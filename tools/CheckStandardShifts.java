package com.mg4.zorst.audio.engine;

import com.mg4.zorst.audio.ShiftSoundVoice;
import java.util.Arrays;
import java.util.Random;

public final class CheckStandardShifts {
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        double previousRms = 0;
        for (int style = 0; style < 3; style++) {
            ShiftSoundVoice voice = new ShiftSoundVoice();
            voice.update(1, 1, style, .8, 4800, true, 2);
            double energy = 0;
            int peak = 0, jump = 0, previous = 0;
            for (int n = 0; n < 22050; n++) {
                voice.nextFrame();
                int sample = voice.mix((short) 0);
                energy += sample * (double) sample;
                peak = Math.max(peak, Math.abs(sample));
                jump = Math.max(jump, Math.abs(sample - previous));
                previous = sample;
                require(voice.mix((short) 32767) > 25000 && voice.mix((short) -32768) < -25000,
                        "PCM overflow");
            }
            double rms = Math.sqrt(energy / 22050);
            require(rms > previousRms && peak < 8000 && jump < 800, "Style/headroom " + style);
            previousRms = rms;
            require(voice.mix((short) 12345) == 12345, "Shift did not end");
            voice.update(1, 1, style, .8, 4800, true, 2);
            require(voice.eventCount() == 1, "Repeated event");
            voice.update(2, 1, style, .8, 4800, false, 2);
            voice.update(2, 1, style, .8, 4800, true, 2);
            require(voice.eventCount() == 1, "Stale READY event");
            voice.update(3, -1, style, .8, 4800, true, 0);
            for (int n = 0; n < 20000; n++) {
                voice.nextFrame();
                require(voice.mix((short) 0) == 0, "Master mute ignored");
            }
            System.out.printf("PASS shift style=%d rms=%.1f peak=%d maxStep=%d%n", style, rms, peak, jump);
        }
        for (int mode : new int[]{3, 0, 1, 2}) checkGearbox(mode);
        for (String profile : EngineRenderer.profileIds()) {
            if (hasOwnVoice(profile)) checkOwnVoice(profile);
            else checkDryEngine(profile);
        }
        require(Arrays.equals(render(false), render(true)), "Render partition changed PCM");
        System.out.println("PASS standard shifts, unchanged gearbox, cabin100 reference PCM, all " + EngineRenderer.profileIds().length + " engines, fragmented render");
    }

    private static void checkGearbox(int mode) {
        EnginePowertrain p = new EnginePowertrain();
        EnginePowertrainReference reference = new EnginePowertrainReference();
        EngineRenderer.State state = new EngineRenderer.State();
        long event = 0, now = 1_000_000_000L;
        int up = 0, down = 0;
        for (int n = 0; n < 7000; n++) {
            double t = n * .008;
            double speed = t < 30 ? t * 5 : Math.max(0, 150 - (t - 30) * 7);
            double pedal = t < 30 ? .65 : .04;
            now += 8_000_000L;
            p.tick(.008, now, speed, pedal, true, false, mode, 8000);
            reference.tick(.008, now, speed, pedal, true, false, mode, 8000);
            require(p.gear() == reference.gear() && p.rpm() == reference.rpm()
                    && p.shifting() == reference.shifting(), "Gearbox regression mode=" + mode + " tick=" + n);
            p.copyTo(state);
            if (state.shiftEvent != event) {
                require(state.shiftEvent == event + 1 && p.shifting(), "Invalid shift event");
                require(state.shiftStyle == (mode == 3 ? 0 : mode == 0 ? 1 : 2), "Wrong shift style");
                if (state.shiftDirection > 0) up++; else down++;
                event = state.shiftEvent;
            }
        }
        require(up >= 3 && down >= 2, "Too few shifts: " + mode + " up=" + up + " down=" + down);
        for (int n = 0; n < 1000; n++) p.tick(.008, now += 8_000_000L, 0, 1, true, true, mode, 8000);
        p.copyTo(state);
        require(state.shiftEvent == event, "Park rev produced shift");
        p.tick(.008, now += 8_000_000L, 120, 1, false, false, mode, 8000);
        p.copyTo(state);
        require(state.shiftEvent == event, "Shutdown produced shift");
        System.out.println("PASS published gearbox mode=" + mode + " up=" + up + " down=" + down);
    }

    private static void checkDryEngine(String profile) {
        EngineRenderer r = new EngineRenderer(s -> {
            s.profile = profile; s.rpm = 3800; s.load = .65; s.pedal = .65;
            s.lumpyCam = true; s.lumpyIdle = true;
        }, new Random(132));
        EngineRendererReference old = new EngineRendererReference(s -> {
            s.profile = profile; s.rpm = 3800; s.load = .65; s.pedal = .65; s.interior = 1;
            s.lumpyCam = true; s.lumpyIdle = true;
        }, new Random(132));
        short[] actual = new short[44100 * 2], expected = new short[actual.length];
        r.render(actual, actual.length / 2);
        old.render(expected, expected.length / 2);
        require(Arrays.equals(actual, expected), "Engine PCM changed outside shifts: " + profile);
        long energy = 0;
        for (short sample : actual) energy += (long) sample * sample;
        require(energy > 1000000, "Silent engine: " + profile);
        require(r.shiftSoundCount() == 0, "Phantom shift: " + profile);
        System.out.println("PASS cabin100 original PCM " + profile);
    }

    // These voices were added after the reference renderer and never pass through EngineSynth.
    private static boolean hasOwnVoice(String profile) {
        return profile.equals("f1v10") || profile.equals("futuristic") || profile.equals("futuristicb");
    }

    /** Between shifts the renderer must pass a dedicated voice through bit for bit. */
    private static void checkOwnVoice(String profile) {
        EngineRenderer r = new EngineRenderer(s -> {
            s.profile = profile; s.rpm = 3800; s.load = .65; s.pedal = .65;
            s.lumpyCam = true; s.lumpyIdle = true;
        }, new Random(132));
        int blocks = 172;
        short[] actual = new short[blocks * EngineRenderer.BLOCK * 2], expected = new short[actual.length];
        r.render(actual, actual.length / 2);
        short[] pcm = new short[EngineRenderer.BLOCK * 2];
        byte[] raw = new byte[EngineRenderer.BLOCK * 4];
        ElectricSwellVoice swell = new ElectricSwellVoice();
        OrbitVoice orbit = new OrbitVoice();
        // The renderer supplies constant rpm, load and pedal, and owns a fixed F1 seed.
        F1EngineSynth f1 = new F1EngineSynth(r, new Random(1010));
        f1.profile = EngineProfile.get("f1v10");
        f1.volume = 2;
        f1.interior = 1;
        f1.chargerMode = 0;
        f1.setMuted(false);
        f1.camAmount = f1.idleAmount = 1;
        for (int n = 0; n < blocks; n++) {
            if (profile.equals("futuristic")) swell.render(pcm, EngineRenderer.BLOCK, (3800 - 750) / 5700., 2, true);
            else if (profile.equals("futuristicb")) orbit.render(pcm, EngineRenderer.BLOCK, (3800 - 850) / (9000 - 850.), .65, 2, true);
            else {
                f1.render(raw);
                for (int i = 0; i < pcm.length; i++) pcm[i] = (short) ((raw[i * 2] & 255) | (raw[i * 2 + 1] << 8));
            }
            System.arraycopy(pcm, 0, expected, n * pcm.length, pcm.length);
        }
        require(Arrays.equals(actual, expected), "Voice PCM changed outside shifts: " + profile);
        long energy = 0;
        for (short sample : actual) energy += (long) sample * sample;
        require(energy > 1000000, "Silent engine: " + profile);
        require(r.shiftSoundCount() == 0, "Phantom shift: " + profile);
        System.out.println("PASS dedicated voice PCM " + profile);
    }

    private static short[] render(boolean fragmented) {
        int[] block = {0};
        EngineRenderer r = new EngineRenderer(s -> {
            int n = block[0]++;
            s.rpm = 3800; s.load = .65; s.pedal = .65; s.volume = 2;
            s.shiftEvent = n >= 5 ? 1 : 0; s.shiftDirection = 1;
            s.shiftStyle = 2; s.shiftPedal = .65; s.shiftRpm = 3800;
        }, new Random(4321));
        short[] result = new short[44100 * 2];
        if (!fragmented) r.render(result, 44100);
        else {
            int at = 0, k = 0;
            int[] sizes = {1, 17, 255, 4096, 32, 3};
            while (at < 44100) {
                int frames = Math.min(sizes[k++ % sizes.length], 44100 - at);
                short[] part = new short[frames * 2];
                r.render(part, frames);
                System.arraycopy(part, 0, result, at * 2, part.length);
                at += frames;
            }
        }
        require(r.shiftSoundCount() == 1, "Standard shift not enabled");
        return result;
    }
}
