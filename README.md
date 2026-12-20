# MG4Zorst / MG4 Exhaust

MG4Zorst generates engine sound in real time on the MG4 head unit (Android 9 / API 28).
The sound follows your accelerator input, road speed, engine load and regenerative
braking. Choose from 18 engine profiles and three instrument layouts.

[Download the latest release: v0.2.24](https://github.com/suchhodler-boop/MG4Zorst/releases/latest)

**Updating from v0.2.13?** Use **Save APK** and open the file in Downloads,
or use MG4 Install. Do not use **Update now**.

**Updating from an earlier version?** Use MG4 Install or manually download the
signed APK from GitHub in a browser and open it. Install over your existing app.
Do not uninstall first. The new updater takes effect in v0.2.15 and later.

![Futuristic dashboard with a blue RPM ribbon, animated road, battery, gear, speed, throttle and boost](docs/screenshots/futuristic.png)

## What's new in 0.2.24

All three dashboards now open with the controls hidden so the startup animation
fills the screen. Tap once to reveal Back, layout and speed controls.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.24)

## Version 0.2.21

- Choose Classic, Modern, DSG or Race transmission sounds. Race pairs gear whine with a two-stage mechanical shift.
- Tune gear whine, shift aggression and rev matching. Set a global gearbox or override it for an engine or drive profile.
- Try the Shift Test in the Test menu. Turbo Test now appears only when a turbo is active.
- Fixed the power meter showing positive power during regenerative braking.

Race uses three short CC0 recordings for the mechanical shift, not engine loops:
[Big Metal Chain](https://freesound.org/people/qubodup/sounds/199282/) by qubodup,
[Thud2](https://freesound.org/people/BMacZero/sounds/96137/) by BMacZero and
[Box with Metal Latches Hit](https://freesound.org/people/suspensiondigital/sounds/389704/) by suspensiondigital.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.21)

## Version 0.2.15

Future updates request internal storage explicitly. On Android 9, if the install
session cannot start or be submitted, the app can retry through Android's package manager.
If direct installation cannot start, open Android's installer
where available or save the verified APK to Downloads without downloading it again.
**Diagnostics** now shows the last installation failure even when logging is off.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.15)

## Version 0.2.13

- Fixed a bug where **Auto start drive** could remain checked but stop monitoring after an external update. Monitoring now resumes after updates and when you reopen the app.
- Added support for quick boot. Selecting Drive or Reverse starts the sound, and returning to Park stops it when **Auto start drive** is enabled.
- Pressing **Stop** keeps the current trip quiet without disabling autostart for the next trip.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.13)

## Version 0.2.12

- Fixed Android 9 signature verification for future in-app updates and added clearer error messages.
- Improved the Futuristic road animation and added optional dashboard speed calibration.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.12)

## Version 0.2.11

- Redesigned Classic, Digital and Futuristic instruments with full-screen surrounds and startup animations.
- Added battery charge to all three dashboards. Engines without forced induction show power or regen instead of boost.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.11)

## Version 0.2.10

Enable **Startup > Allow external app control** to let compatible dashboard
apps control sound and receive playback state. This is off by default and
requires client support. See the [integration guide](INTEGRATION.md) for
the permission, commands, Kotlin example and profile behaviour.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.10)

## Version 0.2.9

- Reduced supercharger static at idle and during gentle take-off on Hellcat, Classic Roots and Street Blower.
- Fixed a volume dip when lifting off the accelerator while driving with overrun enabled. Parked revving is unchanged.
- Added a separate BOV volume slider under Forced Induction > Turbo. Standard BOV, Flutter, Surge and Snap now default to 200%, adjustable from 0% to 300% without changing boost volume.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.9)

## Version 0.2.8

- Added optional Drive Profiles for ECO/Snow, Normal/Custom and Sports. Save an engine, induction sound, gearbox, overrun, dashboard and volume for each. Turning profiles off restores your usual setup.
- Added procedural lift-off sounds: Off, Subtle, Sport and Aggressive.
- Forced Induction and Overrun now have global defaults and per-engine overrides. Active drive profiles take priority.
- Choose continuous drive or a 4-, 5- or 6-speed gearbox independently of shift style.
- Added a new MG4 exhaust icon and in-app installation for future updates. Android may ask for confirmation. Save APK is still available for manual installation.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.8)

## Version 0.2.4

Enable **Startup > Open dials when app opens** to go straight to your saved
dashboard, even when MG4Zorst is already running in the background. Your
existing preference carries over. Audio autostart stays in the background.

