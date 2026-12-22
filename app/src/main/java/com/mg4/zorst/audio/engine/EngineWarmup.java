package com.mg4.zorst.audio.engine;

import java.util.function.BooleanSupplier;

/** Runs the selected voice silently so its code is compiled before it has to meet deadlines. */
public final class EngineWarmup {
    private static final double BUDGET_MS = 1000.0 * EngineRenderer.BLOCK / EngineRenderer.RATE;
    public final int blocks;
    public final double elapsedMs, blockMs;

    private EngineWarmup(int blocks, double elapsedMs, double blockMs) {
        this.blocks = blocks;
        this.elapsedMs = elapsedMs;
        this.blockMs = blockMs;
    }

    /** Uses its own renderer, so the audible engine still starts from a clean state. */
    public static EngineWarmup run(String profile, int charger, int blowoff, int blower,
                                   int transmission, long limitMs, BooleanSupplier alive) {
        int[] count = {0};
        EngineRenderer renderer = new EngineRenderer(s -> {
            int n = count[0]++;
            double t = n % 64 / 64.0;
            s.profile = profile;
            s.rpm = 900 + 4600 * t;
            s.shaftRpm = s.rpm;
            // Lift at the end of each sweep, so the blowoff path runs too.
            s.load = s.pedal = t < .8 ? .15 + t : 0;
            s.charger = charger;
            s.blowoffStyle = blowoff;
            s.blowerStyle = blower;
            s.transmission = transmission;
            s.gearWhine = .3;
            s.roadSpeed = 60;
            s.shiftEvent = n / 24;
            s.shiftDirection = 1;
            s.shiftPedal = .6;
            s.shiftRpm = s.rpm;
        });
        short[] scratch = new short[EngineRenderer.BLOCK * 2];
        long start = System.nanoTime(), now = start, limit = limitMs * 1000000L;
        double average = BUDGET_MS;
        int blocks = 0, fast = 0;
        while (now - start < limit && alive.getAsBoolean()) {
            renderer.render(scratch, EngineRenderer.BLOCK);
            long end = System.nanoTime();
            average += ((end - now) / 1e6 - average) * .1;
            now = end;
            blocks++;
            fast = average < BUDGET_MS * .35 ? fast + 1 : 0;
            if (blocks >= 128 && fast >= 20) break;
        }
        return new EngineWarmup(blocks, (now - start) / 1e6, average);
    }
}
