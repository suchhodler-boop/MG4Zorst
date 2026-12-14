package com.mg4.zorst.audio.engine;

import static java.lang.Math.*;

/** Orbit EV: continuous octave sweep from listening study C, at 44.1 kHz. */
final class OrbitVoice {
    private static final double STEP = 2 * PI / EngineRenderer.RATE;
    // The listening export used peak 3.500745 and -6.5 dB trim. Match it at 200%.
    private static final double GAIN = .0493;
    private final Band body = new Band(), air = new Band();
    private final double[] phase = new double[9], weight = new double[9], rate = new double[9];
    private final double[] delay = new double[4314];
    private int index, seed = 801, clock;
    private double spin, drive, master, gate, field, flux, dc, lp, lp2, lift;
    private double fieldStep, fluxStep, depth, level;

    void render(short[] out, int frames, double rpm, double pedal, double volume, boolean ready) {
        for (int i = 0; i < frames; i++) {
            spin += .00042 * (rpm - spin);
            drive += .00055 * (pedal - drive);
            // Replace the two scripted release swells with a pedal-closure envelope.
            lift = max(0, min(1, lift * .99994 + .00055 * (drive - pedal)));
            master += .0004 * (volume - master);
            gate += .0005 * ((ready ? 1 : 0) - gate);
            if ((clock++ & 15) == 0) update();
            field += fieldStep;
            flux += fluxStep;
            double modulation = depth * sin(field + .23 * sin(flux));
            double x = 0;
            for (int j = 0; j < phase.length; j++) {
                phase[j] += rate[j];
                if (weight[j] > .00001) x += weight[j] * sin(phase[j] + modulation + j * .7);
            }
            seed ^= seed << 13;
            seed ^= seed >>> 17;
            seed ^= seed << 5;
            double noise = seed / 2147483648.0;
            x = (.75 * x + .44 * body.tick(x) + (.34 + 1.1 * spin + lift) * air.tick(noise))
                    * (level + .08 * lift);
            dc += .0039 * (x - dc);
            lp += .155 * (x - dc - lp);
            lp2 += .155 * (lp - lp2);

            double a = tap(1591), b = tap(2773), c = tap(4313);
            delay[index] = lp2 + .24 * b - .17 * c;
            if (++index == delay.length) index = 0;
            double mid = lp2 + .46 * (.48 * a + .34 * b + .25 * c);
            double side = .46 * (a - .68 * b - .32 * c);
            double gain = GAIN * master * gate;
            out[i * 2] = pcm((mid + side) * gain);
            out[i * 2 + 1] = pcm((mid - side) * gain);
        }
    }

    private void update() {
        double time = Integer.toUnsignedLong(clock) / (double) EngineRenderer.RATE;
        double effort = .79 * spin + .21 * drive;
        double f = 51 * pow(2, 1.84 * effort) * (1 + .002 * sin(11*time) + .0015 * sin(17.2*time));
        fieldStep = STEP * f * (1.407 + .018 * drive) * .67;
        fluxStep = STEP * f * .502;
        depth = .12 + .51 * drive;
        level = .255 + .44 * sqrt(spin) + .32 * drive;
        double sweep = 1.95 * spin + .25 * drive;
        double hz = 62 * pow(2, sweep - 3);
        // Each octave fades through the same spectral window without phase resets.
        for (int j = 0; j < rate.length; j++, hz *= 2) {
            double distance = (j - 3 + sweep - .67 - .73 * effort) / (1.04 + .37 * drive);
            double fade = max(0, min(1, (hz - 29) / 22));
            weight[j] = hz > 2400 ? 0 : exp(-distance * distance) * fade * fade * (3 - 2 * fade);
            rate[j] = STEP * hz * (1 + .003 * sin(time * (.73 + j * .113) + j) + .001 * sin(j * 4.3));
        }
        body.tune(148 + 165 * effort, 1.65);
        air.tune(260 + 660 * effort, 4);
    }

    private double tap(int offset) {
        int at = index - offset;
        return delay[at < 0 ? at + delay.length : at];
    }

    private static short pcm(double x) {
        if (abs(x) > .85) x = copySign(.85 + .14 * tanh((abs(x) - .85) / .14), x);
        return (short) round(x * 32767);
    }

    private static final class Band {
        private double k, damping, low, band;
        void tune(double hz, double q) {
            k = 2 * sin(.5 * STEP * hz);
            damping = 1 / q;
        }
        double tick(double input) {
            low += k * band;
            band += k * (input - low - band * damping);
            return band * damping;
        }
    }
}