[Release notes](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.4)

## What's new in 0.2.3

Choose **NA**, **Turbo** or **Supercharger** directly in Engine Configuration.
The spanner opens tuning for the selected engine. Pick from four turbo blowoff
sounds or three supercharger styles, with simulated boost on all three dashboards.
Each engine remembers its own settings.

[Full changelog since 0.2.1](https://github.com/suchhodler-boop/MG4Zorst/releases/tag/v0.2.3)

## Compatibility

Support is confirmed for:

- SWI68
- SWI69
- SWI165
- SWI173

Expected to work on all other MG4 models, but compatibility outside the versions
listed above has not yet been confirmed.

## Engines

![Engine configuration with all 18 profiles and the per-engine sound controls](docs/screenshots/engines.png)

| Profile group | Engines |
| --- | --- |
| Inline | Inline 3, I4 Hot Hatch, Turbo 4, Volvo I5, Inline 6, Diesel I6 |
| Flat | Flat 4, Flat 6 |
| V engines | V6, V8 Flat, V8 Cross, TT V8, V10, F1 V10, V12 |
| Rotary | Mazda 13B |
| Electric | Futuristic, Orbit EV |

## Instruments

Select **Open instruments**, then tap the dashboard to reveal the controls.
They fade after five seconds. Tap **Back** or swipe left to return to settings.
Your layout and units are saved independently of the engine.

Tap **Speed: Raw** to adjust the displayed speed by up to +5% in 0.5% steps.
This does not affect engine sound or gear shifts. Choose **Use raw speed** to reset.

The battery gauge shows the vehicle's charge, or `--%` when unavailable.
The screenshots use simulated driving data at 1920 x 720. The Futuristic
dashboard is shown at the top of this page.

![Classic dashboard with speedometer, tachometer, battery and boost gauges](docs/screenshots/classic.png)
![Digital dashboard with RPM strip, speed, gear, boost and battery level](docs/screenshots/digital.png)

## Startup

**Open dials when app opens** opens the saved dashboard. **Startup & shutdown
sounds** adds an engine-specific start and a short rundown. Both are optional
and independent of the automatic playback settings.

![Startup and volume settings with both new options enabled](docs/screenshots/startup.png)

<details>
<summary>Earlier releases</summary>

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

- Added boost gauge when turbo engine is enabled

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

</details>

## Audio and controls

![Main controls](docs/screenshots/main.png)

The procedural renderer and six-speed powertrain live in the `audio/engine` package. The V6 has six evenly spaced firing events and separate
bank exhaust paths. Turbo 4 has its own exhaust profile and uses the existing
progressive boost renderer. Driving sounds are synthesized through AudioTrack,
not played from loops. Only the optional starter motor uses recorded audio:
two short [CC0 starter clips](STARTER_SOURCES.md).

Per-engine lumpy cam, lumpy idle and maximum RPM are retained. Source gain is
0-500%, with a 200% default; cabin mix is fixed at 100%. The gearbox offers Early,
Normal, Sport and Hold to limiter, with an option to follow the car drive mode.

Diagnostics > Output device selects a preferred exposed output independently of
the stream. Requested and actual routing are displayed separately. A missing
device requests system default while retaining its saved preference. Bluetooth
and rear-speaker routing depend on the head unit. App volume does not set global
music/radio volume or fader.

## Updates And Logs

The app checks GitHub releases and shows the changelog. **Update now** verifies
the APK and sends it to Android's installer. **Save APK** keeps a copy in
Downloads for manual installation.
Diagnostics can export standard or verbose logs to Downloads.

## Build

Use the Android SDK with platform 28 and a compatible JDK:

```powershell
.\gradlew.bat assembleRelease
.\tools\sign_release.ps1
```

Output: `app/build/outputs/apk/release/MG4Zorst-0.2.24-platform-signed.apk`.
The release uses the existing platform key and v1 signing for the MG head unit.
The APK does not package engine WAV/RAW banks or a native engine-sim core.

## Verification And Provenance

Desktop checks cover original-reference PCM, firing schedules, boost defaults,
headroom, all profiles' idle/rev/lift and source gearbox behaviour.
Android tests cover playback, routing, persistence and dashboard screenshots.
Emulator success is not a guarantee of head-unit sound quality or routing.

See `tools/OUTPUT_ROUTING.txt` for routing tests, and `Todo.txt` for project history.
