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
    public static final int ENGINE_V8_FLAT = 4;
    public static final int ENGINE_V8 = 5;
    public static final int ENGINE_V10 = 6;
    public static final int ENGINE_V12 = 7;
    public static final int ENGINE_ROTARY = 8;
    public static final int ENGINE_VOLVO_5 = 9;
    public static final int ENGINE_V6 = 10;
    public static final int ENGINE_TURBO_4 = 11;
    public static final int ENGINE_F1_V10 = 12;
    public static final int ENGINE_FUTURISTIC = 13;
    public static final int ENGINE_DIESEL_I6 = 14;
    public static final int ENGINE_FLAT_6 = 15;
    public static final int ENGINE_V8_TWIN_TURBO = 16;
    public static final int ENGINE_FUTURISTIC_B = 17;
    public static final int ENGINE_COUNT = 18;
    private static final String[] ENGINE_PROFILES = {
            "r3", "r4", "boxer", "r6", "v8flat", "v8", "v10", "v12", "13b", "volvo5", "v6", "r4t",
            "f1v10", "futuristic", "dieseli6", "flat6", "v8tt", "futuristicb"
    };
    private static final String[] ENGINE_NAMES = {
            "Inline 3", "I4 Hot Hatch", "Flat 4", "Inline 6", "V8 Flat", "V8 Cross",
            "V10", "V12", "Mazda 13B", "Volvo I5", "V6", "Turbo 4", "F1 V10", "Futuristic",
            "Diesel I6", "Flat 6", "TT V8", "Orbit EV"
    };
    public static final int TURBO_HAIR_DRYER = 0;
    public static final int TURBO_REALISTIC = 1;
    public static final int TURBO_FUTURISTIC = 2;
    public static final int SYNTH_ENGINE = 0;
    public static final int SYNTH_CLEAN_TONE = 1;
    public static final int SYNTH_NO_NOISE = 2;
    public static final int SYNTH_PULSE_ONLY = 3;
    public static final int SYNTH_RUMBLE_ONLY = 4;
    public static final int SYNTH_SAMPLED_V6 = 5;
    public static final int SYNTH_HYBRID_V6 = 6;
    public static final int SHIFT_STYLE_ECO = 0;
    public static final int SHIFT_STYLE_NORMAL = 1;
    public static final int SHIFT_STYLE_SPORTS = 2;
    public static final int SHIFT_STYLE_LIMITER = 3;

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
    private static final int[] sInertiaAdjust = new int[ENGINE_COUNT];
    private static final int[] sMaxRpm = new int[ENGINE_COUNT];
    private static final int[] sOutputGainAdjust = new int[ENGINE_COUNT];
    private static final int[] sLimiterAdjust = new int[ENGINE_COUNT];

    public static final int NONE = 0, TURBO = 1, SUPERCHARGER = 2;
    private static final int[] induction = new int[ENGINE_COUNT], blowoff = new int[ENGINE_COUNT],
            blower = new int[ENGINE_COUNT], pulley = new int[ENGINE_COUNT],
            whine = new int[ENGINE_COUNT], turboGain = new int[ENGINE_COUNT],
            turboPeak = new int[ENGINE_COUNT], blowerPeak = new int[ENGINE_COUNT];
    private static final int[] DEFAULT_RATIOS = {236, 213, 222};
    private static boolean sTurbo = false;
    private static boolean sTurbo4 = true;
    private static boolean sTurboV8tt = true;
    private static boolean sTurboFlutter = false;
    private static int sTurboVolume = 70;
    private static int sMaxBoostPsi = 12;
    private static int sTurboType = TURBO_HAIR_DRYER;
    private static int sSynthMode = SYNTH_ENGINE;
    private static int sGearMode = 6;
    private static boolean sFollowDriveMode = true;
    private static int sShiftStyle = SHIFT_STYLE_NORMAL;
    private static boolean sAutoShiftSpeeds = true;
    private static int sShiftRpmPercent = 88;
    private static int sEarlyShiftThrottlePercent = 35;
    private static int sEarlyShiftRangePercent = 70;
    private static final float[] DEFAULT_SHIFT_SPEEDS = new float[]{30f, 55f, 82f, 112f, 140f, 165f};
    private static final float[][] sShiftSpeeds = new float[7][6];
    private static boolean sAutoStartOn = false;
    private static boolean sAutoStartDrive = false;
    private static boolean sStartSounds;
    private static final float[] sEngineVolume = new float[ENGINE_COUNT];
    private static boolean sLoggingEnabled = false;
    private static boolean sVerboseLogging = false;

    static {
        resetEngineDefaults();
    }

    private EngineConfig() {}

    public static void load(Context context) {
        SharedPreferences p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        synchronized (LOCK) {
            resetEngineDefaults();
            resetShiftDefaults();
            int oldLayout = p.getInt("engine_layout", p.getInt("cylinders", 4) == 3 ? ENGINE_3_CYL : ENGINE_STRAIGHT_4);
            // Old slot 4 was V6; do not silently reinterpret it as flat-plane V8.
            int migrated = oldLayout == 4 ? ENGINE_STRAIGHT_6 : oldLayout == 8 ? ENGINE_STRAIGHT_4 : oldLayout;
            sEngineLayout = clampEngineLayout(p.getInt("synth_engine_layout", migrated));
            boolean legacySmooth = p.getBoolean("smooth", true);
            boolean legacyLumpyCam = p.getBoolean("lumpy_cam", false);
            boolean legacyLumpyIdle = p.getBoolean("lumpy_idle", false);
            int legacyPitch = p.getInt("pitch_adjust", 0);
            int legacyFiring = p.getInt("firing_speed_adjust", 0);
            for (int i = 0; i < ENGINE_COUNT; i++) {
                sSmooth[i] = p.getBoolean(key("smooth", i), legacySmooth);
                sLumpyCam[i] = p.getBoolean(key("synth_lumpy_cam", i), false);
                sLumpyIdle[i] = p.getBoolean(key("synth_lumpy_idle", i), false);
                sSmooth[i] = !sLumpyCam[i];
                sPitchAdjust[i] = clampAdjust(p.getInt(key("pitch_adjust", i), legacyPitch));
                sFiringSpeedAdjust[i] = clampAdjust(p.getInt(key("firing_speed_adjust", i), legacyFiring));
                sRumbleAdjust[i] = clampAdjust(p.getInt(key("rumble_adjust", i), 0));
                sExhaustToneAdjust[i] = clampAdjust(p.getInt(key("exhaust_tone_adjust", i), 0));
                sPulseSharpnessAdjust[i] = clampAdjust(p.getInt(key("pulse_sharpness_adjust", i), 0));
                sIdleLopeAdjust[i] = clampAdjust(p.getInt(key("idle_lope_adjust", i), 0));
                sRaspAdjust[i] = clampAdjust(p.getInt(key("rasp_adjust", i), 0));
                sInertiaAdjust[i] = clampAdjust(p.getInt(key("inertia_adjust", i), 0));
                // v0.1.92: the Max RPM knob was removed (0.1.88), so any persisted
                // value is dead config that would freeze old ceilings and defeat the
                // bank-matched limits. Always take the current bank-matched default.
                sMaxRpm[i] = clampMaxRpm(p.getInt(key("synth_max_rpm", i), defaultMaxRpm(i)));
                sOutputGainAdjust[i] = clampAdjust(p.getInt(key("output_gain_adjust", i), 0));
                sLimiterAdjust[i] = clampAdjust(p.getInt(key("limiter_adjust", i), 0));
            }
            sTurbo = p.getBoolean("turbo", false);
            sTurbo4 = p.getBoolean("turbo4_enabled", true);
            sTurboV8tt = p.getBoolean("turbo_v8tt_enabled", true);
            sTurboType = clampTurboType(p.getInt("turbo_type", TURBO_HAIR_DRYER));
            sTurboFlutter = p.getBoolean("turbo_flutter", false);
            sTurboVolume = clampPercent(p.getInt("turbo_volume_pct", 70), 0, 100);
            sMaxBoostPsi = clampPsi(p.getInt("turbo_psi", 12));
            sSynthMode = SYNTH_ENGINE;
            sGearMode = clampGearMode(p.getInt("gear_mode", 6));
            sFollowDriveMode = p.getBoolean("synth_follow_drive", true);
            sShiftStyle = clampShiftStyle(p.getInt("shift_style", SHIFT_STYLE_NORMAL));
            sAutoShiftSpeeds = p.getBoolean("auto_shift_speeds", true);
            sShiftRpmPercent = clampPercent(p.getInt("shift_rpm_percent", 88), 45, 100);
            sEarlyShiftThrottlePercent = clampPercent(p.getInt("early_shift_throttle_percent", 35), 5, 95);
            sEarlyShiftRangePercent = clampPercent(p.getInt("early_shift_range_percent", 70), 35, 100);
            sAutoStartOn = p.getBoolean("auto_start_on", false);
            sAutoStartDrive = p.getBoolean("auto_start_drive", false);
            sStartSounds = p.getBoolean("start_stop_sounds", false);
            float legacyVolume = Math.max(0, Math.min(5,
                    p.getFloat("synth_volume", p.getFloat("car_volume", 0.65f) == 0 ? 0 : 2f)));
            for (int i = 0; i < ENGINE_COUNT; i++) {
                boolean legacyTurbo = i == ENGINE_TURBO_4 ? sTurbo4 : i == ENGINE_V8_TWIN_TURBO ? sTurboV8tt : sTurbo;
                induction[i] = clampPercent(p.getInt(key("induction", i), legacyTurbo ? TURBO : NONE), 0, 2);
                blowoff[i] = clampPercent(p.getInt(key("blowoff", i), sTurboFlutter ? 1 : 0), 0, 3);
                blower[i] = clampPercent(p.getInt(key("blower", i), 0), 0, 2);
                pulley[i] = clampPercent(p.getInt(key("pulley", i), DEFAULT_RATIOS[blower[i]]), 100, 350);
                whine[i] = clampPercent(p.getInt(key("whine", i), 65), 0, 100);
                turboGain[i] = clampPercent(p.getInt(key("turbo_gain", i), sTurboVolume), 0, 100);
                turboPeak[i] = clampPercent(p.getInt(key("turbo_peak", i), p.contains("turbo_psi") ?
                        Math.round(sMaxBoostPsi / 1.45f) : 10), 1, 10);
                blowerPeak[i] = clampPercent(p.getInt(key("blower_peak", i), 8), 1, 10);
                sEngineVolume[i] = Math.max(0, Math.min(5,
                        p.getFloat(key("engine_volume", i), legacyVolume)));
            }
            sLoggingEnabled = p.getBoolean("logging_enabled", false);
            sVerboseLogging = p.getBoolean("verbose_logging", false);
            int[] gearModes = {4, 5, 6};
            for (int mode : gearModes) {
                for (int i = 0; i < sShiftSpeeds[mode].length; i++) {
                    float legacy = p.getFloat("shift_" + i, sShiftSpeeds[mode][i]);
                    sShiftSpeeds[mode][i] = p.getFloat(shiftKey(mode, i), legacy);
                }
            }
        }
    }

    public static void save(Context context) {
        SharedPreferences.Editor e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        synchronized (LOCK) {
            e.putInt("engine_layout", sEngineLayout);
            e.putInt("synth_engine_layout", sEngineLayout);
            for (int i = 0; i < ENGINE_COUNT; i++) {
                e.putBoolean(key("smooth", i), sSmooth[i]);
                e.putBoolean(key("lumpy_cam", i), sLumpyCam[i]);
                e.putBoolean(key("lumpy_idle", i), sLumpyIdle[i]);
                e.putBoolean(key("synth_lumpy_cam", i), sLumpyCam[i]);
                e.putBoolean(key("synth_lumpy_idle", i), sLumpyIdle[i]);
                e.putInt(key("pitch_adjust", i), sPitchAdjust[i]);
                e.putInt(key("firing_speed_adjust", i), sFiringSpeedAdjust[i]);
                e.putInt(key("rumble_adjust", i), sRumbleAdjust[i]);
                e.putInt(key("exhaust_tone_adjust", i), sExhaustToneAdjust[i]);
                e.putInt(key("pulse_sharpness_adjust", i), sPulseSharpnessAdjust[i]);
                e.putInt(key("idle_lope_adjust", i), sIdleLopeAdjust[i]);
                e.putInt(key("rasp_adjust", i), sRaspAdjust[i]);
                e.putInt(key("inertia_adjust", i), sInertiaAdjust[i]);
                e.putInt(key("max_rpm", i), sMaxRpm[i]);
                e.putInt(key("synth_max_rpm", i), sMaxRpm[i]);
                e.putInt(key("output_gain_adjust", i), sOutputGainAdjust[i]);
                e.putInt(key("limiter_adjust", i), sLimiterAdjust[i]);
                e.putFloat(key("engine_volume", i), sEngineVolume[i]);
            }
            int active = sEngineLayout;
            e.putInt(key("induction", active), induction[active]);
            e.putInt(key("blowoff", active), blowoff[active]);
            e.putInt(key("blower", active), blower[active]);
            e.putInt(key("pulley", active), pulley[active]);
            e.putInt(key("whine", active), whine[active]);
            e.putInt(key("turbo_gain", active), turboGain[active]);
            e.putInt(key("turbo_peak", active), turboPeak[active]);
            e.putInt(key("blower_peak", active), blowerPeak[active]);
            e.putBoolean("turbo", sTurbo);
            e.putBoolean("turbo4_enabled", sTurbo4);
            e.putBoolean("turbo_v8tt_enabled", sTurboV8tt);
            e.putInt("turbo_type", sTurboType);
            e.putBoolean("turbo_flutter", sTurboFlutter);
            e.putInt("turbo_volume_pct", sTurboVolume);
            e.putInt("turbo_psi", sMaxBoostPsi);
            e.putInt("synth_mode", sSynthMode);
            e.putInt("gear_mode", sGearMode);
            e.putInt("shift_style", sShiftStyle);
            e.putBoolean("auto_shift_speeds", sAutoShiftSpeeds);
            e.putInt("shift_rpm_percent", sShiftRpmPercent);
            e.putInt("early_shift_throttle_percent", sEarlyShiftThrottlePercent);
            e.putInt("early_shift_range_percent", sEarlyShiftRangePercent);
            e.putBoolean("auto_start_on", sAutoStartOn);
            e.putBoolean("auto_start_drive", sAutoStartDrive);
            e.putBoolean("start_stop_sounds", sStartSounds);
            float currentVolume = sEngineVolume[clampEngineLayout(sEngineLayout)];
            e.putFloat("car_volume", currentVolume);
            e.putFloat("synth_volume", currentVolume);
            e.remove("synth_cabin");
            e.remove("soundsim_cabin");
            e.putBoolean("synth_follow_drive", sFollowDriveMode);
            e.putBoolean("logging_enabled", sLoggingEnabled);
            e.putBoolean("verbose_logging", sVerboseLogging);
            int[] gearModes = {4, 5, 6};
            for (int mode : gearModes) {
                for (int i = 0; i < sShiftSpeeds[mode].length; i++) {
                    e.putFloat(shiftKey(mode, i), sShiftSpeeds[mode][i]);
                }
            }
        }
        e.apply();
    }

    public static Snapshot snapshot() {
        synchronized (LOCK) {
            int engine = clampEngineLayout(sEngineLayout);
            boolean turbo = supportsTurbo(engine) && induction[engine] == TURBO;
            boolean flutter = blowoff[engine] == 1;
            return new Snapshot(
                    engine,
                    cylindersForLayout(engine),
                    sSmooth[engine],
                    sLumpyCam[engine],
                    sLumpyIdle[engine],
                    turbo,
                    sTurboType,
                    flutter,
                    turboGain[engine],
                    sMaxBoostPsi,
                    sSynthMode,
                    sPitchAdjust[engine],
                    sFiringSpeedAdjust[engine],
                    sRumbleAdjust[engine],
                    sExhaustToneAdjust[engine],
                    sPulseSharpnessAdjust[engine],
                    sIdleLopeAdjust[engine],
                    sRaspAdjust[engine],
                    sInertiaAdjust[engine],
                    sMaxRpm[engine],
                    sOutputGainAdjust[engine],
                    sLimiterAdjust[engine],
                    sGearMode,
                    sShiftStyle,
                    sAutoShiftSpeeds,
                    sShiftRpmPercent,
                    sEarlyShiftThrottlePercent,
                    sEarlyShiftRangePercent,
                    shiftCopyForMode(sGearMode),
                    sAutoStartOn,
                    sAutoStartDrive,
                    sEngineVolume[engine],
                    sLoggingEnabled,
                    sVerboseLogging);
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

    public static void setTurboEnabled(boolean enabled) { setInduction(enabled ? TURBO : NONE); }

    public static void setInduction(int mode) {
        synchronized (LOCK) {
            if (supportsTurbo(sEngineLayout)) induction[sEngineLayout] = clampPercent(mode, NONE, SUPERCHARGER);
        }
    }

    public static void setTurboFlutter(boolean flutter) { setBlowoff(flutter ? 1 : 0); }
    public static void setBlowoff(int style) {
        synchronized (LOCK) { blowoff[sEngineLayout] = clampPercent(style, 0, 3); }
    }

    public static void setBlower(int style) {
        synchronized (LOCK) {
            int i = sEngineLayout;
            if (blower[i] == style) return;
            blower[i] = clampPercent(style, 0, 2);
            pulley[i] = DEFAULT_RATIOS[blower[i]];
        }
    }

    public static void setPulley(int value) {
        synchronized (LOCK) { pulley[sEngineLayout] = clampPercent(value, 100, 350); }
    }

    public static void setPeak(int tenths) {
        synchronized (LOCK) {
            int i = sEngineLayout;
            (induction[i] == SUPERCHARGER ? blowerPeak : turboPeak)[i] = clampPercent(tenths, 1, 10);
        }
    }

    public static void setWhine(int value) {
        synchronized (LOCK) { whine[sEngineLayout] = clampPercent(value, 0, 100); }
    }

    public static void setTurboVolume(int volume) {
        synchronized (LOCK) { turboGain[sEngineLayout] = clampPercent(volume, 0, 100); }
    }

    public static void setMaxBoostPsi(int psi) {
        synchronized (LOCK) {
            sMaxBoostPsi = clampPsi(psi);
        }
    }

    public static int getMaxBoostPsi() {
        synchronized (LOCK) {
            return sMaxBoostPsi;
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

    public static void setInertiaAdjust(int inertiaAdjust) {
        setCurrentAdjust(sInertiaAdjust, inertiaAdjust);
    }

    public static void setMaxRpm(int maxRpm) {
        synchronized (LOCK) {
            sMaxRpm[clampEngineLayout(sEngineLayout)] = clampMaxRpm(maxRpm);
        }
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

    public static void setShiftStyle(int shiftStyle) {
        synchronized (LOCK) {
            sShiftStyle = clampShiftStyle(shiftStyle);
        }
    }

    public static void setAutoShiftSpeeds(boolean autoShiftSpeeds) {
        synchronized (LOCK) {
            sAutoShiftSpeeds = autoShiftSpeeds;
        }
    }

    public static void setShiftSpeed(int index, float speedKmh) {
        int mode = clampGearMode(sGearMode);
        if (mode == 0 || index < 0 || index >= sShiftSpeeds[mode].length) return;
        synchronized (LOCK) {
            sShiftSpeeds[mode][index] = Math.max(5f, Math.min(220f, speedKmh));
        }
    }

    public static void setShiftRpmPercent(int percent) {
        synchronized (LOCK) {
            sShiftRpmPercent = clampPercent(percent, 45, 100);
        }
    }

    public static void setEarlyShiftThrottlePercent(int percent) {
        synchronized (LOCK) {
            sEarlyShiftThrottlePercent = clampPercent(percent, 5, 95);
        }
    }

    public static void setEarlyShiftRangePercent(int percent) {
        synchronized (LOCK) {
            sEarlyShiftRangePercent = clampPercent(percent, 35, 100);
        }
    }

    public static void setStartSounds(boolean enabled) {
        synchronized (LOCK) { sStartSounds = enabled; }
    }

    public static void setAutoStart(boolean autoStartOn, boolean autoStartDrive) {
        synchronized (LOCK) {
            sAutoStartOn = autoStartOn;
            sAutoStartDrive = autoStartDrive;
        }
    }

    public static void setCarVolume(float carVolume) {
        synchronized (LOCK) {
            sEngineVolume[clampEngineLayout(sEngineLayout)] = Math.max(0, Math.min(5, carVolume));
        }
    }

    public static void setLogging(boolean loggingEnabled, boolean verboseLogging) {
        synchronized (LOCK) {
            sLoggingEnabled = loggingEnabled;
            sVerboseLogging = verboseLogging && loggingEnabled;
        }
    }

    public static final class Snapshot {
        public final boolean followDriveMode;
        public final int engineLayout;
        public final int cylinders;
        public final boolean smooth;
        public final boolean lumpyCam;
        public final boolean lumpyIdle;
        public final int inductionMode, blowoffStyle, blowerStyle, whineVolume, pulleyRatio, peakTenths;
        public final boolean turbo;
        public final int turboType;
        public final boolean turboFlutter;
        public final int turboVolume;
        public final int maxBoostPsi;
        public final int synthMode;
        public final int pitchAdjust;
        public final int firingSpeedAdjust;
        public final int rumbleAdjust;
        public final int exhaustToneAdjust;
        public final int pulseSharpnessAdjust;
        public final int idleLopeAdjust;
        public final int raspAdjust;
        public final int inertiaAdjust;
        public final int maxRpm;
        public final int outputGainAdjust;
        public final int limiterAdjust;
        public final int gearMode;
        public final int shiftStyle;
        public final boolean autoShiftSpeeds;
        public final int shiftRpmPercent;
        public final int earlyShiftThrottlePercent;
        public final int earlyShiftRangePercent;
        public final float[] shiftSpeeds;
        public final boolean autoStartOn;
        public final boolean autoStartDrive;
        public final boolean startSounds;
        public final float carVolume;
        public final boolean loggingEnabled;
        public final boolean verboseLogging;

        Snapshot(int engineLayout, int cylinders, boolean smooth, boolean lumpyCam, boolean lumpyIdle, boolean turbo,
                 int turboType, boolean turboFlutter, int turboVolume, int maxBoostPsi, int synthMode, int pitchAdjust, int firingSpeedAdjust, int rumbleAdjust, int exhaustToneAdjust,
                 int pulseSharpnessAdjust, int idleLopeAdjust, int raspAdjust, int inertiaAdjust, int maxRpm, int outputGainAdjust,
                 int limiterAdjust, int gearMode, int shiftStyle, boolean autoShiftSpeeds, int shiftRpmPercent, int earlyShiftThrottlePercent, int earlyShiftRangePercent,
                 float[] shiftSpeeds, boolean autoStartOn, boolean autoStartDrive,
                 float carVolume, boolean loggingEnabled, boolean verboseLogging) {
            this.engineLayout = engineLayout;
            this.followDriveMode = sFollowDriveMode;
            this.cylinders = cylinders;
            this.smooth = smooth;
            this.lumpyCam = lumpyCam;
            this.lumpyIdle = lumpyIdle;
            inductionMode = supportsTurbo(engineLayout) ? induction[engineLayout] : NONE;
            blowoffStyle = blowoff[engineLayout];
            blowerStyle = blower[engineLayout];
            whineVolume = whine[engineLayout];
            pulleyRatio = pulley[engineLayout];
            peakTenths = (inductionMode == SUPERCHARGER ? blowerPeak : turboPeak)[engineLayout];
            this.turbo = turbo;
            this.turboType = turboType;
            this.turboFlutter = turboFlutter;
            this.turboVolume = turboVolume;
            this.maxBoostPsi = maxBoostPsi;
            this.synthMode = synthMode;
            this.pitchAdjust = pitchAdjust;
            this.firingSpeedAdjust = firingSpeedAdjust;
            this.rumbleAdjust = rumbleAdjust;
            this.exhaustToneAdjust = exhaustToneAdjust;
            this.pulseSharpnessAdjust = pulseSharpnessAdjust;
            this.idleLopeAdjust = idleLopeAdjust;
            this.raspAdjust = raspAdjust;
            this.inertiaAdjust = inertiaAdjust;
            this.maxRpm = maxRpm;
            this.outputGainAdjust = outputGainAdjust;
            this.limiterAdjust = limiterAdjust;
            this.gearMode = gearMode;
            this.shiftStyle = shiftStyle;
            this.autoShiftSpeeds = autoShiftSpeeds;
            this.shiftRpmPercent = shiftRpmPercent;
            this.earlyShiftThrottlePercent = earlyShiftThrottlePercent;
            this.earlyShiftRangePercent = earlyShiftRangePercent;
            this.shiftSpeeds = shiftSpeeds;
            this.autoStartOn = autoStartOn;
            this.autoStartDrive = autoStartDrive;
            this.startSounds = sStartSounds;
            this.carVolume = carVolume;
            this.loggingEnabled = loggingEnabled;
            this.verboseLogging = verboseLogging;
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
            sInertiaAdjust[i] = 0;
            sMaxRpm[i] = defaultMaxRpm(i);
            sOutputGainAdjust[i] = 0;
            sLimiterAdjust[i] = 0;
            sEngineVolume[i] = 2f;
        }
    }

    private static void resetShiftDefaults() {
        float[][] defaults = {
                null,
                null,
                null,
                null,
                {32f, 62f, 96f, 132f, 160f, 185f},
                {26f, 50f, 76f, 106f, 138f, 170f},
                {22f, 42f, 64f, 90f, 120f, 152f}
        };
        for (int mode = 0; mode < sShiftSpeeds.length; mode++) {
            for (int i = 0; i < sShiftSpeeds[mode].length; i++) {
                if (mode >= 4 && mode <= 6) {
                    sShiftSpeeds[mode][i] = defaults[mode][i];
                } else {
                    sShiftSpeeds[mode][i] = DEFAULT_SHIFT_SPEEDS[i];
                }
            }
        }
    }

    private static float[] shiftCopyForMode(int gearMode) {
        int mode = clampGearMode(gearMode);
        float[] source = mode == 0 ? DEFAULT_SHIFT_SPEEDS
                : sAutoShiftSpeeds ? automaticShiftSpeeds(mode, sShiftStyle, sShiftRpmPercent)
                : sShiftSpeeds[mode];
        return new float[]{source[0], source[1], source[2], source[3], source[4], source[5]};
    }

    private static float[] automaticShiftSpeeds(int gearMode, int shiftStyle, int shiftRpmPercent) {
        // v0.1.57: Euro-gearbox progression - short low gears, step ratios
        // that narrow toward long overdrive top gears. Values are the shift
        // speeds you observe at moderate pedal; the synth stretches them at
        // full pedal and shortens them on a light pedal.
        float[] base;
        if (gearMode == 4) {
            base = new float[]{24f, 47f, 78f, 118f, 150f, 180f};
        } else if (gearMode == 5) {
            base = new float[]{20f, 39f, 62f, 90f, 124f, 156f};
        } else if (gearMode == 6) {
            base = new float[]{18f, 33f, 51f, 73f, 100f, 132f};
        } else {
            base = DEFAULT_SHIFT_SPEEDS;
        }

        // Eco = taller gearing (relaxed cruise revs), Sports = closer,
        // shorter gearing that keeps the engine higher in the range. The
        // stretch grows toward the top gears, like real eco overdrives.
        float styleScale;
        float topStretch;
        switch (shiftStyle) {
            case SHIFT_STYLE_ECO:
            case SHIFT_STYLE_SPORTS:
                // v0.1.65: identical ratios in every mode; the shift STYLE only
                // changes throttle response, never the gearing.
                styleScale = 1.00f;
                topStretch = 1.00f;
                break;
            case SHIFT_STYLE_NORMAL:
            default:
                styleScale = 1.00f;
                topStretch = 1.00f;
                break;
        }
        float[] result = new float[6];
        for (int i = 0; i < 6; i++) {
            float progress = i / 5f;
            float scale = styleScale * (1f + (topStretch - 1f) * progress);
            result[i] = clampShiftSpeed(base[i] * scale);
        }
        return result;
    }

    private static void setCurrentAdjust(int[] values, int value) {
        synchronized (LOCK) {
            values[clampEngineLayout(sEngineLayout)] = clampAdjust(value);
        }
    }

    private static String key(String base, int engine) {
        return base + "_" + engine;
    }

    private static String shiftKey(int gearMode, int index) {
        return "shift_" + gearMode + "_" + index;
    }

    private static float clamp01(float value) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(0f, Math.min(1f, value));
    }

    private static int clampAdjust(int value) {
        return Math.max(-10, Math.min(10, value));
    }

    private static int clampMaxRpm(int value) {
        return Math.max(3000, Math.min(19000, value));
    }

    private static int clampPercent(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampShiftSpeed(float speedKmh) {
        return Math.max(5f, Math.min(220f, speedKmh));
    }

    private static int defaultMaxRpm(int engineLayout) {
        if (engineLayout == ENGINE_TURBO_4) return 6500;
        if (engineLayout == ENGINE_V6) return 7000;
        if (engineLayout == ENGINE_F1_V10) return 18000;
        if (engineLayout == ENGINE_FUTURISTIC || engineLayout == ENGINE_FUTURISTIC_B) return 9000;
        if (engineLayout == ENGINE_DIESEL_I6) return 4800;
        if (engineLayout == ENGINE_FLAT_6) return 7800;
        if (engineLayout == ENGINE_V8_TWIN_TURBO) return 7000;
        return engineLayout == ENGINE_ROTARY ? 9000 : engineLayout == ENGINE_VOLVO_5 ? 7000 : 8000;
    }

    /** Character knobs that only apply to the combustion EngineSynth path. */
    public static boolean supportsCombustionCharacter(int engineLayout) {
        int engine = clampEngineLayout(engineLayout);
        return engine != ENGINE_FUTURISTIC && engine != ENGINE_FUTURISTIC_B;
    }

    /** F1 V10 and Futuristic voices have no turbo/flutter path. */
    public static boolean supportsTurbo(int engineLayout) {
        int engine = clampEngineLayout(engineLayout);
        return engine != ENGINE_F1_V10 && engine != ENGINE_FUTURISTIC && engine != ENGINE_FUTURISTIC_B;
    }

    public static void setFollowDriveMode(boolean enabled) { synchronized (LOCK) { sFollowDriveMode = enabled; } }

    public static String engineProfileName(int engineLayout) {
        return ENGINE_PROFILES[clampEngineLayout(engineLayout)];
    }

    public static String engineName(int engineLayout) {
        return ENGINE_NAMES[clampEngineLayout(engineLayout)];
    }

    private static int clampPsi(int value) {
        // v0.1.63: Max boost PSI slider range.
        return Math.max(4, Math.min(30, value));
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

    private static int clampShiftStyle(int value) {
        if (value < SHIFT_STYLE_ECO || value > SHIFT_STYLE_LIMITER) {
            return SHIFT_STYLE_NORMAL;
        }
        return value;
    }

    private static int clampGearMode(int value) {
        // 0 = no gearbox (direct drive). 6 = locked six-speed used with shift styles.
        if (value == 0 || value == 6) return value;
        if (value == 4 || value == 5) return value; // keep reading old prefs without crashing
        return 6;
    }

    public static boolean hasGearbox(int gearMode) {
        return clampGearMode(gearMode) != 0;
    }

    private static int clampEngineLayout(int engineLayout) {
        if (engineLayout < ENGINE_3_CYL || engineLayout >= ENGINE_COUNT) {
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
            case ENGINE_DIESEL_I6:
            case ENGINE_FLAT_6:
                return 6;
            case ENGINE_V8_FLAT:
            case ENGINE_V8:
            case ENGINE_V8_TWIN_TURBO:
                return 8;
            case ENGINE_V10:
            case ENGINE_F1_V10:
                return 10;
            case ENGINE_V12:
                return 12;
            case ENGINE_ROTARY:
                return 2;
            case ENGINE_VOLVO_5:
                return 5;
            case ENGINE_FUTURISTIC:
            case ENGINE_FUTURISTIC_B:
                return 0;
            default:
                return 4;
        }
    }
}
