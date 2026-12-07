package com.mg4.zorst.audio;

import com.mg4.zorst.audio.engine.EngineRenderer;
import com.mg4.zorst.audio.engine.EnginePowertrain;
import com.mg4.zorst.telemetry.DriveSignal;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.SignalState;

/** MG4 telemetry/gearbox adapter; the engine package owns all engine and boost audio. */
public final class ZorstSynthEngine {
    private final EnginePowertrain powertrain = new EnginePowertrain();
    private final EngineRenderer renderer = new EngineRenderer(this::prepare);
    private int debugBlocks;
    private volatile boolean physicsRunning;
    private Thread physicsThread;
    private long offlineClock = 1_000_000_000L;

    public ZorstSynthEngine(int sampleRate) {
        if (sampleRate != EngineRenderer.RATE) throw new IllegalArgumentException("Engine requires 44100 Hz");
    }

    public int render(short[] output, int frames) { return renderer.render(output, frames); }

    public synchronized void startPhysics() {
        if (physicsRunning) return;
        physicsRunning = true;
        physicsThread = new Thread(() -> {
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
        powertrain.tick(dt, now, signal.speedKmh, signal.throttle01, signal.ready, neutral, sourceMode, config.maxRpm);
    }

    private void prepare(EngineRenderer.State state) {
        DriveSignal signal = SignalState.getSignal();
        EngineConfig.Snapshot config = EngineConfig.snapshot();
        if (!physicsRunning) {
            double dt = EngineRenderer.BLOCK / (double) EngineRenderer.RATE;
            offlineClock += Math.round(dt * 1e9);
            tick(dt, offlineClock);
        }
        state.profile = EngineConfig.engineProfileName(config.engineLayout);
        powertrain.copyTo(state);
        state.ready = signal.ready;
        state.volume = SignalState.getMasterVolume();
        state.charger = config.turbo ? (config.turboFlutter ? 2 : 1) : 0;
        state.chargerVolume = config.turboVolume / 100.0;
        state.lumpyCam = config.lumpyCam;
        state.lumpyIdle = config.lumpyIdle;
        SignalState.setAudioDebugValues((float) powertrain.rpm(), powertrain.gear());
        if (++debugBlocks >= 16) {
            debugBlocks = 0;
            SignalState.setAudioDebugStatus("Engine " + state.profile + " | 44100 Hz | procedural"
                    + " | shift sounds=" + renderer.shiftSoundCount()
                    + (state.overrun ? " | overrun" : ""));
        }
    }
}
