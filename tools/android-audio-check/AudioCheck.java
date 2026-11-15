package com.mg4.zorst.audiocheck;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.SignalState;
import com.mg4.zorst.service.ZorstService;

/** Runs inside the emulator-only package; never ships in the car APK. */
public final class AudioCheck extends Instrumentation {
    private boolean routingOnly;
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        routingOnly = arguments != null && "true".equals(arguments.getString("routing"));
        start();
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        Context context = getTargetContext();
        try {
            context = startActivitySync(new Intent().setClassName(context, "com.mg4.zorst.ui.MainActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)).getApplicationContext();
            EngineConfig.load(context);
            EngineConfig.setGears(6);
            EngineConfig.setLogging(true, true);
            EngineConfig.setTurboEnabled(true);
            EngineConfig.setTurboFlutter(true);
            EngineConfig.setTurboVolume(60);
            EngineConfig.save(context);
            if (routingOnly) {
                checkRouting(context);
                result.putString("stream", "PASS: output enumeration, live preference, unavailable fallback, default restore and restart\n");
                finish(-1, result);
                return;
            }
            for (int engine = 0; engine < EngineConfig.ENGINE_COUNT; engine++) {
                EngineConfig.setEngineLayout(engine);
                EngineConfig.save(context);
                signal(context, 0, engine == 0);
                Thread.sleep(engine == 0 ? 1500 : 700);
                float idle = SignalState.getAudioRpm();
                require(idle > 650 && idle < 850, "idle=" + idle + " engine=" + engine);
                signal(context, 1, false);
                Thread.sleep(800);
                require(SignalState.getAudioRpm() > 5000, "Pedal failed engine=" + engine);
                signal(context, 0, false);
                // Source limiter phase + pedal filtering can put final idle just past 2 seconds.
                long deadline = android.os.SystemClock.elapsedRealtime() + 3000;
                Thread.sleep(300);
                while (SignalState.getAudioRpm() >= 900 && android.os.SystemClock.elapsedRealtime() < deadline) Thread.sleep(50);
                require(SignalState.getAudioRpm() < 900, "Park rev stuck engine=" + engine + " rpm=" + SignalState.getAudioRpm());
                EngineConfig.setEngineType(false, true, true);
                EngineConfig.save(context);
                Thread.sleep(500);
                require(SignalState.getAudioRpm() > 650 && SignalState.getAudioRpm() < 900, "Lumpy idle stalled engine=" + engine);
                EngineConfig.setEngineType(true, false, false);
                EngineConfig.save(context);
                Bundle progress = new Bundle();
                progress.putString("stream", "PASS Android playback " + EngineConfig.engineProfileName(engine) + " idle/rev/lift\n");
                sendStatus(0, progress);
            }
            context.startService(new Intent(context, ZorstService.class).setAction(ZorstService.ACTION_STOP));
            Thread.sleep(500);
            java.io.File log = new java.io.File(context.getFilesDir(), "diagnostics/MG4Zorst-diagnostic-log.txt");
            String events = new String(java.nio.file.Files.readAllBytes(log.toPath()), java.nio.charset.StandardCharsets.UTF_8);
            require(events.contains("usage=13"), "Not on Assistance usage");
            require(events.contains("underruns="), "Missing transport diagnostics");
            java.util.regex.Matcher counts = java.util.regex.Pattern.compile("underruns=(\\d+)").matcher(events);
            int maximumUnderruns = 0;
            while (counts.find()) maximumUnderruns = Math.max(maximumUnderruns, Integer.parseInt(counts.group(1)));
            result.putString("stream", "PASS: all " + EngineConfig.ENGINE_COUNT + " profiles idle/rev/lift/lumpy; source Assistance routing; max recorded underruns=" + maximumUnderruns + "\n");
            finish(-1, result);
        } catch (Throwable error) {
            result.putString("stream", "FAIL: " + error);
            finish(0, result);
        } finally {
            context.startService(new Intent(context, ZorstService.class).setAction(ZorstService.ACTION_STOP));
        }
    }
    private void signal(Context context, float throttle, boolean first) {
        context.startService(new Intent(context, ZorstService.class)
                .setAction(first ? ZorstService.ACTION_START : ZorstService.ACTION_SIGNAL)
                .putExtra(ZorstService.EXTRA_MANUAL, true).putExtra(ZorstService.EXTRA_READY, true)
                .putExtra(ZorstService.EXTRA_THROTTLE, throttle).putExtra(ZorstService.EXTRA_REGEN, 0f)
                .putExtra(ZorstService.EXTRA_SPEED, 0f).putExtra(ZorstService.EXTRA_MASTER, 2f));
    }
    private void checkRouting(Context context) throws Exception {
        android.media.AudioDeviceInfo[] outputs = com.mg4.zorst.audio.AudioOutputDevices.outputs(context);
        require(outputs.length > 0, "No emulator outputs");
        com.mg4.zorst.audio.AudioOutputDevices.select(context, null);
        signal(context, 0, true);
        Thread.sleep(1800);
        require(SignalState.getAudioOutputStatus().contains("Actual:")
                && !SignalState.getAudioOutputStatus().contains("Pending playback"), "No actual route: " + SignalState.getAudioOutputStatus());
        com.mg4.zorst.audio.AudioOutputDevices.select(context, outputs[0]);
        Thread.sleep(1200);
        require(!SignalState.getAudioOutputStatus().contains("Requested: System default"), "Selection not observed");
        com.mg4.zorst.audio.AudioOutputDevices.preferences(context).edit()
                .putInt("type", android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
                .putString("address", "missing-test-address").putString("name", "Unavailable test speaker")
                .putLong("request", System.nanoTime()).commit();
        Thread.sleep(1200);
        require(SignalState.getAudioOutputStatus().contains("Unavailable or ambiguous"), "Missing fallback: " + SignalState.getAudioOutputStatus());
        com.mg4.zorst.audio.AudioOutputDevices.select(context, null);
        Thread.sleep(1200);
        require(SignalState.getAudioOutputStatus().contains("Requested: System default"), "Default not restored");
        context.startService(new Intent(context, ZorstService.class).setAction(ZorstService.ACTION_STOP));
        Thread.sleep(500);
        signal(context, 0, true);
        Thread.sleep(1500);
        require(SignalState.getAudioOutputStatus().contains("Actual:")
                && !SignalState.getAudioOutputStatus().contains("error"), "Restart routing failed");
    }
    private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
