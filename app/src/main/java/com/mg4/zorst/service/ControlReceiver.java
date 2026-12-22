package com.mg4.zorst.service;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.EngineConfig.Snapshot;

/** Signature permission is enforced by the manifest. Only validated settings cross this boundary. */
public final class ControlReceiver extends BroadcastReceiver {
    private static final String PERMISSION = "com.mg4.zorst.permission.CONTROL";
    private static final String PREFIX = "com.mg4.zorst.action.";
    static final String TOGGLE = PREFIX + "TOGGLE";
    private static final String STATE = PREFIX + "STATE";
    private static int[] last;

    public static boolean enabled(Context context) {
        return context.getSharedPreferences("external_control", 0).getBoolean("enabled", false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        context.getSharedPreferences("external_control", 0).edit().putBoolean("enabled", enabled).apply();
        last = null;
        if (enabled) publish(context, EngineConfig.snapshot(), true);
        else send(context, new Bundle());
    }

    private static void send(Context context, Bundle state) {
        state.putInt("api", 1);
        state.putBoolean("enabled", enabled(context));
        context.sendBroadcast(new Intent(STATE).addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                .putExtras(state), PERMISSION);
    }

    // Called from the service and activity on the main thread. Never send telemetry.
    public static void publish(Context context, Snapshot s, boolean force) {
        if (!enabled(context)) return;
        int style = s.inductionMode == EngineConfig.TURBO ? s.blowoffStyle :
                s.inductionMode == EngineConfig.SUPERCHARGER ? s.blowerStyle : -1;
        int volume = Math.round(s.carVolume * 20);
        boolean running = ZorstService.playing();
        boolean stopping = ZorstService.fading();
        boolean test = ZorstService.testing();
        int flags = (running ? 1 : 0) | (stopping ? 2 : 0) | (test ? 4 : 0);
        int[] values = {flags, s.engineLayout, s.inductionMode, style, s.overrunStyle, volume, s.profileIndex};
        if (!force && java.util.Arrays.equals(values, last)) return;
        last = values;
        Bundle b = new Bundle();
        b.putBoolean("running", running);
        b.putBoolean("stopping", stopping);
        b.putBoolean("test", test);
        b.putString("engine", EngineConfig.engineProfileName(s.engineLayout));
        b.putString("name", EngineConfig.engineName(s.engineLayout));
        b.putInt("induction", s.inductionMode);
        b.putInt("style", style);
        b.putInt("overrun", s.overrunStyle);
        b.putInt("volume", volume);
        b.putInt("profile", s.profileIndex);
        b.putBoolean("profiles", s.profileIndex >= 0);
        send(context, b);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (isOrderedBroadcast()) setResultCode(Activity.RESULT_CANCELED);
        String action = intent.getAction();
        if (!enabled(context) || action == null) return;
        switch (action) {
            case ZorstService.ACTION_START:
            case ZorstService.ACTION_STOP:
            case TOGGLE:
                // Never forward client extras, URI grants, manual telemetry or service actions.
                context.startForegroundService(new Intent(context, ZorstService.class)
                        .setAction(action).putExtra(ZorstService.EXTERNAL, true));
                break;
            case PREFIX + "GET_STATE":
                EngineConfig.load(context);
                publish(context, EngineConfig.snapshot(), true);
                break;
            default:
                EngineConfig.load(context);
                try {
                    if (!change(action, intent, EngineConfig.snapshot())) return;
                } catch (android.os.BadParcelableException | ClassCastException malformed) {
                    return;
                }
                EngineConfig.save(context);
                publish(context, EngineConfig.snapshot(), true);
        }
        if (isOrderedBroadcast()) setResultCode(Activity.RESULT_OK);
    }

    private static boolean change(String action, Intent i, Snapshot s) {
        EngineConfig.DriveProfile p = s.profileIndex < 0 ? null : EngineConfig.profile(s.profileIndex);
        switch (action) {
            case PREFIX + "SET_ENGINE":
                String engine = i.getStringExtra("engine");
                for (int n = 0; n < EngineConfig.ENGINE_COUNT; n++) {
                    if (EngineConfig.engineProfileName(n).equals(engine)) {
                        EngineConfig.setEngineLayout(n);
                        return true;
                    }
                }
                return false;
            case PREFIX + "SET_PROFILES":
                if (!(i.getExtras() != null && i.getExtras().get("profiles") instanceof Boolean)) return false;
                EngineConfig.setProfilesEnabled(i.getBooleanExtra("profiles", false));
                return true;
            case PREFIX + "SET_VOLUME":
                int volume = i.getIntExtra("volume", -1);
                if (volume < 0 || volume > 100) return false;
                EngineConfig.setCarVolume(volume / 20f);
                return true;
            case PREFIX + "SET_OVERRUN":
                int overrun = i.getIntExtra("overrun", -2);
                if (!EngineConfig.supportsOverrun(s.engineLayout) || overrun < (p == null ? -1 : 0)
                        || overrun > 3) return false;
                if (p == null) EngineConfig.setEngineOverrun(s.engineLayout, overrun);
                else {
                    p.overrunStyle = overrun;
                    EngineConfig.setProfile(s.profileIndex, p);
                }
                return true;
            case PREFIX + "SET_INDUCTION":
                int mode = i.getIntExtra("induction", -2);
                if (!EngineConfig.supportsTurbo(s.engineLayout) || mode < (p == null ? -1 : 0)
                        || mode > 2 || EngineConfig.alwaysTurbo(s.engineLayout) && mode != EngineConfig.TURBO) return false;
                int style = i.getIntExtra("style", -1);
                if (i.hasExtra("style") && (mode <= 0 || style < 0 || style > (mode == 1 ? 3 : 2))) return false;
                if (p != null) {
                    p.inductionMode = mode;
                    if (mode == 1 && style >= 0) p.blowoffStyle = style;
                    if (mode == 2 && style >= 0) p.blowerStyle = style;
                    EngineConfig.setProfile(s.profileIndex, p);
                } else {
                    EngineConfig.InductionSettings settings = EngineConfig.inductionSettings(s.engineLayout);
                    settings.inductionMode = mode;
                    if (mode == 1 && style >= 0) settings.blowoffStyle = style;
                    if (mode == 2 && style >= 0 && settings.blowerStyle != style) settings.setBlower(style);
                    EngineConfig.setInductionSettings(settings);
                }
                return true;
            default: return false;
        }
    }
}
