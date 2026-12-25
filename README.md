# MG4Zorst / MG4 Exhaust

MG4Zorst generates engine sound in real time on the MG4 head unit (Android 9 / API 28).
The sound follows your accelerator input, road speed, engine load and regenerative
braking. Choose from 18 engines and three dashboard layouts, including dark
and white versions of the Classic dials.

[Download the latest release: v0.2.29](https://github.com/suchhodler-boop/MG4Zorst/releases/latest) | [Release history](https://github.com/suchhodler-boop/MG4Zorst/releases)

**Updating from v0.2.13?** Use **Save APK** and open the file in Downloads,
or use MG4 Install. Do not use **Update now**.

**Updating from an earlier version?** Use MG4 Install or manually download the
signed APK from GitHub in a browser and open it. Install over your existing app.
Do not uninstall first. The new updater takes effect in v0.2.15 and later.

![Main page with engine arrows, Start, Dials and six settings buttons](docs/screenshots/main.png)

Use the arrows to change engines, **Start** or **Stop** to control the sound,
and **Dials** to open the dashboard. With profiles enabled, the name under
the engine tells you which drive profile you're editing.

| Button | What you can change |
| --- | --- |
| Engine | Pick an engine and tap **Tune** for cam, idle, overrun and maximum RPM. |
| Turbo | Choose no boost, a turbo or a supercharger, and adjust the sound. |
| Gearbox | Set transmission sound, gears, shift style and launch audio. |
| Drive profiles | Choose settings and a dashboard for Eco, Normal and Sports. Select **Engine > None** to silence a mode without stopping playback. |
| Stop in Park | In **Sound & startup**, enable **Stop in Park** and leave both auto-start switches off for manual starts. Press Start even while parked. Returning to P stops sound until you press Start again. |
| Sound & startup | Adjust engine, turbo and blow-off volumes and automatic startup. |
| More | Open Test drive, Diagnostics or Updates. |

## Compatibility

Support is confirmed for:

- SWI68
- SWI69
- SWI165
- SWI173

Expected to work on all other MG4 models, but compatibility outside the versions
listed above has not yet been confirmed.

## Engines

![Engine page with all 18 engines in groups, the selected engine and the Tune button](docs/screenshots/engines.png)

Pick an engine from its group, then use **Tune** for cam, idle, overrun and
maximum RPM. **Only** followed by the engine name keeps a choice to that engine.

| Profile group | Engines |
| --- | --- |
| Inline | Inline 3, Inline 4, Turbo 4, Volvo I5, Inline 6, Diesel I6 |
| Flat | Flat 4, Flat 6 |
| V engines | V6, V8 Flat, V8 Cross, TT V8, V10, F1 V10, V12 |
| Rotary | Mazda 13B |
| Electric | Futuristic, Orbit EV |

## Instruments

Select **Dials**, or swipe right on the main page, then tap the dashboard to reveal the controls.
They fade after five seconds. Tap **Back** or swipe left to return to settings.
Your layout and units are saved independently of the engine.

Tap **Speed: Raw** to adjust the displayed speed by up to +5% in 0.5% steps.
This does not affect engine sound or gear shifts. Choose **Use raw speed** to reset.

The battery gauge shows the vehicle's charge, or `--%` when unavailable.
The screenshots show the 1920 x 720 dashboard on the emulator.

**Classic White and Classic Dark**. Hold a finger on the Classic dials to
choose **White** for light faces with red needles or **Dark** for black faces.
To save a different look for each drive mode, open **Drive profiles**, select
a profile and tap **Dashboard**. Choose Classic Dark, Classic White, Digital
or Futuristic from the four previews.

![Classic dashboard with white dials and red needles](docs/screenshots/classic-white.png)
![Classic dashboard with dark dials, battery and boost gauges](docs/screenshots/classic.png)

**Digital and Futuristic**

![Digital dashboard with RPM strip, speed, gear, boost and battery level](docs/screenshots/digital.png)
![Futuristic dashboard with a blue RPM ribbon, animated road, battery, gear, speed, throttle and boost](docs/screenshots/futuristic.png)

## Sound And Startup

Every volume is on this page, from 0 to 100%. **Open dials first** opens the saved dashboard. **Start and stop
sounds** adds an engine-specific start and a short rundown. Both are optional
and independent of the automatic playback settings.

![Sound and startup page with engine, turbo and blow-off volumes and five switches](docs/screenshots/startup.png)

Enable **Sound & startup > Other apps can control sound** to let compatible dashboard
apps control sound and receive playback state. This is off by default and
requires client support. See the [integration guide](INTEGRATION.md) for
the permission, commands, Kotlin example and profile behaviour.

## Audio and controls

The procedural renderer and six-speed powertrain live in the `audio/engine` package. The V6 has six evenly spaced firing events and separate
bank exhaust paths. Turbo 4 has its own exhaust profile and uses the existing
progressive boost renderer. Driving sounds are synthesized through AudioTrack,
not played from loops. The optional starter motor uses two short [CC0 starter clips](STARTER_SOURCES.md).

Race uses three short CC0 recordings for the mechanical shift, not engine loops:
[Big Metal Chain](https://freesound.org/people/qubodup/sounds/199282/) by qubodup,
[Thud2](https://freesound.org/people/BMacZero/sounds/96137/) by BMacZero and
[Box with Metal Latches Hit](https://freesound.org/people/suspensiondigital/sounds/389704/) by suspensiondigital.

Per-engine lumpy cam, lumpy idle and maximum RPM are retained. Engine volume
defaults to 40%; cabin mix is fixed at 100%. Choose Classic, Modern, DSG or Race for the transmission sound. Shift styles include Early,
Normal, Sport and Limiter, with an option to follow the car drive mode.

With a turbo and a stepped gearbox, boost carries through upshifts. Classic
loses the most pressure and DSG retains the most. Lift the pedal to hear
the selected blow-off or flutter sound.

With overrun enabled, a full lift changes how the gearbox coasts. Early holds
briefly before resuming normal shifts. Normal holds the gear for engine braking.
Sport can also downshift as speed falls, with a blip based on Rev matching.
Continuous and Hold to limiter keep their existing shift behaviour.

With Drive Profiles on, changes on the settings pages save to the active profile,
which is named at the top of the page.

More > Diagnostics > Output device selects a preferred exposed output independently of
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

Output: `app/build/outputs/apk/release/MG4Zorst-0.2.29-platform-signed.apk`.
The release uses the existing platform key and v1 signing for the MG head unit.
The APK does not package engine WAV/RAW banks or a native engine-sim core.

## Verification And Provenance

Desktop checks cover original-reference PCM, firing schedules, boost defaults,
headroom, all profiles' idle/rev/lift and source gearbox behaviour.
Android tests cover playback, routing, persistence and dashboard screenshots.
Emulator success is not a guarantee of head-unit sound quality or routing.

See `tools/OUTPUT_ROUTING.txt` for routing tests, and `Todo.txt` for project history.
