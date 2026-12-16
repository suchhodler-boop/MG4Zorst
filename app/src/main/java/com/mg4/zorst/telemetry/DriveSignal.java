package com.mg4.zorst.telemetry;

public final class DriveSignal {
    public final float throttle01;
    public final float regen01;
    public final float speedKmh;
    public final boolean ready;
    public final int gear;
    /** Car drive mode: -1 unknown, 2=Eco, 3=Normal, 4=Sport, 6=Snow, 7=Custom (PROP_DRIVE_MODE). */
    public final int driveMode;
    /** Signed drivetrain power: -1..+1, negative = regen/deceleration, positive = drive load. */
    public final float powerSigned;
    public final long sampleMs;
    public final LaunchControl.Phase launch;

    public boolean launchReady(long now) {
        return launch == LaunchControl.Phase.READY && now - sampleMs <= LaunchControl.TIMEOUT_MS;
    }

    public DriveSignal(float throttle01, float regen01, float speedKmh, boolean ready) {
        this(throttle01, regen01, speedKmh, ready, -1);
    }

    public DriveSignal(float throttle01, float regen01, float speedKmh, boolean ready, int gear) {
        this(throttle01, regen01, speedKmh, ready, gear, -1, 0f);
    }

    public DriveSignal(float throttle01, float regen01, float speedKmh, boolean ready, int gear,
                       int driveMode, float powerSigned) {
        this(throttle01, regen01, speedKmh, ready, gear, driveMode, powerSigned, 0, LaunchControl.Phase.OFF);
    }

    DriveSignal(float throttle01, float regen01, float speedKmh, boolean ready, int gear,
                int driveMode, float powerSigned, long sampleMs, LaunchControl.Phase launch) {
        this.launch = launch;
        this.sampleMs = sampleMs;
        this.throttle01 = clamp01(throttle01);
        this.regen01 = clamp01(regen01);
        this.speedKmh = Math.max(0f, speedKmh);
        this.ready = ready;
        this.gear = gear;
        this.driveMode = driveMode;
        this.powerSigned = clampSigned(powerSigned);
    }

    private static float clamp01(float value) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(0f, Math.min(1f, value));
    }

    private static float clampSigned(float value) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(-1f, Math.min(1f, value));
    }
}
