# MG4Zorst external control (API 1)

Available from **v0.2.10**. This is the MG4Zorst side of
[issue #1](https://github.com/suchhodler-boop/MG4Zorst/issues/1). The dashboard
app supplies its own button and picker; installing MG4Zorst does not add a
button to MG4Dash. No activity launch or service binding is needed.

## Setup

1. Install MG4Zorst, open it once, then enable **Startup > Allow external app control**.
   This switch is off by default, independent of Drive Profiles. A remote app
   cannot enable it.
2. Declare this permission in the client manifest, outside the application:

```xml
<uses-permission android:name="com.mg4.zorst.permission.CONTROL" />
```

3. The client must have the permission granted by Android. Use a signing
   certificate compatible with MG4Zorst's signature permission. A regular debug
   build signed with an unrelated key will not work. Test the installed package
   on the target firmware; no specific MG4Dash release has been verified here.

The permission is not an MG4Dash-only allowlist. The platform signing material
is shared, so it is **not** proof of the identity of a particular developer.
Only enable this on a head unit where you trust the installed apps. Commands
affect simulated sound, not physical vehicle controls. The service remains
private; no remote route for telemetry injection, updates or installation exists.

## Android client example

Use explicit broadcasts to `com.mg4.zorst/.service.ControlReceiver`. Commands and
state events share the prefix `com.mg4.zorst.action.`. Use a runtime receiver
for state, register it before requesting a snapshot, and unregister when the
dashboard leaves the foreground. This Kotlin example targets Android 9 (API 28).

```kotlin
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

class ZorstControl(private val context: Context, private val onState: (Intent) -> Unit) {
    private val prefix = "com.mg4.zorst.action."
    private val permission = "com.mg4.zorst.permission.CONTROL"
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == prefix + "STATE" && intent.getIntExtra("api", 0) == 1)
                onState(intent)
        }
    }

    fun startListening() {
        context.registerReceiver(receiver, IntentFilter(prefix + "STATE"), permission, null)
        send("GET_STATE")
    }

    fun stopListening() = context.unregisterReceiver(receiver)

    fun send(command: String, extras: Intent.() -> Unit = {}) {
        val message = Intent(prefix + command)
        message.component = ComponentName("com.mg4.zorst", "com.mg4.zorst.service.ControlReceiver")
        extras.invoke(message)
        context.sendBroadcast(message)
    }
}
```

Suggested wiring in the client:

```kotlin
// Short tap; don't optimistically flip the icon. Wait for STATE.
control.send("TOGGLE")

// Long press opens your picker. Send only the choice the user changed.
control.send("SET_ENGINE") { putExtra("engine", "v6") }
// Wait for the engine change in STATE before setting its induction.
control.send("SET_INDUCTION") { putExtra("induction", 1); putExtra("style", 2) }
control.send("SET_OVERRUN") { putExtra("overrun", 2) }
control.send("SET_VOLUME") { putExtra("volume", 40) }
control.send("SET_PROFILES") { putExtra("profiles", true) }
```

## Commands

Use case-sensitive strings, Kotlin Int and Boolean extras, not numeric strings.
No extras are needed for playback or state requests.

| Suffix | Extras and behaviour |
| --- | --- |
| START | Start in car mode, or keep playing. No dashboard launch. |
| STOP | Stop playback, including the configured shutdown fade. |
| TOGGLE | Start if stopped or fading out; otherwise stop. Never retry blindly. |
| GET_STATE | Ask for a fresh STATE even if nothing changed. Does not start audio. |
| SET_ENGINE | String `engine` from the table below. |
| SET_INDUCTION | Int `induction`: -1 inherit global, 0 NA, 1 Turbo, 2 Supercharger. Optional Int `style` only for 1 or 2. |
| SET_OVERRUN | Int `overrun`: -1 inherit global, 0 Off, 1 Subtle, 2 Sport, 3 Aggressive. |
| SET_VOLUME | Int `volume` 0..100, the percentage of the car-mode slider's full range. 40 means 200 on the 0..500 scale. Not Android media volume or manual test volume. |
| SET_PROFILES | Boolean `profiles`. Changes whether saved drive profiles are applied; does not change the car's drive mode. |

Turbo styles: 0 Standard BOV, 1 Flutter, 2 Surge, 3 Snap.
Supercharger styles: 0 Hellcat, 1 Classic Roots, 2 Street Blower.
Omit style to keep the saved style. A different supercharger style selected
outside profiles resets its pulley to that style's default, like the app.

| Engine | ID | Engine | ID |
| --- | --- | --- | --- |
| Inline 3 | r3 | I4 Hot Hatch | r4 |
| Flat 4 | boxer | Inline 6 | r6 |
| V8 Flat | v8flat | V8 Cross | v8 |
| V10 | v10 | V12 | v12 |
| Mazda 13B | 13b | Volvo I5 | volvo5 |
| V6 | v6 | Turbo 4 | r4t |
| F1 V10 | f1v10 | Futuristic | futuristic |
| Diesel I6 | dieseli6 | Flat 6 | flat6 |
| TT V8 | v8tt | Orbit EV | futuristicb |

Disable induction and overrun controls for `f1v10`, `futuristic` and
`futuristicb`. `r4t` and `v8tt` are always turbocharged: only induction 1 is
accepted, with any turbo style. Unsupported selections and out-of-range values are rejected.
With profiles on, changes persist to the active profile (including its engine);
-1 inheritance is not available. With profiles off, edits use the base engine
and its overrides. No command overwrites global induction or overrun defaults.
While stopped the active profile can reflect the last known car mode or
the preview selection rather than live telemetry.

## STATE

`com.mg4.zorst.action.STATE` is a non-sticky broadcast to registered receivers
holding CONTROL. It is sent for GET_STATE, accepted setting changes and changes
in observed playback/configuration. It is shared, not a one-to-one reply.
Use the permission on the client receiver as shown above, too.

| Extra | Type | Meaning |
| --- | --- | --- |
| api | Int | 1 |
| enabled | Boolean | False on opt-out. In that event only api and enabled are sent. |
| running, stopping, test | Boolean each | Player running, shutdown fade in progress, manual test playback. Running does not guarantee audible output. |
| engine, name | String each | Stable engine ID and display label. |
| induction, style, overrun, volume | Int each | Effective values as above, not inheritance flags. Style is -1 for NA. |
| profiles, profile | Boolean, Int | Profiles enabled; -1 disabled, 0 ECO/Snow, 1 Normal/Custom, 2 Sports. |

Show **Stopping** before checking running. If disabled, absent, force-stopped
or denied, a request may return no event. Time out to **Unavailable**, not
**Stopped**. Re-request state after reconnect or resume. An ordered broadcast
can use RESULT_CANCELED as initial result: RESULT_OK means accepted, not
that the player successfully opened an audio device. Invalid commands do
not change settings. Debounce volume changes; send on slider release.

## Playback policy

- With startup sounds enabled, stationary starts use the existing start
  sequence when the pedal is released. Rolling starts above 1.5 km/h use a
  short engagement sound instead, based on speed available at first ready audio.
- With Auto start drive, remote STOP suppresses restart until Park followed by
  a ready driving gear. Remote START in Park can hold playback until gear
  engagement; the next Park then stops it normally.
- With Auto start on alone, suppression clears when READY goes false.
  Screen-off, explicit start and service recreation reset session overrides.
  Neither STOP nor TOGGLE changes saved autostart settings.
- A normal shutdown can take about 820 ms. Allow for audio startup and
  telemetry delays. Resynchronise with GET_STATE instead of repeating TOGGLE.

## Validation on a head unit

While parked, confirm that the client times out with control disabled, then
enable it and request state. Check start, stop, repeated toggles and the
shutdown fade. Set a V6 and Turbo/Surge, change volume and verify the saved
profile after reopening. Disable profiles and verify the base settings return.
Check manual stop across a new drive cycle, screen sleep and READY transitions.

Standalone session-policy regression test from the repository root:

```powershell
javac -d build/control-test app/src/main/java/com/mg4/zorst/service/PlaybackOverride.java tools/external-control/PlaybackOverrideCheck.java
java -ea -cp build/control-test com.mg4.zorst.service.PlaybackOverrideCheck
```
