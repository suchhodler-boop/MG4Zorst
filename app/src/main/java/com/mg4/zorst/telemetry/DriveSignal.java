package com.mg4.zorst.telemetry;

public final class DriveSignal {
    public final float throttle01;
    public final float regen01;
    public final float speedKmh;
    public final boolean ready;
    public final int gear;

    public DriveSignal(float throttle01, float regen01, float speedKmh, boolean ready) {
        this(throttle01, regen01, speedKmh, ready, -1);
    }

    public DriveSignal(float throttle01, float regen01, float speedKmh, boolean ready, int gear) {
        this.throttle01 = clamp01(throttle01);
        this.regen01 = clamp01(regen01);
        this.speedKmh = Math.max(0f, speedKmh);
        this.ready = ready;
        this.gear = gear;
    }

    private static float clamp01(float value) {
        if (Float.isNaN(value)) return 0f;
        return Math.max(0f, Math.min(1f, value));
    }
}
