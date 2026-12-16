function Read-ToolkitDeviceConfiguration {
    param([string]$Path)

    if ([string]::IsNullOrWhiteSpace($Path)) {
        $Path = $script:DeviceConfigurationPath
    }
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) {
        throw "Device configuration '$Path' was not found. Copy dev-tools\device-config.example.json to dev-tools\device-config.json and fill in your device settings."
    }

    try {
        $configuration = Get-Content -LiteralPath $Path -Raw -ErrorAction Stop | ConvertFrom-Json -ErrorAction Stop
    } catch {
        throw "Could not parse device configuration '$Path': $($_.Exception.Message)"
    }

    foreach ($sectionName in @('wireless', 'usb', 'scrcpy')) {
        if (-not $configuration.PSObject.Properties[$sectionName] -or
            -not $configuration.$sectionName -or
            $configuration.$sectionName -isnot [pscustomobject]) {
            throw "Device configuration '$Path' is missing the '$sectionName' object."
        }
    }

    $modeProperty = $configuration.PSObject.Properties['connectionMode']
    if (-not $modeProperty -or [string]::IsNullOrWhiteSpace([string]$modeProperty.Value)) {
        throw "Device configuration '$Path' must define connectionMode as auto, usb, or wifi."
    }
    $mode = ([string]$modeProperty.Value).ToLowerInvariant()
    if ($mode -notin @('auto', 'usb', 'wifi')) {
        throw "Invalid connectionMode '$($modeProperty.Value)' in '$Path'. Use auto, usb, or wifi."
    }

    $wireless = $configuration.wireless
    $usb = $configuration.usb
    $scrcpy = $configuration.scrcpy
    foreach ($item in @(
        @{ Section = 'wireless'; Name = 'enabled'; Value = $wireless.enabled },
        @{ Section = 'wireless'; Name = 'preferWireless'; Value = $wireless.preferWireless },
        @{ Section = 'usb'; Name = 'enabled'; Value = $usb.enabled },
        @{ Section = 'usb'; Name = 'fallbackEnabled'; Value = $usb.fallbackEnabled },
        @{ Section = 'scrcpy'; Name = 'enabled'; Value = $scrcpy.enabled },
        @{ Section = 'scrcpy'; Name = 'noAudio'; Value = $scrcpy.noAudio }
    )) {
        if ($item.Value -isnot [bool]) {
            throw "Device configuration '$Path' requires '$($item.Section).$($item.Name)' to be true or false."
        }
    }

    if ($null -eq $wireless.PSObject.Properties['host']) {
        throw "Device configuration '$Path' is missing 'wireless.host'."
    }
    $wirelessHost = ([string]$wireless.host).Trim()
    if ($wireless.enabled) {
        $parsedAddress = $null
        $isAddress = [System.Net.IPAddress]::TryParse($wirelessHost, [ref]$parsedAddress)
        $isHostname = $wirelessHost -match '^(?=.{1,253}$)[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*$'
        if ([string]::IsNullOrWhiteSpace($wirelessHost) -or (-not $isAddress -and -not $isHostname)) {
            throw "Device configuration '$Path' has an invalid or missing wireless.host. Enter the phone's current IP address or a valid host name."
        }
    }

    $port = 0
    if (-not [int]::TryParse([string]$wireless.port, [ref]$port) -or $port -lt 1 -or $port -gt 65535) {
        throw "Device configuration '$Path' has an invalid wireless.port. Use a number from 1 through 65535."
    }
    $timeoutSeconds = 0
    if (-not [int]::TryParse([string]$wireless.connectionTimeoutSeconds, [ref]$timeoutSeconds) -or
        $timeoutSeconds -lt 1 -or $timeoutSeconds -gt 120) {
        throw "Device configuration '$Path' has an invalid wireless.connectionTimeoutSeconds. Use a number from 1 through 120."
    }

    if ($null -eq $usb.PSObject.Properties['serial']) {
        throw "Device configuration '$Path' is missing 'usb.serial'."
    }
    $usbSerial = ([string]$usb.serial).Trim()
    if ($usb.enabled -and [string]::IsNullOrWhiteSpace($usbSerial)) {
        throw "Device configuration '$Path' requires 'usb.serial' when USB is enabled."
    }
    if ($mode -eq 'wifi' -and -not $wireless.enabled) {
        throw "Device configuration '$Path' selects Wi-Fi mode but wireless.enabled is false."
    }
    if ($mode -eq 'usb' -and -not $usb.enabled) {
        throw "Device configuration '$Path' selects USB mode but usb.enabled is false."
    }
    if ($mode -eq 'auto' -and -not $wireless.enabled -and (-not $usb.enabled -or -not $usb.fallbackEnabled)) {
        throw "Device configuration '$Path' selects auto mode but has no enabled wireless device or USB fallback."
    }
    if ($mode -eq 'auto' -and $wireless.enabled -and -not $wireless.preferWireless) {
        throw "Auto mode is Wi-Fi-first; set wireless.preferWireless to true or choose connectionMode 'usb' to force USB."
    }

    if ($null -eq $scrcpy.PSObject.Properties['executablePath']) {
        throw "Device configuration '$Path' is missing 'scrcpy.executablePath'."
    }
    $scrcpyPath = ([string]$scrcpy.executablePath).Trim()
    if ($scrcpy.enabled -and [string]::IsNullOrWhiteSpace($scrcpyPath)) {
        throw "Device configuration '$Path' requires 'scrcpy.executablePath' when scrcpy is enabled."
    }

    return [pscustomobject]@{
        ConnectionMode = $mode
        Wireless = [pscustomobject]@{
            Enabled = [bool]$wireless.enabled
            Host = $wirelessHost
            Port = $port
            PreferWireless = [bool]$wireless.preferWireless
            ConnectionTimeoutSeconds = $timeoutSeconds
        }
        Usb = [pscustomobject]@{
            Enabled = [bool]$usb.enabled
            Serial = $usbSerial
            FallbackEnabled = [bool]$usb.fallbackEnabled
        }
        Scrcpy = [pscustomobject]@{
            Enabled = [bool]$scrcpy.enabled
            ExecutablePath = $scrcpyPath
            NoAudio = [bool]$scrcpy.noAudio
        }
    }
}

