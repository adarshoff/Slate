# Headless Android SDK setup for the Slate build.
# Installs the command-line tools + the packages this project needs, then writes local.properties.
# Run from an ordinary PowerShell (no admin needed):  ./scripts/setup-android-sdk.ps1

$ErrorActionPreference = 'Stop'

$SdkRoot   = 'E:\Android\Sdk'
$CmdlineZip = "$env:TEMP\android-cmdline-tools.zip"
$CmdlineUrl = 'https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip'

Write-Host "SDK root: $SdkRoot"
New-Item -ItemType Directory -Force -Path "$SdkRoot\cmdline-tools" | Out-Null

if (-not (Test-Path "$SdkRoot\cmdline-tools\latest\bin\sdkmanager.bat")) {
    Write-Host "Downloading command-line tools..."
    Invoke-WebRequest -Uri $CmdlineUrl -OutFile $CmdlineZip
    Expand-Archive -Path $CmdlineZip -DestinationPath "$SdkRoot\cmdline-tools\_tmp" -Force
    # the zip extracts to a folder named 'cmdline-tools'; SDK expects it at 'latest'
    Move-Item "$SdkRoot\cmdline-tools\_tmp\cmdline-tools" "$SdkRoot\cmdline-tools\latest" -Force
    Remove-Item "$SdkRoot\cmdline-tools\_tmp" -Recurse -Force
    Remove-Item $CmdlineZip -Force
}

$env:ANDROID_HOME = $SdkRoot
$env:ANDROID_SDK_ROOT = $SdkRoot
$sdkmanager = "$SdkRoot\cmdline-tools\latest\bin\sdkmanager.bat"

# find a JDK 17 (Android Studio's JBR, or Microsoft OpenJDK from winget)
$jdk = Get-ChildItem 'C:\Program Files\Microsoft\jdk-17*','C:\Program Files\Android\Android Studio\jbr','C:\Program Files\Eclipse Adoptium\jdk-17*' -Directory -ErrorAction SilentlyContinue | Select-Object -First 1
if ($jdk) { $env:JAVA_HOME = $jdk.FullName; Write-Host "JAVA_HOME = $($jdk.FullName)" }
else { Write-Warning "No JDK 17 found yet - re-run this after the winget installs finish." }

Write-Host "Accepting licenses..."
'y' * 20 -split '' | Out-Null
echo y | & $sdkmanager --licenses | Out-Null

Write-Host "Installing packages..."
& $sdkmanager "platform-tools" "platforms;android-35" "build-tools;35.0.0" "emulator" "system-images;android-35;google_apis;x86_64"

$local = "$PSScriptRoot\..\local.properties"
"sdk.dir=$($SdkRoot -replace '\\','\\')" | Out-File -FilePath $local -Encoding ascii -Force
Write-Host "Wrote $local"
Write-Host "Done. Add to your shell profile if you want it permanent:"
Write-Host "  setx ANDROID_HOME $SdkRoot"
