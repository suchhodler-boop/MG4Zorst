package com.mg4.zorst.service;

/** Run with assertions enabled; no Android runtime needed. */
public final class PlaybackOverrideCheck {
    public static void main(String[] args) {
        PlaybackOverride session = new PlaybackOverride();
        assert !session.suppress(true, true, 4);
        session.stop(false);
        for (int gear : new int[]{4, 4, -1, 3, 2, 4}) assert session.suppress(true, true, gear);
        assert session.suppress(true, true, 1);
        assert session.suppress(true, false, 4);
        assert !session.suppress(true, true, 4);
        session.stop(true);
        assert session.suppress(true, true, 1);
        assert !session.suppress(true, true, 2);
        session.stop(false);
        assert session.suppress(false, true, 1);
        assert !session.suppress(false, false, 1);
        assert !session.suppress(false, true, 1);
        session.start();
        assert session.suppress(true, true, 1);
        assert !session.suppress(true, true, 4);
        assert !session.suppress(true, true, 1);
        session.stop(false);
        session.clear();
        assert !session.suppress(true, true, 4);
        // Start tapped in Park with Start in Drive on: holds over many polls, ends at the first gear.
        session.start();
        for (int gear : new int[]{1, 1, -1, 1}) assert session.suppress(true, true, gear);
        assert !session.suppress(true, true, 3);
        assert !session.suppress(true, true, 1);
        // Start then Stop in Park stays silent until the next driving gear.
        session.start();
        session.stop(true);
        assert session.suppress(true, true, 1);
        assert !session.suppress(true, true, 4);
        // Without Start in Drive a start never holds anything back.
        session.start();
        assert !session.suppress(false, true, 1);
        System.out.println("PASS: drive/park, ready, manual start, unknown gear, session reset");
    }
}