function Get-ToolkitWirelessSerial {
    param([Parameter(Mandatory = $true)][object]$Configuration)

    if (-not $Configuration.Wireless.Enabled) {
        return $null
    }
    $hostName = $Configuration.Wireless.Host
    $address = $null
    if ([System.Net.IPAddress]::TryParse($hostName, [ref]$address) -and
        $address.AddressFamily -eq [System.Net.Sockets.AddressFamily]::InterNetworkV6) {
        return "[$hostName]:$($Configuration.Wireless.Port)"
    }
    return '{0}:{1}' -f $hostName, $Configuration.Wireless.Port
}

function Invoke-ToolkitAdbCommand {
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [Parameter(Mandatory = $true)][string[]]$Arguments
    )

    if (-not (Test-Path -LiteralPath $AdbPath -PathType Leaf)) {
        throw "ADB executable '$AdbPath' was not found."
    }

    $previousErrorActionPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        $output = @(& $AdbPath @Arguments 2>&1)
        $exitCode = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousErrorActionPreference
    }
    $lines = @($output | ForEach-Object { $_.ToString() })
    return [pscustomobject]@{
        ExitCode = $exitCode
        Lines = $lines
        Output = $lines -join "`n"
    }
}

function Invoke-ToolkitAndroidDeployment {
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [Parameter(Mandatory = $true)][string]$Serial,
        [Parameter(Mandatory = $true)][string]$ApkPath,
        [Parameter(Mandatory = $true)][string]$PackageName
    )

    $install = Invoke-ToolkitAdbCommand -AdbPath $AdbPath -Arguments @('-s', $Serial, 'install', '-r', '-t', $ApkPath)
    if ($install.ExitCode -ne 0) {
        throw "APK installation failed on device $Serial.`n$($install.Output)"
    }
    if ($install.Output) {
        Write-Output $install.Output
    }

    $installedPath = Invoke-ToolkitAdbCommand -AdbPath $AdbPath -Arguments @('-s', $Serial, 'shell', 'pm', 'path', $PackageName)
    if ($installedPath.ExitCode -ne 0 -or $installedPath.Output -notmatch '(?m)^package:') {
        throw "Could not verify that $PackageName is installed on device $Serial.`n$($installedPath.Output)"
    }
    if ($installedPath.Output) {
        Write-Output $installedPath.Output
    }

    $forceStop = Invoke-ToolkitAdbCommand -AdbPath $AdbPath -Arguments @('-s', $Serial, 'shell', 'am', 'force-stop', $PackageName)
    if ($forceStop.ExitCode -ne 0) {
        throw "Could not stop the previous $PackageName process before launch on device $Serial.`n$($forceStop.Output)"
    }

    $launch = Invoke-ToolkitAdbCommand -AdbPath $AdbPath -Arguments @(
        '-s', $Serial, 'shell', 'am', 'start', '-n', "$PackageName/.AndroidLauncher"
    )
    if ($launch.ExitCode -ne 0) {
        throw "The installed game could not be launched on device $Serial.`n$($launch.Output)"
    }
    if ($launch.Output) {
        Write-Output $launch.Output
    }
}

