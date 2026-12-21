package local.swapclock;

import java.util.concurrent.CompletableFuture;

/** Aggregate on the render thread. Emit only one summary per 30 seconds of frames. */
final class FrameStats {
    private static final long TOLERANCE = 500_000L;
    private static int target;
    private static int count;
    private static int lateOnEntry;
    private static int lateDuringWait;
    private static long worstEntry;
    private static long worstWait;
    private static long worstInterval;

    private static int budgetCuts;
    private static long maxUpload;

    static void chunks(int fps, int cuts, long duration) {
        if (target != fps) reset(fps);
        budgetCuts += cuts;
        maxUpload = Math.max(maxUpload, duration);
    }

    private FrameStats() {}

    static void record(int fps, long period, long elapsed, long interval) {
        if (target != fps) reset(fps);
        long entryDelay = Math.max(0, elapsed - period);
        long waitDelay = Math.max(0, interval - Math.max(period, elapsed));
        if (entryDelay > TOLERANCE) lateOnEntry++;
        if (elapsed < period && waitDelay > TOLERANCE) lateDuringWait++;
        worstEntry = Math.max(worstEntry, entryDelay);
        if (elapsed < period) worstWait = Math.max(worstWait, waitDelay);
        worstInterval = Math.max(worstInterval, interval);
        if (++count >= 30L * fps) {
            Summary sample = new Summary(fps, count, lateOnEntry, lateDuringWait,
                    worstEntry / 1000, worstWait / 1000, worstInterval / 1000,
                    budgetCuts, maxUpload / 1000);
            reset(fps);
            CompletableFuture.runAsync(sample);
        }
    }

    static void reset(int fps) {
        target = fps;
        budgetCuts = 0;
        maxUpload = 0;
        count = lateOnEntry = lateDuringWait = 0;
        worstEntry = worstWait = worstInterval = 0;
    }

    private record Summary(int fps, int frames, int lateBefore, int lateWaiting,
                           long maxBeforeUs, long maxWaitingUs, long maxIntervalUs,
                           int budgetCuts, long maxUploadUs)
            implements Runnable {
        public void run() {
            System.out.println("[SwapClock] " + this);
        }
    }
}

