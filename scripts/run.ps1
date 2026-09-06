# Build, install and launch Slate on a connected device.
#   ./scripts/run.ps1              build + install + launch
#   ./scripts/run.ps1 -SkipBuild   just reinstall the existing APK

param([switch] $SkipBuild)
$ErrorActionPreference = 'Stop'

$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-17.0.20.101-hotspot'
$env:ANDROID_HOME = 'E:\Android\Sdk'
$adb = 'E:\Android\Sdk\platform-tools\adb.exe'
$root = Split-Path $PSScriptRoot -Parent

$devices = & $adb devices | Select-String '\tdevice$'
if (-not $devices) {
    Write-Host "No device. On your phone: Settings > About phone > tap 'Build number' 7x," -ForegroundColor Yellow
    Write-Host "then Settings > System > Developer options > enable 'USB debugging', plug in USB, tap 'Allow'." -ForegroundColor Yellow
    exit 1
}
Write-Host "Device: $($devices -replace '\s+device$','')"

if (-not $SkipBuild) {
    Push-Location $root
    & '.\gradlew.bat' assembleDebug --no-daemon --console=plain
    Pop-Location
    if ($LASTEXITCODE -ne 0) { throw "build failed" }
}

$apk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
Write-Host "Installing $apk"
& $adb install -r -d $apk
& $adb shell am start -n 'com.slate.app/.MainActivity'
Write-Host "Launched. Logcat filter:  adb logcat -s Slate MediaPipe LlmInference"
