package com.mg4.zorst.audio;

/**
 * Output queue length while the head unit may still be busy after boot. Pure arithmetic.
 * Starts long, shortens one block at a time once playback has stayed clean, and gets
 * longer and more patient after every dropout.
 */
public final class BufferPlan {
    public static final int BLOCK = 256;
    /** Blocks between quiet checks, about half a second. */
    public static final int WINDOW = 86;
    private static final int NORMAL = 8, WARM = 20, COLD = 28, LONGEST = 44;
    private static final int MAX_HOLD = 240;
    private final int normal, capacity;
    private int target, quiet, hold, dropouts;

    public BufferPlan(int minimumFrames, boolean cold) {
        this(minimumFrames, cold, false);
    }

    public BufferPlan(int minimumFrames, boolean cold, boolean slowWarmup) {
        normal = Math.max(minimumFrames, NORMAL * BLOCK);
        capacity = Math.max(normal, LONGEST * BLOCK);
        target = Math.max(normal, (cold ? COLD : WARM) * BLOCK);
        if (cold && slowWarmup) target = capacity;
        hold = cold ? 40 : 16;
    }

    public int capacity() { return capacity; }
    public int target() { return target; }
    public int dropouts() { return dropouts; }

    public int dropout() {
        dropouts++;
        quiet = 0;
        hold = Math.min(MAX_HOLD, hold * 2);
        return target = Math.min(capacity, target + 8 * BLOCK);
    }

    public int quietWindow() {
        if (++quiet > hold) target = Math.max(normal, target - BLOCK);
        return target;
    }
}
