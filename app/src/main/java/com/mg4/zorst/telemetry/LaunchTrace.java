package com.mg4.zorst.telemetry;

import java.util.ArrayDeque;

/** Keep a bounded launch trace in memory while verbose logging is enabled. */
public final class LaunchTrace {
    private static final ArrayDeque<String> samples = new ArrayDeque<>();
    private static long last, until, attempt;
    private static String closest = "", transition = "", lastPeak = "";
    private static float error = Float.POSITIVE_INFINITY;

    private LaunchTrace() {}

    public static synchronized void record(long now, boolean audioEnabled, boolean ready, float gear, float speed,
            float pedal, float power, float brake, float brakeValid, float powerValid,
            LaunchControl.Phase phase, LaunchControl.Phase previous) {
        long gap = last == 0 ? 0 : now - last;
        last = now;
        boolean near = power >= 55 && power <= 78;
        boolean staging = !(speed > 3) && (near || pedal > 15);
        boolean changed = phase != previous;
        if (staging || changed) {
            if (now > until) {
                samples.clear();
                if (!closest.isEmpty() && error <= 1) lastPeak = closest;
                closest = transition = "";
                error = Float.POSITIVE_INFINITY;
                attempt = now;
            }
            until = now + 1300;
        }
        if (now > until) return;
        StringBuilder reason = new StringBuilder();
        if (!audioEnabled) reason.append("launch audio off; ");
        if (!ready) reason.append("not ready; ");
        if (gear != 4) reason.append("not D; ");
        if (!(speed >= 0 && speed <= 1)) reason.append("speed; ");
        if (!(pedal > 5 && pedal <= 100)) reason.append("pedal; ");
        if (!(brake >= 0 && brake < 65535)) reason.append("brake missing; ");
        else if (brake == 0) reason.append("no brake; ");
        if (!(Math.abs(power - 66) <= 1)) reason.append("power; ");
        String verdict = phase == LaunchControl.Phase.READY || phase == LaunchControl.Phase.RELEASE
                ? phase.name() : reason.length() == 0 ? phase.name() : reason.toString();
        String row = "+" + (now-attempt) + "ms " + previous + "->" + phase + " " + verdict
                + " audio=" + audioEnabled + " power=" + power + "% brake=" + brake + " flags(B/P)=" + brakeValid + "/" + powerValid
                + " gear=" + gear + " speed=" + speed + " pedal=" + pedal + "% gap=" + gap + "ms"
                + (gap > LaunchControl.TIMEOUT_MS ? " TIMEOUT" : "");
        if (samples.size() >= 300) samples.removeFirst();
        samples.addLast(row);
        if (changed) transition = row;
        if (staging) {
            float distance = Float.isFinite(power) ? Math.abs(power-66) : Float.MAX_VALUE;
            if (distance < error || (distance == error && phase == LaunchControl.Phase.READY)) {
                closest = row;
                error = distance;
            }
        }
    }


    public static synchronized String summary() {
        if (samples.isEmpty()) return "Launch: no attempt recorded this session";
        return (lastPeak.isEmpty() ? "" : "Previous 66%: " + lastPeak + "\n")
                + "Closest to 66%: " + closest + (transition.isEmpty() ? "" : "\nLast change: " + transition);
    }

    public static synchronized String report() {
        if (samples.isEmpty()) return "";
        StringBuilder out = new StringBuilder("\n[launch] startElapsedMs=" + attempt + "\n" + summary() + "\n");
        for (String row : samples) out.append("[launch] ").append(row).append('\n');
        return out.toString();
    }

    public static synchronized void clear() {
        samples.clear();
        closest = transition = lastPeak = "";
        last = until = attempt = 0;
        error = Float.POSITIVE_INFINITY;
    }
}
