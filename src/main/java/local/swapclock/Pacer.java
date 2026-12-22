package local.swapclock;

/** Called only by the render thread, immediately before the buffer swap. */
public final class Pacer {
    private static final long MILLIS = 1_000_000L;
    private static int waitLimit;
    private static long minGuard, maxGuard;
    private static long guard;
    private static long lastSwap;
    private static int pendingLimit;
    private static boolean swapped;

    private static final boolean EARLY = !Boolean.getBoolean("swapclock.disableEarlyFlush");
    private static long swapStart, previousSwap, flushStart;

    static boolean hasSlack(int fps, long age) {
        return fps > 0 && age >= 0 && age < Timing.period(fps) - Timing.slack(fps);
    }

    public static boolean prepareFlush() {
        if (!EARLY || pendingLimit <= 0) return false;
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
        // The cap may change while this image is still pending.
        int fps = queued != 0 ? queued : pendingLimit;
        return fps > 0 && frameAge() + guardNs < Timing.period(fps);
    }

    static boolean defer(long guardNs) {
        if (queued != 0 || pendingLimit <= 0 || !room(guardNs)) return false;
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
        if (!room(-Timing.TOLERANCE)) overruns++;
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
            waitLimit = 0;
            ChunkBudget.finish(0, 0);
            FrameStats.reset(0);
            Stages.frame(0, 0, 0, 0);
            GcProbe.frame(0, 0, 0);
            buffers = overruns = 0;
            lastSwap = System.nanoTime();
            return;
        }

        if (waitLimit != fps) {
            waitLimit = fps;
            minGuard = Timing.minSpin(fps);
            maxGuard = Timing.maxSpin(fps);
            guard = minGuard;
        }
        long period = Timing.period(fps);
        long start = System.nanoTime();
        long elapsed = start - lastSwap;
        FrameStats.presentation(fps, previousSwap, flushDuration);
        flushDuration = 0;
        flushStart = 0;
        ChunkBudget.finish(fps, elapsed);
        long remaining = lastSwap + period - System.nanoTime();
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

    private static WindowsTimer timer = openTimer();

    static void initialize() { /* Initialize before the first capped frame. */ }

    private static WindowsTimer openTimer() {
        if (!System.getProperty("os.name", "").startsWith("Windows")
                || Boolean.getBoolean("swapclock.disableHighResTimer")) return null;
        try {
            WindowsTimer t = new WindowsTimer();
            Runtime.getRuntime().addShutdownHook(new Thread(t::close, "SwapClock timer cleanup"));
            System.out.println("[SwapClock] Windows high-resolution timer enabled");
            return t;
        } catch (RuntimeException | LinkageError unavailable) {
            System.out.println("[SwapClock] Using Java timer " + unavailable);
            return null;
        }
    }

    private static void waitFor(long deadline, long remaining) {
        if (Thread.currentThread().isInterrupted()) return;
        long sleepNs = remaining - guard;
        if (sleepNs >= 250_000 && timer != null) {
            long started = System.nanoTime();
            try {
                if (timer.sleep(sleepNs)) {
                    adaptWait(System.nanoTime() - started - sleepNs);
                } else {
                    timer.close();
                    timer = null;
                }
            } catch (LinkageError | RuntimeException failure) {
                timer = null;
            }
        }
        if (timer == null) {
            long millis = (deadline - System.nanoTime() - guard) / MILLIS;
            if (millis > 0) {
                long started = System.nanoTime();
                try {
                    Thread.sleep(millis);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
                adaptWait(System.nanoTime() - started - millis * MILLIS);
            }
        }
        while (deadline - System.nanoTime() > 0) Thread.onSpinWait();
    }

    private static void adaptWait(long oversleep) {
        long requested = Math.min(maxGuard, oversleep + 400_000L);
        guard = Math.max(minGuard, Math.max(requested, guard - Timing.scale(waitLimit, 5_000)));
    }
}
