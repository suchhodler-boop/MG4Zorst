package com.mg4.zorst.audio;

import com.mg4.zorst.telemetry.DriveSignal;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.SignalState;

import java.util.Random;

public final class ZorstSynthEngine {
    private static final float TWO_PI = (float) (Math.PI * 2.0);

    private final int mSampleRate;
    private final Random mRandom = new Random(0x4d47345a);

    private float mRpm = 900f;
    private float mCyclePhase = 0f;
    private float mSubPhase = 0f;
    private float mRumblePhase = 0f;
    private float mNoiseLow = 0f;
    private float mNoiseState = 0f;
    private float mExhaustResonance = 0f;
    private float mCabinBoom = 0f;
    private float mRumbleState = 0f;
    private float mBodyState = 0f;
    private float mLimiter = 0f;
    private float mBoost = 0f;
    private float mTurboPhase = 0f;
    private float mTurboWhistlePhase = 0f;
    private float mTurboAir = 0f;
    private float mTurboWind = 0f;
    private float mTurboBand = 0f;
    private float mTurboPressure = 0f;
    private float mTurboSpool = 0f;
    private float mFlutterAir = 0f;
    private float mFlutterThump = 0f;
    private float mFlutterBody = 0f;
    private float mFlutterPhase = 0f;
    private float mFlutterGatePhase = 0f;
    private float mFlutterAmp = 0f;
    private int mFlutterSamples = 0;
    private float mLastThrottle = 0f;
    private float mLastRegen = 0f;
    private float mEventAmp = 1f;
    private float mLopePhase = 0f;
    private float mIdleDriftRpm = 0f;
    private float mIdleDriftTargetRpm = 0f;
    private int mIdleDriftSamples = 0;
    private int mCurrentGear = 1;

    public ZorstSynthEngine(int sampleRate) {
        mSampleRate = sampleRate;
    }

