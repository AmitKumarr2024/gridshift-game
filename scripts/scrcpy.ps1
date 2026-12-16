param([string]$Serial)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

$configuration = Read-ToolkitDeviceConfiguration
$adb = Get-AdbPath
$selectedDevice = Resolve-ToolkitAndroidDevice -AdbPath $adb -Serial $Serial
try {
    Start-ToolkitScrcpy -Configuration $configuration -Serial $selectedDevice.Serial
} finally {
    Write-Host "SCRCPY_SHUTDOWN: scrcpy exited for $($selectedDevice.Serial); the ADB server was left running."
}
