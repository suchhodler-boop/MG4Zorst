package com.mg4.zorst.audio;

import com.mg4.zorst.audio.engine.EngineRenderer;
import com.mg4.zorst.audio.engine.EngineSequence;
import com.mg4.zorst.audio.engine.EnginePowertrain;
import com.mg4.zorst.telemetry.DriveSignal;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.SignalState;
import com.mg4.zorst.telemetry.LaunchControl;

/** MG4 telemetry/gearbox adapter; the engine package owns all engine and boost audio. */
public final class ZorstSynthEngine {
    private final EnginePowertrain powertrain = new EnginePowertrain();
    private final EngineRenderer renderer = new EngineRenderer(this::prepare);
    private int debugBlocks;
    private volatile boolean physicsRunning;
    private Thread physicsThread;
    private long offlineClock = 1_000_000_000L;
    private EngineSequence sequence;
    private volatile boolean stopping;
    private EngineConfig.Snapshot audible;
    private int fadeStep = 8;
    private static final int MUTE_FRAMES = EngineRenderer.RATE / 50;
    private int profileGain = -1;
    private double liftTime = -1;
    private boolean liftArmed;
    private boolean firstReady = true;
    private boolean rollingStart;

    void setSequence(EngineSequence sequence) { this.sequence = sequence; }
    void setStopping(boolean stopping) { this.stopping = stopping; }

    public ZorstSynthEngine(int sampleRate) {
        if (sampleRate != EngineRenderer.RATE) throw new IllegalArgumentException("Engine requires 44100 Hz");
    }

    public int render(short[] output, int frames) {
        int written = renderer.render(output, frames);
        if (sequence != null) sequence.mix(output, frames);
        // Gate the complete stereo mix, including starter samples, without stopping the session.
        int target = audible != null && audible.silentProfile ? 0 : MUTE_FRAMES;
        if (profileGain < 0) profileGain = target;
        if (profileGain == 0 && target == 0) java.util.Arrays.fill(output, 0, written, (short) 0);
        else if (profileGain != target) {
            for (int i = 0; i < written; i += 2) {
                profileGain += Integer.signum(target - profileGain);
                output[i] = (short) (output[i] * profileGain / MUTE_FRAMES);
                output[i+1] = (short) (output[i+1] * profileGain / MUTE_FRAMES);
            }
        }
        SignalState.setAudioBoost((float) renderer.boost());
        return written;
    }

