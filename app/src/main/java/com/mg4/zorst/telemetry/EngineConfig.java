package com.mg4.zorst.telemetry;

import android.content.Context;
import android.content.SharedPreferences;

public final class EngineConfig {
    private static final Object LOCK = new Object();
    private static final String PREFS = "mg4zorst";
    public static final int ENGINE_3_CYL = 0;
    public static final int ENGINE_STRAIGHT_4 = 1;
    public static final int ENGINE_FLAT_4 = 2;
    public static final int ENGINE_STRAIGHT_6 = 3;
    public static final int ENGINE_V6 = 4;
    public static final int ENGINE_V8 = 5;
    public static final int ENGINE_V10 = 6;
    public static final int ENGINE_V12 = 7;
    public static final int TURBO_HAIR_DRYER = 0;
    public static final int TURBO_REALISTIC = 1;
    public static final int TURBO_FUTURISTIC = 2;

    private static int sEngineLayout = ENGINE_STRAIGHT_4;
    private static boolean sSmooth = true;
    private static boolean sLumpyCam = false;
    private static boolean sLumpyIdle = false;
    private static boolean sTurbo = false;
    private static int sTurboType = TURBO_HAIR_DRYER;
    private static int sPitchAdjust = 0;
    private static int sFiringSpeedAdjust = 0;
    private static int sGearMode = 0;
    private static final float[] sShiftSpeeds = new float[]{30f, 55f, 82f, 112f};
    private static boolean sAutoStartOn = false;
    private static boolean sAutoStartDrive = false;
    private static float sCarVolume = 0.65f;

    private EngineConfig() {}

    public static void load(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        synchronized (LOCK) {
            sEngineLayout = p.getInt("engine_layout", p.getInt("cylinders", 4) == 3 ? ENGINE_3_CYL : ENGINE_STRAIGHT_4);
            sSmooth = p.getBoolean("smooth", true);
            sLumpyCam = p.getBoolean("lumpy_cam", false);
            sLumpyIdle = p.getBoolean("lumpy_idle", false);
            sTurbo = p.getBoolean("turbo", false);
            sTurboType = clampTurboType(p.getInt("turbo_type", TURBO_HAIR_DRYER));
            sPitchAdjust = p.getInt("pitch_adjust", 0);
            sFiringSpeedAdjust = p.getInt("firing_speed_adjust", 0);
            sGearMode = p.getInt("gear_mode", 0);
            sAutoStartOn = p.getBoolean("auto_start_on", false);
            sAutoStartDrive = p.getBoolean("auto_start_drive", false);
            sCarVolume = p.getFloat("car_volume", 0.65f);
            for (int i = 0; i < sShiftSpeeds.length; i++) {
                sShiftSpeeds[i] = p.getFloat("shift_" + i, sShiftSpeeds[i]);
            }
        }
    }

    public static void save(Context context) {
        SharedPreferences.Editor e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        synchronized (LOCK) {
            e.putInt("engine_layout", sEngineLayout);
            e.putBoolean("smooth", sSmooth);
            e.putBoolean("lumpy_cam", sLumpyCam);
            e.putBoolean("lumpy_idle", sLumpyIdle);
            e.putBoolean("turbo", sTurbo);
            e.putInt("turbo_type", sTurboType);
            e.putInt("pitch_adjust", sPitchAdjust);
            e.putInt("firing_speed_adjust", sFiringSpeedAdjust);
            e.putInt("gear_mode", sGearMode);
            e.putBoolean("auto_start_on", sAutoStartOn);
            e.putBoolean("auto_start_drive", sAutoStartDrive);
            e.putFloat("car_volume", sCarVolume);
            for (int i = 0; i < sShiftSpeeds.length; i++) {
                e.putFloat("shift_" + i, sShiftSpeeds[i]);
            }
        }
        e.apply();
    }

    public static Snapshot snapshot() {
        synchronized (LOCK) {
            return new Snapshot(
                    sEngineLayout,
                    cylindersForLayout(sEngineLayout),
                    sSmooth,
                    sLumpyCam,
                    sLumpyIdle,
                    sTurbo,
                    sTurboType,
                    sPitchAdjust,
                    sFiringSpeedAdjust,
                    sGearMode,
                    new float[]{sShiftSpeeds[0], sShiftSpeeds[1], sShiftSpeeds[2], sShiftSpeeds[3]},
                    sAutoStartOn,
                    sAutoStartDrive,
                    sCarVolume);
        }
    }

