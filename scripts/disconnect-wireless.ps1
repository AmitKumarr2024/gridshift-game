$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

$configuration = Read-ToolkitDeviceConfiguration
$serial = Get-ToolkitWirelessSerial -Configuration $configuration
if (-not $serial) {
    throw 'Wireless ADB is disabled in dev-tools\device-config.json; there is no configured wireless device to disconnect.'
}
$adb = Get-AdbPath
$result = Invoke-ToolkitAdbCommand -AdbPath $adb -Arguments @('disconnect', $serial)
if ($result.ExitCode -ne 0) {
    throw "Could not disconnect wireless Android device '$serial'.`n$($result.Output)"
}
if ($result.Output) {
    Write-Output $result.Output
}
Write-Host "Disconnected configured wireless Android device $serial."