    public synchronized void startPhysics() {
        if (physicsRunning) return;
        physicsRunning = true;
        physicsThread = new Thread(() -> {
            // Default priority lets a busy boot stall RPM while the audio thread keeps going.
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY);
            long previous = System.nanoTime();
            while (physicsRunning) {
                long now = System.nanoTime();
                tick(Math.min(0.1, (now - previous) / 1e9), now);
                previous = now;
                try { Thread.sleep(8); }
                catch (InterruptedException stopped) { return; }
            }
        }, "ZorstPhysics");
        physicsThread.start();
    }

    public synchronized void stopPhysics() {
        physicsRunning = false;
        if (physicsThread != null) {
            physicsThread.interrupt();
            try { physicsThread.join(300); }
            catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
            physicsThread = null;
        }
    }

    private void tick(double dt, long now) {
        DriveSignal signal = SignalState.getSignal();
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        boolean neutral = signal.gear == 1 || signal.gear == 3 || signal.gear < 0 && signal.speedKmh < 1.5f;
        int style = config.shiftStyle;
        if (config.followDriveMode) {
            if (signal.driveMode == 2 || signal.driveMode == 6) style = EngineConfig.SHIFT_STYLE_ECO;
            else if (signal.driveMode == 3) style = EngineConfig.SHIFT_STYLE_NORMAL;
            else if (signal.driveMode == 4) style = EngineConfig.SHIFT_STYLE_SPORTS;
        }
        int sourceMode = style == EngineConfig.SHIFT_STYLE_ECO ? 3
                : style == EngineConfig.SHIFT_STYLE_SPORTS ? 1
                : style == EngineConfig.SHIFT_STYLE_LIMITER ? 2 : 0;
        boolean noGearbox = !EngineConfig.hasGearbox(config.gearMode);
        powertrain.setGearCount(config.gearMode);
        powertrain.setCoastEnabled(config.overrunStyle > 0);
        powertrain.setTransmission(config.transmission, config.shiftAggression / 100., config.revMatching / 100.);
        powertrain.tick(dt, now, signal.speedKmh, signal.throttle01, signal.ready, neutral,
                sourceMode, config.maxRpm, noGearbox);
    }

    /** Saved levels up to the slider midpoint are unchanged. Above it each step counts double. */
    private static double upperHalf(double gain, double middle) {
        return gain <= middle ? gain : middle + (gain - middle) * 2;
    }

    private double launchRpm, launchTime;
    private LaunchControl.Phase previousLaunch = LaunchControl.Phase.OFF;

    // Keep the road gearbox running underneath. Blend back to its real RPM rather
    // than injecting predicted speed into the dashboard or the shift logic.
    private void launchSound(EngineRenderer.State state, DriveSignal signal) {
        LaunchControl.Phase phase = signal.launch;
        if (phase == LaunchControl.Phase.OFF && launchRpm == 0 && previousLaunch == phase) return;
        if (stopping || !EngineConfig.launchAudio || !signal.ready || signal.gear != 4
                || android.os.SystemClock.elapsedRealtime() - signal.sampleMs > LaunchControl.TIMEOUT_MS)
            phase = LaunchControl.Phase.OFF;
        if (phase != previousLaunch) {
            launchTime = 0;
            previousLaunch = phase;
        }
        double dt = EngineRenderer.BLOCK / (double) EngineRenderer.RATE;
        launchTime += dt;
        double limit = Math.min(4500, state.maxRpm * .62);
        if (phase == LaunchControl.Phase.BUILD || phase == LaunchControl.Phase.READY) {
            if (launchRpm == 0) launchRpm = state.rpm;
            boolean ready = phase == LaunchControl.Phase.READY;
            double target = ready ? limit : 850 + (limit - 850) * Math.min(.94, signal.throttle01);
            launchRpm += (target - launchRpm) * Math.min(1, dt / .085);
            boolean cut = ready && launchRpm > limit * .96 && launchTime % .112 < .032;
            state.rpm = launchRpm - (cut ? limit * .023 : 0);
            state.limiter = cut;
            state.load = Math.max(state.load, signal.throttle01);
        } else if (launchRpm > 0) {
            boolean released = phase == LaunchControl.Phase.RELEASE;
            if (released && launchTime < .1) {
                launchRpm += dt * limit * 1.1;
            } else {
                launchRpm += (state.rpm - launchRpm) * Math.min(1, dt / (released ? .20 : .10));
            }
            if (Math.abs(launchRpm - state.rpm) < 15 && (!released || launchTime > .1)) {
                launchRpm = 0;
            } else {
                state.rpm = launchRpm;
                state.limiter = false;
            }
        }
    }

    private void prepare(EngineRenderer.State state) {
        DriveSignal signal = SignalState.getSignal();
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        if (!physicsRunning) {
            double dt = EngineRenderer.BLOCK / (double) EngineRenderer.RATE;
            offlineClock += Math.round(dt * 1e9);
            tick(dt, offlineClock);
        }
        // Ramp across the change instead of running two renderers on the head unit.
        if (audible != null && (config.profileIndex != audible.profileIndex
                || config.engineLayout != audible.engineLayout) && fadeStep > 0) {
            fadeStep--;
            config = audible;
            liftTime = -1;
            liftArmed = false;
        } else {
            audible = config;
            fadeStep = Math.min(8, fadeStep + 1);
        }
        state.profile = EngineConfig.engineProfileName(config.engineLayout);
        powertrain.copyTo(state);
        state.maxRpm = config.maxRpm;
        state.transmission = config.transmission;
        state.aggression = config.shiftAggression / 100.;
        state.gearWhine = EngineConfig.hasGearbox(config.gearMode) && signal.gear != 1 && signal.gear != 3
                ? config.gearWhine / 100. * Math.min(1, signal.speedKmh / 18.) : 0;
        state.shaftRpm = state.rpm;
        state.roadSpeed = signal.speedKmh;
        state.regen = signal.regen01;
        state.gear = powertrain.gear();
        state.ready = signal.ready;
        launchSound(state, signal);
        state.volume = SignalState.getMasterVolume() * fadeStep / 8.0;
        state.overrunStyle = config.overrunStyle;
        state.bovGain = upperHalf(config.bovVolume / 100.0, 2);
        state.liftSeconds = -1;
        // Regen telemetry is intermittent. One full lift starts a continuous window;
        // only a fresh pedal application can arm the next one.
        if (!signal.ready || stopping || config.overrunStyle == 0) {
            liftTime = -1;
            liftArmed = false;
        } else if (signal.throttle01 > .035f) {
            liftTime = -1;
            if (signal.throttle01 > .12f) liftArmed = true;
        } else {
            if (liftArmed && state.rpm > 2000) liftTime = 0;
            liftArmed = false;
            if (liftTime >= 0 && liftTime < 2.5 && state.rpm > 1500) {
                // Only parked free-revs need synthetic fuel cut. On the road the
                // powertrain owns fuel cut; lift timing only adds exhaust pulses.
                if (signal.gear == 1 || signal.gear == 3 || (signal.gear < 0 && signal.speedKmh < 1.5f)) {
                    state.overrun = true;
                    state.overrunTime = liftTime;
                } else {
                    state.liftSeconds = liftTime;
                }
                liftTime += EngineRenderer.BLOCK / (double) EngineRenderer.RATE;
            } else liftTime = -1;
        }
        boolean blower = config.inductionMode == EngineConfig.SUPERCHARGER;
        state.charger = blower ? 3 : config.turbo ? (config.blowoffStyle == 0 ? 1 : 2) : 0;
        state.blowoffStyle = config.blowoffStyle;
        state.blowerStyle = config.blowerStyle;
        state.pulleyRatio = config.pulleyRatio / 100.0;
        state.peakBar = config.peakTenths / 10.0;
        state.chargerVolume = blower ? config.whineVolume / 100.0 : upperHalf(config.turboVolume / 100.0, 1);
        state.lumpyCam = config.lumpyCam;
        state.lumpyIdle = config.lumpyIdle;
        if (config.engineLayout == EngineConfig.ENGINE_F1_V10) {
            // Approved F1 V2: map full powertrain travel (idle→maxRpm) into 3000-18500 acoustic RPM.
            // Using maxRpm (not a fixed 5700 span) keeps pedal/speed response audible across the gauge.
            double srcIdle = 750;
            double srcSpan = Math.max(500, config.maxRpm - srcIdle);
            double n = Math.max(0, Math.min(1, (state.rpm - srcIdle) / srcSpan));
            double sn = Math.max(0, Math.min(1, (state.shiftRpm - srcIdle) / srcSpan));
            state.rpm = 3000 + n * 15500;
            state.shiftRpm = 3000 + sn * 15500;
        }
        // Offset the event counter once, leaving subsequent real shifts distinct.
        if (firstReady && signal.ready) {
            firstReady = false;
            rollingStart = config.startSounds && signal.speedKmh > 1.5f && !stopping;
            if (rollingStart) {
                state.shiftDirection = 1;
                state.shiftStyle = ShiftSoundVoice.NORMAL;
                state.shiftPedal = .5;
                state.shiftRpm = state.rpm;
            }
        }
        if (rollingStart) state.shiftEvent++;
        if (sequence != null) sequence.prepare(state,
                signal.speedKmh > 0 || signal.throttle01 > .015f || !config.startSounds, stopping);
        // Cluster/debug must show the RPM the synth hears (acoustic), not pre-remap gearbox RPM.
        SignalState.setAudioDebugValues((float) state.rpm, powertrain.gear());
        if (++debugBlocks >= 16) {
            debugBlocks = 0;
            SignalState.setAudioDebugStatus("Engine " + state.profile + " | 44100 Hz | procedural"
                    + " | shift sounds=" + renderer.shiftSoundCount()
                    + (state.overrun ? " | overrun" : ""));
        }
    }
}
