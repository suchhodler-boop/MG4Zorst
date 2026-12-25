package com.mg4.zorst.service;

/** Session-only decisions. Unknown gear is not a new drive cycle. */
final class PlaybackOverride {
    private boolean stopped, parked, started;
    private boolean parkArmed;

    boolean returnedToPark(boolean enabled, int gear) {
        if (!enabled) parkArmed = false;
        else if (gear >= 2 && gear <= 4) parkArmed = true;
        else if (gear == 1 && parkArmed) {
            parkArmed = false;
            return true;
        }
        return false;
    }

    void stop(boolean inPark) {
        stopped = true;
        parked = inPark;
        started = false;
    }

    void start() {
        clear();
        parkArmed = false;
        started = true;
    }

    void clear() {
        stopped = parked = started = false;
    }

    boolean suppress(boolean autoDrive, boolean ready, int gear) {
        boolean movingGear = gear >= 2 && gear <= 4;
        if (started) {
            // An explicit start in Park wins until the car first engages gear.
            if (autoDrive && !movingGear) return true;
            started = false;
        }
        if (!stopped) return false;
        if (gear == 1) parked = true;
        if (autoDrive ? parked && movingGear && ready : !ready) clear();
        return stopped;
    }
}
