$script:OriginalAdbUsbLegacy = $env:ADB_USB_LEGACY
. "$PSScriptRoot\..\dev-common.ps1"

$script:ScrcpyTestRoot = Join-Path $env:TEMP "traffic-puzzle-scrcpy-tests-$([guid]::NewGuid().ToString('N'))"
$null = New-Item -Path $script:ScrcpyTestRoot -ItemType Directory -Force
$script:ScrcpyConfigPath = Join-Path $script:ScrcpyTestRoot 'device-config.json'

function Set-TestScrcpyConfiguration {
    param([string]$ExecutablePath, [bool]$NoAudio = $false, [bool]$Enabled = $true)

    $configuration = [ordered]@{
        connectionMode = 'wifi'
        wireless = [ordered]@{
            enabled = $true
            host = '192.0.2.20'
            port = 5555
            preferWireless = $true
            connectionTimeoutSeconds = 1
        }
        usb = [ordered]@{
            enabled = $true
            serial = 'USB-TEST-02'
            fallbackEnabled = $true
        }
        scrcpy = [ordered]@{
            enabled = $Enabled
            executablePath = $ExecutablePath
            noAudio = $NoAudio
        }
    }
    $configuration | ConvertTo-Json -Depth 6 |
        Set-Content -LiteralPath $script:ScrcpyConfigPath -Encoding UTF8
}

Describe 'scrcpy launch configuration' {
    BeforeEach {
        $script:CapturedScrcpyPath = $null
        $script:CapturedScrcpyArguments = @()
    }

    Mock Invoke-ToolkitScrcpyExecutable {
        param([string]$ExecutablePath, [string[]]$Arguments)
        $script:CapturedScrcpyPath = $ExecutablePath
        $script:CapturedScrcpyArguments = @($Arguments)
    }

    It 'reports a missing configured scrcpy executable' {
        $missingPath = Join-Path $script:ScrcpyTestRoot 'missing-scrcpy.exe'
        Set-TestScrcpyConfiguration -ExecutablePath $missingPath
        $configuration = Read-ToolkitDeviceConfiguration -Path $script:ScrcpyConfigPath
        $threw = $false
        try {
            Start-ToolkitScrcpy -Configuration $configuration -Serial '192.0.2.20:5555'
        } catch {
            $threw = $_.Exception.Message -match 'scrcpy was not found'
        }
        if (-not $threw) {
            throw 'A missing scrcpy executable did not produce an actionable error.'
        }
    }

    It 'launches the configured executable with the selected wireless serial and optional no-audio flag' {
        $executablePath = Join-Path $script:ScrcpyTestRoot 'scrcpy.exe'
        Set-Content -LiteralPath $executablePath -Value 'test executable' -Encoding Ascii
        Set-TestScrcpyConfiguration -ExecutablePath $executablePath -NoAudio $true
        $configuration = Read-ToolkitDeviceConfiguration -Path $script:ScrcpyConfigPath
        Start-ToolkitScrcpy -Configuration $configuration -Serial '192.0.2.20:5555'
        if ($script:CapturedScrcpyPath -ne $executablePath -or
            $script:CapturedScrcpyArguments -notcontains '--serial=192.0.2.20:5555' -or
            $script:CapturedScrcpyArguments -notcontains '--no-audio') {
            throw 'scrcpy was not invoked with the configured path, selected serial, and audio option.'
        }
    }

    It 'does not pass no-audio when audio is enabled in the config' {
        $executablePath = Join-Path $script:ScrcpyTestRoot 'scrcpy-audio.exe'
        Set-Content -LiteralPath $executablePath -Value 'test executable' -Encoding Ascii
        Set-TestScrcpyConfiguration -ExecutablePath $executablePath -NoAudio $false
        $configuration = Read-ToolkitDeviceConfiguration -Path $script:ScrcpyConfigPath
        $null = Start-ToolkitScrcpy -Configuration $configuration -Serial 'USB-TEST-02'
        if ($script:CapturedScrcpyArguments -contains '--no-audio') {
            throw 'scrcpy was forced into no-audio mode despite configuration.'
        }
    }
}

if (Test-Path -LiteralPath $script:ScrcpyTestRoot) {
    Remove-Item -LiteralPath $script:ScrcpyTestRoot -Recurse -Force
}
if ($null -eq $script:OriginalAdbUsbLegacy) {
    Remove-Item Env:ADB_USB_LEGACY -ErrorAction SilentlyContinue
} else {
    $env:ADB_USB_LEGACY = $script:OriginalAdbUsbLegacy
}
