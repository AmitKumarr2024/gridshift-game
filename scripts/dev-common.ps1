$script:ProjectRoot = Split-Path -Parent $PSScriptRoot

function Get-AndroidSdkPath {
    if ($env:ANDROID_SDK_ROOT -and (Test-Path $env:ANDROID_SDK_ROOT)) {
        return (Resolve-Path $env:ANDROID_SDK_ROOT).Path
    }
    if ($env:ANDROID_HOME -and (Test-Path $env:ANDROID_HOME)) {
        return (Resolve-Path $env:ANDROID_HOME).Path
    }
    $defaultSdk = 'C:\Android\Sdk'
    if (Test-Path $defaultSdk) {
        return $defaultSdk
    }
    throw 'Android SDK not found. Set ANDROID_SDK_ROOT or ANDROID_HOME, or install it at C:\Android\Sdk.'
}

function Get-AdbPath {
    $candidate = Join-Path (Get-AndroidSdkPath) 'platform-tools\adb.exe'
    if (Test-Path $candidate) {
        return $candidate
    }
    $adbCommand = Get-Command adb.exe -ErrorAction SilentlyContinue
    if ($adbCommand) {
        return $adbCommand.Source
    }
    throw "ADB was not found at '$candidate' or on PATH."
}

function Resolve-AuthorizedAndroidDevice {
    param(
        [Parameter(Mandatory = $true)][string]$AdbPath,
        [string]$Serial
    )

    $deviceOutput = & $AdbPath devices
    if ($LASTEXITCODE -ne 0) {
        throw 'ADB could not query connected devices. Check the USB cable and Android SDK platform-tools.'
    }
    $deviceLines = @($deviceOutput | Select-Object -Skip 1 | Where-Object { $_ -match '\S' })
    $authorized = @($deviceLines | Where-Object { $_ -match '^\s*(\S+)\s+device(?:\s|$)' })
    $unauthorized = @($deviceLines | Where-Object { $_ -match '^\s*(\S+)\s+unauthorized(?:\s|$)' })

    if ($Serial) {
        $selected = $authorized | Where-Object { $_ -match "^\s*$([regex]::Escape($Serial))\s+device(?:\s|$)" }
        if (-not $selected) {
            if ($unauthorized | Where-Object { $_ -match "^\s*$([regex]::Escape($Serial))\s+unauthorized(?:\s|$)" }) {
                throw "Android device '$Serial' is unauthorized. Unlock the phone and accept its USB debugging prompt."
            }
            throw "Authorized Android device '$Serial' is not connected. Output from 'adb devices' was:`n$($deviceOutput -join "`n")"
        }
        return $Serial
    }

    if ($authorized.Count -eq 1) {
        return (($authorized[0] -split '\s+')[0])
    }
    if ($authorized.Count -gt 1) {
        $serials = @($authorized | ForEach-Object { ($_ -split '\s+')[0] }) -join ', '
        throw "More than one authorized Android device is connected ($serials). Pass -Serial to choose one."
    }
    if ($unauthorized.Count -gt 0) {
        throw 'Android device detected but not authorized. Unlock it and accept the USB debugging prompt.'
    }
    throw 'No Android device is connected. Connect the phone with USB debugging enabled and run adb devices.'
}

function Enter-DevMutex {
    param(
        [Parameter(Mandatory = $true)][string]$Name,
        [int]$TimeoutSeconds = 600
    )

    $mutex = [System.Threading.Mutex]::new($false, "Local\$Name")
    try {
        $acquired = $mutex.WaitOne([TimeSpan]::FromSeconds($TimeoutSeconds))
    }
    catch [System.Threading.AbandonedMutexException] {
        $acquired = $true
        Write-Warning "Recovered abandoned development lock '$Name'."
    }
    if (-not $acquired) {
        $mutex.Dispose()
        throw "Timed out waiting for '$Name'. Another development build or deployment may still be running."
    }
    return $mutex
}

function Exit-DevMutex {
    param([Parameter(Mandatory = $true)][System.Threading.Mutex]$Mutex)
    $Mutex.ReleaseMutex()
    $Mutex.Dispose()
}
