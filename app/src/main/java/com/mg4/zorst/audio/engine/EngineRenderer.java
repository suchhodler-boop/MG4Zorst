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
        public double rpm = 750, maxRpm = 9000, load = 0.12, pedal, volume = 2;
        public double liftSeconds = -1, bovGain = 2;
        public double chargerVolume = 0.6, overrunTime;
        public int overrunStyle, charger, blowerStyle, blowoffStyle = 1;
        public double peakBar = 1, pulleyRatio = 2.36;
        public boolean ready = true, overrun, limiter, lumpyCam, lumpyIdle;
        public int transmission;
        public boolean geared;
        public double upshiftSeconds;
        public double aggression = .5, gearWhine, shaftRpm, roadSpeed, regen;
        public int gear = 1;
        public long shiftEvent;
        public int shiftDirection, shiftStyle;
        public double shiftPedal, shiftRpm;
    }
    private final State state = new State();
    private final EngineSynth synth;
    private final F1EngineSynth f1Synth;
    private final ElectricSwellVoice swell = new ElectricSwellVoice();
    private final OrbitVoice orbit = new OrbitVoice();
    private final ShiftSoundVoice shifts = new ShiftSoundVoice();
    private final byte[] block = new byte[BLOCK * 4];
    private final short[] swellBlock = new short[BLOCK * 2];
    private final BlockSource source;
    private int position = BLOCK;
    private String activeVoice = "combustion";

    public EngineRenderer(BlockSource source) { this(source, new Random()); }
    public EngineRenderer(BlockSource source, Random random) {
        this.source = source;
        synth = new EngineSynth(this, random);
        f1Synth = new F1EngineSynth(this, new Random(1010));
    }
    public int render(short[] output, int frames) {
        if (frames < 0 || frames > output.length / 2) throw new IllegalArgumentException("Stereo buffer too short");
        for (int frame = 0; frame < frames; frame++) {
            if (position == BLOCK) {
                source.prepare(state);
                shifts.configure(state.transmission, state.aggression, state.gearWhine, state.shaftRpm,
                        state.pedal, state.roadSpeed, state.regen, state.gear);
                shifts.update(state.shiftEvent, state.shiftDirection, state.shiftStyle,
                        state.shiftPedal, state.shiftRpm, state.ready, state.volume);
                String profileId = state.profile == null ? "r4" : state.profile;
                if ("futuristic".equals(profileId)) {
                    activeVoice = "swell";
                    double effort = clamp((state.rpm - 750) / 5700, 0, 1);
                    // Same 0..5 master as combustion/F1 — previous /2 clamp froze loudness at volume 2.
                    swell.render(swellBlock, BLOCK, effort, bounded(state.volume, 0, 5), state.ready);
                } else if ("futuristicb".equals(profileId)) {
                    activeVoice = "orbit";
                    double spin = clamp((state.rpm - 850) / Math.max(500, state.maxRpm - 850), 0, 1);
                    orbit.render(swellBlock, BLOCK, spin, clamp(state.pedal, 0, 1),
                            bounded(state.volume, 0, 5), state.ready);
                } else if ("f1v10".equals(profileId)) {
                    activeVoice = "f1";
                    f1Synth.profile = EngineProfile.get("f1v10");
                    if (f1Synth.profile == null) f1Synth.profile = EngineProfile.get("v10");
                    f1Synth.volume = bounded(state.volume, 0, 5);
                    f1Synth.interior = 1;
                    f1Synth.chargerMode = 0;
                    f1Synth.setMuted(!state.ready);
                    f1Synth.camAmount = state.lumpyCam ? 1 : 0;
                    f1Synth.idleAmount = state.lumpyIdle ? 1 : 0;
                    f1Synth.render(block);
                } else {
                    activeVoice = "combustion";
                    synth.overrunStyle = state.overrunStyle;
                    synth.liftSeconds = state.liftSeconds;
                    synth.bovGain = bounded(state.bovGain, 0, 6);
                    synth.profile = EngineProfile.get(profileId);
                    if (synth.profile == null) synth.profile = EngineProfile.get("r4");
                    synth.volume = bounded(state.volume, 0, 5);
                    synth.interior = 1;
                    synth.induction(state.charger, state.blowoffStyle, state.blowerStyle,
                            state.pulleyRatio, state.peakBar);
                    synth.chargerVolume = bounded(state.chargerVolume, 0, 3);
                    synth.gearedTurbo(state.geared && state.ready, state.transmission, state.upshiftSeconds);
                    synth.setMuted(!state.ready);
                    synth.camAmount = state.lumpyCam ? 1 : 0;
                    synth.idleAmount = state.lumpyIdle ? 1 : 0;
                    synth.render(block);
                }
                position = 0;
            }
            shifts.nextFrame();
            if ("swell".equals(activeVoice) || "orbit".equals(activeVoice)) {
                int at = position++ * 2;
                output[frame * 2] = shifts.mix(swellBlock[at]);
                output[frame * 2 + 1] = shifts.mix(swellBlock[at + 1]);
            } else {
                int at = position++ * 4;
                output[frame * 2] = shifts.mix((short) ((block[at] & 255) | (block[at + 1] << 8)));
                output[frame * 2 + 1] = shifts.mix((short) ((block[at + 2] & 255) | (block[at + 3] << 8)));
            }
        }
        return frames * 2;
    }
    public static String[] profileIds() {
        return new String[]{"r3", "r4", "boxer", "r6", "v8flat", "v8", "v10", "v12", "13b", "volvo5", "v6", "r4t", "f1v10", "futuristic", "dieseli6", "flat6", "v8tt", "futuristicb"};
    }
    public boolean cranking() { return false; }
    public int shiftSoundCount() { return shifts.eventCount(); }
    public boolean firing() { return state.ready && state.rpm > 250; }
    public boolean limiter() { return state.limiter; }
    public double load() { return bounded(state.load, 0, 1); }
    public boolean overrun() { return state.overrun; }
    public double overrunTime() { return state.overrunTime; }
    public double pedal() { return bounded(state.pedal, 0, 1); }
    public double rpm() { return bounded(state.rpm, 0, 20000); }
    /** Simulated manifold boost in bar when forced induction is armed; otherwise 0. */
    public double boost() {
        if (!"combustion".equals(activeVoice) || state.charger <= 0) return 0;
        return bounded(synth.boost(), 0, 1);
    }
    private static double bounded(double x, double low, double high) {
        return Double.isNaN(x) ? low : Math.max(low, Math.min(high, x));
    }
    private static double clamp(double x, double low, double high) {
        return Double.isFinite(x) ? Math.max(low, Math.min(high, x)) : low;
    }
}
