package local.swapclock;



/** Render-thread only. All timestamps and intervals are in nanoseconds. */
public final class Pacer {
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

    public static void beforeSwap() {
        int fps = pendingLimit;
        // Unlimited skips limitDisplayFPS, so expire each request after one use.
        pendingLimit = 0;
        swapped = true;
        if (fps > 0) {
            long deadline = lastSwap + 1_000_000_000L / fps;
            while (!Thread.currentThread().isInterrupted()) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) break;
                if (remaining >= 2_350_000L) {
                    try {
                        Thread.sleep((remaining - 1_350_000L) / 1_000_000L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                } else {
                    Thread.onSpinWait();
                }
            }
        }
        // Start over after a late frame. Never produce a burst of catch-up frames.
        lastSwap = System.nanoTime();
    }
}

