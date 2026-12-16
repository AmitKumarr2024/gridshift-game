param([string]$Serial)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

Write-Host 'DEV_STARTING'
$deployScript = Join-Path $PSScriptRoot 'deploy-phone.ps1'
$logcatScript = Join-Path $PSScriptRoot 'logcat.ps1'
$syncScript = Join-Path $PSScriptRoot 'sync-assets.ps1'
$mutex = $null
$logcatJob = $null
$syncJob = $null
$deviceSerial = $Serial
$shutdownRequested = $false
$cancelHandler = $null
$logcatProcessIdFile = Join-Path $env:TEMP "traffic-puzzle-logcat-$([guid]::NewGuid().ToString('N')).json"
$assetSyncReadyFile = Join-Path $env:TEMP "traffic-puzzle-assets-$([guid]::NewGuid().ToString('N')).ready"

function Stop-WorkflowOwnedLogcat {
    param([string]$MetadataFile, [string]$ExpectedSerial)

    if (-not (Test-Path -LiteralPath $MetadataFile -PathType Leaf)) { return }
    $metadata = Get-Content -LiteralPath $MetadataFile -Raw | ConvertFrom-Json
    $processId = [int]$metadata.ProcessId
    $process = Get-CimInstance Win32_Process -Filter "ProcessId = $processId"
    if (-not $process) {
        Remove-Item -LiteralPath $MetadataFile -Force -ErrorAction SilentlyContinue
        Remove-Item -LiteralPath "$MetadataFile.uploading" -Force -ErrorAction SilentlyContinue
        return
    }

    $expectedExecutable = [System.IO.Path]::GetFullPath([string]$metadata.ExecutablePath)
    $actualExecutable = [System.IO.Path]::GetFullPath([string]$process.ExecutablePath)
    $expectedStart = [DateTime]::Parse([string]$metadata.StartTimeUtc).ToUniversalTime()
    $actualStart = [System.Management.ManagementDateTimeConverter]::ToDateTime($process.CreationDate).ToUniversalTime()
    $startDifference = [Math]::Abs(($actualStart - $expectedStart).TotalSeconds)
    $expectedArguments = "-s $ExpectedSerial logcat -v threadtime"
    $ownsProcess = $metadata.Serial -eq $ExpectedSerial -and
        $process.Name -eq 'adb.exe' -and
        $actualExecutable -ieq $expectedExecutable -and
        $process.CommandLine.Contains($expectedArguments) -and
        $startDifference -lt 2
    if (-not $ownsProcess) {
        Write-Warning "Refusing to stop PID $processId because it no longer matches this workflow's Logcat process."
        Remove-Item -LiteralPath $MetadataFile -Force -ErrorAction SilentlyContinue
        Remove-Item -LiteralPath "$MetadataFile.uploading" -Force -ErrorAction SilentlyContinue
        return
    }

    Write-Host "Stopping workflow-owned ADB Logcat process (PID $processId)..."
    Stop-Process -Id $processId -ErrorAction Stop
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        if (-not (Get-CimInstance Win32_Process -Filter "ProcessId = $processId")) {
            Remove-Item -LiteralPath $MetadataFile -Force -ErrorAction SilentlyContinue
            Remove-Item -LiteralPath "$MetadataFile.uploading" -Force -ErrorAction SilentlyContinue
            return
        }
        Start-Sleep -Milliseconds 100
    }
    throw "Workflow-owned ADB Logcat process PID $processId did not stop."
}

