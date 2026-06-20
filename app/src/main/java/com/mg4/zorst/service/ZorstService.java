package com.mg4.zorst.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import com.mg4.zorst.R;
import com.mg4.zorst.audio.ZorstAudioPlayer;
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

    private static final String CHANNEL_ID = "mg4zorst_audio";
    private static final int NOTIFICATION_ID = 44;

    private final ZorstAudioPlayer mPlayer = new ZorstAudioPlayer();
    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Mg4SignalProvider mSignalProvider = new Mg4SignalProvider();
    private boolean mManualMode = false;
    private final Runnable mPollRunnable = new Runnable() {
        @Override
        public void run() {
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        if (!mManualMode) {
            SignalState.setMasterVolume(config.carVolume);
        }
        boolean shouldMonitor = config.autoStartOn || config.autoStartDrive || mPlayer.isRunning();
            if (shouldMonitor && !mManualMode) {
                mSignalProvider.read(ZorstService.this);
                applyAutoStart(config);
            }
            mHandler.postDelayed(this, 50);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        EngineConfig.load(this);
        createNotificationChannel();
        mSignalProvider.init(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            mPlayer.stop();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null) {
            applyIntentSignal(intent);
        }

        if (ACTION_START.equals(action) || ACTION_SIGNAL.equals(action) || ACTION_MONITOR.equals(action)) {
            startForeground(NOTIFICATION_ID, buildNotification());
            if (ACTION_START.equals(action) && !mPlayer.isRunning()) {
                mPlayer.start();
            }
            mHandler.removeCallbacks(mPollRunnable);
            mHandler.post(mPollRunnable);
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        mHandler.removeCallbacks(mPollRunnable);
        mPlayer.stop();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void applyIntentSignal(Intent intent) {
        EngineConfig.load(this);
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
        }
    }

    private void applyAutoStart(EngineConfig.Snapshot config) {
        if (mManualMode) return;
        DriveSignal signal = SignalState.getSignal();
        if (config.autoStartDrive) {
            if (signal.gear == 4 && signal.ready && !mPlayer.isRunning()) {
                mPlayer.start();
            } else if (signal.gear == 1 && mPlayer.isRunning()) {
                mPlayer.stop();
            }
            return;
        }
        if (config.autoStartOn && signal.ready && !mPlayer.isRunning()) {
            mPlayer.start();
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
