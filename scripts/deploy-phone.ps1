param([string]$Serial)

$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

$packageName = 'com.traffic.escape.compat'
$stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
$mutex = $null
$success = $false
try {
    $mutex = Enter-DevMutex -Name 'TrafficPuzzlePhoneDeployment' -TimeoutSeconds 900
    $adb = Get-AdbPath
    $selectedDevice = Resolve-ToolkitAndroidDevice -AdbPath $adb -Serial $Serial
    $device = $selectedDevice.Serial

    $gradleFile = Join-Path $script:ProjectRoot 'android\build.gradle.kts'
    $gradleText = Get-Content -Path $gradleFile -Raw
    if ($gradleText -notmatch 'applicationId\s*=\s*"([^"]+)"') {
        throw "Could not verify the application ID in '$gradleFile'."
    }
    if ($Matches[1] -ne $packageName) {
        throw "Application ID mismatch: expected '$packageName', found '$($Matches[1])'."
    }

    Write-Host "Deploying $packageName to authorized device $device..."
    & (Join-Path $PSScriptRoot 'build-android.ps1')
    if ($LASTEXITCODE -ne 0) {
        throw 'The debug build failed. The phone was not updated or launched.'
    }

    $apkDirectory = Join-Path $script:ProjectRoot 'android\build\outputs\apk\debug'
    $apk = Get-ChildItem -Path $apkDirectory -Filter '*.apk' -File -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTimeUtc -Descending |
        Select-Object -First 1
    if (-not $apk) {
        throw "No debug APK was produced in '$apkDirectory'."
    }

    Invoke-ToolkitAndroidDeployment -AdbPath $adb -Serial $device `
        -ApkPath $apk.FullName -PackageName $packageName

    $success = $true
}
catch {
    Write-Host ("Deployment error: " + $_.ToString()) -ForegroundColor Red
    throw
}
finally {
    $stopwatch.Stop()
    if ($success) {
        Write-Host ("DEPLOYMENT SUCCESS: {0} on {1} ({2:mm\:ss\.fff})" -f $packageName, $device, $stopwatch.Elapsed)
    } else {
        Write-Host ("DEPLOYMENT FAILED after {0:mm\:ss\.fff}. The game was not reported as successfully deployed." -f $stopwatch.Elapsed)
    }
    if ($mutex) {
        Exit-DevMutex -Mutex $mutex
    }
}
