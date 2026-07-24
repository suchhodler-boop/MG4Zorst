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
    private float mPulseState = 0f;
    private float mTestTonePhase = 0f;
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
    private float mTurboPsiNorm = 0f;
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
    private float mEventAmpTarget = 1f;
    private float mLopePhase = 0f;
    private float mIdleDriftRpm = 0f;
    private float mIdleDriftTargetRpm = 0f;
    private int mIdleDriftSamples = 0;
    private int mCurrentGear = 1;
    private int mShiftSamples = 0;
    private int mShiftDirection = 0;
    private int mShiftLockoutSamples = 0;
    private int mReverseGuardSamples = 0;
    private int mLastShiftDir = 0;
    private float mGearSpeedSmooth = 0f;
    private int mShiftLen = 1;
    private int mDebugFrames = 0;
    // v0.1.57: no two shifts are identical. Per-shift randomized shift
    // point, torque-cut depth, shift duration, and a post-shift RPM
    // settle/flare that decays away.
    private float mUpshiftJitterFrac = 0f;
    private float mShiftCutDepth = 1f;
    private float mShiftSettleRpm = 0f;
    // v0.1.58/60: turbo flutter state (event-based surge)
    private int mFlutterLen = 1;
    private int mFlutterEventTimer = 0;
    private int mFlutterEventAge = -1;
    private int mFlutterEventLen = 1;
    private float mFlutterEventGain = 0f;
    private float mFlutterChirp = 900f;
    // v0.1.61: swept-resonator turbo whistle (breathy, not zoomy)
    private float mTurboWzZ1 = 0f;
    private float mTurboWzZ2 = 0f;
    private float mTurboWzF = -1f;
    private float mTurboWzA1 = 0f;
    private float mTurboWzA2 = 0f;
    private float mTurboWzG = 0f;
    // v0.1.60: engine-sim sampled bed + speaker-safe output high-pass
    private final double[] mBedPhase = new double[8];
    private float mLoadSmooth = 0f;
    private float mOutHpX = 0f;
    private float mOutHpY = 0f;

    // v0.1.55: exhaust formant resonators (two-pole bandpass bank).
    // These model fixed acoustic pipe/body resonances that the firing pulses
    // excite, which is where most of a real exhaust's character comes from.
    private final float[] mResZ1 = new float[3];
    private final float[] mResZ2 = new float[3];
    private final float[] mResA1 = new float[3];
    private final float[] mResA2 = new float[3];
    private final float[] mResGain = new float[3];
    private final float[] mResWeight = new float[3];
    private int mResLayout = -1;
    // v0.1.55: colored combustion noise state (removes broadband fizz).
    private float mNoiseBpZ1 = 0f;
    private float mNoiseBpZ2 = 0f;
    // v0.1.55: target RPM slew to remove stepped/choppy decay from
    // block-rate telemetry and gear-change jumps.
    private float mTargetRpmSlew = 900f;
    // v0.1.55: per-firing-event variation so cycles are not machine-identical.
    private final float[] mEventAmpJit = new float[12];
    private final float[] mEventTimeJit = new float[12];
    private boolean mJitterInit = false;

    public ZorstSynthEngine(int sampleRate) {
        mSampleRate = sampleRate;
    }

    public int render(short[] out, int frames) {
        DriveSignal signal = SignalState.getSignal();
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        float master = SignalState.getMasterVolume();
        float character = config.smooth ? 0.25f : 0.55f;
        float pitchScale = (float) Math.pow(2.0, config.pitchAdjust / 24.0);
        float maxRpm = clamp(config.maxRpm * pitchScale, 2800f, 12500f);
        float firingScale = (float) Math.pow(2.0, config.firingSpeedAdjust / 24.0);
        float rumbleTune = clamp(0.68f + config.rumbleAdjust * 0.045f, 0.12f, 1.22f);
        float exhaustTune = clamp(1f + config.exhaustToneAdjust * 0.075f, 0.30f, 1.90f);
        float pulseSharp = clamp(1f + config.pulseSharpnessAdjust * 0.060f, 0.42f, 1.70f);
        float idleLopeTune = clamp(1f + config.idleLopeAdjust * 0.080f, 0.20f, 1.90f);
        float raspTune = clamp(1f + config.raspAdjust * 0.080f, 0.15f, 1.90f);
        float gainTune = (float) Math.pow(2.0, config.outputGainAdjust / 18.0);
        float limiterCeiling = clamp(0.985f + config.limiterAdjust * 0.006f, 0.90f, 0.995f);

        float throttle = signal.ready ? signal.throttle01 : 0f;
        float regen = signal.ready ? signal.regen01 : 0f;
        float speed = signal.ready ? signal.speedKmh : 0f;
        float overrun = throttle < 0.05f ? regen : 0f;
        float load = Math.max(throttle, overrun * 0.35f);
        float midLoadLift = 1f + 0.18f * (1f - Math.abs(load * 2f - 1f)) + load * 0.025f;

        float idleRpm = 850f * pitchScale;
        float usablePeak = idleRpm + (maxRpm - idleRpm) * (config.shiftRpmPercent / 100f);
        mShiftSettleRpm *= (float) Math.exp(-frames / (0.35f * mSampleRate));
        updateVirtualGear(config, speed, throttle, frames, idleRpm, usablePeak);
        float targetRpm;
        if (config.gearMode == 0) {
            float speedRpm = 860f + speed * (25f + character * 5f);
            float loadRpm = throttle * (360f + speed * (3.2f + character * 0.8f));
            float overrunRpm = overrun * (70f + speed * 1.2f);
            targetRpm = (speedRpm + loadRpm + overrunRpm) * pitchScale;
        } else {
            targetRpm = gearRpm(config, mCurrentGear, speed, idleRpm, usablePeak)
                    + throttle * (usablePeak - idleRpm) * 0.04f
                    + mShiftSettleRpm;
        }

        if (speed < 1.5f && config.gearMode == 0) {
            // Park/Neutral (or test): genuine free-rev to redline.
            float freeRev = idleRpm + throttle * (maxRpm - idleRpm) * (0.96f + character * 0.02f);
            targetRpm = Math.max(idleRpm, freeRev);
        } else if (config.gearMode != 0 && mCurrentGear <= 1 && speed < 25f) {
            // v0.1.63: converter-style launch flare in Drive. Off the line the
            // engine flares up with pedal like a torque converter multiplying,
            // then road speed takes over by ~25 km/h. This replaced the old
            // Park free-rev leaking into gear 1, which spiked to near-redline
            // at standstill then collapsed to the speed-based 1st-gear rpm the
            // instant the car rolled - the launch "wave" (rise->collapse->rise).
            float handIn = clamp(1f - speed / 25f, 0f, 1f);
            float flare = idleRpm + throttle * (usablePeak - idleRpm) * 0.88f * handIn;
            targetRpm = Math.max(targetRpm, flare);
        }
        targetRpm = clamp(targetRpm, 780f, maxRpm);

        float lumpy = ((config.lumpyCam ? 0.20f : 0f) + (config.lumpyIdle && speed < 3f ? 0.40f : 0f)) * idleLopeTune;
        boolean lumpyIdleActive = (config.lumpyCam || config.lumpyIdle) && speed < 4f && throttle < 0.08f;
        float idleLope = lumpyIdleActive ? 1f : 0f;
        float rpmSmooth = rpmSmoothing(config.inertiaAdjust, targetRpm, mRpm, throttle);
        updateTurbo(config, throttle, regen, mRpm);
        updateResonators(config.engineLayout);
        if (!mJitterInit) {
            for (int j = 0; j < mEventAmpJit.length; j++) {
                mEventAmpJit[j] = 1f;
                mEventTimeJit[j] = 0f;
            }
            mJitterInit = true;
        }
        int eventCount = firingOffsets(config.engineLayout).length;
        updateDebugStatus(config, signal, targetRpm, load, overrun, frames);

        float masterGain = master * 1.65f * gainTune;
        float turboGain = config.turboVolume / 70f;
        if (config.synthMode == EngineConfig.SYNTH_CLEAN_TONE) {
            return renderCleanTone(out, frames, signal.ready, masterGain, limiterCeiling, throttle, speed);
        }

        for (int i = 0; i < frames; i++) {
            // Slew the raw target first (~60 ms) so quantized speed telemetry
            // and gear-change jumps cannot step the audible RPM, then apply
            // the user-selected inertia on top.
            mTargetRpmSlew += (targetRpm - mTargetRpmSlew) * 0.00035f;
            mRpm += (mTargetRpmSlew - mRpm) * rpmSmooth;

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
                mEventAmpTarget = clamp(1f + randomSkew + lopeWave * idleLope * 0.045f, 0.86f, 1.14f);
                // Refresh per-cylinder-event variation once per engine cycle:
                // real engines never fire two identical cycles, and this is
                // what stops the pulse train sounding like a synth buzzer.
                float ampVar = 0.040f + lumpy * 0.11f;
                float timeVar = 0.0022f + lumpy * 0.009f;
                if (config.engineLayout == EngineConfig.ENGINE_ROTARY) {
                    ampVar += 0.05f;
                }
                for (int j = 0; j < eventCount && j < mEventAmpJit.length; j++) {
                    mEventAmpJit[j] = 1f + ((mRandom.nextFloat() * 2f) - 1f) * ampVar;
                    mEventTimeJit[j] = ((mRandom.nextFloat() * 2f) - 1f) * timeVar;
                }
                if (config.engineLayout == EngineConfig.ENGINE_ROTARY) {
                    // signature rotary idle chop: random weak/missed faces
                    // at closed throttle ("brap-brap"), and light overrun
                    // burble pops on lift while rolling.
                    int nFace = Math.max(1, Math.min(eventCount, mEventAmpJit.length));
                    if (speed < 4f && throttle < 0.10f) {
                        // v0.1.63: stronger idle brap - ~half the cycles knock a
                        // rotor face down to ~10%, and a quarter of those drop a
                        // second face a bit softer for the "brap-brap" stutter.
                        if (mRandom.nextFloat() < 0.50f) {
                            mEventAmpJit[mRandom.nextInt(nFace)] *= 0.10f;
                            if (mRandom.nextFloat() < 0.25f) {
                                mEventAmpJit[mRandom.nextInt(nFace)] *= 0.30f;
                            }
                        }
                    } else if (throttle < 0.05f && mRpm > 1800f && mRandom.nextFloat() < 0.22f) {
                        mEventAmpJit[mRandom.nextInt(nFace)] *= 1.55f;   // overrun burble pop
                    }
                }
            }
            mEventAmp += (mEventAmpTarget - mEventAmp) * (0.00045f + lumpy * 0.00020f);

            mSubPhase += (audioRpm / 120f) / mSampleRate;
            mSubPhase -= (int) mSubPhase;
            mRumblePhase += (audioRpm / 170f) / mSampleRate;
            mRumblePhase -= (int) mRumblePhase;

            float pulseRaw = enginePulse(config.engineLayout, mCyclePhase, lumpy, pulseSharp, audioRpm) * mEventAmp;
            mPulseState += (pulseRaw - mPulseState) * (0.090f + pulseSharp * 0.032f);
            float pulse = mPulseState * 0.82f + pulseRaw * 0.18f;
            float layoutSub = layoutSubScale(config.engineLayout);
            float layoutRumble = layoutRumbleScale(config.engineLayout);
            float layoutNoise = layoutNoiseScale(config.engineLayout);
            float idleClean = clamp((audioRpm - 820f) / 900f, 0.25f, 1f);
            float sub = (float) Math.sin(mSubPhase * TWO_PI) * layoutSub * rumbleTune * (0.16f + load * 0.025f + overrun * 0.030f);
            float slowLump = ((float) Math.sin(mRumblePhase * TWO_PI)
                    + 0.45f * (float) Math.sin((mRumblePhase * 2.07f + 0.13f) * TWO_PI))
                    * layoutRumble * rumbleTune * (0.058f + load * 0.010f + overrun * 0.030f + lumpy * 0.025f);

            float rawNoise = (mRandom.nextFloat() * 2f) - 1f;
            mNoiseLow += (rawNoise - mNoiseLow) * 0.010f;
            float highNoise = rawNoise - mNoiseLow;
            mNoiseState += (highNoise - mNoiseState) * (0.012f + character * 0.010f + pulseSharp * 0.003f);
            float cylinderSmooth = clamp(3.6f / config.cylinders, 0.22f, 1.10f);
            // Color the combustion noise through a ~1 kHz two-pole band so it
            // reads as exhaust gas texture instead of broadband digital hiss.
            float noiseBp = rawNoise * 0.04f + 1.9036f * mNoiseBpZ1 - 0.9216f * mNoiseBpZ2;
            mNoiseBpZ2 = mNoiseBpZ1;
            mNoiseBpZ1 = noiseBp;
            float combustion = (mNoiseState * 0.50f + noiseBp * 0.12f) * pulse
                    * (0.006f + idleClean * 0.004f + load * 0.010f + overrun * 0.006f)
                    * cylinderSmooth * layoutNoise * 1.55f;
            if (config.synthMode == EngineConfig.SYNTH_NO_NOISE) {
                combustion = 0f;
            }
            float resonanceInput = pulse * (0.50f + exhaustTune * 0.18f) + combustion * 0.12f;
            mExhaustResonance += (resonanceInput - mExhaustResonance) * (0.010f + load * 0.010f);
            // Excite the fixed exhaust formant bank with the transient part of
            // the pulse train (pulse minus its own smoothed state) plus a
            // little combustion noise, like gas slugs hitting the pipe.
            float exciter = (pulse - mPulseState * 0.55f) + combustion * 0.35f;
            float formant = 0f;
            for (int b = 0; b < 3; b++) {
                float y = exciter * mResGain[b] + mResA1[b] * mResZ1[b] + mResA2[b] * mResZ2[b];
                mResZ2[b] = mResZ1[b];
                mResZ1[b] = y;
                float loadLift = b == 2 ? (0.55f + load * 0.75f) : (0.85f + load * 0.25f);
                formant += y * mResWeight[b] * loadLift;
            }
            mCabinBoom += (sub - mCabinBoom) * 0.012f;
            mRumbleState += (slowLump - mRumbleState) * 0.010f;
            float rasp = bandLimitedRasp(mCyclePhase, audioRpm)
                    * layoutRaspScale(config.engineLayout)
                    * raspTune
                    * (0.0005f + idleClean * 0.0004f + character * 0.0008f + load * 0.0018f)
                    * cylinderSmooth;
            float turboCore = renderTurbo(config, load);
            float flutter = renderFlutter(config);
            // surge interrupts the charge airflow: duck the spool whoosh
            float turbo = (turboCore * (mFlutterSamples > 0 ? 0.25f : 1f) + flutter * 1.35f)
                    * turboGain;
            float shiftCut = 0f;
            float shiftBump = 0f;
            if (mShiftSamples > 0) {
                float shiftT = clamp(mShiftSamples / (float) mShiftLen, 0f, 1f);
                float shiftShape = (float) Math.sin(shiftT * Math.PI);
                shiftCut = (mShiftDirection > 0 ? 0.30f : 0.16f) * shiftShape * mShiftCutDepth;
                shiftBump = (mShiftDirection > 0 ? 0.009f : 0.005f) * shiftShape * mShiftCutDepth;
                mShiftSamples--;
            }

            if (config.synthMode == EngineConfig.SYNTH_NO_NOISE) {
                rasp = 0f;
                turbo = 0f;
            }

            float rawPulseBlend = pulse * (0.014f + pulseSharp * 0.010f);
            float directPulse = rawPulseBlend * (2.55f + load * 0.28f)
                    * layoutDirectPulseScale(config.engineLayout);
            float bodyScale = layoutBodyScale(config.engineLayout);
            float combustionLayer = combustion * 0.72f;
            float exhaustLayer = (mExhaustResonance * 0.30f + formant * 0.42f)
                    * exhaustTune * (0.72f + load * 0.08f);
            float rumbleLayer = (mCabinBoom * 0.34f + mRumbleState * 0.27f) * bodyScale;
            float intakeLayer = combustion * (0.26f + load * 0.24f);
            float raspLayer = rasp * 0.52f;
            float pulseLayer = directPulse * 0.72f;
            float bodyTarget = (pulseLayer
                    + exhaustLayer
                    + rumbleLayer
                    + intakeLayer
                    + combustionLayer
                    + raspLayer) * (0.96f + midLoadLift * 0.10f);
            // v0.1.56: loudness tracks revs like a real exhaust. The formant
            // bank naturally booms at low revs (dense harmonics around the low
            // band) and thins out up top, so tilt the other way: quieter at
            // idle, noticeably louder toward max RPM (also fights road noise).
            float rpmNorm = clamp((mRpm - idleRpm) / Math.max(1f, maxRpm - idleRpm), 0f, 1f);
            float revGain = 0.72f + 0.78f * rpmNorm;
            bodyTarget *= revGain;
            if (config.synthMode == EngineConfig.SYNTH_SAMPLED_V6 && SampleBank.isLoaded()) {
                // engine-sim bed: crossfade the coast and power rails at the
                // live RPM; rails blend with smoothed load.
                mLoadSmooth += (load - mLoadSmooth) * 0.00014f;
                float lm = clamp(mLoadSmooth, 0f, 1f);
                float pw = (float) Math.sqrt(lm);
                float cw = (float) Math.sqrt(1f - lm);
                float bed = railSample(SampleBank.POWER_RPM, 1, mRpm) * pw
                        + railSample(SampleBank.COAST_RPM, 0, mRpm) * cw;
                bodyTarget = bed * (0.72f + rpmNorm * 0.60f);
            }
            bodyTarget = bodyTarget * (1f - shiftCut) + shiftBump;
            if (config.synthMode == EngineConfig.SYNTH_PULSE_ONLY) {
                bodyTarget = rawPulseBlend * 7.6f + mExhaustResonance * 0.60f;
                turbo = 0f;
            } else if (config.synthMode == EngineConfig.SYNTH_RUMBLE_ONLY) {
                bodyTarget = mCabinBoom * 0.70f + mRumbleState * 0.48f;
                turbo = 0f;
            }
            mBodyState += (bodyTarget - mBodyState) * (0.020f + pulseSharp * 0.006f);

            float mixed = (mBodyState + turbo * 0.52f) * masterGain * (signal.ready ? 1f : 0f);
            // v0.1.60: ~45 Hz high-pass - content below this only distorts
            // car speakers, it can never be reproduced.
            mOutHpY = mixed - mOutHpX + 0.9958f * mOutHpY;
            mOutHpX = mixed;
            float sample = saturate(mOutHpY);
            mLimiter = Math.max(Math.abs(sample), mLimiter * 0.999f);
            if (mLimiter > limiterCeiling) {
                sample *= limiterCeiling / mLimiter;
            }

            short pcm = (short) (sample * 32767f);
            out[i * 2] = pcm;
            out[i * 2 + 1] = pcm;
        }
        // v0.1.56: publish dial values every block (~10 ms) so the gauge
        // page is smooth; the debug string stays at 0.5 s.
        SignalState.setAudioDebugValues(mRpm, mCurrentGear);
        return frames * 2;
    }

    private void updateDebugStatus(EngineConfig.Snapshot config, DriveSignal signal, float targetRpm, float load, float overrun, int frames) {
        mDebugFrames += frames;
        if (mDebugFrames < mSampleRate / 2) {
            return;
        }
        mDebugFrames = 0;
        SignalState.setAudioDebugStatus(String.format(java.util.Locale.US,
                "Audio: Java synth13 rpm=%.0f target=%.0f max=%d pedal=%.0f%% speed=%.0f load=%.2f overrun=%.2f gear=%d shift=%d%% style=%s speeds=%s inertia=%+d mode=%d",
                mRpm,
                targetRpm,
                config.maxRpm,
                signal.throttle01 * 100f,
                signal.speedKmh,
                load,
                overrun,
                mCurrentGear,
                config.shiftRpmPercent,
                shiftStyleName(config.shiftStyle),
                config.autoShiftSpeeds ? "auto" : "manual",
                config.inertiaAdjust,
                config.synthMode));
        SignalState.setAudioDebugValues(mRpm, mCurrentGear);
    }

    private int renderCleanTone(short[] out, int frames, boolean ready, float masterGain,
                                float limiterCeiling, float throttle, float speed) {
        float hz = 95f + throttle * 185f + speed * 0.42f;
        float amp = ready ? 0.26f : 0f;
        for (int i = 0; i < frames; i++) {
            mTestTonePhase += hz / mSampleRate;
            mTestTonePhase -= (int) mTestTonePhase;
            float sample = ((float) Math.sin(mTestTonePhase * TWO_PI)
                    + 0.18f * (float) Math.sin(mTestTonePhase * TWO_PI * 2f))
                    * amp * masterGain;
            sample = saturate(sample) * 1.18f;
            mLimiter = Math.max(Math.abs(sample), mLimiter * 0.999f);
            if (mLimiter > limiterCeiling) {
                sample *= limiterCeiling / mLimiter;
            }
            short pcm = (short) (sample * 32767f);
            out[i * 2] = pcm;
            out[i * 2 + 1] = pcm;
        }
        return frames * 2;
    }

    private void updateVirtualGear(EngineConfig.Snapshot config, float speed, float throttle,
                                   int frames, float idleRpm, float usablePeak) {
        // speed trend (~0.5 s) so coast downshifts fire only when genuinely
        // slowing, and upshifts are suppressed while decelerating.
        final boolean decelerating = speed < mGearSpeedSmooth - 0.5f;
        mGearSpeedSmooth += (speed - mGearSpeedSmooth) * 0.02f;
        if (config.gearMode == 0) {
            mCurrentGear = 1;
            mShiftLockoutSamples = 0;
            return;
        }
        int maxGear = config.gearMode;
        if (mCurrentGear > maxGear) {
            mCurrentGear = maxGear;
        }
        if (speed < 2f) {
            // rolling to a stop: back to first like a real auto
            mCurrentGear = 1;
            return;
        }
        if (mShiftLockoutSamples > 0) {
            mShiftLockoutSamples = Math.max(0, mShiftLockoutSamples - frames);
            mReverseGuardSamples = Math.max(0, mReverseGuardSamples - frames);
            return;
        }
        mReverseGuardSamples = Math.max(0, mReverseGuardSamples - frames);
        float span = Math.max(200f, usablePeak - idleRpm);
        float rpmNow = gearRpm(config, mCurrentGear, speed, idleRpm, usablePeak);
        float pedalSnap = throttle - mLastThrottle;
        // Real automatics pick the shift RPM from the pedal: light pedal
        // upshifts low in the rev range for economy, heavy pedal holds each
        // gear out toward the shift RPM ceiling.
        // v0.1.65: gear ratios are identical in every mode; the mode only sets
        // how throttle raises the upshift point. At/below ~20% throttle all modes
        // upshift at the same low cruise point; above that Eco upshifts earliest
        // and Sports holds longest; at full pedal all reach the Shift-RPM% ceiling.
        float upThrottle = clamp((throttle - 0.20f) / 0.80f, 0f, 1f);
        upThrottle = (float) Math.pow(upThrottle, styleUpshiftShape(config.shiftStyle));
        float upshiftRpm = idleRpm + span * clamp(0.33f + 0.67f * upThrottle + mUpshiftJitterFrac, 0.30f, 1.0f);
        int oldGear = mCurrentGear;
        // v0.1.63: upshifts require the AUDIBLE revs (what you actually hear) to
        // reach the shift point, not just the speed->rpm math - so a hard launch
        // makes every gear sing to the top instead of machine-gunning up on
        // speed alone. Anti-hunt: no upshift at a closed throttle unless the
        // revs are genuinely high.
        float audibleRpm = mRpm;
        boolean upshiftAllowed = (throttle > 0.08f && !decelerating) || audibleRpm >= idleRpm + span * 0.72f;
        // v0.1.63 anti-hunt: never make an opposite-direction shift inside the
        // ~1.2 s reversal window (a downshift can't bounce straight back up, and
        // vice-versa). Same-direction sequences (e.g. 6->5->4 braking) still flow.
        boolean noReverseUp = !(mReverseGuardSamples > 0 && mLastShiftDir < 0);
        boolean noReverseDown = !(mReverseGuardSamples > 0 && mLastShiftDir > 0);
        if (mCurrentGear < maxGear && speed > 6f && audibleRpm >= upshiftRpm && upshiftAllowed && noReverseUp) {
            mCurrentGear++;
        } else if (mCurrentGear > 1) {
            float rpmAfterDown = gearRpm(config, mCurrentGear - 1, speed, idleRpm, usablePeak);
            // v0.1.63: coast downshifts fire when the LOWER gear would land at a
            // comfortable rpm (~2400, style-adjusted), like a real box - so they
            // spread naturally down the deceleration instead of bunching up just
            // before the stop. Only at a genuinely closed pedal (<8%) so a
            // trailing throttle holds the gear.
            // v0.1.65: land the lower gear at ~40% of the rev range (scales with
            // the Max-RPM setting) so downshifts spread down the decel instead of
            // bunching at the stop. "Coasting" = foot basically off, or light
            // pedal while actually slowing - so steady light-throttle cruise and
            // feathering / one-pedal lift never trigger phantom downshifts.
            float coastLandRpm = idleRpm + span * (0.40f + mUpshiftJitterFrac * 0.20f);
            boolean coasting = throttle < 0.05f || (throttle < 0.20f && decelerating);
            boolean coastDown = coasting && rpmAfterDown <= coastLandRpm;
            boolean kickdown = throttle > 0.15f
                    && (throttle >= styleKickdownThrottle(config.shiftStyle)
                        || pedalSnap >= styleKickdownSnap(config.shiftStyle))
                    && rpmAfterDown <= idleRpm + span * 0.88f
                    // never kick down into revs above the current pedal's
                    // upshift point - that is what causes gear hunting
                    && rpmAfterDown <= upshiftRpm - span * 0.06f;
            if ((coastDown || kickdown) && noReverseDown) {
                mCurrentGear--;
            }
        }
        if (mCurrentGear != oldGear) {
            float gearNorm = maxGear > 1 ? (mCurrentGear - 1f) / (maxGear - 1f) : 0f;
            beginShift(mCurrentGear - oldGear, gearNorm);
        }
    }

    private float gearRpm(EngineConfig.Snapshot config, int gear, float speed,
                          float idleRpm, float usablePeak) {
        // Linear speed->RPM inside each virtual gear, calibrated by the
        // configured per-gear shift speed (unchanged): that speed is where the
        // gear reaches the usable peak at moderate pedal (~55% of the range),
        // so full pedal stretches every gear further out.
        float vmax = shiftSpeedForGear(config, gear) / 0.55f;
        float progress = clamp(speed / Math.max(5f, vmax), 0f, 1.15f);
        // v0.1.67: progressive gear-band compression. In the old model every
        // gear swept the whole idle->peak band, so under steady acceleration
        // every upshift landed at the SAME rpm and the rev trace was a uniform
        // saw-tooth ("too wavy - peak revs and upshifts all land in the same
        // spot"). Real gearboxes have ratios that close up in the higher gears,
        // so each successive upshift drops the revs LESS. Emulate that by
        // lifting the FLOOR of each gear's usable band as the gear climbs:
        // gear 1 still sweeps the full range from a standstill, but every
        // higher gear starts - and therefore lands after an upshift -
        // progressively higher, so the saw-tooth shrinks up the box instead of
        // repeating identically. Peak (pre-shift) stays near the shift point as
        // in a real car; only the drop shrinks.
        int gearIndex = Math.max(0, gear - 1);
        float bandFloor = Math.min(0.35f, 0.075f * gearIndex);
        progress = bandFloor + (1f - bandFloor) * progress;
        return idleRpm + (usablePeak - idleRpm) * progress;
    }

    private static float shiftSpeedForGear(EngineConfig.Snapshot config, int gear) {
        int index = Math.max(0, Math.min(gear - 1, config.shiftSpeeds.length - 1));
        return Math.max(8f, config.shiftSpeeds[index]);
    }

    private static float styleMinUpshiftFrac(int shiftStyle) {
        // v0.1.64: raised the light-pedal upshift floor so the box holds each
        // gear higher up the range instead of short-shifting early (0.1.63 was
        // 0.26/0.36/0.50). At full pedal the shift still lands at the Shift RPM %
        // ceiling; this only lifts part-throttle upshifts toward it. Tune knob.
        switch (shiftStyle) {
            case EngineConfig.SHIFT_STYLE_ECO:
                return 0.40f;
            case EngineConfig.SHIFT_STYLE_SPORTS:
                return 0.64f;
            case EngineConfig.SHIFT_STYLE_NORMAL:
            default:
                return 0.50f;
        }
    }

    private static float styleUpshiftShape(int shiftStyle) {
        // v0.1.65: how eagerly throttle raises the upshift point. Higher = more
        // eager to upshift early (Eco); lower = holds gears longer (Sports).
        switch (shiftStyle) {
            case EngineConfig.SHIFT_STYLE_ECO:
                return 1.75f;
            case EngineConfig.SHIFT_STYLE_SPORTS:
                return 0.62f;
            case EngineConfig.SHIFT_STYLE_NORMAL:
            default:
                return 1.10f;
        }
    }

    private static float stylePedalShape(int shiftStyle) {
        switch (shiftStyle) {
            case EngineConfig.SHIFT_STYLE_ECO:
                return 1.35f;
            case EngineConfig.SHIFT_STYLE_SPORTS:
                return 0.75f;
            case EngineConfig.SHIFT_STYLE_NORMAL:
            default:
                return 1.0f;
        }
    }

    private static float styleCoastDownFrac(int shiftStyle) {
        switch (shiftStyle) {
            case EngineConfig.SHIFT_STYLE_ECO:
                return 0.07f;
            case EngineConfig.SHIFT_STYLE_SPORTS:
                return 0.12f;
            case EngineConfig.SHIFT_STYLE_NORMAL:
            default:
                return 0.09f;
        }
    }

    private static float styleCoastLandRpm(int shiftStyle) {
        // v0.1.63: rpm the LOWER gear should land at on a coast downshift.
        switch (shiftStyle) {
            case EngineConfig.SHIFT_STYLE_ECO:
                return 2050f;   // lazier - lets the revs fall further first
            case EngineConfig.SHIFT_STYLE_SPORTS:
                return 2850f;   // revvier - grabs the lower gear earlier/higher
            case EngineConfig.SHIFT_STYLE_NORMAL:
            default:
                return 2400f;
        }
    }

    private static float styleKickdownThrottle(int shiftStyle) {
        switch (shiftStyle) {
            case EngineConfig.SHIFT_STYLE_ECO:
                return 0.74f;
            case EngineConfig.SHIFT_STYLE_SPORTS:
                return 0.34f;
            case EngineConfig.SHIFT_STYLE_NORMAL:
            default:
                return 0.52f;
        }
    }

    private static float styleKickdownSnap(int shiftStyle) {
        switch (shiftStyle) {
            case EngineConfig.SHIFT_STYLE_ECO:
                return 0.30f;
            case EngineConfig.SHIFT_STYLE_SPORTS:
                return 0.12f;
            case EngineConfig.SHIFT_STYLE_NORMAL:
            default:
                return 0.20f;
        }
    }

    private static String shiftStyleName(int shiftStyle) {
        switch (shiftStyle) {
            case EngineConfig.SHIFT_STYLE_ECO:
                return "Eco";
            case EngineConfig.SHIFT_STYLE_SPORTS:
                return "Sports";
            case EngineConfig.SHIFT_STYLE_NORMAL:
            default:
                return "Normal";
        }
    }

    private void beginShift(int direction, float gearNorm) {
        mShiftDirection = direction > 0 ? 1 : -1;
        float vary = 0.80f + mRandom.nextFloat() * 0.40f;
        // low gears snap through the shift, high gears take visibly longer
        float base = direction > 0 ? (0.11f + gearNorm * 0.11f) : (0.08f + gearNorm * 0.06f);
        mShiftLen = Math.max(1, (int) (mSampleRate * base * vary));
        mShiftSamples = mShiftLen;
        mShiftCutDepth = 0.75f + mRandom.nextFloat() * 0.50f;
        // v0.1.63: hold longer after a shift so a wavering pedal can't bounce
        // the box straight back (anti-hunt). The downshift hold covers the full
        // ~1.2 s reversal window so a kickdown never immediately upshifts.
        mShiftLockoutSamples = (int) (mSampleRate * (direction > 0 ? 0.50f : 0.40f) * vary);
        mReverseGuardSamples = (int) (mSampleRate * 1.28f);
        mLastShiftDir = mShiftDirection;
        if (direction > 0) {
            // land slightly under the line and settle up into it
            mShiftSettleRpm = -(40f + mRandom.nextFloat() * 150f);
        } else {
            // torque-converter style flare above the landing revs
            mShiftSettleRpm = 70f + mRandom.nextFloat() * 190f;
        }
        // next shift point moves a little, like a real TCU under
        // changing load/temperature/slope
        mUpshiftJitterFrac = ((mRandom.nextFloat() * 2f) - 1f) * 0.035f;
    }

    private void updateTurbo(EngineConfig.Snapshot config, float throttle, float regen, float rpm) {
        if (!config.turbo) {
            mBoost *= 0.992f;
            mTurboSpool *= 0.995f;
            mLastThrottle = throttle;
            mLastRegen = regen;
            return;
        }
        // v0.1.63: boost follows a real S-curve set by the Max boost PSI slider.
        // Bigger PSI spools LATER (needs more rpm before the turbine lights) and
        // gives a louder charge-air whoosh + longer flutter, but the same
        // wastegate plateau. psiNorm is the psi normalised to the 12 psi default
        // and drives the flutter/whoosh loudness, not the peak boost.
        float psi = clamp(config.maxBoostPsi, 4f, 30f);
        mTurboPsiNorm = psi / 12f;
        // spool onset (rpm where the turbine starts to light) and its ramp width
        // both climb with PSI.
        float spoolOnset = 1500f + 60f * psi;
        float spoolRange = 1800f + 55f * psi;
        float rpmBoostGate = clamp((rpm - spoolOnset) / spoolRange, 0f, 1f);
        // smoothstep S-curve of the rpm gate: nothing until lit, compounding
        // surge, then a wastegate plateau.
        float surge = rpmBoostGate * rpmBoostGate * (3f - 2f * rpmBoostGate);
        float pedalGate = throttle > 0.06f ? clamp((throttle - 0.06f) / 0.94f, 0f, 1f) : 0f;
        float targetBoost = (float) Math.pow(pedalGate, 1.35) * surge;
        // bigger turbo takes longer to build (laggier response) but the same
        // quick bleed-down off throttle.
        float response = targetBoost > mBoost
                ? (0.0016f + 0.0125f * mBoost + 0.0028f * throttle)
                : 0.030f;
        mBoost += (targetBoost - mBoost) * response;
        mTurboSpool += (targetBoost - mTurboSpool)
                * (targetBoost > mTurboSpool ? (0.0022f + 0.004f * mTurboSpool) : 0.014f);

        if (config.turboFlutter && mFlutterSamples <= 0
                && (mLastThrottle - throttle) > 0.20f && mBoost > 0.30f) {
            // compressor surge on lift-off: chop the charge air, dump boost
            mFlutterLen = (int) (mSampleRate * (0.5f + mBoost * 0.55f));
            mFlutterSamples = mFlutterLen;
            mFlutterAmp = clamp(mBoost * (0.95f + mTurboPsiNorm * 0.45f), 0f, 1f);
            mFlutterGatePhase = 0f;
            mBoost *= 0.30f;
            mTurboSpool *= 0.88f;
        }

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

    private float renderTurboCore(float load, float fLo, float fHi, float noiseAmt,
                                  float whistleAmt, float q, float sineAmt) {
        float spool = clamp(mTurboSpool, 0f, 1f);
        float boost = clamp(mBoost, 0f, 1f);
        float rawAir = (mRandom.nextFloat() * 2f) - 1f;
        mTurboAir += (rawAir - mTurboAir) * (0.006f + spool * 0.055f);
        mTurboWind += (mTurboAir - mTurboWind) * (0.002f + spool * 0.012f);
        float whoosh = (mTurboAir - mTurboWind) * (0.55f + spool * 0.85f);
        // A real turbo whistle is a narrow band of AIR at the shaft
        // frequency, not a pure tone - so sweep a resonator over the same
        // charge-air noise instead of playing a sine (that was the "zoom").
        float f = fLo * (float) Math.pow(fHi / fLo, Math.pow(spool, 0.65));
        if (Math.abs(f - mTurboWzF) > 6f) {
            mTurboWzF = f;
            float bw = f / q;
            float r = 1f - (float) (Math.PI * bw / mSampleRate);
            r = clamp(r, 0.85f, 0.9992f);
            mTurboWzA1 = 2f * r * (float) Math.cos(TWO_PI * f / mSampleRate);
            mTurboWzA2 = -(r * r);
            mTurboWzG = 1f - r;
        }
        float wz = rawAir * mTurboWzG + mTurboWzA1 * mTurboWzZ1 + mTurboWzA2 * mTurboWzZ2;
        mTurboWzZ2 = mTurboWzZ1;
        mTurboWzZ1 = wz;
        float whistle = wz * 2.4f;
        if (sineAmt > 0f) {
            mTurboWhistlePhase += f / mSampleRate;
            mTurboWhistlePhase -= (int) mTurboWhistlePhase;
            whistle += (float) Math.sin(mTurboWhistlePhase * TWO_PI) * sineAmt;
        }
        mTurboPressure += (boost - mTurboPressure) * 0.006f;
        float amp = (float) Math.sqrt(mTurboPressure) * (0.24f + load * 0.50f)
                * (0.75f + mTurboPsiNorm * 0.45f);   // v0.1.63: louder at higher PSI
        return (whoosh * noiseAmt + whistle * whistleAmt * (0.04f + spool * spool * 0.55f)) * amp;
    }

    private float renderHairDryerTurbo(float load) {
        return renderTurboCore(load, 300f, 1500f, 1.30f, 0.55f, 8f, 0f);
    }

    private float renderRealisticTurbo(float load) {
        return renderTurboCore(load, 380f, 3400f, 0.85f, 0.90f, 16f, 0f);
    }

    private float renderFuturisticTurbo(float load) {
        return renderTurboCore(load, 620f, 5200f, 0.45f, 1.20f, 24f, 0.30f);
    }

    private float renderFlutter(EngineConfig.Snapshot config) {
        if (mFlutterSamples <= 0 || !config.turbo) {
            return 0f;
        }
        // Compressor surge = a train of DISCRETE pressure-wave bursts with
        // gaps of near-silence: stu..stu..stu, slowing down and dying out.
        float t = 1f - mFlutterSamples / (float) Math.max(1, mFlutterLen);
        float env = (float) Math.exp(-t * 2.6f) * mFlutterAmp;
        mFlutterSamples--;
        if (mFlutterEventAge < 0 && --mFlutterEventTimer <= 0 && env > 0.05f) {
            mFlutterEventAge = 0;
            mFlutterEventLen = (int) (mSampleRate * (0.028f + mRandom.nextFloat() * 0.014f));
            mFlutterEventGain = env * (0.85f + mRandom.nextFloat() * 0.30f);
            mFlutterChirp = 920f - t * 260f + (mRandom.nextFloat() - 0.5f) * 120f;
            // gaps widen as the surge dies: stu-stu-stu -> stu...stu
            mFlutterEventTimer = (int) (mSampleRate * (0.052f + t * 0.055f + mRandom.nextFloat() * 0.014f));
            mFlutterPhase = 0f;
        }
        float outSample = 0f;
        if (mFlutterEventAge >= 0) {
            float et = mFlutterEventAge / (float) mFlutterEventLen;
            float attack = Math.min(1f, et * 9f);
            float eEnv = attack * (float) Math.exp(-et * 5.2f);
            float freq = mFlutterChirp * (1f - et * 0.38f);
            mFlutterPhase += freq / mSampleRate;
            mFlutterPhase -= (int) mFlutterPhase;
            float body = (float) Math.sin(mFlutterPhase * TWO_PI);
            float nz = (mRandom.nextFloat() * 2f) - 1f;
            mFlutterAir += (nz - mFlutterAir) * 0.18f;
            float hiss = nz - mFlutterAir;
            outSample = (hiss * 1.15f + body * 0.55f) * eEnv * mFlutterEventGain;
            if (++mFlutterEventAge >= mFlutterEventLen) {
                mFlutterEventAge = -1;
            }
        }
        return outSample;
    }

    private float railSample(float[] railRpms, int rail, float rpm) {
        float r = clamp(rpm, railRpms[0], railRpms[railRpms.length - 1]);
        int j = 0;
        while (j < railRpms.length - 2 && r > railRpms[j + 1]) {
            j++;
        }
        float t = clamp((r - railRpms[j]) / Math.max(1f, railRpms[j + 1] - railRpms[j]), 0f, 1f);
        float wHi = (float) Math.sin(t * Math.PI * 0.5);
        float wLo = (float) Math.cos(t * Math.PI * 0.5);
        return fetchLoop(rail, j, r, railRpms[j]) * wLo
                + fetchLoop(rail, j + 1, r, railRpms[j + 1]) * wHi;
    }

    private float fetchLoop(int rail, int idx, float rpm, float loopRpm) {
        float[] buf = rail == 1 ? SampleBank.power(idx) : SampleBank.coast(idx);
        if (buf == null || buf.length < 4) {
            return 0f;
        }
        int slot = rail * 4 + idx;
        double ph = mBedPhase[slot] + rpm / (double) loopRpm;
        double len = buf.length;
        if (ph >= len) {
            ph -= len * Math.floor(ph / len);
        }
        mBedPhase[slot] = ph;
        int i0 = (int) ph;
        int i1 = i0 + 1 >= buf.length ? 0 : i0 + 1;
        float fr = (float) (ph - i0);
        return buf[i0] * (1f - fr) + buf[i1] * fr;
    }

    private void updateIdleDrift() {
        if (mIdleDriftSamples <= 0) {
            mIdleDriftTargetRpm = ((mRandom.nextFloat() * 2f) - 1f) * 42f;
            mIdleDriftSamples = (int) (mSampleRate * (3f + mRandom.nextFloat() * 7f));
        }
        mIdleDriftSamples--;
        mIdleDriftRpm += (mIdleDriftTargetRpm - mIdleDriftRpm) * 0.00008f;
    }

    private static float smoothFiringWave(int engineLayout, float phase, float lumpy, float pulseSharp) {
        float[] offsets = firingOffsets(engineLayout);
        float width = clamp(0.20f / pulseSharp + lumpy * 0.018f, 0.085f, 0.34f);
        float sum = 0f;
        for (int i = 0; i < offsets.length; i++) {
            float d = Math.abs(phase - offsets[i]);
            d = Math.min(d, 1f - d);
            if (d < width) {
                float x = 0.5f + 0.5f * (float) Math.cos((d / width) * Math.PI);
                sum += x * exhaustGroupWeight(engineLayout, i);
            }
        }
        return clamp(sum / Math.max(1f, offsets.length * 0.32f), 0f, 1.25f);
    }

    private static float engineTone(int engineLayout, float phase, float foldPhase, float load, float idleClean) {
        float p = phase * TWO_PI;
        float f = foldPhase * TWO_PI;
        float fundamental = (float) Math.sin(p);
        float second = (float) Math.sin(p * 2f + 0.13f);
        float third = (float) Math.sin(p * 3f + 0.31f);
        float half = (float) Math.sin(f + 0.21f);
        float weight = 0.34f + load * 0.16f + idleClean * 0.06f;
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return fundamental * weight + half * 0.18f + second * 0.10f;
            case EngineConfig.ENGINE_FLAT_4:
                return fundamental * (weight * 0.86f) + second * 0.20f + half * 0.12f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return fundamental * (weight * 0.94f) + second * 0.14f + third * 0.06f;
            case EngineConfig.ENGINE_V6:
                return fundamental * (weight * 0.88f) + half * 0.16f + second * 0.13f;
            case EngineConfig.ENGINE_V8:
                return fundamental * (weight * 1.02f) + half * 0.20f + second * 0.10f;
            case EngineConfig.ENGINE_V10:
                return fundamental * (weight * 0.88f) + second * 0.14f + third * 0.10f;
            case EngineConfig.ENGINE_V12:
                return fundamental * (weight * 0.76f) + second * 0.12f + third * 0.08f;
            case EngineConfig.ENGINE_STRAIGHT_4:
            default:
                return fundamental * weight + second * 0.17f + third * 0.05f;
        }
    }

    private float enginePulse(int engineLayout, float phase, float lumpy, float pulseSharp, float audioRpm) {
        int[] order = firingOrder(engineLayout);
        float[] bank = bankWeights(engineLayout);
        float[] offsets = firingOffsets(engineLayout);
        float sum = 0f;
        float runner = 0f;
        float width = pulseWidth(engineLayout, lumpy) / pulseSharp;
        float comp = 1f;
        if (engineLayout == EngineConfig.ENGINE_ROTARY) {
            // v0.1.64: the rotary port pulse is the narrowest in the app and its
            // width was fixed in CYCLE phase. As revs rise the pulse shrinks in
            // absolute time, its harmonics climb past Nyquist and fold back as
            // gritty aliasing - a level-independent "software clipping" that the
            // 45 Hz HPF and formant bank cannot remove because the direct-pulse
            // layer bypasses them. Offline: alias/signal was -18 dB at redline.
            // Hold the pulse's ABSOLUTE duration ~constant above ~1600 rpm so the
            // harmonic content stops climbing (idle braps below 1600 keep the
            // crisp 0.020 width). Amplitude-compensate for the wider raised
            // cosine so direct-pulse loudness stays steady. Offline result:
            // alias flattened to ~-31 dB across the whole rev range, no CPU cost.
            float scale = clamp(audioRpm / 1600f, 1f, 3.75f);
            width *= scale;
            comp = 1f / (float) Math.sqrt(scale);
        }
        for (int i = 0; i < order.length; i++) {
            int oi = Math.min(i, offsets.length - 1);
            float timeJit = oi < mEventTimeJit.length ? mEventTimeJit[oi] : 0f;
            float ampJit = oi < mEventAmpJit.length ? mEventAmpJit[oi] : 1f;
            float eventPhase = offsets[oi] + timeJit;
            int cylinder = order[i] - 1;
            float bankWeight = bank[Math.max(0, Math.min(cylinder, bank.length - 1))];
            float grouped = exhaustGroupWeight(engineLayout, i);
            float uneven = 1f + ((i % 2 == 0) ? lumpy * 0.16f : -lumpy * 0.12f);
            float attack = pulseAt(phase, eventPhase, width) * bankWeight * grouped * uneven * ampJit;
            float tail = pulseAt(phase, eventPhase + width * 2.4f, width * 4.4f) * (0.24f + lumpy * 0.05f) * grouped * ampJit;
            sum += attack + tail;
            runner += pulseAt(phase, eventPhase + bankWeight * 0.014f, width * 5.8f) * 0.085f * grouped;
        }
        return (sum + runner) * layoutPulseScale(engineLayout) / densityDivisor(order.length) * comp;
    }

    private void updateResonators(int engineLayout) {
        if (mResLayout == engineLayout) {
            return;
        }
        mResLayout = engineLayout;
        float[] freqs = layoutFormantFreqs(engineLayout);
        float[] weights = layoutFormantWeights(engineLayout);
        float[] qs = {5.0f, 3.6f, 2.6f};
        for (int b = 0; b < 3; b++) {
            float f = freqs[b];
            float bw = f / qs[b];
            float r = 1f - (float) (Math.PI * bw / mSampleRate);
            r = clamp(r, 0.80f, 0.9990f);
            float w = TWO_PI * f / mSampleRate;
            mResA1[b] = 2f * r * (float) Math.cos(w);
            mResA2[b] = -(r * r);
            mResGain[b] = 1f - r;
            mResWeight[b] = weights[b];
            mResZ1[b] = 0f;
            mResZ2[b] = 0f;
        }
    }

    private static float[] layoutFormantFreqs(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return new float[]{105f, 265f, 660f};
            case EngineConfig.ENGINE_FLAT_4:
                return new float[]{88f, 215f, 540f};
            case EngineConfig.ENGINE_STRAIGHT_6:
                return new float[]{100f, 330f, 780f};
            case EngineConfig.ENGINE_V6:
                return new float[]{125f, 355f, 850f};
            case EngineConfig.ENGINE_V8:
                return new float[]{78f, 200f, 500f};
            case EngineConfig.ENGINE_V10:
                return new float[]{150f, 430f, 990f};
            case EngineConfig.ENGINE_V12:
                return new float[]{160f, 470f, 1080f};
            case EngineConfig.ENGINE_ROTARY:
                return new float[]{150f, 480f, 1250f};
            case EngineConfig.ENGINE_STRAIGHT_4:
            default:
                return new float[]{118f, 300f, 720f};
        }
    }

    private static float[] layoutFormantWeights(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return new float[]{0.34f, 0.24f, 0.15f};
            case EngineConfig.ENGINE_FLAT_4:
                return new float[]{0.40f, 0.26f, 0.12f};
            case EngineConfig.ENGINE_STRAIGHT_6:
                return new float[]{0.32f, 0.24f, 0.15f};
            case EngineConfig.ENGINE_V6:
                return new float[]{0.32f, 0.28f, 0.19f};
            case EngineConfig.ENGINE_V8:
                return new float[]{0.42f, 0.28f, 0.14f};
            case EngineConfig.ENGINE_V10:
                return new float[]{0.28f, 0.26f, 0.20f};
            case EngineConfig.ENGINE_V12:
                return new float[]{0.26f, 0.24f, 0.20f};
            case EngineConfig.ENGINE_ROTARY:
                return new float[]{0.22f, 0.25f, 0.20f};
            case EngineConfig.ENGINE_STRAIGHT_4:
            default:
                return new float[]{0.32f, 0.26f, 0.16f};
        }
    }

    private static float[] firingOffsets(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return new float[]{0.000f, 0.333f, 0.667f};
            case EngineConfig.ENGINE_FLAT_4:
                return new float[]{0.000f, 0.190f, 0.500f, 0.690f};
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
            case EngineConfig.ENGINE_ROTARY:
                // twin rotor, 2 pulses per rev = 4 per 720-degree cycle
                return new float[]{0.000f, 0.250f, 0.500f, 0.750f};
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
                return eventIndex == 0 || eventIndex == 2 ? 1.36f : 0.74f;
            case EngineConfig.ENGINE_V6:
                return (eventIndex & 1) == 0 ? 1.16f : 0.88f;
            case EngineConfig.ENGINE_V8:
                return eventIndex == 1 || eventIndex == 5 ? 1.24f : eventIndex == 2 || eventIndex == 6 ? 0.86f : 1.02f;
            case EngineConfig.ENGINE_V10:
                return (eventIndex % 5 == 0 || eventIndex % 5 == 1) ? 1.12f : 0.96f;
            case EngineConfig.ENGINE_ROTARY:
                // rotor A slightly stronger than rotor B
                return (eventIndex & 1) == 0 ? 1.10f : 0.93f;
            default:
                return 1f;
        }
    }

    private static float layoutPulseScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return 1.30f;
            case EngineConfig.ENGINE_FLAT_4:
                return 1.22f;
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
            case EngineConfig.ENGINE_ROTARY:
                // v0.1.63 trimmed rotary pulse level to tame the port-pulse clip
                return 1.02f;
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

    private static float layoutToneScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return 0.92f;
            case EngineConfig.ENGINE_FLAT_4:
                return 0.88f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 0.70f;
            case EngineConfig.ENGINE_V6:
                return 0.82f;
            case EngineConfig.ENGINE_V8:
                return 0.76f;
            case EngineConfig.ENGINE_V10:
                return 0.68f;
            case EngineConfig.ENGINE_V12:
                return 0.62f;
            case EngineConfig.ENGINE_STRAIGHT_4:
            default:
                return 0.86f;
        }
    }

    private static float layoutSubScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return 1.20f;
            case EngineConfig.ENGINE_FLAT_4:
                return 1.22f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 1.34f;
            case EngineConfig.ENGINE_V8:
                return 1.28f;
            case EngineConfig.ENGINE_V10:
                return 1.12f;
            case EngineConfig.ENGINE_V12:
                return 1.04f;
            case EngineConfig.ENGINE_ROTARY:
                return 0.85f;
            default:
                return 1.0f;
        }
    }

    private static float layoutRumbleScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
                return 1.24f;
            case EngineConfig.ENGINE_FLAT_4:
                return 1.34f;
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
            case EngineConfig.ENGINE_ROTARY:
                return 0.80f;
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
                return 0.58f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 0.46f;
            case EngineConfig.ENGINE_V8:
                return 0.62f;
            case EngineConfig.ENGINE_V10:
                return 0.70f;
            case EngineConfig.ENGINE_V12:
                return 0.44f;
            case EngineConfig.ENGINE_ROTARY:
                // v0.1.63 trimmed rotary rasp alongside the pulse-level trim
                return 1.05f;
            default:
                return 0.88f;
        }
    }

    private static float layoutNoiseScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_3_CYL:
            case EngineConfig.ENGINE_FLAT_4:
                return engineLayout == EngineConfig.ENGINE_FLAT_4 ? 0.54f : 0.78f;
            case EngineConfig.ENGINE_STRAIGHT_6:
            case EngineConfig.ENGINE_V12:
                return 0.42f;
            case EngineConfig.ENGINE_V8:
                return 0.50f;
            case EngineConfig.ENGINE_STRAIGHT_4:
            case EngineConfig.ENGINE_V10:
                return 0.54f;
            case EngineConfig.ENGINE_ROTARY:
                return 0.62f;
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
            case EngineConfig.ENGINE_ROTARY:
                return new int[]{1, 2, 1, 2};
            case EngineConfig.ENGINE_STRAIGHT_4:
            default:
                return new int[]{1, 3, 4, 2};
        }
    }

    private static float[] bankWeights(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_FLAT_4:
                return new float[]{1.22f, 0.78f, 1.18f, 0.82f};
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
                return 0.046f + lumpy * 0.010f;
            case EngineConfig.ENGINE_V8:
                return 0.030f + lumpy * 0.006f;
            case EngineConfig.ENGINE_V10:
                return 0.026f + lumpy * 0.005f;
            case EngineConfig.ENGINE_V12:
                return 0.024f + lumpy * 0.004f;
            case EngineConfig.ENGINE_STRAIGHT_6:
                return 0.030f + lumpy * 0.006f;
            case EngineConfig.ENGINE_ROTARY:
                // exhaust port snaps open with no valve: short, hard pulse.
                // v0.1.63 widened this to 0.026 (out of the alias zone); the
                // v0.1.64 enginePulse rpm-scaled widening sits on top of it.
                return 0.026f + lumpy * 0.004f;
            default:
                return 0.035f + lumpy * 0.007f;
        }
    }

    private static float densityDivisor(int cylinders) {
        return 1.32f + cylinders * 0.18f;
    }

    private static float layoutDirectPulseScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_FLAT_4:
                return 0.98f;
            case EngineConfig.ENGINE_V10:
            case EngineConfig.ENGINE_V12:
                return 0.90f;
            default:
                return 1.0f;
        }
    }

    private static float layoutBodyScale(int engineLayout) {
        switch (engineLayout) {
            case EngineConfig.ENGINE_FLAT_4:
                return 1.12f;
            default:
                return 1.0f;
        }
    }

    private static float pulseAt(float phase, float center, float width) {
        float wrapped = center - (float) Math.floor(center);
        float d = Math.abs(phase - wrapped);
        d = Math.min(d, 1f - d);
        if (d >= width || width <= 0f) {
            return 0f;
        }
        float x = d / width;
        float raisedCosine = 0.5f + 0.5f * (float) Math.cos(x * Math.PI);
        return raisedCosine * raisedCosine;
    }

    private static float bandLimitedRasp(float phase, float rpm) {
        float p = phase - (float) Math.floor(phase);
        float harmonic = (float) Math.sin(p * TWO_PI * 2f) * 0.18f
                + (float) Math.sin(p * TWO_PI * 3f) * 0.08f;
        float rpmGate = clamp((rpm - 2600f) / 3000f, 0f, 1f);
        return (float) Math.tanh(harmonic * rpmGate);
    }

    private float rpmSmoothing(int inertiaAdjust, float targetRpm, float currentRpm, float throttle) {
        float heavy = (inertiaAdjust + 10f) / 20f;
        heavy = clamp(heavy, 0f, 1f);
        boolean rising = targetRpm > currentRpm;
        float tauSeconds;
        if (rising) {
            tauSeconds = 0.045f + heavy * heavy * 1.25f;
            tauSeconds *= 1f - throttle * 0.18f;
        } else {
            tauSeconds = 0.075f + heavy * heavy * 1.85f;
        }
        tauSeconds = clamp(tauSeconds, 0.035f, 2.2f);
        return clamp(1f - (float) Math.exp(-1f / (mSampleRate * tauSeconds)), 0.00001f, 0.0028f);
    }

    private static float saturate(float x) {
        return (float) Math.tanh(x);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float smoothStep(float value) {
        float x = clamp(value, 0f, 1f);
        return x * x * (3f - 2f * x);
    }
}
