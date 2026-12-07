package com.mg4.zorst.audio;

/** Original procedural clutch/exhaust transient; observes shifts, never chooses gears. */
public final class ShiftSoundVoice {
    public static final int ECO = 0, NORMAL = 1, SPORTS = 2;
    private static final double RATE = 44100;
    private long lastEvent;
    private int age, length, style, events;
    private int noise = 0x31574b29;
    private double load, frequency, phase, air, body, gain, wet, cut;
    private boolean enabled;

    public void update(long event, int direction, int mode, double pedal, double rpm,
                       boolean ready, double volume) {
        enabled = ready;
        gain = Math.max(0, Math.min(1.5, volume / 2));
        if (!ready) { length = age = 0; body = 0; }
        if (event == lastEvent) return;
        lastEvent = event;
        if (!enabled || direction == 0) return;
        style = Math.max(ECO, Math.min(SPORTS, mode));
        load = Math.max(0, Math.min(1, pedal));
        length = (int) (RATE * (style == ECO ? .30 : style == NORMAL ? .24 : .18));
        age = 0;
        phase = 0;
        air = 0;
        frequency = Math.max(65, Math.min(150, rpm / 35)) * (direction < 0 ? 1.12 : 1);
        events++;
    }

    public void nextFrame() {
        body += ((enabled ? 1 : 0) - body) * .004;
        wet = cut = 0;
        if (length == 0 || age >= length) return;
        double t = age++ / (double) length;
        double edge = Math.sin(Math.PI * t);
        double envelope = edge * edge * body;
        phase += 2 * Math.PI * frequency * (1 - .22 * t) / RATE;
        noise = noise * 1664525 + 1013904223;
        double white = noise / 2147483648.0;
        air += (white - air) * (style == SPORTS ? .16 : .07);
        double thump = Math.sin(phase) + .22 * Math.sin(phase * 2.17);
        double burble = style == SPORTS ? .4 + .6 * Math.pow(Math.sin(t * Math.PI * 3), 2) : 1;
        double strength = (style == ECO ? .035 : style == NORMAL ? .065 : .12) * (.4 + .6 * load);
        wet = (thump * .65 + air * .5) * burble * envelope * strength * gain;
        cut = envelope * (style == ECO ? .025 : style == NORMAL ? .055 : .10);
    }

    public short mix(short dry) {
        if (wet == 0 && cut == 0) return dry;
        // Leave the dry path bit-identical between shifts. A bounded convex mix reserves
        // transient headroom even when the engine already reaches full PCM scale.
        double base = dry * (1 - cut);
        double room = Math.max(0, 32767 - Math.abs(base));
        return (short) Math.round(base + wet * room);
    }

    public int eventCount() { return events; }
}
