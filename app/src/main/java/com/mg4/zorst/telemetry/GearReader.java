package com.mg4.zorst.telemetry;

/**
 * Reconciles the gear read directly from the car with the last pushed update.
 * Either one can go stale. Gears: 1 P, 2 R, 3 N, 4 D, -1 unknown.
 */
public final class GearReader {
    private static final long EVENT_LEAD_MS = 1500, TOO_FAST_MS = 2000;
    /** Reverse or Park against another gear is settled above this speed. */
    private static final float MOVING_KMH = 25, TOO_FAST_KMH = 40;
    private int direct = -1, event = -1, trusted;
    private long eventAt, fastSince = -1;
    private boolean rejected;
    private int mismatches;
    private boolean differed;
    private String note = "";

    public int read(long now, int directNow, int eventNow, boolean eventFresh, float speed) {
        directNow = valid(directNow);
        eventNow = valid(eventNow);
        if (directNow != direct) {
            direct = directNow;
            trusted = 0;
        }
        if (eventNow != event) {
            event = eventNow;
            eventAt = now;
            trusted = 0;
        }
        int gear;
        boolean differs = direct > 0 && event > 0 && direct != event;
        if (direct < 0) gear = eventFresh ? event : -1;
        else if (!differs) gear = direct;
        else {
            if (speed > MOVING_KMH && implausible(direct) != implausible(event))
                trusted = implausible(direct) ? 2 : 1;
            gear = trusted == 2 ? event : trusted == 1 ? direct
                    : now - eventAt < EVENT_LEAD_MS ? event : direct;
        }
        // A short lead between the two sources is normal. Count it once it lasts.
        boolean lasting = differs && now - eventAt >= EVENT_LEAD_MS;
        if (lasting && !differed) report("direct " + name(direct) + ", update " + name(event), gear, speed);
        differed = lasting;

        // Both sources stuck in reverse at road speed.
        if (gear != 2) {
            rejected = false;
            fastSince = -1;
        } else if (!(speed > TOO_FAST_KMH)) {
            fastSince = -1;
        } else if (fastSince < 0) {
            fastSince = now;
        } else if (!rejected && now - fastSince >= TOO_FAST_MS) {
            rejected = true;
            report("R ignored at road speed", 4, speed);
        }
        return rejected ? 4 : gear;
    }

    private void report(String what, int used, float speed) {
        mismatches++;
        note = "Gear mismatch " + mismatches + ": " + what + ", used " + name(used)
                + " at " + Math.round(speed) + " km/h";
    }

    /** Changes only when a new mismatch is found. Empty until then. */
    public String note() { return note; }

    private static boolean implausible(int gear) { return gear == 1 || gear == 2; }
    private static int valid(int gear) { return gear >= 1 && gear <= 4 ? gear : -1; }
    private static String name(int gear) { return gear < 1 ? "?" : "PRND".substring(gear - 1, gear); }
}
