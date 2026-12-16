$script:AdbLogMaximumBytes = 5 * 1000 * 1000
$script:AdbLogRetainedFiles = 3
$script:LogcatSessionMaximumBytes = 10 * 1000 * 1000
$script:LogcatSessionRetainedFiles = 3
$script:DevelopmentLogRetentionDays = 7

function Get-ToolkitLogRoot {
    $basePath = if ($env:LOCALAPPDATA) { $env:LOCALAPPDATA } else { $env:TEMP }
    return (Join-Path (Join-Path $basePath 'CarParkingPuzzle') 'logs')
}

function Get-ToolkitLogDirectory {
    param([Parameter(Mandatory = $true)][ValidateSet('dev', 'logcat')][string]$Kind)

    return (Join-Path (Get-ToolkitLogRoot) $Kind)
}

function New-ToolkitLogPath {
    param([Parameter(Mandatory = $true)][ValidateSet('dev', 'logcat')][string]$Kind)

    $directory = Get-ToolkitLogDirectory -Kind $Kind
    $null = New-Item -Path $directory -ItemType Directory -Force
    $timestamp = [DateTime]::UtcNow.ToString(
        'yyyyMMdd-HHmmss-fff',
        [Globalization.CultureInfo]::InvariantCulture
    )
    $fileName = '{0}-{1}-{2}-{3}.log' -f $Kind, $timestamp, $PID, [guid]::NewGuid().ToString('N')
    return (Join-Path $directory $fileName)
}

function Write-ToolkitCappedLogLine {
    param(
        [Parameter(Mandatory = $true)][System.IO.StreamWriter]$Writer,
        [Parameter(Mandatory = $true)][string]$Line,
        [Parameter(Mandatory = $true)][long]$CurrentBytes,
        [Parameter(Mandatory = $true)][long]$MaximumBytes
    )

    $lineBytes = [System.Text.Encoding]::UTF8.GetByteCount($Line + [Environment]::NewLine)
    if ($CurrentBytes + $lineBytes -gt $MaximumBytes) {
        return [pscustomobject]@{
            Written = $false
            CurrentBytes = $CurrentBytes
            LineBytes = $lineBytes
        }
    }

    $Writer.WriteLine($Line)
    return [pscustomobject]@{
        Written = $true
        CurrentBytes = $CurrentBytes + $lineBytes
        LineBytes = $lineBytes
    }
}

function Test-ToolkitLogFileActive {
    param([Parameter(Mandatory = $true)][string]$Path)

    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        return $false
    }

    $stream = $null
    try {
        $stream = [System.IO.File]::Open(
            $Path,
            [System.IO.FileMode]::Open,
            [System.IO.FileAccess]::Read,
            [System.IO.FileShare]::None
        )
        return $false
    } catch [System.IO.IOException] {
        return $true
    } catch [System.UnauthorizedAccessException] {
        return $true
    } finally {
        if ($stream) {
            $stream.Dispose()
        }
    }
}

function Test-AdbServerProcessActive {
    param([string]$AdbPath)

    $expectedPath = if ($AdbPath) { [System.IO.Path]::GetFullPath($AdbPath) } else { $null }
    $processes = Get-CimInstance Win32_Process -Filter "Name='adb.exe'" -ErrorAction Stop
    foreach ($process in $processes) {
        if ([string]$process.CommandLine -notmatch '(?i)\bfork-server\s+server\b') {
            continue
        }
        if (-not $expectedPath -or
            [string]::IsNullOrWhiteSpace([string]$process.ExecutablePath) -or
            [System.IO.Path]::GetFullPath([string]$process.ExecutablePath) -ieq $expectedPath) {
            return $true
        }
    }
    return $false
}