    public int render(short[] out, int frames) {
        DriveSignal signal = SignalState.getSignal();
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        float master = SignalState.getMasterVolume();
        float character = config.smooth ? 0.25f : 0.55f;
        float pitchScale = (float) Math.pow(2.0, config.pitchAdjust / 24.0);
        float firingScale = (float) Math.pow(2.0, config.firingSpeedAdjust / 24.0);

        float throttle = signal.ready ? signal.throttle01 : 0f;
        float regen = signal.ready ? signal.regen01 : 0f;
        float speed = signal.ready ? signal.speedKmh : 0f;
        float overrun = throttle < 0.05f ? regen : 0f;
        float load = Math.max(throttle, overrun * 0.35f);

        updateVirtualGear(config, speed, throttle);
        float gearRatio = gearRatio(config.gearMode, mCurrentGear);
        float gearRpm = config.gearMode == 0 ? 0f : speed * gearRatio;
        float speedRpm = 860f + (config.gearMode == 0 ? speed * (25f + character * 5f) : gearRpm * 0.94f);
        float loadRpm = throttle * (360f + speed * (3.2f + character * 0.8f));
        float overrunRpm = overrun * (70f + speed * 1.2f);
        float targetRpm = (speedRpm + loadRpm + overrunRpm) * pitchScale;

        if (speed < 1.5f) {
            float freeRev = (850f + throttle * (3350f + character * 620f)) * pitchScale;
            targetRpm = Math.max(speedRpm, freeRev);
        }
        targetRpm = clamp(targetRpm, 780f, 5200f + character * 550f);

        float lumpy = (config.lumpyCam ? 0.20f : 0f) + (config.lumpyIdle && speed < 3f ? 0.40f : 0f);
        boolean lumpyIdleActive = (config.lumpyCam || config.lumpyIdle) && speed < 4f && throttle < 0.08f;
        float idleLope = lumpyIdleActive ? 1f : 0f;
        float rpmSmooth = targetRpm > mRpm ? (0.00055f + throttle * 0.00075f) : 0.00030f;
        updateTurbo(config, throttle, regen, mRpm);

        float masterGain = master * 2.55f;
        for (int i = 0; i < frames; i++) {
            mRpm += (targetRpm - mRpm) * rpmSmooth;

            mLopePhase += (2.0f + lumpy * 0.45f) / mSampleRate;
            mLopePhase -= (int) mLopePhase;
            float lopeWave = (float) Math.sin(mLopePhase * TWO_PI)
                    + 0.28f * (float) Math.sin((mLopePhase * 0.53f + 0.18f) * TWO_PI);
            if (lumpyIdleActive) {
                updateIdleDrift();
            } else {
                mIdleDriftRpm += (0f - mIdleDriftRpm) * 0.00035f;
            }
            float audioRpm = Math.max(820f, mRpm
                    + lopeWave * idleLope * (42f + lumpy * 26f)
                    + mIdleDriftRpm * idleLope);
            float pulseRpm = audioRpm * layoutPulseRate(config.engineLayout) * firingScale;

            mCyclePhase += (pulseRpm / 120f) / mSampleRate;
            if (mCyclePhase >= 1f) {
                mCyclePhase -= (int) mCyclePhase;
                float randomSkew = ((mRandom.nextFloat() * 2f) - 1f) * lumpy * 0.055f;
                mEventAmp = clamp(1f + randomSkew + lopeWave * idleLope * 0.045f, 0.86f, 1.14f);
            }

            mSubPhase += (audioRpm / 120f) / mSampleRate;
            mSubPhase -= (int) mSubPhase;
            mRumblePhase += (audioRpm / 170f) / mSampleRate;
            mRumblePhase -= (int) mRumblePhase;

            float pulse = enginePulse(config.engineLayout, mCyclePhase, lumpy) * mEventAmp;
            float layoutSub = layoutSubScale(config.engineLayout);
            float layoutRumble = layoutRumbleScale(config.engineLayout);
            float layoutNoise = layoutNoiseScale(config.engineLayout);
            float idleClean = clamp((audioRpm - 820f) / 900f, 0.25f, 1f);
            float sub = (float) Math.sin(mSubPhase * TWO_PI) * layoutSub * (0.34f + load * 0.13f + overrun * 0.06f);
            float slowLump = ((float) Math.sin(mRumblePhase * TWO_PI)
                    + 0.45f * (float) Math.sin((mRumblePhase * 2.07f + 0.13f) * TWO_PI))
                    * layoutRumble * (0.14f + load * 0.04f + overrun * 0.06f + lumpy * 0.04f);

            float rawNoise = (mRandom.nextFloat() * 2f) - 1f;
            mNoiseLow += (rawNoise - mNoiseLow) * 0.028f;
            float highNoise = rawNoise - mNoiseLow;
            mNoiseState += (highNoise - mNoiseState) * (0.055f + character * 0.045f);
            float cylinderSmooth = clamp(3.6f / config.cylinders, 0.22f, 1.10f);
            float combustion = mNoiseState * pulse
                    * (0.026f + idleClean * 0.012f + load * 0.025f + overrun * 0.016f)
                    * cylinderSmooth * layoutNoise;

            float resonanceInput = pulse * 0.64f + combustion * 0.18f;
            mExhaustResonance += (resonanceInput - mExhaustResonance) * (0.027f + load * 0.037f);
            mCabinBoom += (sub - mCabinBoom) * 0.021f;
            mRumbleState += (slowLump - mRumbleState) * 0.015f;
            float rasp = bandLimitedRasp(mCyclePhase, audioRpm)
                    * layoutRaspScale(config.engineLayout)
                    * (0.001f + idleClean * 0.001f + character * 0.002f + load * 0.003f)
                    * cylinderSmooth;
            float turbo = renderTurbo(config, load);

            float bodyTarget = mExhaustResonance * (0.82f + load * 0.14f)
                    + mCabinBoom * 1.12f
                    + mRumbleState * 0.96f
                    + combustion
                    + rasp;
            mBodyState += (bodyTarget - mBodyState) * 0.085f;

            float sample = saturate((mBodyState + turbo) * masterGain * (signal.ready ? 1f : 0f)) * 1.32f;
            mLimiter = Math.max(Math.abs(sample), mLimiter * 0.999f);
            if (mLimiter > 0.985f) {
                sample *= 0.985f / mLimiter;
            }

            short pcm = (short) (sample * 32767f);
            out[i * 2] = pcm;
            out[i * 2 + 1] = pcm;
        }
        return frames * 2;
    }

    private void updateVirtualGear(EngineConfig.Snapshot config, float speed, float throttle) {
        if (config.gearMode == 0) {
            mCurrentGear = 1;
            return;
        }
        int maxGear = config.gearMode;
        while (mCurrentGear < maxGear && speed > config.shiftSpeeds[Math.min(mCurrentGear - 1, config.shiftSpeeds.length - 1)]) {
            mCurrentGear++;
        }
        while (mCurrentGear > 1 && speed < config.shiftSpeeds[Math.min(mCurrentGear - 2, config.shiftSpeeds.length - 1)] - (throttle < 0.1f ? 8f : 4f)) {
            mCurrentGear--;
        }
    }

