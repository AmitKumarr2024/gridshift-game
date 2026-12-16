param(
    [string]$Serial,
    [int]$DebounceMilliseconds = 350,
    [string]$ReadyFile,
    [string]$StopFile,
    [int]$OwnerProcessId = 0,
    [long]$OwnerStartTimeUtcTicks = 0,
    [string]$OwnerExecutablePath
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

Write-Host 'ASSET_SYNC_STARTING'
$packageName = 'com.traffic.escape.compat'
$assetRoot = Join-Path $script:ProjectRoot 'assets'
$configFile = Join-Path $script:ProjectRoot 'dev-tools\ui-config.json'
$remoteRoot = "/sdcard/Android/data/$packageName/files/dev-tools"
$adb = Get-AdbPath
$selectedDevice = Resolve-ToolkitAndroidDevice -AdbPath $adb -Serial $Serial
$device = $selectedDevice.Serial
$reconnectTimeoutSeconds = $selectedDevice.ReconnectTimeoutSeconds
if ($OwnerProcessId -gt 0 -and -not (Test-WorkflowProcessOwner -OwnerProcessId $OwnerProcessId `
        -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks -OwnerExecutablePath $OwnerExecutablePath)) {
    throw 'The development workflow supervisor is no longer running.'
}
if (-not (Test-Path $assetRoot -PathType Container)) {
    throw "Source asset directory '$assetRoot' does not exist."
}

$events = [System.Collections.Concurrent.ConcurrentQueue[object]]::new()
$assetWatcher = $null
$configWatcher = $null
$watchers = @()
$subscriptions = @()
$tempMarker = Join-Path $env:TEMP "traffic-puzzle-reload-$PID.txt"

function Register-QueuedEvent {
    param([System.IO.FileSystemWatcher]$Watcher, [string]$EventName, [string]$SourceId, [string]$ActionName)
    $script:subscriptions += Register-ObjectEvent -InputObject $Watcher -EventName $EventName `
        -SourceIdentifier $SourceId -MessageData @{ Queue = $events; Action = $ActionName } -Action {
        $data = $Event.MessageData
        $path = $Event.SourceEventArgs.FullPath
        if ($Event.SourceEventArgs -is [System.IO.RenamedEventArgs]) {
            $oldAction = if ($data.Action -eq 'Config') { 'ConfigDeleted' } else { 'Deleted' }
            $data.Queue.Enqueue([pscustomobject]@{ Action = $oldAction; Path = $Event.SourceEventArgs.OldFullPath })
        }
        $action = $data.Action
        if ($data.Action -eq 'Config' -and $Event.SourceEventArgs.ChangeType -eq [System.IO.WatcherChangeTypes]::Deleted) {
            $action = 'ConfigDeleted'
        }
        $data.Queue.Enqueue([pscustomobject]@{ Action = $action; Path = $path })
    }
}

function Invoke-AdbChecked {
    param([string[]]$Arguments, [string]$FailureMessage)
    while ($true) {
        if ($StopFile -and (Test-Path -LiteralPath $StopFile -PathType Leaf)) {
            throw 'Asset synchronization shutdown was requested.'
        }
        if ($OwnerProcessId -gt 0 -and -not (Test-WorkflowProcessOwner `
                    -OwnerProcessId $OwnerProcessId `
                    -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks `
                    -OwnerExecutablePath $OwnerExecutablePath)) {
            throw 'The development workflow supervisor is no longer running.'
        }
        if (-not (Wait-ForAuthorizedAndroidDevice -AdbPath $adb -Serial $device `
                    -StopFile $StopFile -OwnerProcessId $OwnerProcessId `
                    -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks `
                    -OwnerExecutablePath $OwnerExecutablePath `
                    -TimeoutSeconds $reconnectTimeoutSeconds)) {
            throw 'Asset synchronization stopped while waiting for the Android device.'
        }

        $previousErrorActionPreference = $ErrorActionPreference
        try {
            $ErrorActionPreference = 'Continue'
            $output = @(& $adb -s $device @Arguments 2>&1)
            $exitCode = $LASTEXITCODE
        } finally {
            $ErrorActionPreference = $previousErrorActionPreference
        }

        $outputText = @($output | ForEach-Object { $_.ToString() })
        if ($exitCode -eq 0) {
            return $outputText
        }

        $errorText = $outputText -join "`n"
        $connection = Get-AndroidDeviceConnection -AdbPath $adb -Serial $device
        if ((Test-AdbTransportFailure -Output $errorText) -or
            $connection.Status -ne 'Connected') {
            Write-Warning "$FailureMessage ADB transport interrupted; waiting for $device to reconnect. $errorText"
            Start-Sleep -Milliseconds 500
            continue
        }
        throw "$FailureMessage`n$errorText"
    }
}

function Wait-ForStableFile {
    param([string]$Path)
    $previousLength = -1L
    $previousWrite = [DateTime]::MinValue
    for ($attempt = 0; $attempt -lt 12; $attempt++) {
        if (-not (Test-Path $Path -PathType Leaf)) { return $false }
        $item = Get-Item -LiteralPath $Path
        if ($item.Length -gt 0 -and $item.Length -eq $previousLength -and $item.LastWriteTimeUtc -eq $previousWrite) {
            return $true
        }
        $previousLength = $item.Length
        $previousWrite = $item.LastWriteTimeUtc
        Start-Sleep -Milliseconds 150
    }
    return $false
}

function Get-SafeRelativePath {
    param([string]$Path, [string]$Root)
    $relative = $Path.Substring($Root.Length).TrimStart('\', '/') -replace '\\', '/'
    if ($relative -notmatch '^[A-Za-z0-9._/-]+$' -or $relative.Split('/') -contains '..') {
        Write-Warning "Skipping unsupported asset path '$relative'. Use letters, digits, dots, underscores, and hyphens."
        return $null
    }
    return $relative
}

function Copy-AssetToDevice {
    param([string]$Path, [System.Collections.Generic.List[string]]$Requests)
    $relative = Get-SafeRelativePath -Path $Path -Root $assetRoot
    if (-not $relative) { return }
    $remoteFile = "$remoteRoot/assets/$relative"
    $remoteDirectory = $remoteFile -replace '/[^/]+$', ''
    $remoteTemporary = "$remoteFile.uploading"
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        Invoke-AdbChecked -Arguments @('shell', 'rm', '-f', $remoteFile, $remoteTemporary) `
            -FailureMessage "Could not remove deleted asset '$relative'."
        $Requests.Add("delete:$relative")
        Write-Host "Removed development override: $relative"
        return
    }
    if (-not (Wait-ForStableFile -Path $Path)) {
        Write-Warning "Asset '$relative' did not settle to a stable file; it will be retried on the next change."
        return
    }
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        Invoke-AdbChecked -Arguments @('shell', 'rm', '-f', $remoteFile, $remoteTemporary) `
            -FailureMessage "Could not remove asset '$relative' deleted during synchronization."
        $Requests.Add("delete:$relative")
        Write-Host "Removed development override: $relative"
        return
    }

    Invoke-AdbChecked -Arguments @('shell', 'mkdir', '-p', $remoteDirectory) -FailureMessage "Could not create the device asset directory for '$relative'."
    try {
        Invoke-AdbChecked -Arguments @('push', $Path, $remoteTemporary) -FailureMessage "Could not transfer asset '$relative'."
    } catch {
        if (Test-Path -LiteralPath $Path -PathType Leaf) {
            throw
        }
        Invoke-AdbChecked -Arguments @('shell', 'rm', '-f', $remoteFile, $remoteTemporary) `
            -FailureMessage "Could not remove asset '$relative' deleted during synchronization."
        $Requests.Add("delete:$relative")
        Write-Host "Removed development override: $relative"
        return
    }
    Invoke-AdbChecked -Arguments @('shell', 'mv', '-f', $remoteTemporary, $remoteFile) -FailureMessage "Could not atomically publish asset '$relative'."
    $Requests.Add($relative)
    Write-Host "Synced development asset: $relative"
}

function Copy-UiConfigToDevice {
    param([System.Collections.Generic.List[string]]$Requests)
    if (-not (Test-Path -LiteralPath $configFile -PathType Leaf)) { return }
    if (-not (Wait-ForStableFile -Path $configFile)) {
        Write-Warning 'UI configuration did not settle to a stable file; it will be retried on the next change.'
        return
    }
    $remoteFile = "$remoteRoot/ui-config.json"
    $remoteTemporary = "$remoteFile.uploading"
    Invoke-AdbChecked -Arguments @('shell', 'mkdir', '-p', $remoteRoot) -FailureMessage 'Could not create the device development directory.'
    Invoke-AdbChecked -Arguments @('push', $configFile, $remoteTemporary) -FailureMessage 'Could not transfer ui-config.json.'
    Invoke-AdbChecked -Arguments @('shell', 'mv', '-f', $remoteTemporary, $remoteFile) -FailureMessage 'Could not atomically publish ui-config.json.'
    $Requests.Add('ui-config')
    Write-Host 'Synced UI configuration.'
}

function Remove-UiConfigFromDevice {
    param([System.Collections.Generic.List[string]]$Requests)
    Invoke-AdbChecked -Arguments @('shell', 'rm', '-f', "$remoteRoot/ui-config.json") `
        -FailureMessage 'Could not remove ui-config.json from the device.'
    $Requests.Add('ui-config')
    Write-Host 'Removed UI configuration; runtime defaults will be reloaded.'
}

function Publish-ReloadRequest {
    param([System.Collections.Generic.List[string]]$Requests)
    $uniqueRequests = @($Requests | Select-Object -Unique)
    if ($uniqueRequests.Count -eq 0) { return }
    Set-Content -LiteralPath $tempMarker -Value $uniqueRequests -Encoding Ascii
    $remoteMarker = "$remoteRoot/reload-request.txt"
    $remoteTemporary = "$remoteMarker.uploading"
    Invoke-AdbChecked -Arguments @('push', $tempMarker, $remoteTemporary) -FailureMessage 'Could not send the runtime reload request.'
    Invoke-AdbChecked -Arguments @('shell', 'mv', '-f', $remoteTemporary, $remoteMarker) -FailureMessage 'Could not activate the runtime reload request.'
    Write-Host "Requested safe runtime reload: $($uniqueRequests -join ', ')"
}

$mutex = Enter-DevMutex -Name 'TrafficPuzzleAssetSync' -TimeoutSeconds 0
try {
    $assetWatcher = [System.IO.FileSystemWatcher]::new($assetRoot, '*.png')
    $assetWatcher.IncludeSubdirectories = $true
    $assetWatcher.NotifyFilter = [IO.NotifyFilters]'FileName, LastWrite, Size'
    $assetWatcher.InternalBufferSize = 32768
    $configWatcher = [System.IO.FileSystemWatcher]::new(
        (Split-Path -Parent $configFile),
        (Split-Path -Leaf $configFile)
    )
    $configWatcher.NotifyFilter = [IO.NotifyFilters]'FileName, LastWrite, Size'
    $watchers = @($assetWatcher, $configWatcher)

    $null = Invoke-AdbChecked -Arguments @('shell', 'mkdir', '-p', $remoteRoot) -FailureMessage 'Could not prepare the development asset directory.'
    foreach ($eventName in @('Changed', 'Created', 'Deleted', 'Renamed')) {
        Register-QueuedEvent -Watcher $assetWatcher -EventName $eventName `
            -SourceId "TrafficPuzzle.Asset.$eventName" -ActionName $eventName
        Register-QueuedEvent -Watcher $configWatcher -EventName $eventName `
            -SourceId "TrafficPuzzle.Config.$eventName" -ActionName 'Config'
    }
    $assetWatcher.EnableRaisingEvents = $true
    $configWatcher.EnableRaisingEvents = $true
    Write-Host "ASSET_SYNC_READY device=$device source=$assetRoot"

    $initialRequests = [System.Collections.Generic.List[string]]::new()
    Copy-UiConfigToDevice -Requests $initialRequests
    Publish-ReloadRequest -Requests $initialRequests
    if ($ReadyFile) {
        $syncProcess = Get-Process -Id $PID
        $readyMetadata = [ordered]@{
            ProcessId = $PID
            StartTimeUtcTicks = $syncProcess.StartTime.ToUniversalTime().Ticks
            ExecutablePath = [string]$syncProcess.Path
            StopFile = $StopFile
        } | ConvertTo-Json -Compress
        $temporaryReadyFile = "$ReadyFile.uploading"
        Set-Content -LiteralPath $temporaryReadyFile -Value $readyMetadata -Encoding Ascii
        Move-Item -LiteralPath $temporaryReadyFile -Destination $ReadyFile -Force
    }

    $lastOwnerPoll = [DateTime]::MinValue
    $lastAdbLogMaintenance = [DateTime]::UtcNow
    while (-not ($StopFile -and (Test-Path -LiteralPath $StopFile -PathType Leaf))) {
        if (([DateTime]::UtcNow - $lastAdbLogMaintenance).TotalMinutes -ge 1) {
            Initialize-AdbUsbBackend -AdbPath $adb
            $lastAdbLogMaintenance = [DateTime]::UtcNow
        }
        if ($OwnerProcessId -gt 0 -and
            ([DateTime]::UtcNow - $lastOwnerPoll).TotalSeconds -ge 1) {
            if (-not (Test-WorkflowProcessOwner -OwnerProcessId $OwnerProcessId `
                    -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks `
                    -OwnerExecutablePath $OwnerExecutablePath)) {
                break
            }
            $lastOwnerPoll = [DateTime]::UtcNow
        }
        $firstEvent = $null
        if (-not $events.TryDequeue([ref]$firstEvent)) {
            Start-Sleep -Milliseconds 150
            continue
        }

        Start-Sleep -Milliseconds $DebounceMilliseconds
        $batch = [System.Collections.Generic.List[object]]::new()
        $batch.Add($firstEvent)
        $nextEvent = $null
        while ($events.TryDequeue([ref]$nextEvent)) {
            $batch.Add($nextEvent)
            $nextEvent = $null
        }

        $latestEvents = @{}
        foreach ($event in $batch) {
            $latestEvents[$event.Path] = $event
        }

        $requests = [System.Collections.Generic.List[string]]::new()
        foreach ($event in $latestEvents.Values) {
            if ($event.Action -eq 'Config') {
                Copy-UiConfigToDevice -Requests $requests
            } elseif ($event.Action -eq 'ConfigDeleted') {
                Remove-UiConfigFromDevice -Requests $requests
            } elseif ($event.Path -match '\.png$') {
                Copy-AssetToDevice -Path $event.Path -Requests $requests
            }
        }
        Publish-ReloadRequest -Requests $requests
    }
}
finally {
    try {
        foreach ($watcher in $watchers) {
            if ($null -eq $watcher) { continue }
            $watcher.EnableRaisingEvents = $false
            $watcher.Dispose()
        }
        foreach ($subscription in $subscriptions) {
            if ($null -ne $subscription -and $null -ne $subscription.SubscriptionId) {
                Unregister-Event -SubscriptionId $subscription.SubscriptionId -ErrorAction SilentlyContinue
            }
        }
        Remove-Item -LiteralPath $tempMarker -Force -ErrorAction SilentlyContinue
        if ($ReadyFile) {
            Remove-Item -LiteralPath $ReadyFile -Force -ErrorAction SilentlyContinue
            Remove-Item -LiteralPath "$ReadyFile.uploading" -Force -ErrorAction SilentlyContinue
        }
    } finally {
        try {
            Exit-DevMutex -Mutex $mutex
        } finally {
            Write-Host 'ASSET_SYNC_SHUTDOWN: file watchers stopped and resources released.'
        }
    }
}
