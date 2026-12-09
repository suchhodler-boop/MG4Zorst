package com.mg4.zorst.audio.engine;

/** Locked turbo-flutter v10: mid-ridge + ST attack. Used when chargerMode is flutter. */
final class TurboFlutterVoice {
    private static final double RATE = 44100.0, TAU = Math.PI * 2;
    private final Biquad resonance = new Biquad(), air = new Biquad(), dc = new Biquad();
    private final Biquad consonant = new Biquad();
    private long random = 0x1f83d9abfb41bd6bL;
    private double previousPedal, heldPedal, liftPedal, triggerPedal, capturePressure;
    private double age = 10, duration, strength, targetStrength, phase, pulsePhase;
    private double frequency, modulation, pulseVariation = 1, output, gate, targetGate, bridge;
    private boolean initialized, armed = true;
    private int events, pulses, frame;

    TurboFlutterVoice() {
        air.bandpass(2000, .8, RATE);
        dc.highpass(100, .707, RATE);
        resonance.bandpass(850, 4.6, RATE);
        consonant.bandpass(3200, 1.1, RATE);
    }

    boolean update(double pedal, double boost, boolean enabled, double dt) {
        pedal = clamp(pedal, 0, 1);
        boost = clamp(boost, 0, 1);
        if (!Double.isFinite(dt) || dt <= 0) throw new IllegalArgumentException("Positive finite dt required");
        targetGate = enabled ? 1 : 0;
        if (!initialized || !enabled) {
            previousPedal = heldPedal = pedal;
            initialized = true;
            if (!enabled) {
                armed = true;
                targetStrength = 0;
                if (gate < 1e-5) duration = 0;
            }
            return false;
        }
        double rate = (pedal - previousPedal) / dt;
        previousPedal = pedal;
        heldPedal = Math.max(pedal, heldPedal - dt * .35);
        if (!armed && age > .20 && (pedal > triggerPedal + .12 || age > duration + .25)) {
            armed = true;
            heldPedal = pedal;
        }
        if (!armed && age > .25 && pedal < triggerPedal - .12) armed = true;
        boolean triggered = false;
        double drop = heldPedal - pedal;
        if (armed && drop > .025 && rate < -.45 && boost > .07) {
            liftPedal = heldPedal;
            triggerPedal = pedal;
            capturePressure = boost;
            bridge = output;
            age = 0;
            duration = targetStrength = 0;
            pulsePhase = 0;
            armed = false;
            events++;
            pulses++;
            triggered = true;
        }
        if (age < .22) {
            double release = clamp(liftPedal - pedal, 0, 1);
            targetStrength = Math.max(targetStrength, Math.pow(capturePressure, .70) * Math.pow(release, .70));
            duration = Math.max(duration, .16 + 1.10 * Math.sqrt(capturePressure * release));
        }
        if (age >= duration) targetStrength = 0;
        if (pedal > triggerPedal + .15 && age > .12) targetStrength *= .7;
        return triggered;
    }

    double next() {
        gate += (targetGate - gate) * .004;
        strength += (targetStrength - strength) * .003;
        double noise = noise();
        modulation += (noise - modulation) * .018;
        double remaining = clamp((duration - age) / .16, 0, 1);
        bridge *= .995;
        if (remaining <= 0) {
            output = dc.process(0) * gate;
            age += 1 / RATE;
            return output;
        }

        double cadence = 9.7 + 3.9 * (1 - Math.exp(-age / .70));
        pulsePhase += cadence * pulseVariation / RATE;
        if (pulsePhase >= 1) {
            pulsePhase -= 1;
            pulseVariation = 1 + noise() * .025;
            pulses++;
        }
        double cycle = clamp(pulsePhase / .70, 0, 1);
        double attack = clamp(pulsePhase / .055, 0, 1);
        attack = attack * attack * (3 - 2 * attack);
        double window = attack * Math.pow(Math.sin(Math.PI * cycle), 1.25);
        double envelope = (1 - Math.exp(-age / .007)) * Math.exp(-age / (.40 + .70 * capturePressure));
        envelope *= remaining * remaining * (3 - 2 * remaining);
        frequency = (320 + (560 + 260 * capturePressure) * Math.exp(-age / .85))
                * (1 + .055 * Math.sin(TAU * pulsePhase) + .035 * modulation);
        phase += TAU * frequency / RATE;
        if (phase >= TAU) phase -= TAU;
        if ((frame++ & 31) == 0) resonance.bandpass(frequency, 4.6, RATE);
        double resonantAir = resonance.process(noise);
        double breath = air.process(noise);
        double voiced = Math.sin(phase) + .12 * Math.sin(2 * phase + .35);
        double body = .45 * voiced + 2.4 * resonantAir + .17 * breath;
        double sample = body * window;
        double sEnv = Math.exp(-pulsePhase / .016);
        double tEnv = Math.exp(-pulsePhase / .005);
        double rush = consonant.process(noise);
        sample += (0.95 * sEnv * (0.65 * Math.abs(rush) + 0.35 * Math.abs(breath))
                + 0.55 * tEnv * rush) * (0.55 + 0.45 * window);
        output = (dc.process(sample * .85 * strength * envelope) + bridge) * gate;
        age += 1 / RATE;
        return output;
    }

    double lastSample() { return output; }

    private double noise() {
        random ^= random << 13; random ^= random >>> 7; random ^= random << 17;
        return (random >> 11) * 0x1.0p-52;
    }

    private static double clamp(double x, double low, double high) {
        return Double.isFinite(x) ? Math.max(low, Math.min(high, x)) : low;
    }
}