    private static float gearRatio(int gearMode, int gear) {
        if (gearMode == 4) {
            float[] ratios = {74f, 47f, 34f, 26f};
            return ratios[Math.max(0, Math.min(gear - 1, ratios.length - 1))];
        }
        if (gearMode == 5) {
            float[] ratios = {82f, 57f, 42f, 32f, 25f};
            return ratios[Math.max(0, Math.min(gear - 1, ratios.length - 1))];
        }
        return 0f;
    }

    private void updateTurbo(EngineConfig.Snapshot config, float throttle, float regen, float rpm) {
        if (!config.turbo) {
            mBoost *= 0.992f;
            mTurboSpool *= 0.995f;
            mLastThrottle = throttle;
            mLastRegen = regen;
            return;
        }
        float rpmBoostGate = clamp((rpm - 1000f) / 2100f, 0f, 1f);
        float pedalGate = throttle > 0.04f ? clamp((throttle - 0.04f) / 0.96f, 0f, 1f) : 0f;
        float targetBoost = (float) Math.pow(pedalGate, 1.08f) * (0.18f + rpmBoostGate * 0.82f);
        float response = targetBoost > mBoost ? (0.0045f + throttle * 0.0120f) : 0.030f;
        mBoost += (targetBoost - mBoost) * response;
        mTurboSpool += (targetBoost - mTurboSpool) * (targetBoost > mTurboSpool ? 0.0028f : 0.014f);

        mLastThrottle = throttle;
        mLastRegen = regen;
    }

    private float renderTurbo(EngineConfig.Snapshot config, float load) {
        if (!config.turbo) return 0f;
        if (mBoost <= 0.01f) return 0f;
        switch (config.turboType) {
            case EngineConfig.TURBO_REALISTIC:
                return renderRealisticTurbo(load);
            case EngineConfig.TURBO_FUTURISTIC:
                return renderFuturisticTurbo(load);
            case EngineConfig.TURBO_HAIR_DRYER:
            default:
                return renderHairDryerTurbo(load);
        }
    }

    private float renderHairDryerTurbo(float load) {
        float rawAir = (mRandom.nextFloat() * 2f) - 1f;
        float spool = clamp(mTurboSpool, 0f, 1f);
        float boost = clamp(mBoost, 0f, 1f);
        mTurboAir += (rawAir - mTurboAir) * (0.020f + spool * 0.050f);
        mTurboWind += (mTurboAir - mTurboWind) * (0.004f + spool * 0.010f);
        float highAir = mTurboAir - mTurboWind;
        mTurboBand += (highAir - mTurboBand) * (0.018f + spool * 0.035f);
        float compressorAir = highAir * 0.62f + mTurboBand * 0.95f;
        mTurboPressure += (boost - mTurboPressure) * 0.006f;

        mTurboPhase += (1.1f + spool * 2.6f) / mSampleRate;
        mTurboPhase -= (int) mTurboPhase;
        mTurboWhistlePhase += (360f + spool * 1720f + load * 260f) / mSampleRate;
        mTurboWhistlePhase -= (int) mTurboWhistlePhase;
        float swell = 0.72f + spool * 0.28f + (float) Math.sin(mTurboPhase * TWO_PI) * 0.035f;
        float whistle = (float) Math.sin(mTurboWhistlePhase * TWO_PI)
                + (float) Math.sin(mTurboWhistlePhase * TWO_PI * 1.97f) * 0.10f;
        float pressure = (float) Math.sqrt(mTurboPressure) * (0.22f + load * 0.38f);
        return (compressorAir * 1.45f + whistle * (0.11f + spool * 0.11f)) * pressure * swell;
    }

