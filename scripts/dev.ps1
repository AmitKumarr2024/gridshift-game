param([string]$Serial)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

Write-Host 'DEV_STARTING'
$deployScript = Join-Path $PSScriptRoot 'deploy-phone.ps1'
$logcatScript = Join-Path $PSScriptRoot 'logcat.ps1'
$syncScript = Join-Path $PSScriptRoot 'sync-assets.ps1'
$powershellPath = Join-Path $PSHOME 'powershell.exe'
$mutex = $null
$logcatService = $null
$syncService = $null
$deviceSerial = $Serial
$shutdownSignal = $null
$services = [System.Collections.Generic.List[object]]::new()
$logcatProcessIdFile = Join-Path $env:TEMP "traffic-puzzle-logcat-$([guid]::NewGuid().ToString('N')).json"
$assetSyncReadyFile = Join-Path $env:TEMP "traffic-puzzle-assets-$([guid]::NewGuid().ToString('N')).ready"
$logcatStopFile = Join-Path $env:TEMP "traffic-puzzle-logcat-$([guid]::NewGuid().ToString('N')).stop"
$assetSyncStopFile = Join-Path $env:TEMP "traffic-puzzle-assets-$([guid]::NewGuid().ToString('N')).stop"
$workflowLogPath = $null
$workflowTranscriptStarted = $false

