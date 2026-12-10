# MG4Zorst / MG4 Exhaust

A live engine-sound synthesizer for the MG4 head unit, targeting Android 9 / API 28.

The first build uses a procedural AudioTrack engine instead of bundled WAV loops,
so the sound can be tuned around throttle, regen, speed, and load without dealing
with .wav files.

## Compatibility

Support is confirmed for:

- SWI68
- SWI69
- SWI165
- SWI173

Expected to work on all other MG4 models, but compatibility outside the versions
listed above has not yet been confirmed.

## Version 0.1.113

- Larger, bolder engine selector buttons
- Per-engine car volume slider that saves for each engine
- Fixed Futuristic motor being too loud
- Renamed Futuristic B to Futuristic 2

## Version 0.1.111

- Added Diesel I6, Flat 6, Twin Turbo V8 and Futuristic B
- Louder Futuristic A cabin volume
- Futuristic B multi-layer field that responds to throttle
- Engine selector fits without scrolling

## Version 0.1.103

- Doubled Futuristic Motor volume

## Version 0.1.102

- Added boost guage when turbo engine is enabled

## Version 0.1.101

- Added F1 V10
- Added Futuristic Motor
- Reworked the Turbo Flutter sound
- Reworked the Mazda 13b engine

## Version 0.1.100

- Gearbox shift sounds are standard, with no on/off setting. Their character
  follows Eco, Normal and Sports; the existing gearbox ratios and timing are unchanged.
- Cabin mix is fixed at 100%. The slider and stored adjustment have been removed;
  car-mode, manual-test and turbo volume controls remain available.
- Audio route and output-test controls are hidden by default. Tap the app icon
  in the top-left corner ten times to restore them; ten more taps hide them again.
  This choice is remembered. Normal manual testing and log export remain available.
- The private Media-routing investigation is not included in this release.

## Version 0.1.97

- Refreshed main controls, settings, test panels, diagnostics and output selection.
- Full-screen Classic and Digital instruments, designed for 1920 x 720 and 1920 x 768.
- Classic: large speedometer and tachometer, centre gear, throttle and drive mode.
- Digital: RPM and gear band above the large speed readout.
- Dashboard style is remembered independently of the engine.
- Twelve procedural voices, including the new V6 and Turbo 4 Cyl.
- Turbo 4 starts with boost enabled and a 6500 RPM limit; its turbo toggle is saved separately.
- No experimental labels in the engine selector. Existing engine IDs/settings are preserved.

![Classic instruments](docs/screenshots/classic.png)
![Digital instruments](docs/screenshots/digital.png)
![Main controls](docs/screenshots/main.png)

## Engines And Audio

Inline 3, Inline 4 Hot Hatch, Turbo 4 Cyl, Flat 4 Boxer, Inline 6, Diesel I6,
Flat 6, V6, Volvo 2.5 Inline 5, V8 flat-plane, V8 cross-plane, Twin Turbo V8,
V10, V12, Mazda 13B, F1 V10, Futuristic Motor and Futuristic 2.

The procedural renderer and six-speed powertrain live in the `audio/engine` package. The V6 has six evenly spaced firing events and separate
bank exhaust paths. Turbo 4 has its own exhaust profile and uses the existing
progressive boost renderer. These are synthetic profiles, not recordings or
claims of exact reproductions of a particular production engine.

Per-engine lumpy cam, lumpy idle and maximum RPM are retained. Source gain is
0-500%, with a 200% default; cabin mix is fixed at 100%. The gearbox offers Early,
Normal, Sport and Hold to limiter, with an option to follow the car drive mode.

Diagnostics > Output device selects a preferred exposed output independently of
the stream. Requested and actual routing are displayed separately. A missing
device requests system default while retaining its saved preference. Bluetooth
and rear-speaker routing depend on the head unit. App volume does not set global
music/radio volume or fader.

## Updates And Logs

The app checks GitHub releases, displays release notes and downloads the APK to
Downloads for manual installation. Silent installation is not implemented.
Diagnostics can export standard or verbose logs to Downloads.

## Build

Use the Android SDK with platform 28 and a compatible JDK:

```powershell
.\gradlew.bat assembleRelease
.\tools\sign_release.ps1
```

Output: `app/build/outputs/apk/release/MG4Zorst-0.1.113-platform-signed.apk`.
The release uses the existing platform key and v1 signing for the MG head unit.
The APK does not package engine WAV/RAW banks or a native engine-sim core.

## Verification And Provenance

Desktop checks cover original-reference PCM, firing schedules, boost defaults,
headroom, all profiles' idle/rev/lift and source gearbox behaviour.
Android tests cover playback, routing, persistence and dashboard screenshots.
Emulator success is not a guarantee of head-unit sound quality or routing.

See `tools/OUTPUT_ROUTING.txt` for routing tests, and `Todo.txt` for project history.