    private float renderRealisticTurbo(float load) {
        float rawAir = (mRandom.nextFloat() * 2f) - 1f;
        float spool = clamp(mTurboSpool, 0f, 1f);
        float boost = clamp(mBoost, 0f, 1f);
        mTurboAir += (rawAir - mTurboAir) * (0.010f + spool * 0.018f);
        mTurboWind += (mTurboAir - mTurboWind) * (0.0024f + spool * 0.0048f);
        float broadAir = mTurboAir * 0.60f + mTurboWind * 0.95f;
        float highAir = mTurboAir - mTurboWind;
        mTurboBand += (highAir - mTurboBand) * (0.008f + spool * 0.014f);
        mTurboPressure += (boost - mTurboPressure) * 0.0045f;

        mTurboPhase += (0.42f + spool * 1.25f) / mSampleRate;
        mTurboPhase -= (int) mTurboPhase;
        mTurboWhistlePhase += (190f + spool * 830f + load * 120f) / mSampleRate;
        mTurboWhistlePhase -= (int) mTurboWhistlePhase;
        float compressorTone = (float) Math.sin(mTurboWhistlePhase * TWO_PI)
                + (float) Math.sin((mTurboWhistlePhase * 1.48f + 0.17f) * TWO_PI) * 0.16f;
        float swell = 0.78f + spool * 0.24f + (float) Math.sin(mTurboPhase * TWO_PI) * 0.018f;
        float pressure = (float) Math.sqrt(mTurboPressure) * (0.30f + load * 0.44f);
        float air = broadAir * 1.05f + mTurboBand * 0.34f;
        return (air + compressorTone * (0.045f + spool * 0.090f)) * pressure * swell;
    }

    private float renderFuturisticTurbo(float load) {
        float rawAir = (mRandom.nextFloat() * 2f) - 1f;
        float spool = clamp(mTurboSpool, 0f, 1f);
        float boost = clamp(mBoost, 0f, 1f);
        mTurboAir += (rawAir - mTurboAir) * (0.018f + spool * 0.034f);
        mTurboWind += (mTurboAir - mTurboWind) * (0.004f + spool * 0.008f);
        mTurboPressure += (boost - mTurboPressure) * 0.007f;

        mTurboPhase += (0.8f + spool * 4.2f) / mSampleRate;
        mTurboPhase -= (int) mTurboPhase;
        mTurboWhistlePhase += (480f + spool * 2380f + load * 380f) / mSampleRate;
        mTurboWhistlePhase -= (int) mTurboWhistlePhase;
        float sweep = 1f + (float) Math.sin(mTurboPhase * TWO_PI) * 0.040f;
        float tone = (float) Math.sin(mTurboWhistlePhase * TWO_PI)
                + (float) Math.sin((mTurboWhistlePhase * 2.01f + 0.22f) * TWO_PI) * 0.20f
                + (float) Math.sin((mTurboWhistlePhase * 0.50f + 0.08f) * TWO_PI) * 0.12f;
        float air = (mTurboAir - mTurboWind) * 0.48f;
        float pressure = (float) Math.sqrt(mTurboPressure) * (0.18f + load * 0.34f);
        return (tone * (0.12f + spool * 0.16f) + air) * pressure * sweep;
    }

    private void updateIdleDrift() {
        if (mIdleDriftSamples <= 0) {
            mIdleDriftTargetRpm = ((mRandom.nextFloat() * 2f) - 1f) * 42f;
            mIdleDriftSamples = (int) (mSampleRate * (3f + mRandom.nextFloat() * 7f));
        }
        mIdleDriftSamples--;
        mIdleDriftRpm += (mIdleDriftTargetRpm - mIdleDriftRpm) * 0.00008f;
    }

    private static float enginePulse(int engineLayout, float phase, float lumpy) {
        int[] order = firingOrder(engineLayout);
        float[] bank = bankWeights(engineLayout);
        float[] offsets = firingOffsets(engineLayout);
        float sum = 0f;
        float runner = 0f;
        float width = pulseWidth(engineLayout, lumpy);
        for (int i = 0; i < order.length; i++) {
            float eventPhase = offsets[Math.min(i, offsets.length - 1)];
            int cylinder = order[i] - 1;
            float bankWeight = bank[Math.max(0, Math.min(cylinder, bank.length - 1))];
            float grouped = exhaustGroupWeight(engineLayout, i);
            float uneven = 1f + ((i % 2 == 0) ? lumpy * 0.16f : -lumpy * 0.12f);
            float attack = pulseAt(phase, eventPhase, width) * bankWeight * grouped * uneven;
            float tail = pulseAt(phase, eventPhase + width * 2.2f, width * 3.2f) * (0.20f + lumpy * 0.06f) * grouped;
            sum += attack + tail;
            runner += pulseAt(phase, eventPhase + bankWeight * 0.014f, width * 4.8f) * 0.070f * grouped;
        }
        return (sum + runner) * layoutPulseScale(engineLayout) / densityDivisor(order.length);
    }

