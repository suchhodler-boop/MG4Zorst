package com.mg4.zorst.audio.engine;

/**
 * Futuristic B — BMW PF0008387 multi-layer field.
 *
 * One fused propulsion sound (not two engines):
 *   body   = deep low stack (~45–100 Hz) that carries most energy
 *   core   = higher integer partials that bloom into 120–500 Hz on drive
 *   strands = quiet parallel mid/high lines (promo “rising layers”)
 *   air    = faint high grit at high effort
 *
 * Pitch follows spin (RPM). Spectrum/loudness follow drive (pedal/load),
 * so tip-in opens the sound even when road RPM barely moves.
 */
final class SciFiFieldVoice {
    private static final int RATE = 44100;
    private static final double TAU = 2 * Math.PI;
    private static final int CORE_START = 6;
    private static final int CORE_END = 22;
    private static final int STRANDS = 5;
    private static final double GAIN = 1.45;

    private static final double[] STRAND_RATIO = {1.00, 1.33, 1.70, 2.15, 2.70};
    private static final double[] STRAND_WEIGHT = {1.00, 0.75, 0.55, 0.38, 0.25};

    private final Biquad high = new Biquad(), low = new Biquad(), sideHigh = new Biquad();
    private final AllPass spreadA = new AllPass(211), spreadB = new AllPass(349);

    private final double[] strandPhase = new double[STRANDS];
    private final double[] coreW = new double[CORE_END], coreT = new double[CORE_END];

    private double phase;
    private double hz = 48, targetHz = 48;
    private double spin, drive, amplitude, master, gate, airAmt;
    private double drift;
    private int random = 714951;
    private int update;
    private double center, side;

    SciFiFieldVoice() {
        high.highpass(28, .7, RATE);
        // BMW energy is almost entirely below ~1.5 kHz; keep a little headroom for strands.
        low.lowpass(4200, .55, RATE);
        sideHigh.highpass(140, .7, RATE);
        for (int k = CORE_START; k < CORE_END; k++) {
            coreW[k] = .55 / Math.pow(k + 1, 2.4);
            coreT[k] = coreW[k];
        }
        for (int n = 0; n < RATE; n++) tick(0, 0);
        master = gate = 0;
    }

    /**
     * @param spin   0..1 from RPM (pitch)
     * @param drive  0..1 from pedal/load (opens spectrum + level)
     * @param volume production master 0..5
     */
    void render(short[] leftRight, int frames, double spinTarget, double driveTarget,
                double volume, boolean ready) {
        for (int n = 0; n < frames; n++) {
            tick(clamp01(spinTarget), clamp01(driveTarget));
            master += (clampVol(volume) - master) * .0004;
            gate += ((ready ? 1 : 0) - gate) * .0005;
            double level = 0.65 * master * gate;
            leftRight[n * 2] = pcm(Math.tanh(left() * level));
            leftRight[n * 2 + 1] = pcm(Math.tanh(right() * level));
        }
    }

    private void tick(double spinTarget, double driveTarget) {
        // Faster than previous B so pedal/RPM changes are felt within ~0.2–0.4 s.
        spin += (spinTarget - spin) * .0012;
        drive += (driveTarget - drive) * .0015;

        // BMW centroid ~77→146 Hz: fundamental stays low, rises with spin, load thickens it.
        targetHz = 45 + 55 * spin + 12 * drive;
        hz += (targetHz - hz) * .0010;

        // Clear idle→drive swell (ref envelope climbs ~12 dB into the body of the clip).
        double targetAmp = 0.10 + 0.36 * Math.pow(Math.max(spin, drive), 0.55);
        amplitude += (targetAmp - amplitude) * .0008;

        if (update-- <= 0) {
            // Spectral tilt: dark at idle, opens into body/chest on drive (BMW band growth).
            double tilt = 2.55 - 1.30 * drive;
            double centerHz = 90 + 320 * drive;
            double breadth = 70 + 160 * drive;
            for (int k = CORE_START; k < CORE_END; k++) {
                int order = k + 1;
                double distance = (hz * order - centerHz) / breadth;
                double resonance = 1 + 3.2 * drive * Math.exp(-.5 * distance * distance);
                coreT[k] = .85 * resonance / Math.pow(order, tilt);
            }
            update = 64;
        }

        random ^= random << 13;
        random ^= random >>> 17;
        random ^= random << 5;
        double noise = random / 2147483648.0;
        drift += (noise - drift) * .0025;
        double frequency = hz * (1 + (.006 + .010 * drive) * Math.tanh(28 * drift));

        phase = wrap(phase + TAU * frequency / RATE);

        // --- Layer 1: body (dominant energy, like BMW sub/body) ---
        double body = Math.sin(phase)
                + (.55 + .25 * drive) * Math.sin(2 * phase)
                + (.22 + .28 * drive) * Math.sin(3 * phase)
                + (.08 + .22 * drive) * Math.sin(4 * phase)
                + (.03 + .15 * drive) * Math.sin(5 * phase)
                + (.01 + .10 * drive) * Math.sin(6 * phase);
        body *= 0.55 + 0.45 * drive;

        // --- Layer 2: core (higher integer partials — fused layers, same phase family) ---
        double s = Math.sin(phase), c = Math.cos(phase), sk = s, ck = c;
        for (int k = 0; k < CORE_START; k++) {
            double nextS = sk * c + ck * s;
            ck = ck * c - sk * s;
            sk = nextS;
        }
        double core = 0;
        for (int k = CORE_START; k < CORE_END; k++) {
            coreW[k] += (coreT[k] - coreW[k]) * .0006;
            core += coreW[k] * sk;
            double nextS = sk * c + ck * s;
            ck = ck * c - sk * s;
            sk = nextS;
        }
        core *= 0.15 + 0.85 * drive;

        // --- Layer 3: quiet parallel strands (promo rising lines; low level) ---
        double strandBase = 900 + 2400 * Math.pow(drive, 1.1);
        double strands = 0;
        double strandOpen = 0.015 + 0.09 * Math.pow(drive, 1.5);
        for (int i = 0; i < STRANDS; i++) {
            double f = strandBase * STRAND_RATIO[i];
            if (f > 9000) continue;
            strandPhase[i] = wrap(strandPhase[i] + TAU * f / RATE);
            strands += STRAND_WEIGHT[i] * Math.sin(strandPhase[i]);
        }
        strands *= strandOpen;

        // --- Layer 4: air ---
        airAmt += ((0.01 + 0.05 * Math.pow(drive, 1.8)) - airAmt) * .0008;
        double air = noise * airAmt;

        // One mix / one envelope — layers of one sound.
        double mix = body + 0.55 * core + strands + air;
        center = low.process(high.process(mix * amplitude * GAIN));
        side = 0.26 * sideHigh.process(spreadB.process(spreadA.process(center)) - center);
    }

    private double left() { return center + side; }
    private double right() { return center - side; }

    private static double wrap(double x) {
        if (x >= TAU) x -= TAU;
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
        private final double[] delay;
        private int at;
        AllPass(int length) { delay = new double[length]; }
        double process(double x) {
            double y = delay[at] - .4 * x;
            delay[at] = x + .4 * y;
            if (++at == delay.length) at = 0;
            return y;
        }
    }
}
