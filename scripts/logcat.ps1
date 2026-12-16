param(
    [string]$Serial,
    [switch]$Clear,
    [string]$ProcessIdFile,
    [string]$StopFile,
    [int]$OwnerProcessId = 0,
    [long]$OwnerStartTimeUtcTicks = 0,
    [string]$OwnerExecutablePath
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

if (-not ('TrafficPuzzleLogcatJob' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.ComponentModel;
using System.Diagnostics;
using System.Runtime.InteropServices;

public sealed class TrafficPuzzleLogcatJob : IDisposable
{
    private const uint KillOnJobClose = 0x00002000;
    private const int ExtendedLimitInformationClass = 9;
    private IntPtr handle;

    [StructLayout(LayoutKind.Sequential)]
    private struct BasicLimitInformation
    {
        public long PerProcessUserTimeLimit;
        public long PerJobUserTimeLimit;
        public uint LimitFlags;
        public UIntPtr MinimumWorkingSetSize;
        public UIntPtr MaximumWorkingSetSize;
        public uint ActiveProcessLimit;
        public UIntPtr Affinity;
        public uint PriorityClass;
        public uint SchedulingClass;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct IoCounters
    {
        public ulong ReadOperationCount;
        public ulong WriteOperationCount;
        public ulong OtherOperationCount;
        public ulong ReadTransferCount;
        public ulong WriteTransferCount;
        public ulong OtherTransferCount;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct ExtendedLimitInformation
    {
        public BasicLimitInformation BasicLimitInformation;
        public IoCounters IoInfo;
        public UIntPtr ProcessMemoryLimit;
        public UIntPtr JobMemoryLimit;
        public UIntPtr PeakProcessMemoryUsed;
        public UIntPtr PeakJobMemoryUsed;
    }

    [DllImport("kernel32.dll", CharSet = CharSet.Unicode, SetLastError = true)]
    private static extern IntPtr CreateJobObject(IntPtr jobAttributes, string name);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool SetInformationJobObject(
        IntPtr job,
        int informationClass,
        IntPtr information,
        uint informationLength);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool AssignProcessToJobObject(IntPtr job, IntPtr process);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool CloseHandle(IntPtr handle);

    public TrafficPuzzleLogcatJob()
    {
        handle = CreateJobObject(IntPtr.Zero, null);
        if (handle == IntPtr.Zero)
            throw new Win32Exception(Marshal.GetLastWin32Error(), "Could not create the Logcat process job.");

        var information = new ExtendedLimitInformation();
        information.BasicLimitInformation.LimitFlags = KillOnJobClose;
        var size = Marshal.SizeOf(typeof(ExtendedLimitInformation));
        var pointer = Marshal.AllocHGlobal(size);
        try
        {
            Marshal.StructureToPtr(information, pointer, false);
            if (!SetInformationJobObject(handle, ExtendedLimitInformationClass, pointer, (uint)size))
                throw new Win32Exception(Marshal.GetLastWin32Error(), "Could not configure the Logcat process job.");
        }
        catch
        {
            CloseHandle(handle);
            handle = IntPtr.Zero;
            throw;
        }
        finally
        {
            Marshal.FreeHGlobal(pointer);
        }
    }

    public void Assign(Process process)
    {
        if (process == null)
            throw new ArgumentNullException("process");
        if (handle == IntPtr.Zero || !AssignProcessToJobObject(handle, process.Handle))
            throw new Win32Exception(Marshal.GetLastWin32Error(), "Could not assign ADB Logcat to its process job.");
    }

    public void Dispose()
    {
        if (handle == IntPtr.Zero)
            return;
        var closingHandle = handle;
        handle = IntPtr.Zero;
        if (!CloseHandle(closingHandle))
            throw new Win32Exception(Marshal.GetLastWin32Error(), "Could not close the Logcat process job.");
    }
}
'@
}

Write-Host 'LOGCAT_STARTING'
$packageName = 'com.traffic.escape.compat'
$adb = Get-AdbPath
$selectedDevice = Resolve-ToolkitAndroidDevice -AdbPath $adb -Serial $Serial
$device = $selectedDevice.Serial
$reconnectTimeoutSeconds = $selectedDevice.ReconnectTimeoutSeconds
if ($OwnerProcessId -gt 0 -and -not (Test-WorkflowProcessOwner -OwnerProcessId $OwnerProcessId `
        -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks -OwnerExecutablePath $OwnerExecutablePath)) {
    throw 'The development workflow supervisor is no longer running.'
}
$mutex = Enter-DevMutex -Name 'TrafficPuzzleLogcat' -TimeoutSeconds 0

$lineQueue = $null
$logProcess = $null
$processJob = $null
$outputReader = $null
$logProcessStarted = $false
$readyPublished = $false
$retryDelayMilliseconds = 250
$clearPending = $Clear
$gamePids = [System.Collections.Generic.HashSet[string]]::new()
$systemErrorPattern = 'AndroidRuntime|FATAL EXCEPTION|Fatal signal|ActivityManager|WindowManager|InputDispatcher'
$sessionLogWriter = $null
$sessionLogPath = $null
$script:LogcatSessionWriter = $null
$script:LogcatSessionBytes = 0L
$script:LogcatSessionLines = 0
$script:LogcatSessionLimitReached = $false
$lastAdbLogMaintenance = [DateTime]::UtcNow

function Write-FilteredLogcatOutput {
    param(
        [System.Collections.Concurrent.ConcurrentQueue[string]]$Queue,
        [System.Collections.Generic.HashSet[string]]$GameProcessIds
    )

    $line = $null
    while ($Queue.TryDequeue([ref]$line)) {
        $isGameLine = $false
        if ($line -match '^\d\d-\d\d \d\d:\d\d:\d\d\.\d+\s+(\d+)\s+') {
            $isGameLine = $GameProcessIds.Contains($Matches[1])
        }
        if ($isGameLine -or $line -match $systemErrorPattern -or $line.StartsWith('ADB: ')) {
            if ($script:LogcatSessionWriter -and -not $script:LogcatSessionLimitReached) {
                $writeResult = Write-ToolkitCappedLogLine -Writer $script:LogcatSessionWriter `
                    -Line $line -CurrentBytes $script:LogcatSessionBytes `
                    -MaximumBytes $script:LogcatSessionMaximumBytes
                if ($writeResult.Written) {
                    $script:LogcatSessionBytes = $writeResult.CurrentBytes
                    $script:LogcatSessionLines++
                    if (($script:LogcatSessionLines % 32) -eq 0) {
                        $script:LogcatSessionWriter.Flush()
                    }
                } else {
                    $script:LogcatSessionWriter.Flush()
                    $script:LogcatSessionLimitReached = $true
                    Write-Warning "Logcat session log reached $script:LogcatSessionMaximumBytes bytes; output will continue in the console only."
                }
            }
            Write-Output $line
        }
        $line = $null
    }
}

function Publish-LogcatMetadata {
    param([System.Diagnostics.Process]$Process)

    if (-not $ProcessIdFile) { return }
    $metadata = [ordered]@{
        ProcessId = $Process.Id
        StartTimeUtc = $Process.StartTime.ToUniversalTime().ToString('o')
        StartTimeUtcTicks = $Process.StartTime.ToUniversalTime().Ticks
        Serial = $device
        ExecutablePath = $Process.StartInfo.FileName
        Arguments = $Process.StartInfo.Arguments
    } | ConvertTo-Json -Compress
    $temporaryMetadataFile = "$ProcessIdFile.uploading"
    Set-Content -LiteralPath $temporaryMetadataFile -Value $metadata -Encoding Ascii
    Move-Item -LiteralPath $temporaryMetadataFile -Destination $ProcessIdFile -Force
}

function Remove-LogcatMetadata {
    if ($ProcessIdFile) {
        Remove-Item -LiteralPath $ProcessIdFile -Force -ErrorAction SilentlyContinue
        Remove-Item -LiteralPath "$ProcessIdFile.uploading" -Force -ErrorAction SilentlyContinue
    }
}

try {
    $sessionLogPath = New-ToolkitLogPath -Kind 'logcat'
    $sessionLogStream = [System.IO.File]::Open(
        $sessionLogPath,
        [System.IO.FileMode]::CreateNew,
        [System.IO.FileAccess]::Write,
        [System.IO.FileShare]::Read
    )
    $sessionLogWriter = [System.IO.StreamWriter]::new(
        $sessionLogStream,
        [System.Text.UTF8Encoding]::new($false)
    )
    $script:LogcatSessionWriter = $sessionLogWriter
    $sessionHeader = "LOGCAT_SESSION_STARTED_UTC=$([DateTime]::UtcNow.ToString('o'))"
    $sessionLogWriter.WriteLine($sessionHeader)
    $script:LogcatSessionBytes = [System.Text.Encoding]::UTF8.GetByteCount($sessionHeader + [Environment]::NewLine)
    $null = Invoke-ToolkitLogCleanup
    Write-Host "LOGCAT_SESSION_LOG: $sessionLogPath"

    while ($true) {
        if (-not (Wait-ForAuthorizedAndroidDevice -AdbPath $adb -Serial $device `
                    -StopFile $StopFile -OwnerProcessId $OwnerProcessId `
                    -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks `
                    -OwnerExecutablePath $OwnerExecutablePath `
                    -TimeoutSeconds $reconnectTimeoutSeconds)) {
            break
        }

        $retryRequested = $false
        try {
            if ($clearPending) {
                $previousErrorActionPreference = $ErrorActionPreference
                try {
                    $ErrorActionPreference = 'Continue'
                    $clearOutput = @(& $adb -s $device logcat -c 2>&1)
                    $clearExitCode = $LASTEXITCODE
                } finally {
                    $ErrorActionPreference = $previousErrorActionPreference
                }
                if ($clearExitCode -ne 0) {
                    $errorText = @($clearOutput | ForEach-Object { $_.ToString() }) -join "`n"
                    $connection = Get-AndroidDeviceConnection -AdbPath $adb -Serial $device
                    if ((Test-AdbTransportFailure -Output $errorText) -or
                        $connection.Status -ne 'Connected') {
                        Write-Warning "Could not clear Logcat because ADB disconnected; it will be retried. $errorText"
                        $retryRequested = $true
                    } else {
                        throw "Could not clear Logcat on device $device.`n$errorText"
                    }
                } else {
                    $clearPending = $false
                }
            }

            if (-not $retryRequested) {
                $lineQueue = [System.Collections.Concurrent.ConcurrentQueue[string]]::new()
                $logProcess = [System.Diagnostics.Process]::new()
                $logProcess.StartInfo.FileName = $adb
                $logProcess.StartInfo.Arguments = "-s $device logcat -v threadtime"
                $logProcess.StartInfo.UseShellExecute = $false
                $logProcess.StartInfo.EnvironmentVariables['ADB_USB_LEGACY'] = [string]$env:ADB_USB_LEGACY
                $logProcess.StartInfo.CreateNoWindow = $true
                $logProcess.StartInfo.RedirectStandardOutput = $true
                $logProcess.StartInfo.RedirectStandardError = $true

                if (-not $logProcess.Start()) {
                    throw 'ADB Logcat process could not be started.'
                }
                $logProcessStarted = $true
                $processJob = [TrafficPuzzleLogcatJob]::new()
                $processJob.Assign($logProcess)
                $outputReader = [TrafficPuzzleProcessOutputReader]::new(
                    $logProcess,
                    $lineQueue,
                    '',
                    'ADB: '
                )

                $previousErrorActionPreference = $ErrorActionPreference
                try {
                    $ErrorActionPreference = 'Continue'
                    $verificationOutput = @(& $adb -s $device logcat -d -t 1 2>&1)
                    $verificationExitCode = $LASTEXITCODE
                } finally {
                    $ErrorActionPreference = $previousErrorActionPreference
                }
                if ($verificationExitCode -ne 0) {
                    $errorText = @($verificationOutput | ForEach-Object { $_.ToString() }) -join "`n"
                    $connection = Get-AndroidDeviceConnection -AdbPath $adb -Serial $device
                    if ((Test-AdbTransportFailure -Output $errorText) -or
                        $connection.Status -ne 'Connected') {
                        Write-Warning "Logcat verification was interrupted by ADB; reconnect will be retried. $errorText"
                        $retryRequested = $true
                    } else {
                        throw "ADB Logcat could not read the device log buffer.`n$errorText"
                    }
                } elseif ($logProcess.HasExited) {
                    $connection = Get-AndroidDeviceConnection -AdbPath $adb -Serial $device
                    Write-Warning "ADB Logcat exited with code $($logProcess.ExitCode) during readiness verification ($($connection.Status)); restarting."
                    $retryRequested = $true
                } else {
                    Publish-LogcatMetadata -Process $logProcess
                    if (-not $readyPublished) {
                        Write-Host "LOGCAT_READY: live log stream verified for $packageName on $device."
                        $readyPublished = $true
                    } else {
                        Write-Host "LOGCAT_RECONNECTED: live log stream restored for $packageName on $device."
                    }

                    $retryDelayMilliseconds = 250
                    $gamePids = [System.Collections.Generic.HashSet[string]]::new()
                    $lastPidPoll = [DateTime]::MinValue
                    while (-not $logProcess.HasExited) {
                        if (([DateTime]::UtcNow - $lastAdbLogMaintenance).TotalMinutes -ge 1) {
                            Initialize-AdbUsbBackend -AdbPath $adb
                            $lastAdbLogMaintenance = [DateTime]::UtcNow
                        }
                        if ($StopFile -and (Test-Path -LiteralPath $StopFile -PathType Leaf)) {
                            break
                        }
                        if ($OwnerProcessId -gt 0 -and -not (Test-WorkflowProcessOwner `
                                    -OwnerProcessId $OwnerProcessId `
                                    -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks `
                                    -OwnerExecutablePath $OwnerExecutablePath)) {
                            break
                        }
                        if (([DateTime]::UtcNow - $lastPidPoll).TotalSeconds -ge 1) {
                            $previousErrorActionPreference = $ErrorActionPreference
                            try {
                                $ErrorActionPreference = 'Continue'
                                $pidOutput = @(& $adb -s $device shell pidof $packageName 2>&1)
                                $pidExitCode = $LASTEXITCODE
                            } finally {
                                $ErrorActionPreference = $previousErrorActionPreference
                            }
                            if ($pidExitCode -eq 0) {
                                foreach ($pidValue in ($pidOutput -join ' ' -split '\s+')) {
                                    if ($pidValue -match '^\d+$') { [void]$gamePids.Add($pidValue) }
                                }
                            }
                            $lastPidPoll = [DateTime]::UtcNow
                        }
                        Write-FilteredLogcatOutput -Queue $lineQueue -GameProcessIds $gamePids
                        Start-Sleep -Milliseconds 100
                    }

                    if (-not ($StopFile -and (Test-Path -LiteralPath $StopFile -PathType Leaf)) -and
                        ($OwnerProcessId -le 0 -or (Test-WorkflowProcessOwner `
                            -OwnerProcessId $OwnerProcessId `
                            -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks `
                            -OwnerExecutablePath $OwnerExecutablePath))) {
                        $connection = Get-AndroidDeviceConnection -AdbPath $adb -Serial $device
                        Write-Warning "ADB Logcat exited unexpectedly with code $($logProcess.ExitCode) while the workflow was active ($($connection.Status)); restarting."
                        $retryRequested = $true
                    }
                }
            }
        } finally {
            $processStopError = $null
            $jobDisposeError = $null
            if ($logProcess -and $logProcessStarted) {
                if (-not $logProcess.HasExited) {
                    try {
                        $logProcess.Kill()
                    } catch {
                        if (-not $logProcess.HasExited) {
                            $processStopError = $_
                        }
                    }
                }
            }
            if ($processJob) {
                try {
                    $processJob.Dispose()
                } catch {
                    $jobDisposeError = $_
                }
                $processJob = $null
            }
            if ($logProcess -and $logProcessStarted -and -not $logProcess.HasExited) {
                $null = $logProcess.WaitForExit(5000)
            }
            if ($logProcess -and $logProcessStarted -and -not $logProcess.HasExited) {
                throw "Workflow-owned ADB Logcat process PID $($logProcess.Id) is still running."
            }
            if ($outputReader -and -not $outputReader.WaitForReaders(5000)) {
                throw 'ADB Logcat output streams did not close after the process exited.'
            }
            if ($lineQueue) {
                Write-FilteredLogcatOutput -Queue $lineQueue -GameProcessIds $gamePids
            }
            if ($logProcess) {
                $logProcess.Dispose()
                $logProcess = $null
            }
            $outputReader = $null
            $logProcessStarted = $false
            if ($jobDisposeError) {
                throw "Could not release the workflow-owned ADB Logcat job: $($jobDisposeError.Exception.Message)"
            }
            if ($processStopError -and $logProcess -and -not $logProcess.HasExited) {
                throw "Could not stop the workflow-owned ADB Logcat process: $($processStopError.Exception.Message)"
            }
            Remove-LogcatMetadata
        }

        if ($StopFile -and (Test-Path -LiteralPath $StopFile -PathType Leaf)) { break }
        if ($OwnerProcessId -gt 0 -and -not (Test-WorkflowProcessOwner `
                    -OwnerProcessId $OwnerProcessId `
                    -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks `
                    -OwnerExecutablePath $OwnerExecutablePath)) {
            break
        }
        if (-not $retryRequested) { break }
        Write-Host "Restarting ADB Logcat in $retryDelayMilliseconds ms."
        Start-Sleep -Milliseconds $retryDelayMilliseconds
        $retryDelayMilliseconds = [Math]::Min($retryDelayMilliseconds * 2, 5000)
    }
}
finally {
    try {
        if ($logProcess -and $logProcessStarted -and -not $logProcess.HasExited) {
            throw "Workflow-owned ADB Logcat process PID $($logProcess.Id) is still running."
        }
        if (-not $logProcess -or -not $logProcessStarted -or $logProcess.HasExited) {
            Remove-LogcatMetadata
        }
    } finally {
        try {
            try {
                if ($sessionLogWriter) {
                    try {
                        $sessionLogWriter.Flush()
                    } finally {
                        $sessionLogWriter.Dispose()
                        $sessionLogWriter = $null
                        $script:LogcatSessionWriter = $null
                    }
                }
            } finally {
                Exit-DevMutex -Mutex $mutex
            }
        } finally {
            Write-Host 'LOGCAT_SHUTDOWN: Logcat process stopped and resources released.'
        }
    }
}
