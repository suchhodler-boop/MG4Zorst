package com.mg4.zorst.telemetry;

public final class SignalState {
    private static volatile float battery = -1;
    private static volatile long batteryTime;

    static void updateBattery(float percent, long now) {
        battery = percent;
        batteryTime = now;
    }

    public static float batteryPercent() {
        return android.os.SystemClock.elapsedRealtime() - batteryTime > 30000 ? -1 : battery;
    }

    public static final int AUDIO_ROUTE_NOTIFICATION = 0;
    public static final int AUDIO_ROUTE_ALARM = 1;
    public static final int AUDIO_ROUTE_ASSISTANCE = 2;
    public static final int AUDIO_ROUTE_MEDIA = 3;

    private static final Object LOCK = new Object();
    private static DriveSignal sSignal = new DriveSignal(0f, 0f, 0f, true);
    private static float sMasterVolume = 2f;
    private static float sCharacter = 0.55f;
    // Assistance matches the earlier working emulator/car assess path.
    private static int sAudioRoute = AUDIO_ROUTE_ASSISTANCE;
    private static String sTelemetryStatus = "Telemetry: waiting";
    private static String sAudioDebugStatus = "Audio: waiting";
    private static volatile String sAudioOutputStatus = "Playback stopped; no active output";
    private static volatile String sStartupNote = "Last start: none yet";
    private static volatile String sGearNote = "";

    /** Short results for the Diagnostics screen, readable without exporting a log. */
    public static void setStartupNote(String note) { sStartupNote = note; }
    public static String getStartupNote() { return sStartupNote; }
    static void setGearNote(String note) { sGearNote = note; }
    public static String getGearNote() { return sGearNote.isEmpty() ? "Gear mismatches: none" : sGearNote; }

    public static void setAudioOutputStatus(String status) { sAudioOutputStatus = status; }
    public static String getAudioOutputStatus() { return sAudioOutputStatus; }
    private static float sAudioRpm = 0f;
    private static float sAudioBoost = 0f;
    private static int sAudioGear = 1;

    private SignalState() {}

    public static void setSignal(float throttle01, float regen01, float speedKmh, boolean ready) {
        setSignal(throttle01, regen01, speedKmh, ready, -1);
    }

    public static void setSignal(float throttle01, float regen01, float speedKmh, boolean ready, int gear) {
        setSignal(throttle01, regen01, speedKmh, ready, gear, -1, 0f);
    }

    public static void setSignal(float throttle01, float regen01, float speedKmh, boolean ready, int gear,
                                 int driveMode, float powerSigned) {
        publish(new DriveSignal(throttle01, regen01, speedKmh, ready, gear, driveMode, powerSigned));
    }

    static void publish(DriveSignal signal) {
        synchronized (LOCK) {
            EngineConfig.driveModeChanged(signal.driveMode);
            sSignal = signal;
        }
    }

    public static DriveSignal getSignal() {
        synchronized (LOCK) {
            return sSignal;
        }
    }

    public static void setMasterVolume(float masterVolume) {
        synchronized (LOCK) {
            sMasterVolume = Float.isNaN(masterVolume) ? 0 : Math.max(0, Math.min(5, masterVolume));
        }
    }

    public static float getMasterVolume() {
        synchronized (LOCK) {
            return sMasterVolume;
        }
    }

    public static void setCharacter(float character) {
        synchronized (LOCK) {
            sCharacter = clamp01(character);
        }
    }

    public static float getCharacter() {
        synchronized (LOCK) {
            return sCharacter;
        }
    }

    public static void setAudioRoute(int audioRoute) {
        synchronized (LOCK) {
            if (audioRoute < AUDIO_ROUTE_NOTIFICATION || audioRoute > AUDIO_ROUTE_MEDIA) {
                sAudioRoute = AUDIO_ROUTE_NOTIFICATION;
            } else {
                sAudioRoute = audioRoute;
            }
        }
    }

    public static int getAudioRoute() {
        synchronized (LOCK) {
            return sAudioRoute;
        }
    }

    public static String getAudioRouteName() {
        synchronized (LOCK) {
            switch (sAudioRoute) {
                case AUDIO_ROUTE_ALARM:
                    return "Alarm";
                case AUDIO_ROUTE_ASSISTANCE:
                    return "Assistance";
                case AUDIO_ROUTE_MEDIA:
                    return "Media";
                case AUDIO_ROUTE_NOTIFICATION:
                default:
                    return "Notification";
            }
        }
    }

    public static void setTelemetryStatus(String telemetryStatus) {
        synchronized (LOCK) {
            sTelemetryStatus = telemetryStatus != null ? telemetryStatus : "";
        }
    }

    public static String getTelemetryStatus() {
        synchronized (LOCK) {
            return sTelemetryStatus;
        }
    }

    public static void setAudioDebugStatus(String audioDebugStatus) {
        synchronized (LOCK) {
            sAudioDebugStatus = audioDebugStatus != null ? audioDebugStatus : "";
        }
    }

    public static String getAudioDebugStatus() {
        synchronized (LOCK) {
            return sAudioDebugStatus;
        }
    }

    public static void setAudioDebugValues(float rpm, int gear) {
        synchronized (LOCK) {
            sAudioRpm = rpm;
            sAudioGear = gear;
        }
    }

    public static float getAudioRpm() {
        synchronized (LOCK) {
            return sAudioRpm;
        }
    }

    /** Live turbo boost 0..1, where 1.0 = 1.0 bar (full) on the instrument cluster. */
    public static void setAudioBoost(float boost01) {
        synchronized (LOCK) {
            if (Float.isNaN(boost01) || Float.isInfinite(boost01)) sAudioBoost = 0f;
            else sAudioBoost = Math.max(0f, Math.min(1f, boost01));
        }
    }

    public static float getAudioBoost() {
        synchronized (LOCK) {
            return sAudioBoost;
        }
    }

    public static int getAudioGear() {
        synchronized (LOCK) {
            return sAudioGear;
        }
    }

    /** Human label for the car drive mode (PROP_DRIVE_MODE); unknown shows the raw code. */
    public static String driveModeName(int driveMode) {
        switch (driveMode) {
            case 2:
                return "eco";
            case 3:
                return "normal";
            case 4:
                return "sports";
            case 6:
                return "snow";
            case 7:
                return "custom";
            default:
                return "unknown (" + driveMode + ")";
        }
    }

    private static float clamp01(float value) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(0f, Math.min(1f, value));
    }
}