function Test-ToolkitAndroidDeviceReady {
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [Parameter(Mandatory = $true)][string]$Serial
    )

    $connection = Get-AndroidDeviceConnection -AdbPath $AdbPath -Serial $Serial
    if ($connection.Status -ne 'Connected') {
        return [pscustomobject]@{
            Ready = $false
            Status = $connection.Status
            Details = $connection.Details
        }
    }

    $state = Invoke-ToolkitAdbCommand -AdbPath $AdbPath -Arguments @('-s', $Serial, 'get-state')
    if ($state.ExitCode -eq 0 -and ($state.Output.Trim() -split '\s+') -contains 'device') {
        return [pscustomobject]@{ Ready = $true; Status = 'Connected'; Details = '' }
    }
    return [pscustomobject]@{
        Ready = $false
        Status = 'Unavailable'
        Details = if ($state.Output) { $state.Output } else { "adb -s $Serial get-state did not report device." }
    }
}

function Connect-ToolkitWirelessDevice {
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [Parameter(Mandatory = $true)][object]$Configuration
    )

    if (-not $Configuration.Wireless.Enabled) {
        throw 'Wireless ADB is disabled in dev-tools\device-config.json.'
    }
    $serial = Get-ToolkitWirelessSerial -Configuration $Configuration
    $ready = Test-ToolkitAndroidDeviceReady -AdbPath $AdbPath -Serial $serial
    if ($ready.Ready) {
        return [pscustomobject]@{ Connected = $true; Serial = $serial; Details = 'Already connected.' }
    }

    Write-Host "Connecting to configured wireless Android device $serial..."
    $connectResult = Invoke-ToolkitAdbCommand -AdbPath $AdbPath -Arguments @('connect', $serial)
    $connectDetails = $connectResult.Output
    $deadline = [DateTime]::UtcNow.AddSeconds($Configuration.Wireless.ConnectionTimeoutSeconds)
    do {
        $ready = Test-ToolkitAndroidDeviceReady -AdbPath $AdbPath -Serial $serial
        if ($ready.Ready) {
            return [pscustomobject]@{ Connected = $true; Serial = $serial; Details = $connectDetails }
        }
        Start-Sleep -Milliseconds 250
    } while ([DateTime]::UtcNow -lt $deadline)

    $details = @($connectDetails, $ready.Details | Where-Object { -not [string]::IsNullOrWhiteSpace($_) }) -join "`n"
    if (-not $details) {
        $details = "The device did not become ready within $($Configuration.Wireless.ConnectionTimeoutSeconds) seconds."
    }
    return [pscustomobject]@{ Connected = $false; Serial = $serial; Details = $details }
}

