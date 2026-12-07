package com.mg4.zorst.audiocheck;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.SignalState;
import com.mg4.zorst.audio.ZorstSynthEngine;

/** Release-only controls and persisted-setting migration; no head-unit routing claims. */
public final class ReleaseSettingsCheck extends Instrumentation {
    private Activity activity;
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            getTargetContext().getSharedPreferences("developer_tools", 0).edit().clear().commit();
            getTargetContext().getSharedPreferences("mg4zorst", 0).edit()
                    .putInt("synth_cabin", 0).putInt("soundsim_cabin", 12).commit();
            getTargetContext().getSharedPreferences("audio_trial", 0).edit().putBoolean("shift_sounds", false).commit();
            launch();
            EngineConfig.load(activity);
            EngineConfig.save(activity);
            require(!activity.getSharedPreferences("mg4zorst", 0).contains("synth_cabin")
                    && !activity.getSharedPreferences("mg4zorst", 0).contains("soundsim_cabin"), "Cabin keys not retired");
            for (java.lang.reflect.Method method : EngineConfig.class.getDeclaredMethods())
                require(!method.getName().equals("setCabinPercent"), "Cabin still adjustable");
            capture("main");
            inspect("showStartupDialog", new String[]{"Car mode volume", "Turbo volume"}, new String[]{"Cabin", "Cabin mix"}, "startup");
            inspect("showGearboxDialog", new String[]{"Normal"}, new String[]{"Gearbox shift sounds"}, "gearbox");
            inspect("showTestDialog", new String[]{"Run Test", "Throttle", "Speed"}, new String[]{"Audio route test"}, "test-hidden");
            inspect("showDiagnosticsDialog", new String[]{"Export Log"}, new String[]{"Audio Route Test"}, "diagnostics-hidden");
            inspect("showAudioOutputDialog", new String[]{"Bluetooth settings"}, new String[]{"Stream test", "Test output"}, "output-hidden");
            tap(9);
            require(!enabled(), "Unlocked before ten taps");
            Thread.sleep(3100);
            tap(1);
            require(!enabled(), "Stale tap sequence accepted");
            tap(9);
            require(enabled(), "Ten taps did not unlock");
            runOnMainSync(() -> activity.finish());
            launch();
            require(enabled(), "Unlock not persisted across activity restart");
            inspect("showTestDialog", new String[]{"Audio route test"}, new String[]{}, "test-unlocked");
            inspect("showDiagnosticsDialog", new String[]{"Audio Route Test"}, new String[]{}, "diagnostics-unlocked");
            inspect("showAudioOutputDialog", new String[]{"Stream test", "Test output"}, new String[]{}, "output-unlocked");
            tap(10);
            require(!enabled(), "Ten taps did not hide again");
            inspect("showTestDialog", new String[]{"Run Test"}, new String[]{"Audio route test"}, "test-relocked");
            checkStandardShifts();
            result.putString("stream", "PASS release controls: fixed cabin migration, no shift toggle, standard shifts despite old off preference, 9/10 taps, timeout, persistence and re-hide\n");
            finish(-1, result);
        } catch (Throwable error) {
            result.putString("stream", "FAIL: " + error);
            finish(0, result);
        }
    }

    private void checkStandardShifts() {
        for (int style : new int[]{EngineConfig.SHIFT_STYLE_ECO, EngineConfig.SHIFT_STYLE_NORMAL, EngineConfig.SHIFT_STYLE_SPORTS}) {
            EngineConfig.setShiftStyle(style);
            EngineConfig.setFollowDriveMode(false);
            SignalState.setMasterVolume(2);
            ZorstSynthEngine engine = new ZorstSynthEngine(44100);
            short[] samples = new short[512];
            for (int block = 0; block < 5500; block++) {
                double time = block * 256.0 / 44100;
                SignalState.setSignal(.7f, 0, (float) Math.min(150, time * 5), true, 4, 3, .5f);
                engine.render(samples, 256);
            }
            java.util.regex.Matcher count = java.util.regex.Pattern.compile("shift sounds=(\\d+)").matcher(SignalState.getAudioDebugStatus());
            require(count.find() && Integer.parseInt(count.group(1)) >= 3, "No standard shifts style=" + style + " " + SignalState.getAudioDebugStatus());
        }
    }

    private void launch() throws Exception {
        activity = startActivitySync(new Intent().setClassName(getTargetContext(), "com.mg4.zorst.ui.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(500);
    }
    private boolean enabled() { return activity.getSharedPreferences("developer_tools", 0).getBoolean("audio_diagnostics", false); }
    private void tap(int count) {
        runOnMainSync(() -> {
            View icon = findIcon(activity.getWindow().getDecorView());
            require(icon != null, "Missing app icon");
            for (int n = 0; n < count; n++) icon.performClick();
        });
    }
    private View findIcon(View v) {
        if ("MG4Zorst icon".contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription())) return v;
        if (v instanceof ViewGroup) for (int n = 0; n < ((ViewGroup) v).getChildCount(); n++) {
            View match = findIcon(((ViewGroup) v).getChildAt(n));
            if (match != null) return match;
        }
        return null;
    }
    private void inspect(String method, String[] present, String[] absent, String name) throws Exception {
        runOnMainSync(() -> {
            try {
                java.lang.reflect.Method open = activity.getClass().getDeclaredMethod(method);
                open.setAccessible(true); open.invoke(activity);
            } catch (Exception error) { throw new RuntimeException(error); }
        });
        Thread.sleep(400);
        AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
        require(root != null, "No active window " + method);
        for (String text : present) require(!root.findAccessibilityNodeInfosByText(text).isEmpty(), "Missing " + text);
        for (String text : absent) require(root.findAccessibilityNodeInfosByText(text).isEmpty(), "Unexpected " + text);
        root.recycle();
        capture(name);
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        Thread.sleep(150);
    }
    private void capture(String name) throws Exception {
        Bitmap image = getUiAutomation().takeScreenshot();
        require(image != null && image.getWidth() == 1920, "Wrong screenshot dimensions");
        java.io.File file = new java.io.File(activity.getExternalFilesDir(null), "release-" + name + "-" + image.getHeight() + ".png");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(file)) { image.compress(Bitmap.CompressFormat.PNG, 100, out); }
        image.recycle();
    }
    private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
