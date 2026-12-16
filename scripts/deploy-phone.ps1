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
    $device = Resolve-AuthorizedAndroidDevice -AdbPath $adb -Serial $Serial

    $gradleFile = Join-Path $script:ProjectRoot 'android\build.gradle.kts'
    $gradleText = Get-Content -Path $gradleFile -Raw
    if ($gradleText -notmatch 'applicationId\s*=\s*"([^"]+)"') {
        throw "Could not verify the application ID in '$gradleFile'."
    }
    if ($Matches[1] -ne $packageName) {
        throw "Application ID mismatch: expected '$packageName', found '$($Matches[1])'."
    }

    Write-Host "Deploying $packageName to authorized device $device..."
    & $adb start-server
    if ($LASTEXITCODE -ne 0) {
        throw 'ADB server failed to start.'
    }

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

    & $adb -s $device install -r -t $apk.FullName
    if ($LASTEXITCODE -ne 0) {
        throw "APK installation failed on device $device."
    }

    $installedPath = & $adb -s $device shell pm path $packageName
    if ($LASTEXITCODE -ne 0 -or -not ($installedPath -match '^package:')) {
        throw "Could not verify that $packageName is installed on device $device."
    }
    & $adb -s $device shell am force-stop $packageName
    if ($LASTEXITCODE -ne 0) {
        throw "Could not stop the previous $packageName process before launch."
    }
    & $adb -s $device shell am start -n "$packageName/.AndroidLauncher"
    if ($LASTEXITCODE -ne 0) {
        throw "The installed game could not be launched on device $device."
    }

    $success = $true
}
catch {
    Write-Error $_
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