function Invoke-ToolkitAdbLogRotation {
    param(
        [Parameter(Mandatory = $true)][string]$LogPath,
        [long]$MaximumBytes = $script:AdbLogMaximumBytes,
        [int]$RetainedFiles = $script:AdbLogRetainedFiles,
        [switch]$WriterStopped
    )

    $deletedFiles = [System.Collections.Generic.List[object]]::new()
    $rotated = $false
    $skippedActive = $false
    $directory = Split-Path -Parent $LogPath
    $fileName = Split-Path -Leaf $LogPath
    $rotatedFiles = @()
    if (Test-Path -LiteralPath $directory -PathType Container) {
        $rotatedFiles = @(Get-ChildItem -LiteralPath $directory -File |
            Where-Object { $_.Name -match ('^{0}\.(\d+)$' -f [regex]::Escape($fileName)) } |
            Sort-Object { [int]($_.Name -replace '^.*\.', '') })
    }

    foreach ($oldFile in @($rotatedFiles | Select-Object -Skip $RetainedFiles)) {
        if (Test-ToolkitLogFileActive -Path $oldFile.FullName) {
            $skippedActive = $true
            continue
        }
        $length = $oldFile.Length
        Remove-Item -LiteralPath $oldFile.FullName -Force -ErrorAction Stop
        $deletedFiles.Add([pscustomobject]@{ Path = $oldFile.FullName; Bytes = $length })
    }

    if (-not (Test-Path -LiteralPath $LogPath -PathType Leaf)) {
        return [pscustomobject]@{
            Rotated = $false
            SkippedActive = $skippedActive
            DeletedFiles = @($deletedFiles)
        }
    }

    $activeFile = Get-Item -LiteralPath $LogPath
    if ($activeFile.Length -le $MaximumBytes) {
        return [pscustomobject]@{
            Rotated = $false
            SkippedActive = $skippedActive
            DeletedFiles = @($deletedFiles)
        }
    }
    if (-not $WriterStopped -or (Test-ToolkitLogFileActive -Path $LogPath)) {
        $skippedActive = $true
        return [pscustomobject]@{
            Rotated = $false
            SkippedActive = $skippedActive
            DeletedFiles = @($deletedFiles)
        }
    }

    for ($index = 1; $index -le $RetainedFiles; $index++) {
        $rotatedPath = "$LogPath.$index"
        if ((Test-Path -LiteralPath $rotatedPath -PathType Leaf) -and
            (Test-ToolkitLogFileActive -Path $rotatedPath)) {
            return [pscustomobject]@{
                Rotated = $false
                SkippedActive = $true
                DeletedFiles = @($deletedFiles)
            }
        }
    }

    $oldestPath = "$LogPath.$RetainedFiles"
    if (Test-Path -LiteralPath $oldestPath -PathType Leaf) {
        $oldestLength = (Get-Item -LiteralPath $oldestPath).Length
        Remove-Item -LiteralPath $oldestPath -Force -ErrorAction Stop
        $deletedFiles.Add([pscustomobject]@{ Path = $oldestPath; Bytes = $oldestLength })
    }
    for ($index = $RetainedFiles - 1; $index -ge 1; $index--) {
        $source = "$LogPath.$index"
        if (Test-Path -LiteralPath $source -PathType Leaf) {
            Move-Item -LiteralPath $source -Destination "$LogPath.$($index + 1)" -ErrorAction Stop
        }
    }
    Move-Item -LiteralPath $LogPath -Destination "$LogPath.1" -ErrorAction Stop
    $rotated = $true

    return [pscustomobject]@{
        Rotated = $rotated
        SkippedActive = $skippedActive
        DeletedFiles = @($deletedFiles)
    }
}

function Write-ToolkitLogDeletion {
    param([Parameter(Mandatory = $true)][object]$File)

    Write-Host ("LOG_CLEANUP_DELETED: {0} ({1} bytes)" -f $File.Path, $File.Bytes)
}

function Write-ToolkitAdbLogRotationResult {
    param([Parameter(Mandatory = $true)][object]$Result, [Parameter(Mandatory = $true)][string]$LogPath)

    if ($Result.Rotated) {
        Write-Host "ADB log rotated: $LogPath -> $LogPath.1"
    }
    if ($Result.SkippedActive) {
        Write-Warning "ADB log rotation was skipped because a log file is active: $LogPath"
    }
    foreach ($file in $Result.DeletedFiles) {
        Write-ToolkitLogDeletion -File $file
    }
}

