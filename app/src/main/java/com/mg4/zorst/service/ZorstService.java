package com.mg4.zorst.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import com.mg4.zorst.R;
import com.mg4.zorst.audio.ZorstAudioPlayer;
import com.mg4.zorst.diagnostics.DiagnosticLogger;
import com.mg4.zorst.telemetry.DriveSignal;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.Mg4SignalProvider;
import com.mg4.zorst.telemetry.SignalState;
import com.mg4.zorst.ui.MainActivity;

public final class ZorstService extends Service {
    public static final String ACTION_START = "com.mg4.zorst.action.START";
    public static final String ACTION_STOP = "com.mg4.zorst.action.STOP";
    public static final String ACTION_SIGNAL = "com.mg4.zorst.action.SIGNAL";
    public static final String ACTION_MONITOR = "com.mg4.zorst.action.MONITOR";
    public static final String EXTRA_THROTTLE = "throttle";
    public static final String EXTRA_REGEN = "regen";
    public static final String EXTRA_SPEED = "speed";
    public static final String EXTRA_READY = "ready";
    public static final String EXTRA_MASTER = "master";
    public static final String EXTRA_CHARACTER = "character";
    public static final String EXTRA_MANUAL = "manual";

    static final String EXTERNAL = "external_control";
    // Activity, receivers and service callbacks run on the same main looper.
    private static ZorstService live;
    public static boolean playing() { return live != null && live.mPlayer.isRunning(); }
    public static boolean testing() { return playing() && live.mManualMode; }
    static boolean fading() { return live != null && live.mStopping; }

    // Call after loading settings. Never interrupt an existing test, fade or trip override.
    public static void ensureMonitoring(Context context, String reason) {
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        if (live != null || (!config.autoStartDrive && !config.autoStartOn)) return;
        DiagnosticLogger.configure(context, config.loggingEnabled, config.verboseLogging);
        try {
            context.startForegroundService(new Intent(context, ZorstService.class).setAction(ACTION_MONITOR));
            DiagnosticLogger.log("autostart", "monitor requested: " + reason);
        } catch (RuntimeException error) {
            DiagnosticLogger.log("autostart", "monitor failed: " + reason + " " + error);
        }
    }

    private final PlaybackOverride override = new PlaybackOverride();
    // True while the override came from a Start or Stop tap in this app, so it survives external control being off.
    private boolean localOverride;
    private void notifyPlayback() {
        ControlReceiver.publish(this, EngineConfig.snapshot(), false);
    }

    private static final String CHANNEL_ID = "mg4zorst_audio";
    private static final int NOTIFICATION_ID = 44;

    private final ZorstAudioPlayer mPlayer = new ZorstAudioPlayer();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Mg4SignalProvider mSignalProvider = new Mg4SignalProvider();
    private boolean mManualMode = false;
    private boolean mScreenOff = false;
    private boolean mStopping;
    private int mStopServiceId;
    private int mLastStartId;
    private final Runnable mFinishStop = () -> {
        mStopping = false;
        mPlayer.stop();
        notifyPlayback();
        if (mStopServiceId != 0) {
            stopForeground(true);
            stopSelfResult(mStopServiceId);
            mStopServiceId = 0;
        }
    };

    private void fadeStop(int serviceId) {
        mStopServiceId = serviceId;
        if (mStopping) return;
        mStopping = true;
        mPlayer.setStopping(true);
        // Includes the 620 ms EV release plus the cold-start audio queue.
        mHandler.postDelayed(mFinishStop, 820);
    }

