package com.mg4.zorst.audio.engine;

/** Thin adapter around the engine physics, predictors and six-speed box. */
public final class EnginePowertrainReference {
    private final LiveEngine engine = new LiveEngine();
    private RpmScale scale = RpmScale.NONE;
    private double maximum = 7000;
    private boolean wasNeutral;

    public EnginePowertrainReference() { engine.setEvMode(true); }

    public synchronized void tick(double dt, long now, double speed, double pedal,
                                  boolean ready, boolean neutral, int shiftMode, double maxRpm) {
        if (maximum != maxRpm) { maximum = maxRpm; scale = RpmScale.forMax(maxRpm); }
        if (neutral && !wasNeutral) { engine.gear = 1; engine.shifting = false; }
        wasNeutral = neutral;
        engine.neutral = neutral;
        engine.shiftMode = shiftMode;
        if (ready) engine.feedEv(neutral ? 0 : speed, pedal, now);
        else engine.disconnect();
        engine.step(Math.max(0, Math.min(0.1, dt)), now);
    }

    public synchronized void copyTo(EngineRenderer.State state) {
        state.rpm = scale.map(engine.rpm);
        state.load = engine.load;
        state.pedal = engine.pedal;
        state.overrun = engine.overrun;
        state.overrunTime = engine.overrunTime;
        state.limiter = engine.limiter;
    }

    public synchronized double rpm() { return scale.map(engine.rpm); }
    public synchronized int gear() { return engine.gear; }
    public synchronized boolean shifting() { return engine.shifting; }
}
