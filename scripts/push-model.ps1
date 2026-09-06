# Side-load a MediaPipe .task model onto a connected device/emulator for Slate.
#   ./scripts/push-model.ps1  path\to\gemma3-1b-it-int4.task
#
# Get a model from https://huggingface.co/litert-community (e.g. Gemma3-1B-IT
# ".task" for LiteRT/MediaPipe) or Kaggle. int4, ~550 MB - 1 GB.

param(
    [Parameter(Mandatory = $true)] [string] $ModelPath
)
$ErrorActionPreference = 'Stop'

if (-not (Test-Path $ModelPath)) { throw "Not found: $ModelPath" }

$adb = (Get-Command adb -ErrorAction SilentlyContinue)?.Source
if (-not $adb) { $adb = "E:\Android\Sdk\platform-tools\adb.exe" }
if (-not (Test-Path $adb)) { throw "adb not found - run setup-android-sdk.ps1 first" }

$pkg = 'com.slate.app'
$name = 'gemma3-1b-it-int4.task'

Write-Host "Pushing to /data/local/tmp/ ..."
& $adb push $ModelPath "/data/local/tmp/$name"

Write-Host "Copying into app files/models/ ..."
& $adb shell "run-as $pkg mkdir -p files/models"
& $adb shell "run-as $pkg cp /data/local/tmp/$name files/models/$name"
& $adb shell "run-as $pkg ls -l files/models/"
Write-Host "Done. Relaunch Slate - the header should say 'On-device model ready'."