function Resolve-ToolkitAndroidDevice {
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [string]$Serial,
        [string]$ConfigPath
    )

    $configuration = Read-ToolkitDeviceConfiguration -Path $ConfigPath
    $wirelessSerial = Get-ToolkitWirelessSerial -Configuration $configuration

    if ($Serial) {
        if ($wirelessSerial -and $Serial -eq $wirelessSerial) {
            $wireless = Connect-ToolkitWirelessDevice -AdbPath $AdbPath -Configuration $configuration
            if (-not $wireless.Connected) {
                throw "Configured wireless device '$Serial' is unavailable. Check that the phone is on the same local network and Wireless debugging/TCP mode is active. $($wireless.Details)"
            }
            Write-Host "Selected Android device $Serial (TCP/IP)."
            return [pscustomobject]@{ Serial = $Serial; ConnectionType = 'TCP/IP'; ReconnectTimeoutSeconds = $configuration.Wireless.ConnectionTimeoutSeconds }
        }
        if ($configuration.Usb.Enabled -and $Serial -eq $configuration.Usb.Serial) {
            $ready = Test-ToolkitAndroidDeviceReady -AdbPath $AdbPath -Serial $Serial
            if (-not $ready.Ready) {
                throw "Configured USB device '$Serial' is unavailable ($($ready.Status)). $($ready.Details)"
            }
            Write-Host "Selected Android device $Serial (USB)."
            return [pscustomobject]@{ Serial = $Serial; ConnectionType = 'USB'; ReconnectTimeoutSeconds = 0 }
        }
        throw "Serial '$Serial' is not configured in dev-tools\device-config.json. Configure it under wireless.host/port or usb.serial."
    }

    if ($configuration.ConnectionMode -eq 'wifi') {
        $wireless = Connect-ToolkitWirelessDevice -AdbPath $AdbPath -Configuration $configuration
        if (-not $wireless.Connected) {
            throw "Could not connect to configured Wi-Fi device '$wirelessSerial'. Check that the phone is reachable on the same local network and ADB Wireless debugging/TCP mode is active. $($wireless.Details)"
        }
        Write-Host "Selected Android device $wirelessSerial (TCP/IP)."
        return [pscustomobject]@{ Serial = $wirelessSerial; ConnectionType = 'TCP/IP'; ReconnectTimeoutSeconds = $configuration.Wireless.ConnectionTimeoutSeconds }
    }

    if ($configuration.ConnectionMode -eq 'usb') {
        $ready = Test-ToolkitAndroidDeviceReady -AdbPath $AdbPath -Serial $configuration.Usb.Serial
        if (-not $ready.Ready) {
            throw "Configured USB device '$($configuration.Usb.Serial)' is unavailable ($($ready.Status)). Connect the phone with USB debugging enabled and accept the authorization prompt. $($ready.Details)"
        }
        Write-Host "Selected Android device $($configuration.Usb.Serial) (USB)."
        return [pscustomobject]@{ Serial = $configuration.Usb.Serial; ConnectionType = 'USB'; ReconnectTimeoutSeconds = 0 }
    }

    $wirelessFailure = 'Wireless is disabled in the device configuration.'
    if ($configuration.Wireless.Enabled) {
        $wireless = Connect-ToolkitWirelessDevice -AdbPath $AdbPath -Configuration $configuration
        if ($wireless.Connected) {
            Write-Host "Selected Android device $wirelessSerial (TCP/IP)."
            return [pscustomobject]@{ Serial = $wirelessSerial; ConnectionType = 'TCP/IP'; ReconnectTimeoutSeconds = $configuration.Wireless.ConnectionTimeoutSeconds }
        }
        $wirelessFailure = $wireless.Details
        Write-Warning "Configured wireless device '$wirelessSerial' is unavailable; checking the configured USB fallback."
    }

    if ($configuration.Usb.Enabled -and $configuration.Usb.FallbackEnabled) {
        $ready = Test-ToolkitAndroidDeviceReady -AdbPath $AdbPath -Serial $configuration.Usb.Serial
        if ($ready.Ready) {
            Write-Host "Selected Android device $($configuration.Usb.Serial) (USB fallback)."
            return [pscustomobject]@{ Serial = $configuration.Usb.Serial; ConnectionType = 'USB'; ReconnectTimeoutSeconds = 0 }
        }
        throw "Wireless connection failed ($wirelessFailure), and configured USB fallback '$($configuration.Usb.Serial)' is unavailable ($($ready.Status)). Connect or authorize the configured device, or update dev-tools\device-config.json."
    }

    throw "No configured Android device is available. Wireless: $wirelessFailure. Auto mode has no enabled USB fallback; update dev-tools\device-config.json or connect the configured device."
}

