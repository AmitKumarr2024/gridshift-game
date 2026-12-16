$script:ProjectRoot = Split-Path -Parent $PSScriptRoot
. "$PSScriptRoot\log-management.ps1"
$script:DeviceConfigurationPath = Join-Path $script:ProjectRoot 'dev-tools\device-config.json'
. "$PSScriptRoot\device-management.ps1"

$env:ADB_USB_LEGACY = '1'
$script:AdbUsbBackendInitialized = $false
$script:ExpectedAdbUsbBackend = 'NATIVE'
Write-Host "ADB USB backend configuration: ADB_USB_LEGACY=$env:ADB_USB_LEGACY (legacy/native backend required)."

if (-not ('TrafficPuzzleProcessOutputReader' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.Collections.Concurrent;
using System.Diagnostics;
using System.IO;
using System.Threading;

public sealed class TrafficPuzzleProcessOutputReader
{
    private readonly Thread outputThread;
    private readonly Thread errorThread;

    public TrafficPuzzleProcessOutputReader(
        Process process,
        ConcurrentQueue<string> output,
        string outputPrefix,
        string errorPrefix)
    {
        if (process == null) throw new ArgumentNullException("process");
        if (output == null) throw new ArgumentNullException("output");
        outputThread = CreateReader(process.StandardOutput, output, outputPrefix);
        errorThread = CreateReader(process.StandardError, output, errorPrefix);
        outputThread.Start();
        errorThread.Start();
    }

    public bool WaitForReaders(int millisecondsTimeout)
    {
        var timer = Stopwatch.StartNew();
        var outputDone = outputThread.Join(millisecondsTimeout);
        var remaining = Math.Max(0, millisecondsTimeout - (int)timer.ElapsedMilliseconds);
        var errorDone = errorThread.Join(remaining);
        return outputDone && errorDone;
    }

    private static Thread CreateReader(
        TextReader reader,
        ConcurrentQueue<string> output,
        string prefix)
    {
        var thread = new Thread(delegate()
        {
            try
            {
                string line;
                while ((line = reader.ReadLine()) != null)
                    output.Enqueue(prefix + line);
            }
            catch (IOException error)
            {
                output.Enqueue(prefix + "stream read failed: " + error.Message);
            }
            catch (ObjectDisposedException)
            {
            }
        });
        thread.IsBackground = true;
        return thread;
    }
}

public sealed class TrafficPuzzleCancelSignal : IDisposable
{
    private readonly ManualResetEventSlim signal = new ManualResetEventSlim(false);
    private readonly ConsoleCancelEventHandler handler;
    private bool disposed;

    public TrafficPuzzleCancelSignal()
    {
        handler = delegate(object sender, ConsoleCancelEventArgs args)
        {
            args.Cancel = true;
            signal.Set();
        };
        Console.CancelKeyPress += handler;
    }

    public bool IsSet
    {
        get { return signal.IsSet; }
    }

    public void Dispose()
    {
        if (disposed) return;
        disposed = true;
        Console.CancelKeyPress -= handler;
        signal.Dispose();
    }
}
'@
}

function Get-AndroidSdkPath {
    if ($env:ANDROID_SDK_ROOT -and (Test-Path $env:ANDROID_SDK_ROOT)) {
        return (Resolve-Path $env:ANDROID_SDK_ROOT).Path
    }
    if ($env:ANDROID_HOME -and (Test-Path $env:ANDROID_HOME)) {
        return (Resolve-Path $env:ANDROID_HOME).Path
    }
    $defaultSdk = 'C:\Android\Sdk'
    if (Test-Path $defaultSdk) {
        return $defaultSdk
    }
    throw 'Android SDK not found. Set ANDROID_SDK_ROOT or ANDROID_HOME, or install it at C:\Android\Sdk.'
}

function Get-AdbPath {
    $candidate = Join-Path (Get-AndroidSdkPath) 'platform-tools\adb.exe'
    if (Test-Path $candidate) {
        $adbPath = $candidate
    } else {
        $adbCommand = Get-Command adb.exe -ErrorAction SilentlyContinue
        if (-not $adbCommand) {
            throw "ADB was not found at '$candidate' or on PATH."
        }
        $adbPath = $adbCommand.Source
    }

    Initialize-AdbUsbBackend -AdbPath $adbPath
    return $adbPath
}

function Get-AdbServerStatus {
    param([Parameter(Mandatory = $true)][string]$AdbPath)

    $output = @(& $AdbPath server-status 2>&1)
    return [pscustomobject]@{
        ExitCode = $LASTEXITCODE
        Output = @($output | ForEach-Object { $_.ToString() }) -join "`n"
    }
}

function Get-AdbServerLogPath {
    param([Parameter(Mandatory = $true)][string]$StatusOutput)

    $match = [regex]::Match($StatusOutput, '(?im)^\s*log_absolute_path:\s*"([^"]+)"')
    if ($match.Success) {
        return $match.Groups[1].Value.Replace('\\', '\')
    }
    return (Join-Path $env:TEMP 'adb.log')
}

function Get-AdbServerExecutablePath {
    param([Parameter(Mandatory = $true)][string]$StatusOutput)

    $match = [regex]::Match($StatusOutput, '(?im)^\s*executable_absolute_path:\s*"([^"]+)"')
    if (-not $match.Success) {
        return $null
    }
    return $match.Groups[1].Value.Replace('\\', '\')
}

function Test-AdbLegacyUsbBackend {
    param([Parameter(Mandatory = $true)][string]$Backend)

    return ($Backend.ToUpperInvariant() -in @($script:ExpectedAdbUsbBackend, 'LEGACY', 'ADB_USB_LEGACY'))
}

function Assert-AdbServerOwnedBySdk {
    param(
        [Parameter(Mandatory = $true)][string]$StatusOutput,
        [Parameter(Mandatory = $true)][string]$AdbPath
    )

    $reportedPath = Get-AdbServerExecutablePath -StatusOutput $StatusOutput
    if ([string]::IsNullOrWhiteSpace($reportedPath)) {
        throw 'ADB server status did not identify its executable; refusing to restart an unverified server.'
    }
    $expectedPath = [System.IO.Path]::GetFullPath($AdbPath)
    if ([System.IO.Path]::GetFullPath($reportedPath) -ine $expectedPath) {
        throw "Refusing to restart ADB server '$reportedPath'; only the SDK-owned server '$expectedPath' may be restarted."
    }
}

function Wait-ForAdbServerStopped {
    param([Parameter(Mandatory = $true)][string]$AdbPath)

    for ($attempt = 0; $attempt -lt 50; $attempt++) {
        if (-not (Test-AdbServerProcessActive -AdbPath $AdbPath)) {
            return
        }
        Start-Sleep -Milliseconds 100
    }
    throw 'ADB server did not stop; refusing to rotate its active log file.'
}

function Initialize-AdbUsbBackend {
    param([Parameter(Mandatory = $true)][string]$AdbPath)

    $mutex = Enter-DevMutex -Name 'TrafficPuzzleAdbServerConfig'
    try {
        $status = Get-AdbServerStatus -AdbPath $AdbPath
        if ($status.ExitCode -ne 0 -and
            $status.Output -match '(?i)(cannot connect to daemon|failed to connect to daemon|daemon not running)') {
            $adbLogPath = Join-Path $env:TEMP 'adb.log'
            if (-not (Test-AdbServerProcessActive -AdbPath $AdbPath)) {
                $rotation = Invoke-ToolkitAdbLogRotation -LogPath $adbLogPath -WriterStopped
                Write-ToolkitAdbLogRotationResult -Result $rotation -LogPath $adbLogPath
            }
            Write-Host "No running ADB server detected; starting one with ADB_USB_LEGACY=$env:ADB_USB_LEGACY."
            & $AdbPath start-server
            $startExitCode = $LASTEXITCODE
            $status = Get-AdbServerStatus -AdbPath $AdbPath
            if ($status.ExitCode -ne 0) {
                throw "ADB server failed to start with ADB_USB_LEGACY=$env:ADB_USB_LEGACY. `n$($status.Output)"
            }
            Assert-AdbServerOwnedBySdk -StatusOutput $status.Output -AdbPath $AdbPath
            if ($startExitCode -ne 0) {
                Write-Warning 'ADB start-server returned an error, but a running server is now available; verifying its backend.'
            }
        }
        if ($status.ExitCode -ne 0) {
            throw "Could not verify the ADB server USB backend. Refusing to run ADB commands. `n$($status.Output)"
        }

        $backendMatch = [regex]::Match($status.Output, '(?im)^\s*usb_backend:\s*"?([A-Za-z0-9_]+)')
        if (-not $backendMatch.Success) {
            throw "ADB server status did not report a USB backend. Refusing to run ADB commands. `n$($status.Output)"
        }

        $actualBackend = $backendMatch.Groups[1].Value.ToUpperInvariant()
        $adbLogPath = Get-AdbServerLogPath -StatusOutput $status.Output
        $adbLogNeedsRotation = $false
        if (Test-Path -LiteralPath $adbLogPath -PathType Leaf) {
            $adbLogNeedsRotation = (Get-Item -LiteralPath $adbLogPath).Length -gt $script:AdbLogMaximumBytes
        }
        $backendIsLegacy = Test-AdbLegacyUsbBackend -Backend $actualBackend
        $backendMismatch = -not $backendIsLegacy
        if ($backendMismatch -or $adbLogNeedsRotation) {
            Assert-AdbServerOwnedBySdk -StatusOutput $status.Output -AdbPath $AdbPath
            if ($backendMismatch) {
                Write-Warning "The running ADB server uses $actualBackend, but ADB_USB_LEGACY=1 requires the legacy/native USB backend."
            }
            if ($adbLogNeedsRotation) {
                Write-Warning "ADB log exceeded $script:AdbLogMaximumBytes bytes; restarting the server to rotate it safely."
            }
            Write-Host 'Restarting ADB server; connected devices may briefly disconnect.'
            & $AdbPath kill-server
            if ($LASTEXITCODE -ne 0) {
                throw 'The conflicting ADB server could not be stopped; no device operation was attempted.'
            }
            Wait-ForAdbServerStopped -AdbPath $AdbPath
            $rotation = Invoke-ToolkitAdbLogRotation -LogPath $adbLogPath -WriterStopped
            Write-ToolkitAdbLogRotationResult -Result $rotation -LogPath $adbLogPath
            & $AdbPath start-server
            $startExitCode = $LASTEXITCODE
            $status = Get-AdbServerStatus -AdbPath $AdbPath
            if ($status.ExitCode -ne 0) {
                throw "ADB server failed to restart with ADB_USB_LEGACY=$env:ADB_USB_LEGACY. `n$($status.Output)"
            }
            Assert-AdbServerOwnedBySdk -StatusOutput $status.Output -AdbPath $AdbPath
            if ($startExitCode -ne 0) {
                Write-Warning 'ADB start-server returned an error, but a running server is now available; verifying its backend.'
            }

            $backendMatch = [regex]::Match($status.Output, '(?im)^\s*usb_backend:\s*"?([A-Za-z0-9_]+)')
            if (-not $backendMatch.Success -or
                -not (Test-AdbLegacyUsbBackend -Backend $backendMatch.Groups[1].Value)) {
                $reportedBackend = if ($backendMatch.Success) { $backendMatch.Groups[1].Value } else { 'unknown' }
                throw "ADB server restart did not select the legacy/native USB backend (reported '$reportedBackend')."
            }
            $actualBackend = $backendMatch.Groups[1].Value.ToUpperInvariant()
        } else {
            $rotation = Invoke-ToolkitAdbLogRotation -LogPath $adbLogPath
            Write-ToolkitAdbLogRotationResult -Result $rotation -LogPath $adbLogPath
        }

        Write-Host "ADB server USB backend confirmed: $actualBackend."
        $script:AdbUsbBackendInitialized = $true
    } finally {
        Exit-DevMutex -Mutex $mutex
    }
}

function Get-AndroidDeviceConnection {
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [Parameter(Mandatory = $true)][string]$Serial
    )

    $result = Invoke-ToolkitAdbCommand -AdbPath $AdbPath -Arguments @('devices')
    $outputText = $result.Lines
    if ($result.ExitCode -ne 0) {
        return [pscustomobject]@{
            Status = 'AdbUnavailable'
            Details = $outputText -join "`n"
        }
    }

    $deviceLine = @($outputText | Select-Object -Skip 1 |
        Where-Object { $_ -match "^\s*$([regex]::Escape($Serial))\s+" } |
        Select-Object -First 1)
    if (-not $deviceLine) {
        return [pscustomobject]@{ Status = 'Disconnected'; Details = "Device '$Serial' is not listed by ADB." }
    }
    if ($deviceLine[0] -match '^\s*\S+\s+device(?:\s|$)') {
        return [pscustomobject]@{ Status = 'Connected'; Details = '' }
    }
    if ($deviceLine[0] -match '^\s*\S+\s+unauthorized(?:\s|$)') {
        return [pscustomobject]@{ Status = 'Unauthorized'; Details = "Unlock device '$Serial' and accept USB debugging." }
    }
    if ($deviceLine[0] -match '^\s*\S+\s+offline(?:\s|$)') {
        return [pscustomobject]@{ Status = 'Offline'; Details = "Device '$Serial' is listed as offline." }
    }
    return [pscustomobject]@{ Status = 'Unavailable'; Details = $deviceLine[0] }
}

function Test-AdbTransportFailure {
    param([string]$Output)

    return ($Output -match '(?i)(device .*(not found|offline|unauthorized)|no devices|transport.*(closed|error)|error:\s*closed|cannot connect to daemon|failed to get feature set|still connecting)')
}

function Wait-ForAuthorizedAndroidDevice {
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [Parameter(Mandatory = $true)][string]$Serial,
        [string]$StopFile,
        [int]$OwnerProcessId = 0,
        [long]$OwnerStartTimeUtcTicks = 0,
        [string]$OwnerExecutablePath,
        [int]$TimeoutSeconds = 0
    )

    $lastStatus = $null
    $deadline = if ($TimeoutSeconds -gt 0) { [DateTime]::UtcNow.AddSeconds($TimeoutSeconds) } else { [DateTime]::MaxValue }
    $wirelessReconnectAttempted = $false
    while ($true) {
        if ($StopFile -and (Test-Path -LiteralPath $StopFile -PathType Leaf)) {
            return $false
        }
        if ($OwnerProcessId -gt 0 -and -not (Test-WorkflowProcessOwner `
                    -OwnerProcessId $OwnerProcessId `
                    -OwnerStartTimeUtcTicks $OwnerStartTimeUtcTicks `
                    -OwnerExecutablePath $OwnerExecutablePath)) {
            return $false
        }

        $connection = Get-AndroidDeviceConnection -AdbPath $AdbPath -Serial $Serial
        if ($connection.Status -eq 'Connected') {
            if ($Serial -match ':\d+$') {
                $state = Invoke-ToolkitAdbCommand -AdbPath $AdbPath -Arguments @('-s', $Serial, 'get-state')
                if ($state.ExitCode -eq 0 -and ($state.Output.Trim() -split '\s+') -contains 'device') {
                    if ($lastStatus) {
                        Write-Host "ADB device $Serial is authorized and responding again."
                    }
                    return $true
                }
                $connection.Status = 'Unavailable'
                $connection.Details = if ($state.Output) { $state.Output } else { "adb -s $Serial get-state did not report device." }
            } else {
                if ($lastStatus) {
                    Write-Host "ADB device $Serial is authorized and responding again."
                }
                return $true
            }
        }
        if ($TimeoutSeconds -gt 0 -and -not $wirelessReconnectAttempted -and $Serial -match ':\d+$') {
            Write-Warning "Wireless ADB device $Serial disconnected; making one bounded reconnect attempt."
            $null = Invoke-ToolkitAdbCommand -AdbPath $AdbPath -Arguments @('connect', $Serial)
            $wirelessReconnectAttempted = $true
        }
        if ([DateTime]::UtcNow -ge $deadline) {
            Write-Warning "Wireless ADB device $Serial did not reconnect within $TimeoutSeconds seconds."
            return $false
        }
        if ($connection.Status -ne $lastStatus) {
            Write-Warning "Waiting for authorized Android device $Serial ($($connection.Status)): $($connection.Details)"
            $lastStatus = $connection.Status
        }
        Start-Sleep -Milliseconds 500
    }
}

function Resolve-AuthorizedAndroidDevice {
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [string]$Serial
    )

    $deviceOutput = & $AdbPath devices
    if ($LASTEXITCODE -ne 0) {
        throw 'ADB could not query connected devices. Check the USB cable and Android SDK platform-tools.'
    }
    $deviceLines = @($deviceOutput | Select-Object -Skip 1 | Where-Object { $_ -match '\S' })
    $authorized = @($deviceLines | Where-Object { $_ -match '^\s*(\S+)\s+device(?:\s|$)' })
    $unauthorized = @($deviceLines | Where-Object { $_ -match '^\s*(\S+)\s+unauthorized(?:\s|$)' })

    if ($Serial) {
        $selected = $authorized | Where-Object { $_ -match "^\s*$([regex]::Escape($Serial))\s+device(?:\s|$)" }
        if (-not $selected) {
            if ($unauthorized | Where-Object { $_ -match "^\s*$([regex]::Escape($Serial))\s+unauthorized(?:\s|$)" }) {
                throw "Android device '$Serial' is unauthorized. Unlock the phone and accept its USB debugging prompt."
            }
            throw "Authorized Android device '$Serial' is not connected. Output from 'adb devices' was:`n$($deviceOutput -join "`n")"
        }
        return $Serial
    }

    if ($authorized.Count -eq 1) {
        return (($authorized[0] -split '\s+')[0])
    }
    if ($authorized.Count -gt 1) {
        $serials = @($authorized | ForEach-Object { ($_ -split '\s+')[0] }) -join ', '
        throw "More than one authorized Android device is connected ($serials). Pass -Serial to choose one."
    }
    if ($unauthorized.Count -gt 0) {
        throw 'Android device detected but not authorized. Unlock it and accept the USB debugging prompt.'
    }
    throw 'No Android device is connected. Connect the phone with USB debugging enabled and run adb devices.'
}

function Enter-DevMutex {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [int]$TimeoutSeconds = 600
    )

    $mutex = [System.Threading.Mutex]::new($false, "Local\$Name")
    try {
        $acquired = $mutex.WaitOne([TimeSpan]::FromSeconds($TimeoutSeconds))
    }
    catch [System.Threading.AbandonedMutexException] {
        $acquired = $true
        Write-Warning "Recovered abandoned development lock '$Name'."
    }
    if (-not $acquired) {
        $mutex.Dispose()
        throw "Timed out waiting for '$Name'. Another development build or deployment may still be running."
    }
    return $mutex
}

function Exit-DevMutex {
    param([Parameter(Mandatory = $true)][System.Threading.Mutex]$Mutex)
    $Mutex.ReleaseMutex()
    $Mutex.Dispose()
}

function ConvertTo-WorkflowStartTimeUtcTicks {
    param([Parameter(Mandatory = $true)][object]$Metadata)

    try {
        if ($Metadata.StartTimeUtcTicks) {
            return [long]::Parse([string]$Metadata.StartTimeUtcTicks)
        }
        if ($Metadata.StartTimeUtc) {
            return [DateTime]::Parse(
                [string]$Metadata.StartTimeUtc,
                [Globalization.CultureInfo]::InvariantCulture,
                [Globalization.DateTimeStyles]::RoundtripKind
            ).ToUniversalTime().Ticks
        }
    } catch {
        return 0L
    }

    return 0L
}

function Get-WorkflowProcessIdentity {
    param(
        [Parameter(Mandatory = $true)][int]$ProcessId,
        [Parameter(Mandatory = $true)][long]$ExpectedStartTimeUtcTicks,
        [Parameter(Mandatory = $true)][string]$ExpectedExecutablePath
    )

    if ($ProcessId -le 0 -or $ExpectedStartTimeUtcTicks -le 0 -or
        [string]::IsNullOrWhiteSpace($ExpectedExecutablePath)) {
        return [pscustomobject]@{ Status = 'Invalid'; Process = $null }
    }

    $process = Get-Process -Id $ProcessId -ErrorAction SilentlyContinue
    if (-not $process) {
        return [pscustomobject]@{ Status = 'Exited'; Process = $null }
    }

    try {
        $actualPath = [System.IO.Path]::GetFullPath([string]$process.Path)
        $expectedPath = [System.IO.Path]::GetFullPath($ExpectedExecutablePath)
        $actualStartTimeUtcTicks = $process.StartTime.ToUniversalTime().Ticks
    } catch {
        return [pscustomobject]@{ Status = 'Unknown'; Process = $process }
    }

    if ($actualPath -ine $expectedPath -or
        [Math]::Abs($actualStartTimeUtcTicks - $ExpectedStartTimeUtcTicks) -gt [TimeSpan]::TicksPerSecond) {
        return [pscustomobject]@{ Status = 'Different'; Process = $process }
    }

    return [pscustomobject]@{ Status = 'Match'; Process = $process }
}

function Test-WorkflowProcessOwner {
    param(
        [Parameter(Mandatory = $true)][int]$OwnerProcessId,
        [Parameter(Mandatory = $true)][long]$OwnerStartTimeUtcTicks,
        [Parameter(Mandatory = $true)][string]$OwnerExecutablePath
    )

    $identity = Get-WorkflowProcessIdentity -ProcessId $OwnerProcessId `
        -ExpectedStartTimeUtcTicks $OwnerStartTimeUtcTicks `
        -ExpectedExecutablePath $OwnerExecutablePath
    return ($identity.Status -eq 'Match')
}
