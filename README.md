# MG4Zorst

MG4Zorst is a clean-room MG4 sound synthesizer app. The first build uses a
procedural `AudioTrack` engine instead of bundled WAV loops, so the sound can be
tuned around throttle, regen, speed, and load without dealing with .wav files.

## Current Slice

- Android Java app with a foreground audio service.
- Procedural synth engine: configurable engine layouts, filtered noise, exhaust
  pulse, lumpy idle/cam modes, selectable turbo boost layer, sub body, and
  output limiting.
- Manual/test controls for throttle, speed, turbo test, gears, audio route, and
  master volume.
- Update checker downloads newer GitHub release APKs to the Downloads folder
  for manual installation.
- Split tuning menus for engine configuration, gearbox, and turbo settings.
- Engine tuning is remembered per engine layout, including pitch, firing speed,
  rumble, exhaust tone, pulse sharpness, idle lope, rasp, gain, and limiter.
- Gearbox supports no gears, 4 speed, 5 speed, and 6 speed modes.
- Platform-key signing helper for MG4 installation.

## Current Status

Turbo mode is currently very rough and is the main sound item being worked on.
The engine synthesis and control flow are usable for testing, but the turbo
boost sound does not yet sound realistic.

## Build

```powershell
.\gradlew.bat assembleRelease
.\tools\sign_release.ps1
```

Signed APK output:

```text
app\build\outputs\apk\release\MG4Zorst-0.1.22-platform-signed.apk
```

The included platform signing keys are generic Android platform keys used for
MG4 installation testing.