try {
    $mutex = Enter-DevMutex -Name 'TrafficPuzzleDevelopmentEnvironment' -TimeoutSeconds 0
    if ($Serial) {
        & $deployScript -Serial $Serial
    } else {
        & $deployScript
    }
    if ($LASTEXITCODE -ne 0) {
        throw 'Phone deployment failed; the development environment was not started.'
    }
    if (-not $deviceSerial) {
        $deviceSerial = Resolve-AuthorizedAndroidDevice -AdbPath (Get-AdbPath)
    }
    $cancelHandler = [ConsoleCancelEventHandler]{
        param($sender, $eventArgs)
        $eventArgs.Cancel = $true
        $script:shutdownRequested = $true
    }
    [Console]::add_CancelKeyPress($cancelHandler)

    if ($deviceSerial) {
        $logcatJob = Start-Job -Name 'TrafficPuzzleLogcat' -ScriptBlock {
            param($ScriptPath, $DeviceSerial, $ProcessIdFile)
            & $ScriptPath -Serial $DeviceSerial -ProcessIdFile $ProcessIdFile
        } -ArgumentList $logcatScript, $deviceSerial, $logcatProcessIdFile
        $syncJob = Start-Job -Name 'TrafficPuzzleAssetSync' -ScriptBlock {
            param($ScriptPath, $DeviceSerial, $ReadyFile)
            & $ScriptPath -Serial $DeviceSerial -ReadyFile $ReadyFile
        } -ArgumentList $syncScript, $deviceSerial, $assetSyncReadyFile
    } else {
        $logcatJob = Start-Job -Name 'TrafficPuzzleLogcat' -ScriptBlock {
            param($ScriptPath, $ProcessIdFile)
            & $ScriptPath -ProcessIdFile $ProcessIdFile
        } -ArgumentList $logcatScript, $logcatProcessIdFile
        $syncJob = Start-Job -Name 'TrafficPuzzleAssetSync' -ScriptBlock {
            param($ScriptPath)
            & $ScriptPath
        } -ArgumentList $syncScript
    }

    $startupTimer = [System.Diagnostics.Stopwatch]::StartNew()
    while (-not ((Test-Path -LiteralPath $logcatProcessIdFile -PathType Leaf) -and
            (Test-Path -LiteralPath $assetSyncReadyFile -PathType Leaf))) {
        if ($script:shutdownRequested) {
            throw 'Shutdown requested while development services were starting.'
        }
        $jobs = @($logcatJob, $syncJob) | Where-Object { $_ }
        Receive-Job -Job $jobs -ErrorAction Continue
        $failedJobs = @($logcatJob, $syncJob) | Where-Object { $_.State -eq 'Failed' }
        if ($failedJobs.Count -gt 0) {
            Receive-Job -Job $failedJobs -ErrorAction Continue
            throw "Development service failed during startup: $($failedJobs.Name -join ', ')."
        }
        if ($startupTimer.Elapsed.TotalSeconds -ge 30) {
            throw 'Timed out waiting for Logcat and asset synchronization to become ready.'
        }
        Start-Sleep -Milliseconds 200
    }
    $startupTimer.Stop()
    Write-Host 'DEV_READY: deployment complete; Logcat and asset synchronization are running. Press Ctrl+C to stop.'
    while (-not $script:shutdownRequested) {
        $jobs = @($logcatJob, $syncJob) | Where-Object { $_ }
        Receive-Job -Job $jobs -ErrorAction Continue
        $failedJobs = @($logcatJob, $syncJob) | Where-Object { $_.State -eq 'Failed' }
        if ($failedJobs.Count -gt 0) {
            foreach ($job in $failedJobs) {
                Receive-Job -Job $job -ErrorAction Continue
            }
            throw "Development service failed: $($failedJobs.Name -join ', ')."
        }
        $stoppedJobs = @($logcatJob, $syncJob) | Where-Object {
            $_ -and $_.State -notin @('Running', 'NotStarted')
        }
        if ($stoppedJobs.Count -gt 0) {
            throw "Development service stopped unexpectedly: $($stoppedJobs.Name -join ', ')."
        }
        Start-Sleep -Milliseconds 500
    }
}
finally {
    Write-Host 'DEV_SHUTDOWN: stopping workflow-owned services...'
    $jobs = @($logcatJob, $syncJob) | Where-Object { $_ }
    $cleanupError = $null
    try {
        Stop-WorkflowOwnedLogcat -MetadataFile $logcatProcessIdFile -ExpectedSerial $deviceSerial
    } catch {
        $cleanupError = $_.Exception.Message
        Write-Warning "Could not stop the workflow-owned Logcat process: $cleanupError"
    }
    if ($jobs.Count -gt 0) {
        Stop-Job -Job $jobs -ErrorAction SilentlyContinue
        Wait-Job -Job $jobs -Timeout 10 | Out-Null
        try {
            Stop-WorkflowOwnedLogcat -MetadataFile $logcatProcessIdFile -ExpectedSerial $deviceSerial
        } catch {
            if (-not $cleanupError) { $cleanupError = $_.Exception.Message }
            Write-Warning "Could not finish stopping the workflow-owned Logcat process: $($_.Exception.Message)"
        }
        Remove-Job -Job $jobs -Force -ErrorAction SilentlyContinue
    }
    Remove-Item -LiteralPath $assetSyncReadyFile -Force -ErrorAction SilentlyContinue
    if ($cancelHandler) {
        [Console]::remove_CancelKeyPress($cancelHandler)
    }
    if ($mutex) {
        Exit-DevMutex -Mutex $mutex
    }
    if ($cleanupError) {
        Write-Error "Development workflow cleanup did not finish: $cleanupError"
    } else {
        Write-Host 'DEV_SHUTDOWN_COMPLETE: owned services stopped; Gradle/IDE processes were not terminated.'
    }
}
