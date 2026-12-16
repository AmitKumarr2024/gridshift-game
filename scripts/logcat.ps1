param(
    [string]$Serial,
    [switch]$Clear,
    [string]$ProcessIdFile
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

Write-Host 'LOGCAT_STARTING'
$packageName = 'com.traffic.escape.compat'
$adb = Get-AdbPath
$device = Resolve-AuthorizedAndroidDevice -AdbPath $adb -Serial $Serial
$mutex = Enter-DevMutex -Name 'TrafficPuzzleLogcat' -TimeoutSeconds 0

$lineQueue = $null
$logProcess = $null
$logProcessStarted = $false
$outputHandler = $null
$errorHandler = $null

try {
    $lineQueue = [System.Collections.Concurrent.ConcurrentQueue[string]]::new()
    $logProcess = [System.Diagnostics.Process]::new()
    $logProcess.StartInfo.FileName = $adb
    $logProcess.StartInfo.Arguments = "-s $device logcat -v threadtime"
    $logProcess.StartInfo.UseShellExecute = $false
    $logProcess.StartInfo.CreateNoWindow = $true
    $logProcess.StartInfo.RedirectStandardOutput = $true
    $logProcess.StartInfo.RedirectStandardError = $true
    $logProcess.EnableRaisingEvents = $true
    $queue = $lineQueue
    $outputHandler = [System.Diagnostics.DataReceivedEventHandler]{
        param($sender, $eventArgs)
        if ($eventArgs.Data) { $queue.Enqueue($eventArgs.Data) }
    }
    $errorHandler = [System.Diagnostics.DataReceivedEventHandler]{
        param($sender, $eventArgs)
        if ($eventArgs.Data) { $queue.Enqueue("ADB: $($eventArgs.Data)") }
    }
    $logProcess.add_OutputDataReceived($outputHandler)
    $logProcess.add_ErrorDataReceived($errorHandler)
    $gamePids = [System.Collections.Generic.HashSet[string]]::new()
    $lastPidPoll = [DateTime]::MinValue
    $systemErrorPattern = 'AndroidRuntime|FATAL EXCEPTION|Fatal signal|ActivityManager|WindowManager|InputDispatcher'

    if ($Clear) {
        & $adb -s $device logcat -c
        if ($LASTEXITCODE -ne 0) {
            throw "Could not clear Logcat on device $device."
        }
    }
    if (-not $logProcess.Start()) {
        throw 'ADB Logcat process could not be started.'
    }
    $logProcessStarted = $true
    if ($ProcessIdFile) {
        $processMetadata = [ordered]@{
            ProcessId = $logProcess.Id
            StartTimeUtc = $logProcess.StartTime.ToUniversalTime().ToString('o')
            Serial = $device
            ExecutablePath = $logProcess.StartInfo.FileName
            Arguments = $logProcess.StartInfo.Arguments
        } | ConvertTo-Json -Compress
        $temporaryMetadataFile = "$ProcessIdFile.uploading"
        Set-Content -LiteralPath $temporaryMetadataFile -Value $processMetadata -Encoding Ascii
        Move-Item -LiteralPath $temporaryMetadataFile -Destination $ProcessIdFile -Force
    }
    $logProcess.BeginOutputReadLine()
    $logProcess.BeginErrorReadLine()
    Write-Host "LOGCAT_READY Watching $packageName and Android crash/system errors on $device. Press Ctrl+C to stop."

    while (-not $logProcess.HasExited) {
        if (([DateTime]::UtcNow - $lastPidPoll).TotalSeconds -ge 1) {
            $pidOutput = & $adb -s $device shell pidof $packageName 2>$null
            if ($LASTEXITCODE -eq 0) {
                foreach ($pidValue in ($pidOutput -split '\s+')) {
                    if ($pidValue -match '^\d+$') { [void]$gamePids.Add($pidValue) }
                }
            }
            $lastPidPoll = [DateTime]::UtcNow
        }

        $line = $null
        while ($lineQueue.TryDequeue([ref]$line)) {
            $isGameLine = $false
            if ($line -match '^\d\d-\d\d \d\d:\d\d:\d\d\.\d+\s+(\d+)\s+') {
                $isGameLine = $gamePids.Contains($Matches[1])
            }
            if ($isGameLine -or $line -match $systemErrorPattern -or $line.StartsWith('ADB: ')) {
                Write-Output $line
            }
        }
        Start-Sleep -Milliseconds 100
    }

    if ($logProcess.ExitCode -ne 0) {
        throw "ADB Logcat exited with code $($logProcess.ExitCode)."
    }
}
finally {
    try {
        $logProcessExited = -not $logProcessStarted
        if ($logProcess -and $logProcessStarted) {
            if (-not $logProcess.HasExited) {
                Stop-Process -Id $logProcess.Id -ErrorAction Stop
                if (-not $logProcess.WaitForExit(5000)) {
                    throw "ADB Logcat process PID $($logProcess.Id) did not stop."
                }
            }
            $logProcessExited = $logProcess.HasExited
        }
        if ($logProcess) {
            if ($outputHandler) { $logProcess.remove_OutputDataReceived($outputHandler) }
            if ($errorHandler) { $logProcess.remove_ErrorDataReceived($errorHandler) }
            $logProcess.Dispose()
        }
        if ($ProcessIdFile -and $logProcessExited -and (Test-Path -LiteralPath $ProcessIdFile -PathType Leaf)) {
            Remove-Item -LiteralPath $ProcessIdFile -Force
        }
        if ($ProcessIdFile -and $logProcessExited -and (Test-Path -LiteralPath "$ProcessIdFile.uploading" -PathType Leaf)) {
            Remove-Item -LiteralPath "$ProcessIdFile.uploading" -Force
        }
    } finally {
        try {
            Exit-DevMutex -Mutex $mutex
        } finally {
            Write-Host 'LOGCAT_SHUTDOWN: Logcat process stopped and resources released.'
        }
    }
}