    private void cancelFade() {
        mHandler.removeCallbacks(mFinishStop);
        mStopping = false;
        mStopServiceId = 0;
        mPlayer.setStopping(false);
    }
    private long mLastVerboseLogMs = 0L;
    private final Runnable mPollRunnable = new Runnable() {
        @Override
        public void run() {
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        DiagnosticLogger.configure(ZorstService.this, config.loggingEnabled, config.verboseLogging);
        updateScreenState();
        if (!mManualMode) {
            SignalState.setMasterVolume(config.carVolume);
        }
        boolean shouldMonitor = config.autoStartOn || config.autoStartDrive || mPlayer.isRunning();
            if (shouldMonitor && !mManualMode) {
                mSignalProvider.read(ZorstService.this);
                applyAutoStart(config);
                if (mStopServiceId != 0 || (!config.autoStartOn && !config.autoStartDrive && !mPlayer.isRunning())) return;
            }
            ControlReceiver.publish(ZorstService.this, config, false);
            logVerboseSnapshot(config);
            boolean staging = EngineConfig.launchAudio && !mManualMode && shouldMonitor
                    && SignalState.getSignal().launch != com.mg4.zorst.telemetry.LaunchControl.Phase.OFF;
            mHandler.postDelayed(this, staging ? 20 : 50);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        live = this;
        mPlayer.attach(getApplicationContext());   // v0.1.87: context for output-device routing
        EngineConfig.load(this);
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        DiagnosticLogger.configure(this, config.loggingEnabled, config.verboseLogging);
        // Emulator assess: reset forced output preference to system default (car untouched).
        if (isEmulator()) {
            com.mg4.zorst.audio.AudioOutputDevices.select(this, null);
            DiagnosticLogger.log("service", "emulator audio: system default output");
        }
        DiagnosticLogger.log("service", "created");
        createNotificationChannel();
        mSignalProvider.init(this);
    }

    private static boolean isEmulator() {
        String fingerprint = android.os.Build.FINGERPRINT;
        String product = android.os.Build.PRODUCT;
        String model = android.os.Build.MODEL;
        String hardware = android.os.Build.HARDWARE;
        return (fingerprint != null && (fingerprint.startsWith("generic") || fingerprint.contains("emulator")))
                || (product != null && (product.contains("sdk") || product.contains("emulator") || product.contains("vbox")))
                || (model != null && (model.contains("Emulator") || model.contains("Android SDK")))
                || (hardware != null && (hardware.contains("ranchu") || hardware.contains("goldfish")));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        mLastStartId = startId;
        // A sticky restart must wait for live gear data, not start audio in Park.
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        boolean automatic = config.autoStartDrive || config.autoStartOn;
        String action = intent != null ? intent.getAction() : automatic ? ACTION_MONITOR : ACTION_START;
        boolean external = intent != null && intent.getBooleanExtra(EXTERNAL, false);
        if (external) {
            startForeground(NOTIFICATION_ID, buildNotification());
            if (!ControlReceiver.enabled(this)) {
                if (!playing() && !EngineConfig.snapshot().autoStartDrive && !EngineConfig.snapshot().autoStartOn)
                    stopSelfResult(startId);
                return START_NOT_STICKY;
            }
            if (ControlReceiver.TOGGLE.equals(action))
                action = playing() && !mStopping ? ACTION_STOP : ACTION_START;
        }
        if (ACTION_STOP.equals(action) && automatic) {
            // Stop playback for this trip without losing the next Park -> Drive.
            startForeground(NOTIFICATION_ID, buildNotification());
            localOverride = !external;
            mManualMode = false;
            override.stop(SignalState.getSignal().gear == 1);
            if (playing() && config.startSounds && !intent.getBooleanExtra("immediate", false)) fadeStop(0);
            else { cancelFade(); mPlayer.stop(); }
            mHandler.removeCallbacks(mPollRunnable);
            mHandler.post(mPollRunnable);
            notifyPlayback();
            return START_STICKY;
        }
        if (ACTION_STOP.equals(action)) {
            DiagnosticLogger.log("service", "stop requested");
            mHandler.removeCallbacks(mPollRunnable);
            if (mPlayer.isRunning() && EngineConfig.snapshot().startSounds
                    && !intent.getBooleanExtra("immediate", false)) {
                fadeStop(startId);
                notifyPlayback();
                return START_NOT_STICKY;
            }
            cancelFade();
            mPlayer.stop();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_MONITOR.equals(action) && intent != null && intent.hasExtra(EXTRA_MANUAL)) {
            // The user explicitly changed the automation switches.
            override.clear();
            localOverride = false;
        }
        if (ACTION_START.equals(action)) {
            boolean test = intent != null && intent.getBooleanExtra(EXTRA_MANUAL, false);
            localOverride = !external && !test;
            if (external) {
                override.start();
                if (mManualMode) SignalState.setSignal(0, 0, 0, true);
                mManualMode = false;
                mSignalProvider.read(this);
                SignalState.setMasterVolume(EngineConfig.snapshot().carVolume);
            } else if (test) override.clear();
            else override.start();   // Start in Park plays until the car next leaves and returns to Park.
        }
        if (mStopping && (mStopServiceId != 0 || ACTION_START.equals(action))) cancelFade();
        if (intent != null) {
            applyIntentSignal(intent);
        }

        if (ACTION_START.equals(action) || ACTION_SIGNAL.equals(action) || ACTION_MONITOR.equals(action)) {
            startForeground(NOTIFICATION_ID, buildNotification());
            if (ACTION_START.equals(action) && !mPlayer.isRunning()) {
                DiagnosticLogger.log("service", "start audio requested manual=" + mManualMode);
                mPlayer.start();
            }
            mHandler.removeCallbacks(mPollRunnable);
            mHandler.post(mPollRunnable);
        }
        notifyPlayback();
        return external && !automatic ? START_NOT_STICKY : START_STICKY;
    }

    @Override
    public void onDestroy() {
        cancelFade();
        mHandler.removeCallbacks(mPollRunnable);
        DiagnosticLogger.log("service", "destroyed");
        mPlayer.stop();
        live = null;
        notifyPlayback();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void applyIntentSignal(Intent intent) {
        EngineConfig.load(this);
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        DiagnosticLogger.configure(this, config.loggingEnabled, config.verboseLogging);
        if (intent.hasExtra(EXTRA_MASTER)) {
            SignalState.setMasterVolume(intent.getFloatExtra(EXTRA_MASTER, SignalState.getMasterVolume()));
        }
        if (intent.hasExtra(EXTRA_CHARACTER)) {
            SignalState.setCharacter(intent.getFloatExtra(EXTRA_CHARACTER, SignalState.getCharacter()));
        }
        if (intent.hasExtra(EXTRA_MANUAL)) {
            mManualMode = intent.getBooleanExtra(EXTRA_MANUAL, false);
        }
        if (intent.hasExtra(EXTRA_THROTTLE) || intent.hasExtra(EXTRA_REGEN) || intent.hasExtra(EXTRA_SPEED)) {
            SignalState.setSignal(
                    intent.getFloatExtra(EXTRA_THROTTLE, SignalState.getSignal().throttle01),
                    intent.getFloatExtra(EXTRA_REGEN, SignalState.getSignal().regen01),
                    intent.getFloatExtra(EXTRA_SPEED, SignalState.getSignal().speedKmh),
                    intent.getBooleanExtra(EXTRA_READY, true));
            DriveSignal signal = SignalState.getSignal();
            DiagnosticLogger.verbose("signal", "intent throttle=" + signal.throttle01
                    + " regen=" + signal.regen01
                    + " speed=" + signal.speedKmh
                    + " ready=" + signal.ready
                    + " manual=" + mManualMode);
        }
    }

    private void applyAutoStart(EngineConfig.Snapshot config) {
        if (mManualMode) return;
        DriveSignal signal = SignalState.getSignal();
        if (!localOverride && !ControlReceiver.enabled(this)) override.clear();
        if (override.returnedToPark(config.stopInPark && !config.autoStartDrive
                && mPlayer.isRunning() && !mStopping, signal.gear)) {
            DiagnosticLogger.log("autostart", "stop on return to Park");
            localOverride = true;
            override.stop(true); // Suppress Start with the car until the next ready cycle.
            if (config.startSounds) fadeStop(config.autoStartOn ? 0 : mLastStartId);
            else {
                mPlayer.stop();
                if (!config.autoStartOn) {
                    stopForeground(true);
                    stopSelfResult(mLastStartId);
                }
            }
            notifyPlayback();
            return;
        }
        if (mStopServiceId != 0 || override.suppress(config.autoStartDrive, signal.ready, signal.gear)) return;
        if (mStopping && (!config.autoStartDrive || (signal.gear >= 2 && signal.gear <= 4))) cancelFade();
        if (config.autoStartDrive) {
            boolean inDriveOrReverse = signal.gear == 4 || signal.gear == 3 || signal.gear == 2;
            if (inDriveOrReverse && signal.ready && !mScreenOff && !mPlayer.isRunning()) {
                DiagnosticLogger.log("autostart", "drive start gear=" + signal.gear + " ready=" + signal.ready);
                mPlayer.start();
            } else if (signal.gear == 1 && mPlayer.isRunning()) {
                if (mStopping) return;
                DiagnosticLogger.log("autostart", "park stop gear=" + signal.gear);
                if (config.startSounds) fadeStop(0);
                else mPlayer.stop();
            }
            return;
        }
        if (config.autoStartOn && signal.ready && !mScreenOff && !mPlayer.isRunning()) {
            DiagnosticLogger.log("autostart", "ready start");
            mPlayer.start();
        }
    }

    private void logVerboseSnapshot(EngineConfig.Snapshot config) {
        long now = System.currentTimeMillis();
        if (now - mLastVerboseLogMs < 1000L) {
            return;
        }
        mLastVerboseLogMs = now;
        DriveSignal signal = SignalState.getSignal();
        DiagnosticLogger.verbose("snapshot", "running=" + mPlayer.isRunning()
                + " manual=" + mManualMode
                + " ready=" + signal.ready
                + " throttle=" + signal.throttle01
                + " regen=" + signal.regen01
                + " speed=" + signal.speedKmh
                + " gear=" + signal.gear
                + " engine=" + config.engineLayout
                + " gearMode=" + config.gearMode
                + " volume=" + SignalState.getMasterVolume()
                + " route=" + SignalState.getAudioRouteName()
                + " " + SignalState.getAudioDebugStatus());
    }

    private void updateScreenState() {
        // Screen off on the head unit = car locked / driver gone. Never let the
        // engine audio keep rumbling in a parked, locked car. Polled every 50 ms
        // so it is self-correcting even if a screen-off broadcast is missed.
        boolean interactive = true;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            interactive = pm.isInteractive();
        }
        if (!interactive) {
            if (!mScreenOff) {
                DiagnosticLogger.log("autostop", "screen off -> stop audio");
            }
            override.clear();
            mScreenOff = true;
            cancelFade();
            if (mPlayer.isRunning()) {
                mPlayer.stop();
            }
        } else {
            mScreenOff = false;
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openIntent = PendingIntent.getActivity(
                this,
                0,
                open,
                Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);

        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(getString(R.string.notification_title))
                .setContentText(getString(R.string.notification_text))
                .setContentIntent(openIntent)
                .setOngoing(true)
                .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_audio),
                NotificationManager.IMPORTANCE_LOW);
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.createNotificationChannel(channel);
        }
    }
}
