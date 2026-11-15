$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$java = 'C:\Program Files\Android\Android Studio1\jbr\bin\java.exe'
$tool = 'E:\Work\MG4\apktool\apktool_3.0.1.jar'
$work = Join-Path $root 'build\emulator-port'
$gradle = Get-Content "$root\app\build.gradle" -Raw
if ($gradle -notmatch 'versionName\s+"([^"]+)"') { throw 'Cannot determine version' }
$inputApk = Join-Path $root "app\build\outputs\apk\release\MG4Zorst-$($Matches[1])-platform-signed.apk"
& $java -jar $tool d -s -f -o $work $inputApk
if ($LASTEXITCODE -ne 0) { throw 'Decode failed' }
[xml]$manifest = Get-Content "$work\AndroidManifest.xml" -Raw
$manifest.manifest.RemoveAttribute('sharedUserId', 'http://schemas.android.com/apk/res/android')
$manifest.Save("$work\AndroidManifest.xml")
& $java -jar $tool b $work -o "$work\emulator-unsigned.apk"
if ($LASTEXITCODE -ne 0) { throw 'Test package build failed' }
& $java -jar 'C:\Users\Frasertag\AppData\Local\Android\Sdk\build-tools\36.0.0\lib\apksigner.jar' sign --key "$PSScriptRoot\platform.pk8" --cert "$PSScriptRoot\platform.x509.pem" --out "$work\emulator.apk" "$work\emulator-unsigned.apk"
if ($LASTEXITCODE -ne 0) { throw 'Test signing failed' }
Write-Host 'TEST ONLY: removes system shared UID incompatible with emulator platform key; production APK untouched.'
