package com.mg4.zorst.telemetry;

public final class SignalState {
    public static final int AUDIO_ROUTE_NOTIFICATION = 0;
    public static final int AUDIO_ROUTE_ALARM = 1;
    public static final int AUDIO_ROUTE_ASSISTANCE = 2;
    public static final int AUDIO_ROUTE_MEDIA = 3;

    private static final Object LOCK = new Object();
    private static DriveSignal sSignal = new DriveSignal(0f, 0f, 0f, true);
    private static float sMasterVolume = 0.65f;
    private static float sCharacter = 0.55f;
    private static int sAudioRoute = AUDIO_ROUTE_ALARM;
    private static String sTelemetryStatus = "Telemetry: waiting";
    private static String sAudioDebugStatus = "Audio: waiting";
    private static float sAudioRpm = 0f;
    private static int sAudioGear = 1;

    private SignalState() {}

    public static void setSignal(float throttle01, float regen01, float speedKmh, boolean ready) {
        setSignal(throttle01, regen01, speedKmh, ready, -1);
    }

    public static void setSignal(float throttle01, float regen01, float speedKmh, boolean ready, int gear) {
        synchronized (LOCK) {
            sSignal = new DriveSignal(throttle01, regen01, speedKmh, ready, gear);
        }
    }

    public static DriveSignal getSignal() {
        synchronized (LOCK) {
            return sSignal;
        }
    }

    public static void setMasterVolume(float masterVolume) {
        synchronized (LOCK) {
            sMasterVolume = clamp01(masterVolume);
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

    public static int getAudioGear() {
        synchronized (LOCK) {
            return sAudioGear;
        }
    }

    private static float clamp01(float value) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(0f, Math.min(1f, value));
    }
}
