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
    public static final int ENGINE_COUNT = 8;
    public static final int TURBO_HAIR_DRYER = 0;
    public static final int TURBO_REALISTIC = 1;
    public static final int TURBO_FUTURISTIC = 2;
    public static final int SYNTH_ENGINE = 0;
    public static final int SYNTH_CLEAN_TONE = 1;
    public static final int SYNTH_NO_NOISE = 2;
    public static final int SYNTH_PULSE_ONLY = 3;
    public static final int SYNTH_RUMBLE_ONLY = 4;

    private static int sEngineLayout = ENGINE_STRAIGHT_4;
    private static final boolean[] sSmooth = new boolean[ENGINE_COUNT];
    private static final boolean[] sLumpyCam = new boolean[ENGINE_COUNT];
    private static final boolean[] sLumpyIdle = new boolean[ENGINE_COUNT];
    private static final int[] sPitchAdjust = new int[ENGINE_COUNT];
    private static final int[] sFiringSpeedAdjust = new int[ENGINE_COUNT];
    private static final int[] sRumbleAdjust = new int[ENGINE_COUNT];
    private static final int[] sExhaustToneAdjust = new int[ENGINE_COUNT];
    private static final int[] sPulseSharpnessAdjust = new int[ENGINE_COUNT];
    private static final int[] sIdleLopeAdjust = new int[ENGINE_COUNT];
    private static final int[] sRaspAdjust = new int[ENGINE_COUNT];
    private static final int[] sOutputGainAdjust = new int[ENGINE_COUNT];
    private static final int[] sLimiterAdjust = new int[ENGINE_COUNT];

    private static boolean sTurbo = false;
    private static int sTurboType = TURBO_HAIR_DRYER;
    private static int sSynthMode = SYNTH_ENGINE;
    private static int sGearMode = 0;
    private static final float[] sShiftSpeeds = new float[]{30f, 55f, 82f, 112f, 140f, 165f};
    private static boolean sAutoStartOn = false;
    private static boolean sAutoStartDrive = false;
    private static float sCarVolume = 0.65f;

    static {
        resetEngineDefaults();
    }

    private EngineConfig() {}

    public static void load(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        synchronized (LOCK) {
            resetEngineDefaults();
            sEngineLayout = clampEngineLayout(p.getInt("engine_layout", p.getInt("cylinders", 4) == 3 ? ENGINE_3_CYL : ENGINE_STRAIGHT_4));
            boolean legacySmooth = p.getBoolean("smooth", true);
            boolean legacyLumpyCam = p.getBoolean("lumpy_cam", false);
            boolean legacyLumpyIdle = p.getBoolean("lumpy_idle", false);
            int legacyPitch = p.getInt("pitch_adjust", 0);
            int legacyFiring = p.getInt("firing_speed_adjust", 0);
            for (int i = 0; i < ENGINE_COUNT; i++) {
                sSmooth[i] = p.getBoolean(key("smooth", i), legacySmooth);
                sLumpyCam[i] = p.getBoolean(key("lumpy_cam", i), legacyLumpyCam);
                sLumpyIdle[i] = p.getBoolean(key("lumpy_idle", i), legacyLumpyIdle);
                sPitchAdjust[i] = clampAdjust(p.getInt(key("pitch_adjust", i), legacyPitch));
                sFiringSpeedAdjust[i] = clampAdjust(p.getInt(key("firing_speed_adjust", i), legacyFiring));
                sRumbleAdjust[i] = clampAdjust(p.getInt(key("rumble_adjust", i), 0));
                sExhaustToneAdjust[i] = clampAdjust(p.getInt(key("exhaust_tone_adjust", i), 0));
                sPulseSharpnessAdjust[i] = clampAdjust(p.getInt(key("pulse_sharpness_adjust", i), 0));
                sIdleLopeAdjust[i] = clampAdjust(p.getInt(key("idle_lope_adjust", i), 0));
                sRaspAdjust[i] = clampAdjust(p.getInt(key("rasp_adjust", i), 0));
                sOutputGainAdjust[i] = clampAdjust(p.getInt(key("output_gain_adjust", i), 0));
                sLimiterAdjust[i] = clampAdjust(p.getInt(key("limiter_adjust", i), 0));
            }
            sTurbo = p.getBoolean("turbo", false);
            sTurboType = clampTurboType(p.getInt("turbo_type", TURBO_HAIR_DRYER));
            sSynthMode = clampSynthMode(p.getInt("synth_mode", SYNTH_ENGINE));
            sGearMode = clampGearMode(p.getInt("gear_mode", 0));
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
            for (int i = 0; i < ENGINE_COUNT; i++) {
                e.putBoolean(key("smooth", i), sSmooth[i]);
                e.putBoolean(key("lumpy_cam", i), sLumpyCam[i]);
                e.putBoolean(key("lumpy_idle", i), sLumpyIdle[i]);
                e.putInt(key("pitch_adjust", i), sPitchAdjust[i]);
                e.putInt(key("firing_speed_adjust", i), sFiringSpeedAdjust[i]);
                e.putInt(key("rumble_adjust", i), sRumbleAdjust[i]);
                e.putInt(key("exhaust_tone_adjust", i), sExhaustToneAdjust[i]);
                e.putInt(key("pulse_sharpness_adjust", i), sPulseSharpnessAdjust[i]);
                e.putInt(key("idle_lope_adjust", i), sIdleLopeAdjust[i]);
                e.putInt(key("rasp_adjust", i), sRaspAdjust[i]);
                e.putInt(key("output_gain_adjust", i), sOutputGainAdjust[i]);
                e.putInt(key("limiter_adjust", i), sLimiterAdjust[i]);
            }
            e.putBoolean("turbo", sTurbo);
            e.putInt("turbo_type", sTurboType);
            e.putInt("synth_mode", sSynthMode);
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
            int engine = clampEngineLayout(sEngineLayout);
            return new Snapshot(
                    engine,
                    cylindersForLayout(engine),
                    sSmooth[engine],
                    sLumpyCam[engine],
                    sLumpyIdle[engine],
                    sTurbo,
                    sTurboType,
                    sSynthMode,
                    sPitchAdjust[engine],
                    sFiringSpeedAdjust[engine],
                    sRumbleAdjust[engine],
                    sExhaustToneAdjust[engine],
                    sPulseSharpnessAdjust[engine],
                    sIdleLopeAdjust[engine],
                    sRaspAdjust[engine],
                    sOutputGainAdjust[engine],
                    sLimiterAdjust[engine],
                    sGearMode,
                    new float[]{sShiftSpeeds[0], sShiftSpeeds[1], sShiftSpeeds[2], sShiftSpeeds[3], sShiftSpeeds[4], sShiftSpeeds[5]},
                    sAutoStartOn,
                    sAutoStartDrive,
                    sCarVolume);
        }
    }

    public static void setEngineLayout(int engineLayout) {
        synchronized (LOCK) {
            sEngineLayout = clampEngineLayout(engineLayout);
        }
    }

    public static void setEngineType(boolean smooth, boolean lumpyCam, boolean lumpyIdle) {
        synchronized (LOCK) {
            int engine = clampEngineLayout(sEngineLayout);
            sSmooth[engine] = smooth;
            sLumpyCam[engine] = lumpyCam;
            sLumpyIdle[engine] = lumpyIdle;
        }
    }

    public static void setTurboEnabled(boolean turbo) {
        synchronized (LOCK) {
            sTurbo = turbo;
        }
    }

    public static void setTurboType(int turboType) {
        synchronized (LOCK) {
            sTurboType = clampTurboType(turboType);
        }
    }

    public static void setSynthMode(int synthMode) {
        synchronized (LOCK) {
            sSynthMode = clampSynthMode(synthMode);
        }
    }

    public static void setPitchAdjust(int pitchAdjust) {
        setCurrentAdjust(sPitchAdjust, pitchAdjust);
    }

    public static void setFiringSpeedAdjust(int firingSpeedAdjust) {
        setCurrentAdjust(sFiringSpeedAdjust, firingSpeedAdjust);
    }

    public static void setRumbleAdjust(int rumbleAdjust) {
        setCurrentAdjust(sRumbleAdjust, rumbleAdjust);
    }

    public static void setExhaustToneAdjust(int exhaustToneAdjust) {
        setCurrentAdjust(sExhaustToneAdjust, exhaustToneAdjust);
    }

    public static void setPulseSharpnessAdjust(int pulseSharpnessAdjust) {
        setCurrentAdjust(sPulseSharpnessAdjust, pulseSharpnessAdjust);
    }

    public static void setIdleLopeAdjust(int idleLopeAdjust) {
        setCurrentAdjust(sIdleLopeAdjust, idleLopeAdjust);
    }

    public static void setRaspAdjust(int raspAdjust) {
        setCurrentAdjust(sRaspAdjust, raspAdjust);
    }

    public static void setOutputGainAdjust(int outputGainAdjust) {
        setCurrentAdjust(sOutputGainAdjust, outputGainAdjust);
    }

    public static void setLimiterAdjust(int limiterAdjust) {
        setCurrentAdjust(sLimiterAdjust, limiterAdjust);
    }

    public static void setGears(int gearMode) {
        synchronized (LOCK) {
            sGearMode = clampGearMode(gearMode);
        }
    }

    public static void setShiftSpeed(int index, float speedKmh) {
        if (index < 0 || index >= sShiftSpeeds.length) return;
        synchronized (LOCK) {
            sShiftSpeeds[index] = Math.max(5f, Math.min(220f, speedKmh));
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
        public final int synthMode;
        public final int pitchAdjust;
        public final int firingSpeedAdjust;
        public final int rumbleAdjust;
        public final int exhaustToneAdjust;
        public final int pulseSharpnessAdjust;
        public final int idleLopeAdjust;
        public final int raspAdjust;
        public final int outputGainAdjust;
        public final int limiterAdjust;
        public final int gearMode;
        public final float[] shiftSpeeds;
        public final boolean autoStartOn;
        public final boolean autoStartDrive;
        public final float carVolume;

        Snapshot(int engineLayout, int cylinders, boolean smooth, boolean lumpyCam, boolean lumpyIdle, boolean turbo,
                 int turboType, int synthMode, int pitchAdjust, int firingSpeedAdjust, int rumbleAdjust, int exhaustToneAdjust,
                 int pulseSharpnessAdjust, int idleLopeAdjust, int raspAdjust, int outputGainAdjust, int limiterAdjust,
                 int gearMode, float[] shiftSpeeds, boolean autoStartOn, boolean autoStartDrive, float carVolume) {
            this.engineLayout = engineLayout;
            this.cylinders = cylinders;
            this.smooth = smooth;
            this.lumpyCam = lumpyCam;
            this.lumpyIdle = lumpyIdle;
            this.turbo = turbo;
            this.turboType = turboType;
            this.synthMode = synthMode;
            this.pitchAdjust = pitchAdjust;
            this.firingSpeedAdjust = firingSpeedAdjust;
            this.rumbleAdjust = rumbleAdjust;
            this.exhaustToneAdjust = exhaustToneAdjust;
            this.pulseSharpnessAdjust = pulseSharpnessAdjust;
            this.idleLopeAdjust = idleLopeAdjust;
            this.raspAdjust = raspAdjust;
            this.outputGainAdjust = outputGainAdjust;
            this.limiterAdjust = limiterAdjust;
            this.gearMode = gearMode;
            this.shiftSpeeds = shiftSpeeds;
            this.autoStartOn = autoStartOn;
            this.autoStartDrive = autoStartDrive;
            this.carVolume = carVolume;
        }
    }

    private static void resetEngineDefaults() {
        for (int i = 0; i < ENGINE_COUNT; i++) {
            sSmooth[i] = true;
            sLumpyCam[i] = false;
            sLumpyIdle[i] = false;
            sPitchAdjust[i] = 0;
            sFiringSpeedAdjust[i] = 0;
            sRumbleAdjust[i] = 0;
            sExhaustToneAdjust[i] = 0;
            sPulseSharpnessAdjust[i] = 0;
            sIdleLopeAdjust[i] = 0;
            sRaspAdjust[i] = 0;
            sOutputGainAdjust[i] = 0;
            sLimiterAdjust[i] = 0;
        }
    }

    private static void setCurrentAdjust(int[] values, int value) {
        synchronized (LOCK) {
            values[clampEngineLayout(sEngineLayout)] = clampAdjust(value);
        }
    }

    private static String key(String base, int engine) {
        return base + "_" + engine;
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

    private static int clampSynthMode(int value) {
        if (value < SYNTH_ENGINE || value > SYNTH_RUMBLE_ONLY) {
            return SYNTH_ENGINE;
        }
        return value;
    }

    private static int clampGearMode(int value) {
        return value == 4 || value == 5 || value == 6 ? value : 0;
    }

    private static int clampEngineLayout(int engineLayout) {
        if (engineLayout < ENGINE_3_CYL || engineLayout > ENGINE_V12) {
            return ENGINE_STRAIGHT_4;
        }
        return engineLayout;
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
