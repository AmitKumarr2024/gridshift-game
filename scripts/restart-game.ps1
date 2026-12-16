param(
    [string]$Serial,
    [switch]$NoForceStop
)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

$packageName = 'com.traffic.escape.compat'
$adb = Get-AdbPath
$selectedDevice = Resolve-ToolkitAndroidDevice -AdbPath $adb -Serial $Serial
$device = $selectedDevice.Serial
$installedPath = & $adb -s $device shell pm path $packageName
if ($LASTEXITCODE -ne 0 -or -not ($installedPath -match '^package:')) {
    throw "$packageName is not installed on device $device. Run scripts\deploy-phone.ps1 first."
}

if (-not $NoForceStop) {
    & $adb -s $device shell am force-stop $packageName
    if ($LASTEXITCODE -ne 0) {
        throw "Could not stop $packageName on device $device."
    }
}

& $adb -s $device shell am start -n "$packageName/.AndroidLauncher"
if ($LASTEXITCODE -ne 0) {
    throw "Could not launch $packageName on device $device."
}
Write-Host "Game launched on $device."
