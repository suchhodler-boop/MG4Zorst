# MG4Zorst

MG4Zorst is a clean-room MG4 sound synthesizer app. The first build uses a
procedural `AudioTrack` engine instead of bundled WAV loops, so the sound can be
tuned around throttle, regen, speed, and load without dealing with .wav files.

## Current Slice

- Android Java app with a foreground audio service.
- Procedural synth engine: configurable engine layouts, filtered noise, exhaust
  pulse, lumpy idle/cam modes, turbo boost layer, sub body, and output limiting.
- Manual/test controls for throttle, speed, turbo test, gears, audio route, and
  master volume.
- Configuration controls for engine layout, smooth/lumpy modes, turbo, pitch,
  firing speed, gears, and shift speeds.
- Platform-key signing helper for MG4 installation.

## Build

```powershell
.\gradlew.bat assembleRelease
.\tools\sign_release.ps1
```

Signed APK output:

```text
app\build\outputs\apk\release\MG4Zorst-0.1.12-platform-signed.apk
```

The included platform signing keys are generic Android platform keys used for
MG4 installation testing.
