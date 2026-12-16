$script:OriginalAdbUsbLegacy = $env:ADB_USB_LEGACY
. "$PSScriptRoot\..\dev-common.ps1"

$script:DeviceTestRoot = Join-Path $env:TEMP "traffic-puzzle-device-tests-$([guid]::NewGuid().ToString('N'))"
$null = New-Item -Path $script:DeviceTestRoot -ItemType Directory -Force
$script:DeviceConfigPath = Join-Path $script:DeviceTestRoot 'device-config.json'

function Set-TestDeviceConfiguration {
    param(
        [string]$Mode = 'auto',
        [string]$WirelessHost = '192.0.2.10',
        [int]$WirelessPort = 5555,
        [bool]$WirelessEnabled = $true,
        [bool]$UsbEnabled = $true,
        [bool]$UsbFallback = $true,
        [bool]$PreferWireless = $true,
        [int]$TimeoutSeconds = 1
    )

    $configuration = [ordered]@{
        connectionMode = $Mode
        wireless = [ordered]@{
            enabled = $WirelessEnabled
            host = $WirelessHost
            port = $WirelessPort
            preferWireless = $PreferWireless
            connectionTimeoutSeconds = $TimeoutSeconds
        }
        usb = [ordered]@{
            enabled = $UsbEnabled
            serial = 'USB-TEST-01'
            fallbackEnabled = $UsbFallback
        }
        scrcpy = [ordered]@{
            enabled = $true
            executablePath = (Join-Path $script:DeviceTestRoot 'scrcpy.exe')
            noAudio = $false
        }
    }
    $configuration | ConvertTo-Json -Depth 6 |
        Set-Content -LiteralPath $script:DeviceConfigPath -Encoding UTF8
}

