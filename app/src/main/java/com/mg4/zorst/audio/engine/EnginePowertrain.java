package com.mg4.zorst.audio.engine;

/** Thin adapter around the engine physics, predictors and six-speed box. */
public final class EnginePowertrain {
    private final LiveEngine engine = new LiveEngine();
    private RpmScale scale = RpmScale.NONE;
    private double maximum = 7000;
    private boolean wasNeutral;
    private boolean wasReady;
    private boolean directDrive;
    private long shiftEvent;
    private int shiftDirection, shiftStyle;
    private double shiftPedal, shiftRpm;
    private double directRpm = 850;
    private double directLoad = 0.12;
    private double directPedal;
    private boolean directOverrun;
    private double directOverrunTime;
    private boolean directLimiter;
    private double lastSpeed;

    public synchronized void setGearCount(int gears) { engine.setGearCount(gears); }

    public synchronized void setCoastEnabled(boolean enabled) {
        engine.coastEnabled = enabled;
        if (!enabled) engine.resetCoast();
    }

    public synchronized void setTransmission(int type, double aggression, double match) {
        engine.transmission = type;
        engine.aggression = aggression;
        engine.match = match;
    }

    public EnginePowertrain() { engine.setEvMode(true); }

    public synchronized void tick(double dt, long now, double speed, double pedal,
                                  boolean ready, boolean neutral, int shiftMode, double maxRpm) {
        tick(dt, now, speed, pedal, ready, neutral, shiftMode, maxRpm, false);
    }

    public synchronized void tick(double dt, long now, double speed, double pedal,
                                  boolean ready, boolean neutral, int shiftMode, double maxRpm,
                                  boolean noGearbox) {
        if (maximum != maxRpm) { maximum = maxRpm; scale = RpmScale.forMax(maxRpm); }
        dt = Math.max(0, Math.min(0.1, dt));
        if (noGearbox) {
            engine.resetCoast();
            tickDirect(dt, speed, pedal, ready, neutral);
            return;
        }
        if (directDrive) {
            // Leaving direct-drive: re-seed the six-speed box from current road state.
            directDrive = false;
            engine.gear = 1;
            engine.shifting = false;
        }
        int previousGear = engine.gear;
        boolean canAnnounce = wasReady && ready && !wasNeutral && !neutral;
        if (neutral && !wasNeutral) { engine.gear = 1; engine.shifting = false; }
        wasNeutral = neutral;
        engine.neutral = neutral;
        engine.shiftMode = shiftMode;
        if (ready) engine.feedEv(neutral ? 0 : speed, pedal, now);
        else engine.disconnect();
        engine.step(dt, now);
        if (canAnnounce && engine.shifting && engine.gear != previousGear) {
            shiftEvent++;
            shiftDirection = Integer.signum(engine.gear - previousGear);
            shiftStyle = shiftMode == 3 ? 0 : shiftMode == 0 ? 1 : 2;
            shiftPedal = engine.pedal;
            shiftRpm = scale.map(engine.rpm);
        }
        wasReady = ready;
    }

    /** Continuous road/pedal RPM with no virtual shifts or shift sounds. */
    private void tickDirect(double dt, double speed, double pedal, boolean ready, boolean neutral) {
        directDrive = true;
        pedal = clamp(pedal, 0, 1);
        speed = Math.max(0, speed);
        double idle = 850;
        double mappedMax = scale.map(7000);
        double target;
        if (!ready) {
            target = idle;
            pedal = 0;
        } else if (neutral || speed < 1.5) {
            // Park / Neutral / standstill: free-rev with pedal.
            target = idle + pedal * (mappedMax - idle);
        } else {
            // Direct-drive road curve: speed sets the floor; pedal must still swing RPM
            // hard (Futuristic B / EV voices read tip-in as pitch + spectrum, not load alone).
            target = idle + speed * 28 + pedal * (1400 + speed * 14);
            target = clamp(target, idle, mappedMax);
        }
        double accel = (speed - lastSpeed) / Math.max(dt, 0.001);
        lastSpeed = speed;
        boolean regen = accel < -1.0 && speed > 10 && pedal < 0.03;
        boolean wasOverrun = directOverrun;
        directOverrun = ready && !neutral && speed > 10.8 && pedal < 0.03 && regen && directRpm > 1300;
        directOverrunTime = directOverrun ? (wasOverrun ? directOverrunTime + dt : 0) : 0;
        double targetLoad = !ready || directOverrun ? 0 : Math.max(pedal, 0.12);
        directLoad += (targetLoad - directLoad) * Math.min(1, dt / 0.04);
        directPedal = pedal;
        double cutOn = mappedMax * 0.96;
        double cutOff = mappedMax * 0.92;
        if (directLimiter) {
            directRpm -= 4000 * dt;
            if (directRpm <= cutOff) directLimiter = false;
        } else {
            double follow = neutral || speed < 1.5 ? 0.05 + (1 - pedal) * 0.15 : 0.04;
            directRpm += (target - directRpm) * Math.min(1, dt / follow);
            if (directRpm >= cutOn) directLimiter = true;
        }
        directRpm = clamp(directRpm, idle * 0.9, mappedMax);
        wasNeutral = neutral;
        wasReady = ready;
        // No shift events in direct-drive.
        shiftDirection = 0;
        shiftStyle = 0;
        shiftPedal = pedal;
        shiftRpm = directRpm;
    }

    public synchronized void copyTo(EngineRenderer.State state) {
        state.geared = !directDrive && !wasNeutral;
        state.upshiftSeconds = state.geared ? engine.upshiftDuration() : 0;
        if (directDrive) {
            state.rpm = directRpm;
            state.load = directLoad;
            state.pedal = directPedal;
            state.overrun = directOverrun;
            state.overrunTime = directOverrunTime;
            state.limiter = directLimiter;
            state.shiftEvent = shiftEvent;
            state.shiftDirection = 0;
            state.shiftStyle = 0;
            state.shiftPedal = shiftPedal;
            state.shiftRpm = shiftRpm;
            return;
        }
        state.rpm = scale.map(engine.rpm);
        state.load = engine.load;
        state.pedal = engine.pedal;
        state.overrun = engine.overrun;
        state.overrunTime = engine.overrunTime;
        state.limiter = engine.limiter;
        state.shiftEvent = shiftEvent;
        state.shiftDirection = shiftDirection;
        state.shiftStyle = shiftStyle;
        state.shiftPedal = shiftPedal;
        state.shiftRpm = shiftRpm;
    }

    public synchronized double rpm() { return directDrive ? directRpm : scale.map(engine.rpm); }
    public synchronized int gear() { return directDrive ? 1 : engine.gear; }
    public synchronized boolean shifting() { return !directDrive && engine.shifting; }
    public synchronized boolean directDrive() { return directDrive; }

    private static double clamp(double x, double low, double high) {
        return Double.isFinite(x) ? Math.max(low, Math.min(high, x)) : low;
    }
}
