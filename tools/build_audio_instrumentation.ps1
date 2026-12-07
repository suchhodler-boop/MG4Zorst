$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$out = Join-Path $root 'build\audio-instrumentation'
$sdk = 'C:\Users\Frasertag\AppData\Local\Android\Sdk'
$bin = 'C:\Program Files\Android\Android Studio1\jbr\bin'
$tools = Join-Path $sdk 'build-tools\36.0.0'
$android = Join-Path $sdk 'platforms\android-28\android.jar'
$appClasses = Join-Path $root 'app\build\intermediates\javac\release\compileReleaseJavaWithJavac\classes'
New-Item -ItemType Directory -Force "$out\classes", "$out\dex" | Out-Null
function Verify([string]$name) { if ($LASTEXITCODE -ne 0) { throw "$name failed" } }
& "$bin\javac.exe" -source 8 -target 8 -cp "$android;$appClasses" -d "$out\classes" "$PSScriptRoot\android-audio-check\AudioCheck.java" "$PSScriptRoot\android-audio-check\DashboardCheck.java" "$PSScriptRoot\android-audio-check\ReleaseSettingsCheck.java"
Verify 'Compile'
& "$bin\jar.exe" cf "$out\classes.jar" -C "$out\classes" .
Verify 'Jar'
& "$bin\java.exe" -cp "$tools\lib\d8.jar" com.android.tools.r8.D8 --min-api 28 --lib $android --classpath $appClasses --output "$out\dex" "$out\classes.jar"
Verify 'Dex'
& "$tools\aapt2.exe" link -I $android --manifest "$PSScriptRoot\android-audio-check\AndroidManifest.xml" -o "$out\unsigned.apk"
Verify 'Link'
& "$bin\jar.exe" uf "$out\unsigned.apk" -C "$out\dex" classes.dex
Verify 'Dex packaging'
& "$bin\java.exe" -jar "$tools\lib\apksigner.jar" sign --key "$PSScriptRoot\platform.pk8" --cert "$PSScriptRoot\platform.x509.pem" --out "$out\test.apk" "$out\unsigned.apk"
Verify 'Sign'