function Invoke-ToolkitLogCleanup {
    $mutex = Enter-DevMutex -Name 'TrafficPuzzleLogCleanup' -TimeoutSeconds 30
    try {
        $deletedFiles = [System.Collections.Generic.List[object]]::new()
        $protectedFiles = [System.Collections.Generic.List[string]]::new()
        $adbLogPath = Join-Path $env:TEMP 'adb.log'
        $adbServerActive = Test-AdbServerProcessActive
        $adbRotation = Invoke-ToolkitAdbLogRotation -LogPath $adbLogPath -WriterStopped:(-not $adbServerActive)
        foreach ($file in $adbRotation.DeletedFiles) {
            $deletedFiles.Add($file)
        }
        if ($adbRotation.Rotated) {
            Write-Host "ADB log rotated: $adbLogPath -> $adbLogPath.1"
        }
        if ($adbRotation.SkippedActive) {
            $protectedFiles.Add($adbLogPath)
            Write-Host "LOG_CLEANUP_PROTECTED_ACTIVE: $adbLogPath"
        }

        $logcatDirectory = Get-ToolkitLogDirectory -Kind 'logcat'
        if (Test-Path -LiteralPath $logcatDirectory -PathType Container) {
            $logcatFiles = @(Get-ChildItem -LiteralPath $logcatDirectory -File -Filter 'logcat-*.log' |
                Sort-Object LastWriteTimeUtc -Descending)
            $activeLogcatFiles = @($logcatFiles | Where-Object {
                Test-ToolkitLogFileActive -Path $_.FullName
            })
            $keepCount = [Math]::Max(0, $script:LogcatSessionRetainedFiles - $activeLogcatFiles.Count)
            $keepPaths = @($activeLogcatFiles | ForEach-Object { $_.FullName })
            $keepPaths += @($logcatFiles | Where-Object {
                $activeLogcatFiles.FullName -notcontains $_.FullName
            } | Select-Object -First $keepCount | ForEach-Object { $_.FullName })

            foreach ($file in $logcatFiles) {
                if ($keepPaths -contains $file.FullName) {
                    continue
                }
                if (Test-ToolkitLogFileActive -Path $file.FullName) {
                    $protectedFiles.Add($file.FullName)
                    Write-Host "LOG_CLEANUP_PROTECTED_ACTIVE: $($file.FullName)"
                    continue
                }
                $length = $file.Length
                Remove-Item -LiteralPath $file.FullName -Force -ErrorAction Stop
                $deletedFiles.Add([pscustomobject]@{ Path = $file.FullName; Bytes = $length })
            }
        }

        $developmentDirectory = Get-ToolkitLogDirectory -Kind 'dev'
        if (Test-Path -LiteralPath $developmentDirectory -PathType Container) {
            $cutoff = [DateTime]::UtcNow.AddDays(-$script:DevelopmentLogRetentionDays)
            foreach ($file in Get-ChildItem -LiteralPath $developmentDirectory -File -Filter 'dev-*.log') {
                if ($file.LastWriteTimeUtc -ge $cutoff) {
                    continue
                }
                if (Test-ToolkitLogFileActive -Path $file.FullName) {
                    $protectedFiles.Add($file.FullName)
                    Write-Host "LOG_CLEANUP_PROTECTED_ACTIVE: $($file.FullName)"
                    continue
                }
                $length = $file.Length
                Remove-Item -LiteralPath $file.FullName -Force -ErrorAction Stop
                $deletedFiles.Add([pscustomobject]@{ Path = $file.FullName; Bytes = $length })
            }
        }

        foreach ($file in $deletedFiles) {
            Write-ToolkitLogDeletion -File $file
        }
        $reclaimedBytes = [long](($deletedFiles | Measure-Object -Property Bytes -Sum).Sum)
        if ($null -eq $reclaimedBytes) {
            $reclaimedBytes = 0L
        }
        Write-Host ("LOG_CLEANUP_COMPLETE: deleted_files={0} reclaimed_bytes={1} protected_active={2}" -f `
            $deletedFiles.Count, $reclaimedBytes, $protectedFiles.Count)

        return [pscustomobject]@{
            DeletedFiles = @($deletedFiles)
            ReclaimedBytes = $reclaimedBytes
            ProtectedFiles = @($protectedFiles)
        }
    } finally {
        Exit-DevMutex -Mutex $mutex
    }
}
