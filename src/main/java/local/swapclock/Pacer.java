package local.swapclock;

/** Called only by the render thread, immediately before the buffer swap. */
public final class Pacer {
    private static final long MILLIS = 1_000_000L;
    private static final long MIN_GUARD = 1_350_000L;
    private static final long MAX_GUARD = 3 * MILLIS;
    private static long guard = MIN_GUARD;
    private static long lastSwap;
    private static int pendingLimit;
    private static boolean swapped;

    private Pacer() {}

    public static boolean captureLimit(int fps) {
        if (!swapped || fps <= 0) return false;
        swapped = false;
        pendingLimit = fps;
        return true;
    }

    static int currentLimit() {
        return pendingLimit;
    }

    static long frameAge() {
        return System.nanoTime() - lastSwap;
    }

    public static void beforeSwap() {
        int fps = pendingLimit;
        // Unlimited skips limitDisplayFPS. Each request expires after one frame.
        pendingLimit = 0;
        swapped = true;
        if (fps == 0) {
            ChunkBudget.finish(0, 0);
            FrameStats.reset(0);
            lastSwap = System.nanoTime();
            return;
        }

        long period = 1_000_000_000L / fps;
        long start = System.nanoTime();
        long elapsed = start - lastSwap;
        ChunkBudget.finish(fps, elapsed);
        long remaining = period - elapsed;
        if (remaining > 0) {
            waitFor(lastSwap + period, remaining);
        }

        // Rebase on the actual dispatch time. Never chase a missed deadline.
        long previous = lastSwap;
        lastSwap = System.nanoTime();
        FrameStats.record(fps, period, elapsed, lastSwap - previous);
    }

    private static void waitFor(long deadline, long remaining) {
        // Sleep once, reserving a bounded margin for scheduler jitter.
        long millis = (remaining - guard) / MILLIS;
        if (millis > 0) {
            long sleepStart = System.nanoTime();
            try {
                Thread.sleep(millis);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
            long oversleep = System.nanoTime() - sleepStart - millis * MILLIS;
            // Respond immediately to slow wake-ups, then decay by 5 us per sleep.
            long requested = Math.min(MAX_GUARD, oversleep + 400_000L);
            guard = Math.max(MIN_GUARD, Math.max(requested, guard - 5_000L));
        }

        while (deadline - System.nanoTime() > 0) {
            Thread.onSpinWait();
        }
    }
}