    private static float[] firingOffsets(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return new float[]{0.000f, 0.333f, 0.667f};
            case EngineConfig.ENGINE_FLAT_4:
                return new float[]{0.000f, 0.245f, 0.500f, 0.755f};
            case EngineConfig.ENGINE_STRAIGHT_6:
                return new float[]{0.000f, 0.167f, 0.333f, 0.500f, 0.667f, 0.833f};
            case EngineConfig.ENGINE_V6:
                return new float[]{0.000f, 0.150f, 0.333f, 0.485f, 0.667f, 0.845f};
            case EngineConfig.ENGINE_V8:
                return new float[]{0.000f, 0.118f, 0.250f, 0.382f, 0.500f, 0.618f, 0.750f, 0.882f};
            case EngineConfig.ENGINE_V10:
                return new float[]{0.000f, 0.095f, 0.200f, 0.305f, 0.400f, 0.500f, 0.595f, 0.700f, 0.805f, 0.900f};
            case EngineConfig.ENGINE_V12:
                return new float[]{0.000f, 0.083f, 0.167f, 0.250f, 0.333f, 0.417f, 0.500f, 0.583f, 0.667f, 0.750f, 0.833f, 0.917f};
            case EngineConfig.ENGINE_STRAIGHT_4:
            default:
                return new float[]{0.000f, 0.250f, 0.500f, 0.750f};
        }
    }

    private static float exhaustGroupWeight(int engineLayout, int eventIndex) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return eventIndex == 0 ? 1.18f : eventIndex == 1 ? 0.92f : 1.05f;
            case EngineConfig.ENGINE_FLAT_4:
                return (eventIndex & 1) == 0 ? 1.22f : 0.82f;
            case EngineConfig.ENGINE_V6:
                return (eventIndex & 1) == 0 ? 1.16f : 0.88f;
            case EngineConfig.ENGINE_V8:
                return eventIndex == 1 || eventIndex == 5 ? 1.24f : eventIndex == 2 || eventIndex == 6 ? 0.86f : 1.02f;
            case EngineConfig.ENGINE_V10:
                return (eventIndex % 5 == 0 || eventIndex % 5 == 1) ? 1.12f : 0.96f;
            default:
                return 1f;
        }
    }

    private static float layoutPulseScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return 1.30f;
            case EngineConfig.ENGINE_FLAT_4:
                return 1.18f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 1.18f;
            case EngineConfig.ENGINE_V6:
                return 1.08f;
            case EngineConfig.ENGINE_V8:
                return 1.12f;
            case EngineConfig.ENGINE_V10:
                return 0.98f;
            case EngineConfig.ENGINE_V12:
                return 0.88f;
            default:
                return 1.10f;
        }
    }

    private static float layoutPulseRate(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 0.72f;
            case EngineConfig.ENGINE_STRAIGHT_4:
                return 0.92f;
            case EngineConfig.ENGINE_V8:
                return 0.78f;
            case EngineConfig.ENGINE_V10:
                return 0.70f;
            case EngineConfig.ENGINE_V12:
                return 0.64f;
            default:
                return 1.0f;
        }
    }

    private static float layoutSubScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return 1.20f;
            case EngineConfig.ENGINE_FLAT_4:
                return 1.12f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 1.34f;
            case EngineConfig.ENGINE_V8:
                return 1.28f;
            case EngineConfig.ENGINE_V10:
                return 1.12f;
            case EngineConfig.ENGINE_V12:
                return 1.04f;
            default:
                return 1.0f;
        }
    }

    private static float layoutRumbleScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return 1.24f;
            case EngineConfig.ENGINE_FLAT_4:
                return 1.28f;
            case EngineConfig.ENGINE_V6:
                return 1.14f;
            case EngineConfig.ENGINE_V8:
                return 1.36f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 1.30f;
            case EngineConfig.ENGINE_V10:
                return 1.12f;
            case EngineConfig.ENGINE_V12:
                return 1.02f;
            default:
                return 1.0f;
        }
    }

    private static float layoutRaspScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return 0.80f;
            case EngineConfig.ENGINE_STRAIGHT_4:
                return 0.82f;
            case EngineConfig.ENGINE_FLAT_4:
                return 0.92f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 0.46f;
            case EngineConfig.ENGINE_V8:
                return 0.62f;
            case EngineConfig.ENGINE_V10:
                return 0.70f;
            case EngineConfig.ENGINE_V12:
                return 0.44f;
            default:
                return 0.88f;
        }
    }

    private static float layoutNoiseScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
            case EngineConfig.ENGINE_FLAT_4:
                return 0.78f;
            case EngineConfig.ENGINE_STRAIGHT_6:
            case EngineConfig.ENGINE_V12:
                return 0.42f;
            case EngineConfig.ENGINE_V8:
                return 0.50f;
            case EngineConfig.ENGINE_STRAIGHT_4:
            case EngineConfig.ENGINE_V10:
                return 0.54f;
            default:
                return 0.68f;
        }
    }

    private static int[] firingOrder(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return new int[]{1, 3, 2};
            case EngineConfig.ENGINE_FLAT_4:
                return new int[]{1, 3, 2, 4};
            case EngineConfig.ENGINE_STRAIGHT_6:
                return new int[]{1, 5, 3, 6, 2, 4};
            case EngineConfig.ENGINE_V6:
                return new int[]{1, 4, 2, 5, 3, 6};
            case EngineConfig.ENGINE_V8:
                return new int[]{1, 8, 4, 3, 6, 5, 7, 2};
            case EngineConfig.ENGINE_V10:
                return new int[]{1, 10, 9, 4, 3, 6, 5, 8, 7, 2};
            case EngineConfig.ENGINE_V12:
                return new int[]{1, 7, 5, 11, 3, 9, 6, 12, 2, 8, 4, 10};
            case EngineConfig.ENGINE_STRAIGHT_4:
            default:
                return new int[]{1, 3, 4, 2};
        }
    }

    private static float[] bankWeights(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_FLAT_4:
                return new float[]{0.94f, 1.12f, 0.96f, 1.14f};
            case EngineConfig.ENGINE_V6:
                return new float[]{0.95f, 1.10f, 0.97f, 1.12f, 0.98f, 1.08f};
            case EngineConfig.ENGINE_V8:
                return new float[]{0.95f, 1.13f, 0.96f, 1.10f, 0.98f, 1.12f, 0.97f, 1.09f};
            case EngineConfig.ENGINE_V10:
                return new float[]{0.95f, 1.13f, 0.96f, 1.12f, 0.97f, 1.10f, 0.98f, 1.08f, 0.96f, 1.11f};
            case EngineConfig.ENGINE_V12:
                return new float[]{0.97f, 1.08f, 0.98f, 1.07f, 0.99f, 1.06f, 0.97f, 1.08f, 0.98f, 1.07f, 0.99f, 1.06f};
            default:
                return new float[]{1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f, 1f};
        }
    }

    private static float pulseWidth(int engineLayout, float lumpy) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return 0.044f + lumpy * 0.010f;
            case EngineConfig.ENGINE_FLAT_4:
                return 0.039f + lumpy * 0.008f;
            case EngineConfig.ENGINE_V8:
                return 0.030f + lumpy * 0.006f;
            case EngineConfig.ENGINE_V10:
                return 0.026f + lumpy * 0.005f;
            case EngineConfig.ENGINE_V12:
                return 0.024f + lumpy * 0.004f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 0.030f + lumpy * 0.006f;
            default:
                return 0.035f + lumpy * 0.007f;
        }
    }

    private static float densityDivisor(int cylinders) {
        return 1.32f + cylinders * 0.18f;
    }

    private static float pulseAt(float phase, float center, float width) {
        float wrapped = center - (float) Math.floor(center);
        float d = Math.abs(phase - wrapped);
        d = Math.min(d, 1f - d);
        float x = Math.max(0f, 1f - d / width);
        return x * x * (3f - 2f * x);
    }

    private static float bandLimitedRasp(float phase, float rpm) {
        float p = phase - (float) Math.floor(phase);
        float harmonic = (float) Math.sin(p * TWO_PI * 2f) * 0.18f
                + (float) Math.sin(p * TWO_PI * 3f) * 0.08f;
        float rpmGate = clamp((rpm - 2600f) / 3000f, 0f, 1f);
        return (float) Math.tanh(harmonic * rpmGate);
    }

    private static float saturate(float x) {
        return (float) Math.tanh(x * 1.08f);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