Describe 'Wireless device configuration and selection' {
    BeforeEach {
        Set-TestDeviceConfiguration
        $script:DeviceScenario = [pscustomobject]@{
            WirelessConnected = $false
            UsbConnected = $false
            ConnectSucceeds = $false
            ConnectCalls = 0
            Calls = [System.Collections.Generic.List[string]]::new()
        }
    }

    Mock Invoke-ToolkitAdbCommand {
        param([string]$AdbPath, [string[]]$Arguments)

        $call = $Arguments -join ' '
        $script:DeviceScenario.Calls.Add($call)
        if ($Arguments.Count -gt 0 -and $Arguments[0] -eq 'connect') {
            $script:DeviceScenario.ConnectCalls++
            if ($script:DeviceScenario.ConnectSucceeds) {
                $script:DeviceScenario.WirelessConnected = $true
                return [pscustomobject]@{ ExitCode = 0; Lines = @('connected'); Output = 'connected' }
            }
            return [pscustomobject]@{ ExitCode = 1; Lines = @('unable to connect'); Output = 'unable to connect' }
        }
        if ($Arguments.Count -gt 0 -and $Arguments[0] -eq 'devices') {
            $lines = [System.Collections.Generic.List[string]]::new()
            $lines.Add('List of devices attached')
            if ($script:DeviceScenario.WirelessConnected) {
                $lines.Add('192.0.2.10:5555 device product:test model:WirelessTest')
            }
            if ($script:DeviceScenario.UsbConnected) {
                $lines.Add('USB-TEST-01 device product:test model:UsbTest')
            }
            $lines.Add('UNCONFIGURED-DEVICE device product:test model:Other')
            $output = @($lines)
            return [pscustomobject]@{ ExitCode = 0; Lines = $output; Output = $output -join "`n" }
        }
        if ($Arguments -contains 'get-state') {
            $serialIndex = [Array]::IndexOf($Arguments, '-s') + 1
            $serial = $Arguments[$serialIndex]
            $connected = if ($serial -eq '192.0.2.10:5555') {
                $script:DeviceScenario.WirelessConnected
            } else {
                $script:DeviceScenario.UsbConnected
            }
            if ($connected) {
                return [pscustomobject]@{ ExitCode = 0; Lines = @('device'); Output = 'device' }
            }
            return [pscustomobject]@{ ExitCode = 1; Lines = @('error: device offline'); Output = 'error: device offline' }
        }
        if ($Arguments -contains 'path') {
            return [pscustomobject]@{ ExitCode = 0; Lines = @('package:/data/app/test/base.apk'); Output = 'package:/data/app/test/base.apk' }
        }
        return [pscustomobject]@{ ExitCode = 0; Lines = @(); Output = '' }
    }

    It 'loads a valid wireless configuration' {
        Set-TestDeviceConfiguration -Mode 'wifi'
        $configuration = Read-ToolkitDeviceConfiguration -Path $script:DeviceConfigPath
        if ($configuration.ConnectionMode -ne 'wifi' -or
            (Get-ToolkitWirelessSerial -Configuration $configuration) -ne '192.0.2.10:5555') {
            throw 'The valid wireless config was not normalized correctly.'
        }
    }

    It 'rejects a missing wireless IP address' {
        Set-TestDeviceConfiguration -WirelessHost ''
        $threw = $false
        try {
            Read-ToolkitDeviceConfiguration -Path $script:DeviceConfigPath
        } catch {
            $threw = $_.Exception.Message -match 'wireless.host'
        }
        if (-not $threw) {
            throw 'A missing wireless host was accepted.'
        }
    }

    It 'rejects an invalid wireless port' {
        Set-TestDeviceConfiguration -WirelessPort 65536
        $threw = $false
        try {
            Read-ToolkitDeviceConfiguration -Path $script:DeviceConfigPath
        } catch {
            $threw = $_.Exception.Message -match 'wireless.port'
        }
        if (-not $threw) {
            throw 'An out-of-range wireless port was accepted.'
        }
    }

    It 'rejects an auto configuration that contradicts the strict Wi-Fi-first policy' {
        Set-TestDeviceConfiguration -Mode 'auto' -PreferWireless $false
        $threw = $false
        try {
            Read-ToolkitDeviceConfiguration -Path $script:DeviceConfigPath
        } catch {
            $threw = $_.Exception.Message -match 'Auto mode is Wi-Fi-first'
        }
        if (-not $threw) {
            throw 'Auto mode silently accepted a contradictory preferWireless=false setting.'
        }
    }

    It 'connects to Wi-Fi and verifies the device with get-state' {
        Set-TestDeviceConfiguration -Mode 'wifi'
        $script:DeviceScenario.ConnectSucceeds = $true
        $selected = Resolve-ToolkitAndroidDevice -AdbPath 'mock-adb.exe' -ConfigPath $script:DeviceConfigPath
        if ($selected.Serial -ne '192.0.2.10:5555' -or $selected.ConnectionType -ne 'TCP/IP') {
            throw 'The wireless device was not selected.'
        }
        if ($script:DeviceScenario.ConnectCalls -ne 1 -or
            -not ($script:DeviceScenario.Calls -contains '-s 192.0.2.10:5555 get-state')) {
            throw 'Wireless selection did not connect and verify the configured serial.'
        }
    }

    It 'fails Wi-Fi mode when connection fails, even if USB is present' {
        Set-TestDeviceConfiguration -Mode 'wifi'
        $script:DeviceScenario.UsbConnected = $true
        $threw = $false
        try {
            Resolve-ToolkitAndroidDevice -AdbPath 'mock-adb.exe' -ConfigPath $script:DeviceConfigPath
        } catch {
            $threw = $_.Exception.Message -match 'Could not connect to configured Wi-Fi device'
        }
        if (-not $threw) {
            throw 'Wi-Fi mode silently fell back to USB.'
        }
    }

    It 'uses configured USB fallback after wireless connection failure in auto mode' {
        Set-TestDeviceConfiguration -Mode 'auto'
        $script:DeviceScenario.UsbConnected = $true
        $selected = Resolve-ToolkitAndroidDevice -AdbPath 'mock-adb.exe' -ConfigPath $script:DeviceConfigPath
        if ($selected.Serial -ne 'USB-TEST-01' -or $selected.ConnectionType -ne 'USB') {
            throw 'Auto mode did not select the configured USB fallback.'
        }
    }

    It 'prefers configured Wi-Fi when wireless and USB devices are both connected' {
        Set-TestDeviceConfiguration -Mode 'auto'
        $script:DeviceScenario.WirelessConnected = $true
        $script:DeviceScenario.UsbConnected = $true
        $selected = Resolve-ToolkitAndroidDevice -AdbPath 'mock-adb.exe' -ConfigPath $script:DeviceConfigPath
        if ($selected.Serial -ne '192.0.2.10:5555') {
            throw "Auto mode selected '$($selected.Serial)' instead of the configured wireless device."
        }
    }

    It 'uses the configured USB serial in explicit USB mode' {
        Set-TestDeviceConfiguration -Mode 'usb'
        $script:DeviceScenario.WirelessConnected = $true
        $script:DeviceScenario.UsbConnected = $true
        $selected = Resolve-ToolkitAndroidDevice -AdbPath 'mock-adb.exe' -ConfigPath $script:DeviceConfigPath
        if ($selected.Serial -ne 'USB-TEST-01' -or $selected.ConnectionType -ne 'USB') {
            throw 'Explicit USB mode selected the wrong device.'
        }
    }

    It 'does not select an arbitrary device when multiple devices are connected' {
        Set-TestDeviceConfiguration -Mode 'auto'
        $script:DeviceScenario.WirelessConnected = $true
        $script:DeviceScenario.UsbConnected = $true
        $selected = Resolve-ToolkitAndroidDevice -AdbPath 'mock-adb.exe' -ConfigPath $script:DeviceConfigPath
        if ($selected.Serial -eq 'UNCONFIGURED-DEVICE') {
            throw 'The resolver selected an unconfigured device.'
        }
    }

    It 'fails safely when neither the configured wireless nor USB device is available' {
        Set-TestDeviceConfiguration -Mode 'auto'
        $threw = $false
        try {
            Resolve-ToolkitAndroidDevice -AdbPath 'mock-adb.exe' -ConfigPath $script:DeviceConfigPath
        } catch {
            $threw = $_.Exception.Message -match 'No configured Android device is available|USB fallback'
        }
        if (-not $threw) {
            throw 'Auto mode did not report that no configured device is available.'
        }
    }

    It 'passes the selected serial to every deployment command' {
        Set-TestDeviceConfiguration -Mode 'wifi'
        $script:DeviceScenario.WirelessConnected = $true
        $selected = Resolve-ToolkitAndroidDevice -AdbPath 'mock-adb.exe' -ConfigPath $script:DeviceConfigPath
        Invoke-ToolkitAndroidDeployment -AdbPath 'mock-adb.exe' -Serial $selected.Serial `
            -ApkPath 'test.apk' -PackageName 'com.example.test'
        $deploymentCalls = @($script:DeviceScenario.Calls | Where-Object { $_ -match '^(?:-s |connect )' })
        if ($deploymentCalls.Count -lt 5 -or
            @($deploymentCalls | Where-Object { $_ -notmatch '^-s 192\.0\.2\.10:5555 ' }).Count -ne 0) {
            throw 'Deployment commands did not consistently target the selected wireless serial.'
        }
    }
}

if (Test-Path -LiteralPath $script:DeviceTestRoot) {
    Remove-Item -LiteralPath $script:DeviceTestRoot -Recurse -Force
}
if ($null -eq $script:OriginalAdbUsbLegacy) {
    Remove-Item Env:ADB_USB_LEGACY -ErrorAction SilentlyContinue
} else {
    $env:ADB_USB_LEGACY = $script:OriginalAdbUsbLegacy
}
