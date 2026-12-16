$script:OriginalLocalAppData = $env:LOCALAPPDATA
$script:OriginalTemp = $env:TEMP
$script:TestRoot = Join-Path $env:TEMP "traffic-puzzle-log-tests-$([guid]::NewGuid().ToString('N'))"
$null = New-Item -Path $script:TestRoot -ItemType Directory
$env:LOCALAPPDATA = Join-Path $script:TestRoot 'local'
$env:TEMP = Join-Path $script:TestRoot 'temp'
$null = New-Item -Path $env:LOCALAPPDATA -ItemType Directory -Force
$null = New-Item -Path $env:TEMP -ItemType Directory -Force
. "$PSScriptRoot\..\dev-common.ps1"

Describe 'Toolkit log management' {
    It 'caps a Logcat session file at its exact byte limit' {
        $path = Join-Path $script:TestRoot 'capped-session.log'
        $stream = [System.IO.File]::Open(
            $path,
            [System.IO.FileMode]::CreateNew,
            [System.IO.FileAccess]::Write,
            [System.IO.FileShare]::Read
        )
        $writer = [System.IO.StreamWriter]::new(
            $stream,
            [System.Text.UTF8Encoding]::new($false)
        )
        try {
            $maximumBytes = [System.Text.Encoding]::UTF8.GetByteCount('line' + [Environment]::NewLine)
            $firstWrite = Write-ToolkitCappedLogLine -Writer $writer -Line 'line' `
                -CurrentBytes 0 -MaximumBytes $maximumBytes
            $secondWrite = Write-ToolkitCappedLogLine -Writer $writer -Line 'next' `
                -CurrentBytes $firstWrite.CurrentBytes -MaximumBytes $maximumBytes
            $writer.Flush()
            if (-not $firstWrite.Written -or $secondWrite.Written) {
                throw 'The session log did not stop at its byte limit.'
            }
            if ((Get-Item -LiteralPath $path).Length -ne $maximumBytes) {
                throw 'The capped session log exceeded or fell short of its byte limit.'
            }
        } finally {
            $writer.Dispose()
        }
    }

    It 'rotates an oversized ADB log and retains only three rotated files' {
        $directory = Join-Path $script:TestRoot 'rotation'
        $null = New-Item -Path $directory -ItemType Directory -Force
        $logPath = Join-Path $directory 'adb.log'
        $bytes = New-Object byte[] ($script:AdbLogMaximumBytes + 1)
        [System.IO.File]::WriteAllBytes($logPath, $bytes)
        foreach ($index in 1..4) {
            Set-Content -LiteralPath "$logPath.$index" -Value "rotation-$index" -Encoding Ascii
        }

        $result = Invoke-ToolkitAdbLogRotation -LogPath $logPath -WriterStopped

        if (-not $result.Rotated -or -not (Test-Path -LiteralPath "$logPath.1")) {
            throw 'The oversized ADB log was not rotated.'
        }
        if ((Get-Item -LiteralPath "$logPath.1").Length -ne $script:AdbLogMaximumBytes + 1) {
            throw 'The rotated file did not preserve the oversized active log contents.'
        }
        if (Test-Path -LiteralPath "$logPath.4") {
            throw 'More than three rotated ADB logs were retained.'
        }
        if ((Get-Content -LiteralPath "$logPath.3" -Raw).Trim() -ne 'rotation-2') {
            throw 'The newest three rotations were not shifted in the expected order.'
        }
    }

    It 'does not rotate an ADB log while its file is open for writing' {
        $directory = Join-Path $script:TestRoot 'active-adb'
        $null = New-Item -Path $directory -ItemType Directory -Force
        $logPath = Join-Path $directory 'adb.log'
        $stream = [System.IO.File]::Open(
            $logPath,
            [System.IO.FileMode]::CreateNew,
            [System.IO.FileAccess]::Write,
            [System.IO.FileShare]::Read
        )
        try {
            $stream.SetLength($script:AdbLogMaximumBytes + 1)
            $stream.Flush()
            $result = Invoke-ToolkitAdbLogRotation -LogPath $logPath -WriterStopped
            if (-not $result.SkippedActive -or -not (Test-Path -LiteralPath $logPath)) {
                throw 'An active ADB log was not protected.'
            }
        } finally {
            $stream.Dispose()
        }
    }

    It 'keeps the latest three Logcat sessions, expires old workflow logs, and reports cleanup' {
        $logcatDirectory = Get-ToolkitLogDirectory -Kind 'logcat'
        $developmentDirectory = Get-ToolkitLogDirectory -Kind 'dev'
        $null = New-Item -Path $logcatDirectory -ItemType Directory -Force
        $null = New-Item -Path $developmentDirectory -ItemType Directory -Force
        $now = [DateTime]::UtcNow
        $logcatFiles = @()
        for ($index = 0; $index -lt 5; $index++) {
            $path = New-ToolkitLogPath -Kind 'logcat'
            Set-Content -LiteralPath $path -Value "logcat-$index" -Encoding Ascii
            $item = Get-Item -LiteralPath $path
            $item.LastWriteTimeUtc = $now.AddMinutes(-$index)
            $logcatFiles += $item
        }
        $activeLogcat = $logcatFiles | Sort-Object LastWriteTimeUtc | Select-Object -First 1
        $activeStream = [System.IO.File]::Open(
            $activeLogcat.FullName,
            [System.IO.FileMode]::Open,
            [System.IO.FileAccess]::ReadWrite,
            [System.IO.FileShare]::Read
        )

        $expiredDevelopmentLog = New-ToolkitLogPath -Kind 'dev'
        $recentDevelopmentLog = New-ToolkitLogPath -Kind 'dev'
        Set-Content -LiteralPath $expiredDevelopmentLog -Value 'expired' -Encoding Ascii
        Set-Content -LiteralPath $recentDevelopmentLog -Value 'recent' -Encoding Ascii
        (Get-Item -LiteralPath $expiredDevelopmentLog).LastWriteTimeUtc = $now.AddDays(-8)
        $assetPath = Join-Path $script:TestRoot 'assets\keep.png'
        $null = New-Item -Path (Split-Path -Parent $assetPath) -ItemType Directory -Force
        Set-Content -LiteralPath $assetPath -Value 'not a log' -Encoding Ascii

        try {
            $result = Invoke-ToolkitLogCleanup
            $remainingLogcatFiles = @(Get-ChildItem -LiteralPath $logcatDirectory -File -Filter 'logcat-*.log')
            if ($remainingLogcatFiles.Count -ne 3) {
                throw "Expected three Logcat sessions to remain, found $($remainingLogcatFiles.Count)."
            }
            if (-not (Test-Path -LiteralPath $activeLogcat.FullName) -or
                -not (Test-Path -LiteralPath $recentDevelopmentLog)) {
                throw 'An active or recent log was removed.'
            }
            if (Test-Path -LiteralPath $expiredDevelopmentLog) {
                throw 'A workflow log older than seven days was not removed.'
            }
            if (-not (Test-Path -LiteralPath $assetPath)) {
                throw 'Cleanup touched a non-log asset.'
            }
            if ($result.DeletedFiles.Count -lt 3 -or $result.ReclaimedBytes -le 0) {
                throw 'Cleanup did not report the deleted files and reclaimed space.'
            }

            $secondRun = Invoke-ToolkitLogCleanup
            if ($secondRun.DeletedFiles.Count -ne 0 -or $secondRun.ReclaimedBytes -ne 0) {
                throw 'Cleanup was not idempotent.'
            }
        } finally {
            $activeStream.Dispose()
        }
    }
}

if ($null -eq $script:OriginalLocalAppData) {
    Remove-Item Env:LOCALAPPDATA -ErrorAction SilentlyContinue
} else {
    $env:LOCALAPPDATA = $script:OriginalLocalAppData
}
if ($null -eq $script:OriginalTemp) {
    Remove-Item Env:TEMP -ErrorAction SilentlyContinue
} else {
    $env:TEMP = $script:OriginalTemp
}
if (Test-Path -LiteralPath $script:TestRoot) {
    Remove-Item -LiteralPath $script:TestRoot -Recurse -Force
}
