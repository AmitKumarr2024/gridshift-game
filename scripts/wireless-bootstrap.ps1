$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

$configuration = Read-ToolkitDeviceConfiguration
if (-not $configuration.Wireless.Enabled) {
    throw 'Wireless ADB is disabled in dev-tools\device-config.json.'
}
if (-not $configuration.Usb.Enabled) {
    throw 'USB-to-Wi-Fi bootstrap requires usb.enabled=true and a configured usb.serial.'
}
$adb = Get-AdbPath
$usbSerial = $configuration.Usb.Serial
$usbReady = Test-ToolkitAndroidDeviceReady -AdbPath $adb -Serial $usbSerial
if (-not $usbReady.Ready) {
    throw "Configured USB device '$usbSerial' is unavailable ($($usbReady.Status)). Connect and authorize it before requesting TCP mode. $($usbReady.Details)"
}

$wirelessSerial = Get-ToolkitWirelessSerial -Configuration $configuration
Write-Warning "Explicit bootstrap: enabling ADB TCP mode on $usbSerial at port $($configuration.Wireless.Port). Use only on a trusted local network."
$tcpip = Invoke-ToolkitAdbCommand -AdbPath $adb -Arguments @(
    '-s', $usbSerial, 'tcpip', [string]$configuration.Wireless.Port
)
if ($tcpip.ExitCode -ne 0) {
    throw "ADB could not enable TCP mode on USB device '$usbSerial'.`n$($tcpip.Output)"
}
if ($tcpip.Output) {
    Write-Output $tcpip.Output
}

$connection = Connect-ToolkitWirelessDevice -AdbPath $adb -Configuration $configuration
if (-not $connection.Connected) {
    throw "USB-to-Wi-Fi bootstrap enabled TCP mode but could not verify '$wirelessSerial'. Check the phone's current IP address and local network. $($connection.Details)"
}
Write-Host "Wireless bootstrap complete: $wirelessSerial is connected. USB debugging remains enabled."
