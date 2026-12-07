$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$out = Join-Path $root 'build\standard-shift-check'
$bin = 'C:\Program Files\Android\Android Studio1\jbr\bin'
New-Item -ItemType Directory -Force $out | Out-Null
$sources = @(Get-ChildItem "$root\app\src\main\java\com\mg4\zorst\audio\engine\*.java" | ForEach-Object FullName)
$sources += "$root\app\src\main\java\com\mg4\zorst\audio\ShiftSoundVoice.java"
$sources += "$PSScriptRoot\reference\EngineRendererReference.java", "$PSScriptRoot\reference\EnginePowertrainReference.java", "$PSScriptRoot\CheckStandardShifts.java"
& "$bin\javac.exe" -d $out @sources
if ($LASTEXITCODE -ne 0) { throw 'Desktop compile failed' }
& "$bin\java.exe" -cp $out com.mg4.zorst.audio.engine.CheckStandardShifts
if ($LASTEXITCODE -ne 0) { throw 'Desktop regression check failed' }
