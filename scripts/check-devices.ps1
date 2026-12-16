$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

$configuration = Read-ToolkitDeviceConfiguration
$adb = Get-AdbPath
$result = Invoke-ToolkitAdbCommand -AdbPath $adb -Arguments @('devices', '-l')
if ($result.ExitCode -ne 0) {
    throw "ADB could not query connected devices.`n$($result.Output)"
}
Write-Output $result.Output
Write-Host "Configured mode: $($configuration.ConnectionMode)."
if ($configuration.Wireless.Enabled) {
    Write-Host "Configured Wi-Fi device: $(Get-ToolkitWirelessSerial -Configuration $configuration)."
}
if ($configuration.Usb.Enabled) {
    Write-Host "Configured USB device: $($configuration.Usb.Serial)."
}
