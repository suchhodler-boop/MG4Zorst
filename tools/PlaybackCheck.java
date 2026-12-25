package com.mg4.zorst.service;

import com.mg4.zorst.audio.BufferPlan;
import com.mg4.zorst.audio.ZorstSynthEngine;
import com.mg4.zorst.telemetry.EngineConfig;
import com.mg4.zorst.telemetry.SignalState;

/** Run with java -ea against the compiled app classes and SDK android.jar. */
public final class PlaybackCheck {
    private static int peak(ZorstSynthEngine synth, int mode) {
        SignalState.setSignal(.3f, 0, 45, true, 4, mode, 0);
        short[] block = new short[512];
        int peak = 0;
        for (int i = 0; i < 64; i++) {
            synth.render(block, 256);
            if (i >= 16) for (short v : block) peak = Math.max(peak, Math.abs(v));
        }
        return peak;
    }

    public static void main(String[] args) {
        PlaybackOverride trip = new PlaybackOverride();
        for (int gear : new int[]{2, 3, 4}) {
            trip.start();
            assert !trip.returnedToPark(true, 1);
            assert !trip.returnedToPark(true, gear);
            assert !trip.returnedToPark(true, -1);
            assert trip.returnedToPark(true, 1);
            assert !trip.returnedToPark(true, 1);
            assert !trip.returnedToPark(false, gear);
            assert !trip.returnedToPark(true, 1);
        }
        trip.start();
        assert trip.suppress(true, true, 1);
        assert !trip.suppress(true, true, 4);
        assert !trip.suppress(true, true, 1);

        BufferPlan cold = new BufferPlan(1024, true, true);
        assert cold.target() == cold.capacity();
        assert cold.dropout() == cold.capacity();
        for (int i = 0; i < 200; i++) cold.quietWindow();
        assert cold.target() == 8 * BufferPlan.BLOCK;

        EngineConfig.DriveProfile eco = EngineConfig.profile(0);
        eco.silent = true;
        EngineConfig.setProfile(0, eco);
        EngineConfig.setProfilesEnabled(true);
        ZorstSynthEngine synth = new ZorstSynthEngine(44100);
        for (int mode : new int[]{2, 4, 6, 3, 2}) {
            int level = peak(synth, mode);
            System.out.println("Mode " + mode + " peak " + level);
            assert (level == 0) == (mode == 2 || mode == 6);
        }
        assert EngineConfig.profile(0).volume == eco.volume;
        EngineConfig.setProfilesEnabled(false);
        assert peak(synth, 2) > 0;
        System.out.println("Playback checks passed");
    }
}
