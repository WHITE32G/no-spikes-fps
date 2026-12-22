package local.swapclock;

import java.util.concurrent.CompletableFuture;

/** Aggregate on the render thread. Emit only one summary per 30 seconds of frames. */
final class FrameStats {
    private static final long TOLERANCE = Timing.TOLERANCE;
    private static int target;
    private static int count, buffered, bufferOverruns;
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
        upload = duration;
        maxUpload = Math.max(maxUpload, duration);
    }

    private static int earlyFlushes, smallLate;
    private static long swap, maxSwap, swapAtWorst, uploadAtWorst, worstEpochMs, upload, maxFlush;

    static void presentation(int fps, long previousSwap, long flush) {
        if (target != fps) reset(fps);
        swap = previousSwap;
        maxSwap = Math.max(maxSwap, swap);
        if (flush > 0) earlyFlushes++;
        maxFlush = Math.max(maxFlush, flush);
    }

    private FrameStats() {}

    static void record(int fps, long period, long elapsed, long interval, int buffers, int overruns) {
        if (target != fps) reset(fps);
        Stages.frame(fps, elapsed, swap, upload);
        buffered += buffers;
        bufferOverruns += overruns;
        long entryDelay = Math.max(0, elapsed - period);
        long waitDelay = Math.max(0, interval - Math.max(period, elapsed));
        if (entryDelay > TOLERANCE) lateOnEntry++;
        if (elapsed < period && waitDelay > TOLERANCE) lateDuringWait++;
        worstEntry = Math.max(worstEntry, entryDelay);
        if (elapsed < period) worstWait = Math.max(worstWait, waitDelay);
        if (entryDelay > TOLERANCE && entryDelay <= 2_000_000) smallLate++;
        if (interval > worstInterval) {
            worstInterval = interval;
            swapAtWorst = swap;
            uploadAtWorst = upload;
            worstEpochMs = System.currentTimeMillis();
        }
        if (++count >= Timing.window(fps)) {
            Summary sample = new Summary(fps, count, lateOnEntry, lateDuringWait,
                    worstEntry / 1000, worstWait / 1000, worstInterval / 1000,
                    budgetCuts, maxUpload / 1000, smallLate, earlyFlushes, maxFlush / 1000,
                    maxSwap / 1000, swapAtWorst / 1000, uploadAtWorst / 1000, worstEpochMs, buffered, bufferOverruns);
            reset(fps);
            CompletableFuture.runAsync(sample);
        }
    }

    static void reset(int fps) {
        target = fps;
        budgetCuts = buffered = bufferOverruns = 0;
        maxUpload = 0;
        smallLate = earlyFlushes = 0;
        maxSwap = maxFlush = swapAtWorst = uploadAtWorst = swap = upload = worstEpochMs = 0;
        count = lateOnEntry = lateDuringWait = 0;
        worstEntry = worstWait = worstInterval = 0;
    }

    private record Summary(int fps, int frames, int lateBefore, int lateWaiting,
                           long maxBeforeUs, long maxWaitingUs, long maxIntervalUs,
                           int budgetCuts, long maxUploadUs, int lateHalfToTwoMs,
                           int earlyFlushes, long maxFlushUs, long maxSwapUs,
                           long swapAtWorstUs, long uploadAtWorstUs, long worstEpochMs, int buffered, int bufferOverruns)
            implements Runnable {
        public void run() {
            System.out.println("[SwapClock] " + this);
        }
    }
}