function Invoke-ToolkitScrcpyExecutable {
    param(
        [Parameter(Mandatory = $true)][string]$ExecutablePath,
        [Parameter(Mandatory = $true)][string[]]$Arguments
    )

    $cancelSignal = [TrafficPuzzleCancelSignal]::new()
    $process = [System.Diagnostics.Process]::new()
    $process.StartInfo.FileName = $ExecutablePath
    $process.StartInfo.Arguments = $Arguments -join ' '
    $process.StartInfo.WorkingDirectory = Split-Path -Parent $ExecutablePath
    $process.StartInfo.UseShellExecute = $false
    $process.StartInfo.CreateNoWindow = $false
    $process.StartInfo.EnvironmentVariables['ADB_USB_LEGACY'] = [string]$env:ADB_USB_LEGACY

    try {
        if (-not $process.Start()) {
            throw 'scrcpy process could not be started.'
        }
        while (-not $process.WaitForExit(200)) {
            if ($cancelSignal.IsSet) {
                Write-Host 'Ctrl+C received; closing the scrcpy mirror.'
                if (-not $process.HasExited) {
                    [void]$process.CloseMainWindow()
                }
                if (-not $process.WaitForExit(3000) -and -not $process.HasExited) {
                    $process.Kill()
                    if (-not $process.WaitForExit(5000)) {
                        throw "scrcpy process PID $($process.Id) did not stop after Ctrl+C."
                    }
                }
            }
        }
        if (-not $cancelSignal.IsSet -and $process.ExitCode -ne 0) {
            throw "scrcpy exited with code $($process.ExitCode) for the selected device."
        }
    } finally {
        if ($process -and -not $process.HasExited) {
            $process.Kill()
            if (-not $process.WaitForExit(5000)) {
                throw "scrcpy process PID $($process.Id) remained active during cleanup."
            }
        }
        $process.Dispose()
        $cancelSignal.Dispose()
    }
}

function Start-ToolkitScrcpy {
    param(
        [Parameter(Mandatory = $true)][object]$Configuration,
        [Parameter(Mandatory = $true)][string]$Serial
    )

    if (-not $Configuration.Scrcpy.Enabled) {
        throw 'scrcpy is disabled in dev-tools\device-config.json.'
    }
    $executablePath = $Configuration.Scrcpy.ExecutablePath
    if (-not (Test-Path -LiteralPath $executablePath -PathType Leaf)) {
        throw "scrcpy was not found at '$executablePath'. Install scrcpy or update scrcpy.executablePath in dev-tools\device-config.json."
    }

    $arguments = @("--serial=$Serial")
    if ($Configuration.Scrcpy.NoAudio) {
        $arguments += '--no-audio'
    }
    Write-Host "Launching scrcpy for $Serial."
    Invoke-ToolkitScrcpyExecutable -ExecutablePath $executablePath -Arguments $arguments
}