    public static void setEngineLayout(int engineLayout) {
        synchronized (LOCK) {
            sEngineLayout = engineLayout;
        }
    }

    public static void setEngineType(boolean smooth, boolean lumpyCam, boolean lumpyIdle, boolean turbo) {
        synchronized (LOCK) {
            sSmooth = smooth;
            sLumpyCam = lumpyCam;
            sLumpyIdle = lumpyIdle;
            sTurbo = turbo;
        }
    }

    public static void setTurboType(int turboType) {
        synchronized (LOCK) {
            sTurboType = clampTurboType(turboType);
        }
    }

    public static void setPitchAdjust(int pitchAdjust) {
        synchronized (LOCK) {
            sPitchAdjust = clampAdjust(pitchAdjust);
        }
    }

    public static void setFiringSpeedAdjust(int firingSpeedAdjust) {
        synchronized (LOCK) {
            sFiringSpeedAdjust = clampAdjust(firingSpeedAdjust);
        }
    }

    public static void setGears(int gearMode) {
        synchronized (LOCK) {
            sGearMode = gearMode;
        }
    }

    public static void setShiftSpeed(int index, float speedKmh) {
        if (index < 0 || index >= sShiftSpeeds.length) return;
        synchronized (LOCK) {
            sShiftSpeeds[index] = Math.max(5f, Math.min(180f, speedKmh));
        }
    }

    public static void setAutoStart(boolean autoStartOn, boolean autoStartDrive) {
        synchronized (LOCK) {
            sAutoStartOn = autoStartOn;
            sAutoStartDrive = autoStartDrive;
        }
    }

    public static void setCarVolume(float carVolume) {
        synchronized (LOCK) {
            sCarVolume = clamp01(carVolume);
        }
    }

    public static final class Snapshot {
        public final int engineLayout;
        public final int cylinders;
        public final boolean smooth;
        public final boolean lumpyCam;
        public final boolean lumpyIdle;
        public final boolean turbo;
        public final int turboType;
        public final int pitchAdjust;
        public final int firingSpeedAdjust;
        public final int gearMode;
        public final float[] shiftSpeeds;
        public final boolean autoStartOn;
        public final boolean autoStartDrive;
        public final float carVolume;

        Snapshot(int engineLayout, int cylinders, boolean smooth, boolean lumpyCam, boolean lumpyIdle, boolean turbo,
                 int turboType,
                 int pitchAdjust, int firingSpeedAdjust,
                 int gearMode, float[] shiftSpeeds, boolean autoStartOn, boolean autoStartDrive, float carVolume) {
            this.engineLayout = engineLayout;
            this.cylinders = cylinders;
            this.smooth = smooth;
            this.lumpyCam = lumpyCam;
            this.lumpyIdle = lumpyIdle;
            this.turbo = turbo;
            this.turboType = turboType;
            this.pitchAdjust = pitchAdjust;
            this.firingSpeedAdjust = firingSpeedAdjust;
            this.gearMode = gearMode;
            this.shiftSpeeds = shiftSpeeds;
            this.autoStartOn = autoStartOn;
            this.autoStartDrive = autoStartDrive;
            this.carVolume = carVolume;
        }
    }

    private static float clamp01(float value) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(0f, Math.min(1f, value));
    }

    private static int clampAdjust(int value) {
        return Math.max(-10, Math.min(10, value));
    }

    private static int clampTurboType(int value) {
        if (value < TURBO_HAIR_DRYER || value > TURBO_FUTURISTIC) {
            return TURBO_HAIR_DRYER;
        }
        return value;
    }

    private static int cylindersForLayout(int engineLayout) {
        switch (engineLayout) {
            case ENGINE_3_CYL:
                return 3;
            case ENGINE_STRAIGHT_4:
            case ENGINE_FLAT_4:
                return 4;
            case ENGINE_STRAIGHT_6:
            case ENGINE_V6:
                return 6;
            case ENGINE_V8:
                return 8;
            case ENGINE_V10:
                return 10;
            case ENGINE_V12:
                return 12;
            default:
                return 4;
        }
    }
}
