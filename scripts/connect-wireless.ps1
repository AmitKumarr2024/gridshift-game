$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

$configuration = Read-ToolkitDeviceConfiguration
if (-not $configuration.Wireless.Enabled) {
    throw 'Wireless ADB is disabled in dev-tools\device-config.json.'
}
$adb = Get-AdbPath
$connection = Connect-ToolkitWirelessDevice -AdbPath $adb -Configuration $configuration
if (-not $connection.Connected) {
    throw "Could not connect to $($connection.Serial). Check the phone IP, local network, and ADB wireless/TCP mode. $($connection.Details)"
}
Write-Host "Wireless Android device connected and verified: $($connection.Serial)."
