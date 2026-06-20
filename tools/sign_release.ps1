$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$apkIn = Join-Path $root "app\build\outputs\apk\release\app-release-unsigned.apk"
$apkOut = Join-Path $root "app\build\outputs\apk\release\MG4Zorst-0.1.12-platform-signed.apk"
$key = Join-Path $PSScriptRoot "platform.pk8"
$cert = Join-Path $PSScriptRoot "platform.x509.pem"
$buildTools = Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\build-tools" -Directory | Sort-Object Name -Descending | Select-Object -First 1
$apksigner = Join-Path $buildTools.FullName "lib\apksigner.jar"

if (!(Test-Path $apkIn)) { throw "APK not found: $apkIn" }
if (!(Test-Path $key)) { throw "Key not found: $key" }
if (!(Test-Path $cert)) { throw "Cert not found: $cert" }
if (!(Test-Path $apksigner)) { throw "apksigner.jar not found: $apksigner" }

java -jar $apksigner sign --key $key --cert $cert --out $apkOut $apkIn
java -jar $apksigner verify --verbose --print-certs $apkOut
Write-Host "Signed APK: $apkOut"
