package com.mg4.zorst.audio.engine;

/** Approved Futuristic study A (Electric Swell). Driven by powertrain effort, not combustion DSP. */
final class ElectricSwellVoice {
    private static final int RATE = 44100;
    private static final double TAU = 2 * Math.PI;
    // Approved study A was 0.3412; 0.6824 is the cabin-doubled value from v0.1.103.
    // Do not stack another intrinsic boost on top of master 0..5 * 0.65.
    private static final double GAIN = 0.6824;
    private final Biquad high = new Biquad(), low = new Biquad(), sideHigh = new Biquad();
    private final AllPass space = new AllPass();
    private double carrier, field, flux, effort, amplitude, center, side;
    private double master, gate;

    ElectricSwellVoice() {
        high.highpass(28, .7, RATE);
        low.lowpass(1800, .65, RATE);
        sideHigh.highpass(150, .7, RATE);
        for (int n = 0; n < RATE; n++) tick(0);
        master = gate = 0;
    }

    /** @param volume production master 0..5 (same scale as EngineSynth / F1). */
    void render(short[] leftRight, int frames, double targetEffort, double volume, boolean ready) {
        for (int n = 0; n < frames; n++) {
            tick(clamp01(targetEffort));
            // Match combustion: 0.65 * volume. Do NOT clamp to 1 — that froze loudness at car volume 2.
            master += (clampVol(volume) - master) * .0004;
            gate += ((ready ? 1 : 0) - gate) * .0005;
            double level = 0.65 * master * gate;
            leftRight[n * 2] = pcm(Math.tanh(left() * level));
            leftRight[n * 2 + 1] = pcm(Math.tanh(right() * level));
        }
    }

    private void tick(double target) {
        effort += (target - effort) * .0005;
        // Approved Electric Swell A envelope (not the louder v0.1.111 experiment).
        amplitude += (.085 + .23 * Math.sqrt(effort) - amplitude) * .0004;
        double hz = 58 + 42 * effort;
        carrier = wrap(carrier + TAU * hz / RATE);
        field = wrap(field + TAU * hz * 1.419 / RATE);
        flux = wrap(flux + TAU * hz * .504 / RATE);
        double modulation = (.23 + 1.65 * effort) * Math.sin(field + .3 * effort * Math.sin(flux));
        double excitation = Math.sin(carrier + modulation + .19 * effort * Math.sin(2 * field));
        center = low.process(high.process(excitation * amplitude * GAIN));
        side = .18 * sideHigh.process(space.process(center) - center);
    }

    private double left() { return center + side; }
    private double right() { return center - side; }

    private static double wrap(double x) {
        if (x > TAU) x -= TAU;
        if (x < 0) x += TAU;
        return x;
    }

    private static double clamp01(double x) { return Math.max(0, Math.min(1, x)); }

    private static double clampVol(double x) { return Math.max(0, Math.min(5, x)); }

    private static short pcm(double x) {
        if (!Double.isFinite(x)) return 0;
        if (x > .98) x = .98;
        if (x < -.98) x = -.98;
        return (short) Math.round(x * 32767);
    }

    private static final class AllPass {
        private final double[] delay = new double[307];
        private int at;
        double process(double input) {
            double output = delay[at] - .4 * input;
            delay[at] = input + .4 * output;
            if (++at == delay.length) at = 0;
            return output;
        }
    }
}
