$script:OriginalAdbUsbLegacy = $env:ADB_USB_LEGACY
$env:ADB_USB_LEGACY = '1'
. "$PSScriptRoot\..\dev-common.ps1"

function Set-MockAdbServer {
    param(
        [Parameter(Mandatory = $true)][string]$InitialBackend,
        [Parameter(Mandatory = $true)][string]$RestartBackend,
        [string]$ReportedAdbPath
    )

    $script:MockAdbDirectory = Join-Path $env:TEMP "traffic-puzzle-adb-test-$([guid]::NewGuid().ToString('N'))"
    $null = New-Item -Path $script:MockAdbDirectory -ItemType Directory
    $script:MockAdbPath = Join-Path $script:MockAdbDirectory 'mock-adb.cmd'
    $env:ADB_TEST_ADB_PATH = if ($ReportedAdbPath) { $ReportedAdbPath } else { $script:MockAdbPath }
    $env:ADB_TEST_LOG = Join-Path $script:MockAdbDirectory 'commands.log'
    $env:ADB_TEST_STATE = Join-Path $script:MockAdbDirectory 'status-count.txt'
    $env:ADB_TEST_INITIAL_BACKEND = $InitialBackend
    $env:ADB_TEST_RESTART_BACKEND = $RestartBackend
    @'
@echo off
echo %*>>"%ADB_TEST_LOG%"
if /I "%1"=="server-status" (
  echo executable_absolute_path: "%ADB_TEST_ADB_PATH%"
  if exist "%ADB_TEST_STATE%.seen" (
    echo usb_backend: %ADB_TEST_RESTART_BACKEND%
  ) else (
    echo usb_backend: %ADB_TEST_INITIAL_BACKEND%
    type nul>"%ADB_TEST_STATE%.seen"
  )
  exit /b 0
)
exit /b 0
'@ | Set-Content -LiteralPath $script:MockAdbPath -Encoding Ascii
}

Describe 'ADB USB backend configuration' {
    BeforeEach {
        $script:AdbUsbBackendInitialized = $false
        $script:ExpectedAdbUsbBackend = 'NATIVE'
    }

    AfterEach {
        if ($script:MockAdbDirectory -and (Test-Path -LiteralPath $script:MockAdbDirectory)) {
            Remove-Item -LiteralPath $script:MockAdbDirectory -Recurse -Force
        }
        foreach ($name in @('ADB_TEST_LOG', 'ADB_TEST_STATE', 'ADB_TEST_INITIAL_BACKEND', 'ADB_TEST_RESTART_BACKEND', 'ADB_TEST_ADB_PATH')) {
            Remove-Item "Env:$name" -ErrorAction SilentlyContinue
        }
    }

    It 'reuses a server that already has the requested backend' {
        Set-MockAdbServer -InitialBackend 'NATIVE' -RestartBackend 'NATIVE'

        Initialize-AdbUsbBackend -AdbPath $script:MockAdbPath

        $commands = @(Get-Content -LiteralPath $env:ADB_TEST_LOG)
        if ($env:ADB_USB_LEGACY -ne '1') {
            throw 'The toolkit did not set ADB_USB_LEGACY=1.'
        }
        if ($commands -contains 'kill-server') {
            throw 'The matching ADB server was unnecessarily restarted.'
        }
        if (-not $script:AdbUsbBackendInitialized) {
            throw 'The matching ADB server was not marked as verified.'
        }
    }

    It 'restarts a conflicting server and verifies the selected backend' {
        Set-MockAdbServer -InitialBackend 'LIBADBUSB' -RestartBackend 'NATIVE'

        Initialize-AdbUsbBackend -AdbPath $script:MockAdbPath

        $commands = @(Get-Content -LiteralPath $env:ADB_TEST_LOG)
        if ($commands -notcontains 'kill-server' -or $commands -notcontains 'start-server') {
            throw 'A conflicting ADB server was not restarted.'
        }
        if (-not $script:AdbUsbBackendInitialized) {
            throw 'The restarted ADB server was not marked as verified.'
        }
    }

    It 'does not restart a server owned by another executable' {
        Set-MockAdbServer -InitialBackend 'LIBADBUSB' -RestartBackend 'NATIVE' `
            -ReportedAdbPath 'C:\OtherSdk\platform-tools\adb.exe'

        $refused = $false
        try {
            Initialize-AdbUsbBackend -AdbPath $script:MockAdbPath
        } catch {
            $refused = $_.Exception.Message -match 'only the SDK-owned server'
        }
        if (-not $refused) {
            throw 'The toolkit did not refuse to restart a non-SDK ADB server.'
        }
        $commands = @(Get-Content -LiteralPath $env:ADB_TEST_LOG)
        if ($commands -contains 'kill-server') {
            throw 'A non-SDK ADB server was sent kill-server.'
        }
    }

    It 'fails if the restarted server still reports LIBADBUSB' {
        Set-MockAdbServer -InitialBackend 'LIBADBUSB' -RestartBackend 'LIBADBUSB'

        $refused = $false
        try {
            Initialize-AdbUsbBackend -AdbPath $script:MockAdbPath
        } catch {
            $refused = $_.Exception.Message -match 'did not select the legacy/native USB backend'
        }
        if (-not $refused) {
            throw 'The toolkit accepted LIBADBUSB after restart.'
        }
    }
}

if ($null -eq $script:OriginalAdbUsbLegacy) {
    Remove-Item Env:ADB_USB_LEGACY -ErrorAction SilentlyContinue
} else {
    $env:ADB_USB_LEGACY = $script:OriginalAdbUsbLegacy
}
