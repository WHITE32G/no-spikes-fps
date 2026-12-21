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

    private static final boolean EARLY = !Boolean.getBoolean("swapclock.disableEarlyFlush");
    private static long swapStart, previousSwap, flushStart;

    static boolean hasSlack(int fps, long age) {
        return fps >= 90 && age >= 0 && age + 500_000 < 1_000_000_000L / fps;
    }

    public static boolean prepareFlush() {
        if (!EARLY || pendingLimit < 90) return false;
        long now = System.nanoTime();
        if (!hasSlack(pendingLimit, now - lastSwap)) return false;
        flushStart = now;
        return true;
    }

    public static void startSwap() { swapStart = System.nanoTime(); }
    public static void endSwap() { previousSwap = System.nanoTime() - swapStart; }

    private static long flushDuration;
    private static int queued;
    private static int buffers, overruns;

    static void finishFlush() {
        flushDuration = flushStart == 0 ? 0 : System.nanoTime() - flushStart;
        flushStart = 0;
    }

    static boolean room(long guardNs) {
        return frameAge() + guardNs < 1_000_000_000L / 120;
    }

    static boolean defer(long guardNs) {
        if (queued != 0 || pendingLimit != 120 || !room(guardNs)) return false;
        queued = pendingLimit;
        pendingLimit = 0;
        swapped = true;
        return true;
    }

    static void cancelDeferred() {
        queued = 0;
    }

    static void presentDeferred() {
        if (queued == 0) return;
        int next = pendingLimit;
        boolean canCapture = swapped;
        pendingLimit = queued;
        queued = 0;
        buffers++;
        if (!room(-500_000)) overruns++;
        beforeSwap();
        pendingLimit = next;
        swapped = canCapture;
    }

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
            Stages.frame(0, 0, 0, 0);
            GcProbe.frame(0, 0, 0);
            buffers = overruns = 0;
            lastSwap = System.nanoTime();
            return;
        }

        long period = 1_000_000_000L / fps;
        long start = System.nanoTime();
        long elapsed = start - lastSwap;
        FrameStats.presentation(fps, previousSwap, flushDuration);
        flushDuration = 0;
        flushStart = 0;
        ChunkBudget.finish(fps, elapsed);
        long remaining = period - elapsed;
        if (remaining > 0) {
            waitFor(lastSwap + period, remaining);
        }

        // Rebase on the actual dispatch time. Never chase a missed deadline.
        long previous = lastSwap;
        lastSwap = System.nanoTime();
        GcProbe.frame(fps, previous, lastSwap);
        FrameStats.record(fps, period, elapsed, lastSwap - previous, buffers, overruns);
        buffers = overruns = 0;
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
