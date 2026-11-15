package com.mg4.zorst.audio;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioRouting;
import android.media.AudioTrack;
import android.os.Handler;
import com.mg4.zorst.diagnostics.DiagnosticLogger;
import com.mg4.zorst.telemetry.SignalState;

/** Control-plane routing only; neither preferences nor file IO runs in the render loop. */
final class AudioOutputRouter {
    private final Context context;
    private final AudioTrack track;
    private final Handler handler;
    private final AudioManager manager;
    private final SharedPreferences prefs;
    private volatile boolean closed;
    private int attemptedId = Integer.MIN_VALUE;
    private String requestResult = "Pending";
    private String lastStatus = "";
    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added) { refresh(false); }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) { refresh(false); }
    };
    private final SharedPreferences.OnSharedPreferenceChangeListener selection;
    private final AudioRouting.OnRoutingChangedListener routed = router -> refresh(false);
    private final Runnable poll = new Runnable() {
        public void run() {
            if (closed) return;
            refresh(false);
            handler.postDelayed(this, 1000);
        }
    };

    AudioOutputRouter(Context context, AudioTrack track, Handler handler) {
        this.context = context; this.track = track; this.handler = handler;
        selection = (p, key) -> {
            if ("request".equals(key)) this.handler.post(() -> refresh(true));
        };
        manager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        prefs = AudioOutputDevices.preferences(context);
    }
    void start() {
        handler.post(() -> {
            synchronized (AudioOutputRouter.this) {
                if (closed) return;
                manager.registerAudioDeviceCallback(devices, handler);
                prefs.registerOnSharedPreferenceChangeListener(selection);
                track.addOnRoutingChangedListener(routed, handler);
                refresh(true);
                handler.postDelayed(poll, 1000);
            }
        });
    }
    private synchronized void refresh(boolean force) {
        if (closed) return;
        try {
            AudioDeviceInfo[] outputs = AudioOutputDevices.outputs(context);
            int wanted = AudioOutputDevices.selectedId(context, outputs);
            AudioDeviceInfo preferred = null;
            for (AudioDeviceInfo output : outputs) if (output.getId() == wanted) preferred = output;
            boolean defaultOutput = prefs.getInt("type", -1) < 0;
            int decision = defaultOutput ? -1 : preferred == null ? -2 : preferred.getId();
            if (force || decision != attemptedId) {
                attemptedId = decision;
                boolean accepted = track.setPreferredDevice(preferred);
                requestResult = defaultOutput ? "System default"
                        : preferred == null ? "Unavailable or ambiguous; system default requested"
                        : accepted ? "Preference accepted (not route confirmation)" : "Preference rejected by system";
                DiagnosticLogger.log("output", "requested=" + prefs.getString("name", "System default")
                        + " address=" + prefs.getString("address", "") + " result=" + requestResult);
            }
            AudioDeviceInfo actual = track.getRoutedDevice();
            String requested = defaultOutput ? "System default" : prefs.getString("name", "Unknown output");
            String status = "Requested: " + requested + "\n" + requestResult
                    + "\nActual: " + (actual == null ? "Pending playback" : AudioOutputDevices.label(actual));
            SignalState.setAudioOutputStatus(status);
            if (!status.equals(lastStatus)) {
                lastStatus = status;
                DiagnosticLogger.log("output", status.replace('\n', ' '));
            }
        } catch (RuntimeException error) {
            if (!closed) {
                SignalState.setAudioOutputStatus("Output routing error: " + error.getMessage());
                DiagnosticLogger.log("output", "routing failed: " + error);
            }
        }
    }
    synchronized void close() {
        closed = true;
        // Remove the native listener before the render thread releases AudioTrack.
        // Posting this operation can dereference a released native track on Android.
        track.removeOnRoutingChangedListener(routed);
        handler.post(() -> {
            handler.removeCallbacks(poll);
            manager.unregisterAudioDeviceCallback(devices);
            prefs.unregisterOnSharedPreferenceChangeListener(selection);
        });
        SignalState.setAudioOutputStatus("Playback stopped; no active output");
    }
}
