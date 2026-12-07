package com.mg4.zorst.audio.engine;

import java.util.Random;
import com.mg4.zorst.audio.ShiftSoundVoice;

/** Procedural engine DSP at its native clock, independent of Android transport. */
public final class EngineRenderer implements SoundSource {
    public static final int RATE = 44100;
    public static final int BLOCK = 256;
    public interface BlockSource { void prepare(State state); }
    public static final class State {
        public String profile = "r4";
        public double rpm = 750, load = 0.12, pedal, volume = 2;
        public double chargerVolume = 0.6, overrunTime;
        public int charger;
        public boolean ready = true, overrun, limiter, lumpyCam, lumpyIdle;
        public long shiftEvent;
        public int shiftDirection, shiftStyle;
        public double shiftPedal, shiftRpm;
    }
    private final State state = new State();
    private final EngineSynth synth;
    private final ShiftSoundVoice shifts = new ShiftSoundVoice();
    private final byte[] block = new byte[BLOCK * 4];
    private final BlockSource source;
    private int position = BLOCK;

    public EngineRenderer(BlockSource source) { this(source, new Random()); }
    public EngineRenderer(BlockSource source, Random random) {
        this.source = source;
        synth = new EngineSynth(this, random);
    }
    public int render(short[] output, int frames) {
        if (frames < 0 || frames > output.length / 2) throw new IllegalArgumentException("Stereo buffer too short");
        for (int frame = 0; frame < frames; frame++) {
            if (position == BLOCK) {
                source.prepare(state);
                shifts.update(state.shiftEvent, state.shiftDirection, state.shiftStyle,
                        state.shiftPedal, state.shiftRpm, state.ready, state.volume);
                synth.profile = EngineProfile.get(state.profile);
                if (synth.profile == null) synth.profile = EngineProfile.get("r4");
                synth.volume = bounded(state.volume, 0, 5);
                synth.interior = 1;
                synth.chargerMode = state.charger;
                synth.chargerVolume = bounded(state.chargerVolume, 0, 1);
                synth.setMuted(!state.ready);
                synth.camAmount = state.lumpyCam ? 1 : 0;
                synth.idleAmount = state.lumpyIdle ? 1 : 0;
                synth.render(block);
                position = 0;
            }
            int at = position++ * 4;
            shifts.nextFrame();
            output[frame * 2] = shifts.mix((short) ((block[at] & 255) | (block[at + 1] << 8)));
            output[frame * 2 + 1] = shifts.mix((short) ((block[at + 2] & 255) | (block[at + 3] << 8)));
        }
        return frames * 2;
    }
    public static String[] profileIds() { return new String[]{"r3", "r4", "boxer", "r6", "v8flat", "v8", "v10", "v12", "13b", "volvo5", "v6", "r4t"}; }
    public boolean cranking() { return false; }
    public int shiftSoundCount() { return shifts.eventCount(); }
    public boolean firing() { return state.ready && state.rpm > 250; }
    public boolean limiter() { return state.limiter; }
    public double load() { return bounded(state.load, 0, 1); }
    public boolean overrun() { return state.overrun; }
    public double overrunTime() { return state.overrunTime; }
    public double pedal() { return bounded(state.pedal, 0, 1); }
    public double rpm() { return bounded(state.rpm, 0, 20000); }
    private static double bounded(double x, double low, double high) {
        return Double.isNaN(x) ? low : Math.max(low, Math.min(high, x));
    }
}