function ConvertTo-WindowsCommandLineArgument {
    param([AllowEmptyString()][string]$Value)

    if ($Value.Length -gt 0 -and $Value -notmatch '[\s"]') {
        return $Value
    }

    $builder = [System.Text.StringBuilder]::new()
    [void]$builder.Append('"')
    $backslashCount = 0
    foreach ($character in $Value.ToCharArray()) {
        if ($character -eq [char]92) {
            $backslashCount++
            continue
        }
        if ($character -eq [char]34) {
            [void]$builder.Append(('\' * (($backslashCount * 2) + 1)))
            [void]$builder.Append('"')
            $backslashCount = 0
            continue
        }
        if ($backslashCount -gt 0) {
            [void]$builder.Append(('\' * $backslashCount))
            $backslashCount = 0
        }
        [void]$builder.Append($character)
    }
    if ($backslashCount -gt 0) {
        [void]$builder.Append(('\' * ($backslashCount * 2)))
    }
    [void]$builder.Append('"')
    return $builder.ToString()
}

function Set-WorkflowStopSignal {
    param([Parameter(Mandatory = $true)][string]$Path)

    $ownerProcess = Get-Process -Id $PID -ErrorAction Stop
    if ([string]::IsNullOrWhiteSpace([string]$ownerProcess.Path)) {
        throw 'Could not verify the workflow owner before writing a stop signal.'
    }
    $signal = [ordered]@{
        OwnerProcessId = $PID
        OwnerStartTimeUtcTicks = $ownerProcess.StartTime.ToUniversalTime().Ticks
        OwnerExecutablePath = [string]$ownerProcess.Path
    } | ConvertTo-Json -Compress
    Set-Content -LiteralPath $Path -Value $signal -Encoding Ascii
}

function Start-WorkflowService {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [Parameter(Mandatory = $true)][string]$ScriptPath,
        [Parameter(Mandatory = $true)][string[]]$ScriptArguments,
        [Parameter(Mandatory = $true)][string]$StopFile
    )

    $queue = [System.Collections.Concurrent.ConcurrentQueue[string]]::new()
    $process = [System.Diagnostics.Process]::new()
    $process.StartInfo.FileName = $powershellPath
    $process.StartInfo.WorkingDirectory = $script:ProjectRoot
    $process.StartInfo.UseShellExecute = $false
    $process.StartInfo.EnvironmentVariables['ADB_USB_LEGACY'] = [string]$env:ADB_USB_LEGACY
    $process.StartInfo.CreateNoWindow = $true
    $process.StartInfo.RedirectStandardOutput = $true
    $process.StartInfo.RedirectStandardError = $true

    $arguments = @('-NoLogo', '-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $ScriptPath) + $ScriptArguments
    $process.StartInfo.Arguments = (($arguments | ForEach-Object {
        ConvertTo-WindowsCommandLineArgument -Value ([string]$_)
    }) -join ' ')

    $started = $false
    $outputReader = $null
    try {
        if (-not $process.Start()) {
            throw "$Name service process could not be started."
        }
        $started = $true
        $processStartTimeUtcTicks = $process.StartTime.ToUniversalTime().Ticks
        $outputReader = [TrafficPuzzleProcessOutputReader]::new(
            $process,
            $queue,
            "$Name`: ",
            "$Name error: "
        )
        return [pscustomobject]@{
            Name = $Name
            Process = $process
            ProcessStartTimeUtcTicks = $processStartTimeUtcTicks
            ProcessPath = $process.StartInfo.FileName
            OutputQueue = $queue
            OutputReader = $outputReader
            StopFile = $StopFile
            Stopped = $false
        }
    } catch {
        if ($started) {
            if (-not $process.HasExited) {
                try { $process.Kill() } catch { }
                $null = $process.WaitForExit(5000)
            }
            if ($outputReader) {
                $null = $outputReader.WaitForReaders(5000)
            }
        }
        $process.Dispose()
        throw
    }
}

function Receive-WorkflowServiceOutput {
    param([Parameter(Mandatory = $true)][object]$Service)

    $line = $null
    while ($Service.OutputQueue.TryDequeue([ref]$line)) {
        Write-Host $line
        $line = $null
    }
}

function Test-LogcatMetadataReady {
    param([Parameter(Mandatory = $true)][string]$MetadataFile)

    if (-not (Test-Path -LiteralPath $MetadataFile -PathType Leaf)) {
        return $false
    }

    try {
        $metadata = Get-Content -LiteralPath $MetadataFile -Raw | ConvertFrom-Json
        $processId = [int]$metadata.ProcessId
        $startTimeTicks = ConvertTo-WorkflowStartTimeUtcTicks -Metadata $metadata
        $serialFromMetadata = [string]$metadata.Serial
        $arguments = [string]$metadata.Arguments
        $executablePath = [string]$metadata.ExecutablePath
        if ($processId -le 0 -or $startTimeTicks -le 0 -or
            [string]::IsNullOrWhiteSpace($serialFromMetadata) -or
            [string]::IsNullOrWhiteSpace($executablePath) -or
            $arguments -ne "-s $serialFromMetadata logcat -v threadtime") {
            throw 'Logcat ownership metadata is missing valid process identity fields.'
        }
        $identity = Get-WorkflowProcessIdentity -ProcessId $processId `
            -ExpectedStartTimeUtcTicks $startTimeTicks -ExpectedExecutablePath $executablePath
        if ($identity.Status -ne 'Match') {
            throw "Logcat process identity is not valid (status: $($identity.Status))."
        }
        if ($deviceSerial -and $serialFromMetadata -ne $deviceSerial) {
            throw 'Logcat started for a different Android device.'
        }
    } catch {
        throw "Could not verify Logcat readiness: $($_.Exception.Message)"
    }

    return $true
}

function Stop-WorkflowOwnedLogcat {
    param(
        [Parameter(Mandatory = $true)][string]$MetadataFile,
        [string]$ExpectedSerial
    )

    if (-not (Test-Path -LiteralPath $MetadataFile -PathType Leaf)) {
        if (Test-Path -LiteralPath "$MetadataFile.uploading" -PathType Leaf) {
            Remove-Item -LiteralPath "$MetadataFile.uploading" -Force -ErrorAction Stop
        }
        return $true
    }

    try {
        $metadata = Get-Content -LiteralPath $MetadataFile -Raw | ConvertFrom-Json
        $processId = [int]$metadata.ProcessId
        $startTimeTicks = ConvertTo-WorkflowStartTimeUtcTicks -Metadata $metadata
        $serialFromMetadata = [string]$metadata.Serial
        $expectedExecutable = [string]$metadata.ExecutablePath
        $expectedArguments = "-s $serialFromMetadata logcat -v threadtime"
        if ($processId -le 0 -or $startTimeTicks -le 0 -or
            [string]::IsNullOrWhiteSpace($serialFromMetadata) -or
            [string]::IsNullOrWhiteSpace($expectedExecutable) -or
            [string]$metadata.Arguments -ne $expectedArguments -or
            ($ExpectedSerial -and $serialFromMetadata -ne $ExpectedSerial)) {
            throw 'Ownership metadata is incomplete or does not match the expected Logcat command.'
        }
    } catch {
        Write-Warning "Refusing to stop a Logcat process with invalid metadata '$MetadataFile': $($_.Exception.Message)"
        return $false
    }

    $identity = Get-WorkflowProcessIdentity -ProcessId $processId `
        -ExpectedStartTimeUtcTicks $startTimeTicks -ExpectedExecutablePath $expectedExecutable
    if ($identity.Status -eq 'Exited') {
        Remove-Item -LiteralPath $MetadataFile -Force -ErrorAction Stop
        Remove-Item -LiteralPath "$MetadataFile.uploading" -Force -ErrorAction SilentlyContinue
        return $true
    }
    if ($identity.Status -eq 'Different') {
        Write-Warning "PID $processId has been reused; leaving the unrelated process running."
        Remove-Item -LiteralPath $MetadataFile -Force -ErrorAction Stop
        Remove-Item -LiteralPath "$MetadataFile.uploading" -Force -ErrorAction SilentlyContinue
        return $true
    }
    if ($identity.Status -ne 'Match') {
        Write-Warning "Could not verify the process identity for Logcat PID $processId (status: $($identity.Status))."
        return $false
    }

    Write-Host "Stopping workflow-owned ADB Logcat process (PID $processId)..."
    try {
        $identity.Process.Kill()
    } catch {
        if (-not $identity.Process.HasExited) {
            Write-Warning "Could not stop workflow-owned ADB Logcat PID ${processId}: $($_.Exception.Message)"
            return $false
        }
    }
    if (-not $identity.Process.WaitForExit(5000)) {
        Write-Warning "Workflow-owned ADB Logcat process PID $processId did not stop."
        return $false
    }

    $identity = Get-WorkflowProcessIdentity -ProcessId $processId `
        -ExpectedStartTimeUtcTicks $startTimeTicks -ExpectedExecutablePath $expectedExecutable
    if ($identity.Status -eq 'Match' -or $identity.Status -eq 'Unknown') {
        Write-Warning "Workflow-owned ADB Logcat process PID $processId is still not confirmed stopped."
        return $false
    }

    Remove-Item -LiteralPath $MetadataFile -Force -ErrorAction Stop
    Remove-Item -LiteralPath "$MetadataFile.uploading" -Force -ErrorAction SilentlyContinue
    return $true
}

function Clear-StaleWorkflowLogcatMarkers {
    $markerPattern = 'traffic-puzzle-logcat-*.json'
    foreach ($marker in Get-ChildItem -LiteralPath $env:TEMP -Filter $markerPattern -File -ErrorAction SilentlyContinue) {
        if (-not (Stop-WorkflowOwnedLogcat -MetadataFile $marker.FullName)) {
            throw "Could not safely reconcile stale Logcat ownership marker '$($marker.FullName)'."
        }
    }
}

function Stop-WorkflowOwnedAssetSync {
    param([Parameter(Mandatory = $true)][string]$ReadyFile)

    if (-not (Test-Path -LiteralPath $ReadyFile -PathType Leaf)) {
        return $true
    }

    $rawMetadata = Get-Content -LiteralPath $ReadyFile -Raw
    try {
        $metadata = $rawMetadata | ConvertFrom-Json
    } catch {
        $metadata = $null
    }

    if (-not $metadata -or -not $metadata.PSObject.Properties['ProcessId']) {
        $legacyProcessId = 0
        if ([int]::TryParse(([string]$rawMetadata).Trim(), [ref]$legacyProcessId) -and $legacyProcessId -gt 0) {
            $legacyProcess = Get-Process -Id $legacyProcessId -ErrorAction SilentlyContinue
            if (-not $legacyProcess) {
                if (Test-Path -LiteralPath $ReadyFile -PathType Leaf) {
                    Remove-Item -LiteralPath $ReadyFile -Force -ErrorAction Stop
                }
                return $true
            }
        }
        Write-Warning "Refusing to stop asset sync with invalid ownership metadata '$ReadyFile'."
        return $false
    }

    try {
        $processId = [int]$metadata.ProcessId
        $startTimeTicks = ConvertTo-WorkflowStartTimeUtcTicks -Metadata $metadata
        $expectedExecutable = [string]$metadata.ExecutablePath
    } catch {
        Write-Warning "Refusing to stop asset sync with invalid ownership metadata '$ReadyFile'."
        return $false
    }

    if ($processId -le 0 -or $startTimeTicks -le 0 -or [string]::IsNullOrWhiteSpace($expectedExecutable)) {
        Write-Warning "Refusing to stop asset sync with incomplete ownership metadata '$ReadyFile'."
        return $false
    }

    $identity = Get-WorkflowProcessIdentity -ProcessId $processId `
        -ExpectedStartTimeUtcTicks $startTimeTicks -ExpectedExecutablePath $expectedExecutable
    if ($identity.Status -eq 'Exited' -or $identity.Status -eq 'Different') {
        if (Test-Path -LiteralPath $ReadyFile -PathType Leaf) {
            Remove-Item -LiteralPath $ReadyFile -Force -ErrorAction Stop
        }
        return $true
    }
    if ($identity.Status -ne 'Match') {
        Write-Warning "Could not verify asset-sync PID $processId (status: $($identity.Status))."
        return $false
    }

    $stopFile = [string]$metadata.StopFile
    $tempPath = [System.IO.Path]::GetFullPath($env:TEMP).TrimEnd('\') + '\'
    $validStopFile = $false
    if (-not [string]::IsNullOrWhiteSpace($stopFile)) {
        try {
            $fullStopPath = [System.IO.Path]::GetFullPath($stopFile)
            $validStopFile = $fullStopPath.StartsWith($tempPath, [StringComparison]::OrdinalIgnoreCase) -and
                [System.IO.Path]::GetFileName($fullStopPath) -match '^traffic-puzzle-assets-[a-f0-9]{32}\.stop$'
        } catch {
            $validStopFile = $false
        }
    }
    if ($validStopFile) {
        Set-WorkflowStopSignal -Path $fullStopPath
    }

    for ($attempt = 0; $attempt -lt 100; $attempt++) {
        Start-Sleep -Milliseconds 100
        $identity = Get-WorkflowProcessIdentity -ProcessId $processId `
            -ExpectedStartTimeUtcTicks $startTimeTicks -ExpectedExecutablePath $expectedExecutable
        if ($identity.Status -eq 'Exited' -or $identity.Status -eq 'Different') {
            if (Test-Path -LiteralPath $ReadyFile -PathType Leaf) {
                Remove-Item -LiteralPath $ReadyFile -Force -ErrorAction Stop
            }
            if ($validStopFile -and (Test-Path -LiteralPath $fullStopPath -PathType Leaf)) {
                Remove-Item -LiteralPath $fullStopPath -Force -ErrorAction SilentlyContinue
            }
            return $true
        }
        if ($identity.Status -ne 'Match') {
            Write-Warning "Could not confirm asset-sync PID $processId stopped (status: $($identity.Status))."
            return $false
        }
    }

    Write-Warning "Refusing to forcibly stop asset-sync PID $processId while it may be completing an ADB transfer."
    return $false
}

function Clear-StaleWorkflowAssetMarkers {
    foreach ($marker in Get-ChildItem -LiteralPath $env:TEMP -Filter 'traffic-puzzle-assets-*.ready' `
            -File -ErrorAction SilentlyContinue) {
        if (-not (Stop-WorkflowOwnedAssetSync -ReadyFile $marker.FullName)) {
            throw "Could not safely reconcile stale asset-sync marker '$($marker.FullName)'."
        }
    }
}

function Clear-StaleWorkflowStopMarkers {
    foreach ($marker in Get-ChildItem -LiteralPath $env:TEMP -File -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -match '^traffic-puzzle-(logcat|assets)-[a-f0-9]{32}\.stop$' }) {
        $rawSignal = Get-Content -LiteralPath $marker.FullName -Raw -ErrorAction Stop
        $ownerId = 0
        $ownerTicks = 0L
        $ownerPath = ''
        try {
            $signal = $rawSignal | ConvertFrom-Json
            if ($signal.PSObject.Properties['OwnerProcessId']) {
                $ownerId = [int]$signal.OwnerProcessId
                $ownerTicks = [long]$signal.OwnerStartTimeUtcTicks
                $ownerPath = [string]$signal.OwnerExecutablePath
            }
        } catch {
            $ownerId = 0
        }

        if ($ownerId -gt 0 -and $ownerTicks -gt 0 -and -not [string]::IsNullOrWhiteSpace($ownerPath)) {
            $identity = Get-WorkflowProcessIdentity -ProcessId $ownerId `
                -ExpectedStartTimeUtcTicks $ownerTicks -ExpectedExecutablePath $ownerPath
            if ($identity.Status -eq 'Match') {
                throw "Stop marker '$($marker.Name)' belongs to a running workflow supervisor (PID $ownerId)."
            }
            if ($identity.Status -ne 'Exited' -and $identity.Status -ne 'Different') {
                throw "Could not safely reconcile stop marker '$($marker.Name)' (owner status: $($identity.Status))."
            }
        } else {
            $legacyOwnerId = 0
            if (-not [int]::TryParse(([string]$rawSignal).Trim(), [ref]$legacyOwnerId) -or
                $legacyOwnerId -le 0 -or (Get-Process -Id $legacyOwnerId -ErrorAction SilentlyContinue)) {
                throw "Could not safely reconcile stop marker '$($marker.Name)'."
            }
        }

        Remove-Item -LiteralPath $marker.FullName -Force -ErrorAction Stop
        Write-Host "Removed stale workflow stop marker '$($marker.Name)'."
    }
}

function Test-AssetSyncMetadataReady {
    param([Parameter(Mandatory = $true)][string]$ReadyFile)

    if (-not (Test-Path -LiteralPath $ReadyFile -PathType Leaf)) {
        return $false
    }

    try {
        $metadata = Get-Content -LiteralPath $ReadyFile -Raw | ConvertFrom-Json
        $processId = [int]$metadata.ProcessId
        $startTimeTicks = ConvertTo-WorkflowStartTimeUtcTicks -Metadata $metadata
        $executablePath = [string]$metadata.ExecutablePath
        $stopFile = [string]$metadata.StopFile
        if ($processId -ne $syncService.Process.Id -or
            [Math]::Abs($startTimeTicks - $syncService.ProcessStartTimeUtcTicks) -gt [TimeSpan]::TicksPerSecond -or
            $executablePath -ine $syncService.ProcessPath -or
            $stopFile -ine $syncService.StopFile) {
            throw 'Asset-sync ownership metadata does not match the started service.'
        }
        $identity = Get-WorkflowProcessIdentity -ProcessId $processId `
            -ExpectedStartTimeUtcTicks $startTimeTicks -ExpectedExecutablePath $executablePath
        if ($identity.Status -ne 'Match') {
            throw "Asset-sync process identity is not valid (status: $($identity.Status))."
        }
    } catch {
        throw "Could not verify asset-sync readiness: $($_.Exception.Message)"
    }

    return $true
}

function Stop-WorkflowService {
    param([Parameter(Mandatory = $true)][object]$Service)

    $process = $Service.Process
    if (-not $process.HasExited) {
        try {
            Set-WorkflowStopSignal -Path $Service.StopFile
        } catch {
            Write-Warning "Could not request graceful shutdown of $($Service.Name): $($_.Exception.Message)"
        }
        for ($attempt = 0; $attempt -lt 150 -and -not $process.HasExited; $attempt++) {
            Receive-WorkflowServiceOutput -Service $Service
            Start-Sleep -Milliseconds 100
        }

        if (-not $process.HasExited) {
            if ($Service.Name -eq 'Asset sync') {
                throw "Asset sync PID $($process.Id) is still active; it was not force-stopped during a possible ADB transfer."
            }
            $identity = Get-WorkflowProcessIdentity -ProcessId $process.Id `
                -ExpectedStartTimeUtcTicks $Service.ProcessStartTimeUtcTicks `
                -ExpectedExecutablePath $Service.ProcessPath
            if ($identity.Status -ne 'Match') {
                throw "Refusing to terminate $($Service.Name) PID $($process.Id): identity status is $($identity.Status)."
            }
            $identity.Process.Kill()
            if (-not $identity.Process.WaitForExit(5000)) {
                throw "$($Service.Name) PID $($process.Id) did not stop after termination was requested."
            }
        }
    }

    $null = $process.WaitForExit(5000)
    if (-not $process.HasExited) {
        throw "$($Service.Name) PID $($process.Id) is still running."
    }
    if (-not $Service.OutputReader.WaitForReaders(5000)) {
        throw "$($Service.Name) output streams did not close after its process exited."
    }
    Receive-WorkflowServiceOutput -Service $Service
    $process.Dispose()
    $Service.Stopped = $true
    Remove-Item -LiteralPath $Service.StopFile -Force -ErrorAction SilentlyContinue
}

try {
    $workflowLogPath = New-ToolkitLogPath -Kind 'dev'
    Start-Transcript -Path $workflowLogPath -NoClobber | Out-Null
    $workflowTranscriptStarted = $true
    Write-Host "DEV_LOG: $workflowLogPath"

    $mutex = Enter-DevMutex -Name 'TrafficPuzzleDevelopmentEnvironment' -TimeoutSeconds 0
    $shutdownSignal = [TrafficPuzzleCancelSignal]::new()

    Clear-StaleWorkflowLogcatMarkers
    Clear-StaleWorkflowAssetMarkers
    Clear-StaleWorkflowStopMarkers
    if ($shutdownSignal.IsSet) {
        throw 'Shutdown requested before deployment began.'
    }
    $adbPath = Get-AdbPath
    $selectedDevice = Resolve-ToolkitAndroidDevice -AdbPath $adbPath -Serial $Serial
    $deviceSerial = $selectedDevice.Serial
    & $deployScript -Serial $deviceSerial
    if ($LASTEXITCODE -ne 0) {
        throw 'Phone deployment failed; the development environment was not started.'
    }
    if ($shutdownSignal.IsSet) {
        throw 'Shutdown requested before development services started.'
    }
    $ownerProcess = Get-Process -Id $PID
    $ownerStartTimeUtcTicks = $ownerProcess.StartTime.ToUniversalTime().Ticks
    $ownerExecutablePath = [string]$ownerProcess.Path
    if ([string]::IsNullOrWhiteSpace($ownerExecutablePath)) {
        throw 'Could not verify the development workflow process identity.'
    }

    $logcatService = Start-WorkflowService -Name 'Logcat' -ScriptPath $logcatScript `
        -ScriptArguments @(
            '-Serial', $deviceSerial,
            '-ProcessIdFile', $logcatProcessIdFile,
            '-StopFile', $logcatStopFile,
            '-OwnerProcessId', [string]$PID,
            '-OwnerStartTimeUtcTicks', [string]$ownerStartTimeUtcTicks,
            '-OwnerExecutablePath', $ownerExecutablePath
        ) `
        -StopFile $logcatStopFile
    $services.Add($logcatService)
    $syncService = Start-WorkflowService -Name 'Asset sync' -ScriptPath $syncScript `
        -ScriptArguments @(
            '-Serial', $deviceSerial,
            '-ReadyFile', $assetSyncReadyFile,
            '-StopFile', $assetSyncStopFile,
            '-OwnerProcessId', [string]$PID,
            '-OwnerStartTimeUtcTicks', [string]$ownerStartTimeUtcTicks,
            '-OwnerExecutablePath', $ownerExecutablePath
        ) `
        -StopFile $assetSyncStopFile
    $services.Add($syncService)

    $startupTimer = [System.Diagnostics.Stopwatch]::StartNew()
    while (-not ((Test-Path -LiteralPath $logcatProcessIdFile -PathType Leaf) -and
            (Test-Path -LiteralPath $assetSyncReadyFile -PathType Leaf))) {
        if ($shutdownSignal.IsSet) {
            throw 'Shutdown requested while development services were starting.'
        }
        foreach ($service in $services) {
            Receive-WorkflowServiceOutput -Service $service
            if ($service.Process.HasExited) {
                $null = $service.Process.WaitForExit()
                Receive-WorkflowServiceOutput -Service $service
                throw "$($service.Name) exited during startup with code $($service.Process.ExitCode)."
            }
        }
        if ($startupTimer.Elapsed.TotalSeconds -ge 30) {
            throw 'Timed out waiting for Logcat and asset synchronization to become ready.'
        }
        Start-Sleep -Milliseconds 200
    }
    $startupTimer.Stop()
    if (-not (Test-LogcatMetadataReady -MetadataFile $logcatProcessIdFile)) {
        throw 'Logcat did not publish valid process ownership metadata.'
    }
    if (-not (Test-AssetSyncMetadataReady -ReadyFile $assetSyncReadyFile)) {
        throw 'Asset synchronization did not publish valid process ownership metadata.'
    }

    Write-Host 'DEV_READY: deployment complete; Logcat and asset synchronization are running. Press Ctrl+C to stop.'
    $null = Invoke-ToolkitLogCleanup
    $nextAdbLogMaintenance = [DateTime]::UtcNow.AddMinutes(1)
    while (-not $shutdownSignal.IsSet) {
        if ([DateTime]::UtcNow -ge $nextAdbLogMaintenance) {
            Initialize-AdbUsbBackend -AdbPath $adbPath
            $nextAdbLogMaintenance = [DateTime]::UtcNow.AddMinutes(1)
        }
        foreach ($service in $services) {
            Receive-WorkflowServiceOutput -Service $service
            if ($service.Process.HasExited) {
                $null = $service.Process.WaitForExit()
                Receive-WorkflowServiceOutput -Service $service
                throw "$($service.Name) stopped unexpectedly with code $($service.Process.ExitCode)."
            }
        }
        Start-Sleep -Milliseconds 200
    }
}
finally {
    try {
        Write-Host 'DEV_SHUTDOWN: stopping workflow-owned services...'
        $cleanupFailures = [System.Collections.Generic.List[string]]::new()

        foreach ($service in $services) {
            try {
                Stop-WorkflowService -Service $service
            } catch {
                $cleanupFailures.Add("$($service.Name): $($_.Exception.Message)")
                Write-Warning "Could not stop $($service.Name): $($_.Exception.Message)"
            }
        }

        try {
            if (-not (Stop-WorkflowOwnedLogcat -MetadataFile $logcatProcessIdFile -ExpectedSerial $deviceSerial)) {
                $cleanupFailures.Add('Could not confirm that workflow-owned Logcat has stopped.')
            }
        } catch {
            $cleanupFailures.Add("Logcat cleanup: $($_.Exception.Message)")
            Write-Warning "Could not finish Logcat cleanup: $($_.Exception.Message)"
        }

        if ($syncService -and -not $syncService.Stopped) {
            $cleanupFailures.Add("Asset sync PID $($syncService.Process.Id) is still running.")
        }
        if ($logcatService -and -not $logcatService.Stopped) {
            $cleanupFailures.Add("Logcat service PID $($logcatService.Process.Id) is still running.")
        }

        if (-not $syncService -or $syncService.Stopped) {
            foreach ($markerFile in @(
                $assetSyncReadyFile,
                "$assetSyncReadyFile.uploading",
                $assetSyncStopFile
                )) {
                if (-not (Test-Path -LiteralPath $markerFile -PathType Leaf)) {
                    continue
                }
                try {
                    Remove-Item -LiteralPath $markerFile -Force -ErrorAction Stop
                } catch {
                    if (Test-Path -LiteralPath $markerFile -PathType Leaf) {
                        $message = "Could not remove workflow marker '$markerFile': $($_.Exception.Message)"
                        $cleanupFailures.Add($message)
                        Write-Warning $message
                    }
                }
            }
        }
        if (-not $logcatService -or $logcatService.Stopped) {
            Remove-Item -LiteralPath $logcatStopFile -Force -ErrorAction SilentlyContinue
        }
        if ($shutdownSignal) {
            try {
                $shutdownSignal.Dispose()
            } catch {
                $cleanupFailures.Add("Could not release the Ctrl+C handler: $($_.Exception.Message)")
            }
        }
        if ($mutex) {
            try {
                Exit-DevMutex -Mutex $mutex
            } catch {
                $cleanupFailures.Add("Could not release the development mutex: $($_.Exception.Message)")
            }
        }

        if ($cleanupFailures.Count -gt 0) {
            $cleanupMessage = $cleanupFailures -join '; '
            Write-Host "DEV_SHUTDOWN_INCOMPLETE: $cleanupMessage"
            throw "Development workflow cleanup did not finish: $cleanupMessage"
        }
        Write-Host 'DEV_SHUTDOWN_COMPLETE: owned services stopped; Gradle/IDE processes were not terminated.'
    } finally {
        if ($workflowTranscriptStarted) {
            Stop-Transcript | Out-Null
        }
    }
}
