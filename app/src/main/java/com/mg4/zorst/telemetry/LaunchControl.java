package com.mg4.zorst.telemetry;

/** Audio cue only. No vehicle commands or changes to actual speed/gear. */
public final class LaunchControl {
    public enum Phase { OFF, BUILD, READY, RELEASE }
    private Phase phase = Phase.OFF;
    private long lastSample, released, lastPeak;
    public static final int TIMEOUT_MS = 250;

    public Phase update(long now, boolean enabled, int gear, float speed, float pedal,
                        float powerPct, float pressure) {
        if (now - lastSample > TIMEOUT_MS) phase = Phase.OFF;
        lastSample = now;
        if (!enabled || gear != 4 || !(pedal > .05f && pedal <= 1)
                || !(speed >= 0 && speed < 40) || !(pressure >= 0 && pressure < 65535)) {
            return phase = Phase.OFF;
        }
        // Release must follow an observed hold. Power can change before speed does.
        if (phase == Phase.RELEASE) {
            if (pressure > 0 || now - released >= 650) phase = Phase.OFF;
        } else if (phase == Phase.READY && pressure == 0 && now - lastPeak <= TIMEOUT_MS) {
            phase = Phase.RELEASE;
            released = now;
        } else if (pressure == 0 || speed > 1 || !Float.isFinite(powerPct)) {
            phase = Phase.OFF;
        } else if (Math.abs(powerPct - 66) <= 1) {
            lastPeak = now;
            phase = Phase.READY;
        } else if (phase != Phase.READY || now - lastPeak > 120) {
            phase = Phase.BUILD;
        }
        return phase;
    }
}
