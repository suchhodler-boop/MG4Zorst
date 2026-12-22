import com.mg4.zorst.audio.BufferPlan;
import com.mg4.zorst.audio.engine.EngineRenderer;
import com.mg4.zorst.audio.engine.EngineWarmup;
import com.mg4.zorst.telemetry.GearReader;

/** Desktop checks for the startup buffer, silent warm-up and gear source handling. */
public final class CheckStartupAndGear {
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        BufferPlan plan = new BufferPlan(0, true);
        int start = plan.target();
        require(start == 28 * 256 && plan.capacity() == 44 * 256, "Cold start size");
        for (int i = 0; i < 40; i++) require(plan.quietWindow() == start, "Shrank while still settling");
        int last = start;
        for (int i = 0; i < 60; i++) {
            int next = plan.quietWindow();
            require(last - next == 256 || next == 8 * 256, "Uneven shrink");
            last = next;
        }
        require(last == 8 * 256, "Did not return to normal latency");
        for (int i = 0; i < 9; i++) plan.dropout();
        require(plan.target() == plan.capacity() && plan.dropouts() == 9, "Dropout growth");
        for (int i = 0; i < 240; i++) require(plan.quietWindow() == plan.capacity(), "Forgot repeated dropouts");
        require(plan.quietWindow() < plan.capacity(), "Never recovers");
        require(new BufferPlan(20000, false).capacity() == 20000, "Device minimum ignored");
        System.out.println("PASS buffer plan");

        for (String profile : EngineRenderer.profileIds()) {
            EngineWarmup w = EngineWarmup.run(profile, 2, 2, 0, 2, 700, () -> true);
            require(w.blocks >= 128 && w.elapsedMs < 1500, "Warm-up " + profile + " " + w.blocks);
        }
        require(EngineWarmup.run("v8", 0, 0, 0, 0, 700, () -> false).blocks == 0, "Warm-up ignored stop");
        System.out.println("PASS silent warm-up, all " + EngineRenderer.profileIds().length + " engines");

        GearReader g = new GearReader();
        require(g.read(0, 1, -1, false, 0) == 1, "Park");
        require(g.read(100, 1, 2, true, 0) == 2, "Pushed gear should show at once");
        require(g.read(300, 2, 2, true, 5) == 2, "Reverse");
        require(g.read(4000, 2, 4, true, 0) == 4, "Drive");
        require(g.read(4200, 4, 4, true, 5) == 4 && g.note().isEmpty(), "Clean change logged a mismatch");

        // Direct value stuck in reverse, pushed update correct.
        g = new GearReader();
        g.read(0, 2, 2, true, 5);
        for (int t = 1000; t < 9000; t += 50) g.read(t, 2, 4, t < 2500, Math.min(60, t / 100f));
        require(g.read(9000, 2, 4, false, 60) == 4 && !g.note().isEmpty(), "Stuck direct value");
        require(g.read(9500, 2, 4, false, 0) == 4, "Forgot which source was stuck");
        require(g.read(12000, 1, 4, false, 0) == 1, "Park after stuck reverse");

        // Pushed update stuck in reverse and still arriving, direct value correct.
        g = new GearReader();
        g.read(0, 2, 2, true, 5);
        for (int t = 1000; t < 9000; t += 50) require(g.read(t, 4, 2, true, 10) == 4 || t < 1500, "Stuck update at " + t);

        // Both stuck. Real reversing speeds must still show R.
        g = new GearReader();
        for (int t = 0; t < 9000; t += 50) require(g.read(t, 2, 2, true, 20) == 2, "Hid genuine reverse");
        for (int t = 9000; t < 12000; t += 50) g.read(t, 2, 2, true, 50);
        require(g.read(12000, 2, 2, true, 50) == 4, "Reverse shown at road speed");
        require(g.read(13000, 1, 1, true, 0) == 1 && g.read(14000, 2, 2, true, 3) == 2, "Reverse after recovery");
        require(g.read(15000, -1, 2, false, 0) == -1, "Expired update used");
        System.out.println("PASS gear sources");
    }
}
