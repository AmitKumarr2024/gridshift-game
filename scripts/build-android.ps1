$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\dev-common.ps1"

$stopwatch = [System.Diagnostics.Stopwatch]::StartNew()
$mutex = $null
$locationPushed = $false
try {
    $mutex = Enter-DevMutex -Name 'TrafficPuzzleGradleBuild' -TimeoutSeconds 900
    Push-Location $script:ProjectRoot
    $locationPushed = $true
    $gradleWrapper = Join-Path $script:ProjectRoot 'gradlew.bat'
    if (-not (Test-Path $gradleWrapper)) {
        throw "Gradle wrapper not found at '$gradleWrapper'."
    }

    Write-Host 'Building the Android debug APK incrementally...'
    & $gradleWrapper ':android:assembleDebug' '--console=plain' '--no-parallel'
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle assembleDebug failed with exit code $LASTEXITCODE. No APK will be deployed."
    }

    $apkDirectory = Join-Path $script:ProjectRoot 'android\build\outputs\apk\debug'
    $apk = Get-ChildItem -Path $apkDirectory -Filter '*.apk' -File -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTimeUtc -Descending |
        Select-Object -First 1
    if (-not $apk) {
        throw "Gradle reported success, but no debug APK was found in '$apkDirectory'."
    }
    Write-Host "BUILD SUCCESS: $($apk.FullName)"
}
catch {
    Write-Error $_
    throw
}
finally {
    $stopwatch.Stop()
    Write-Host ("Build duration: {0:mm\:ss\.fff}" -f $stopwatch.Elapsed)
    if ($locationPushed) {
        Pop-Location
    }
    if ($mutex) {
        Exit-DevMutex -Mutex $mutex
    }
}
