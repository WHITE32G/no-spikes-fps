package local.swapclock;

/**
 * Limits the estimated upload cost of newly scheduled Sodium mesh jobs.
 * All access is on the render thread. Finished mesh data stays owned by Sodium.
 */
public final class ChunkBudget {
    private static final boolean ENABLED = !Boolean.getBoolean("swapclock.disableChunkBudget");
    private static long allowance;
    private static long recentBase;
    private static int lastLimit;
    private static long uploadStart;
    private static long uploadTime;
    private static long issued;
    private static int limitedCalls;

    private ChunkBudget() {}

    public static void beginUpload() {
        uploadStart = System.nanoTime();
    }

    public static void endUpload() {
        uploadTime += System.nanoTime() - uploadStart;
    }

    public static long limit(long original) {
        int fps = Pacer.currentLimit();
        if (!ENABLED || fps <= 0 || original <= Timing.floor(fps)) return original;
        long age = Pacer.frameAge();
        long result = estimate(original, fps, age);
        if (result < original) limitedCalls++;
        issued += result;
        return result;
    }

    static long estimate(long original, int fps, long age) {
        long period = Timing.period(fps);
        long target = fps == lastLimit ? allowance : period / 10;
        target = GpuPressure.budget(target, fps);
        // Additional terrain passes share the same frame, even with shaders.
        long available = Math.min(target - issued, period - age - Timing.reserve(fps));
        return Math.min(original, Math.max(Timing.floor(fps), available));
    }

    static void finish(int fps, long elapsed) {
        if (fps > 0) {
            adapt(fps, elapsed, uploadTime);
            FrameStats.chunks(fps, limitedCalls, uploadTime);
        } else {
            lastLimit = 0;
        }
        issued = 0;
        limitedCalls = 0;
        uploadTime = 0;
    }

    static void adapt(int fps, long elapsed, long uploads) {
        long period = Timing.period(fps);
        if (lastLimit != fps) {
            lastLimit = fps;
            allowance = period / 10;
            recentBase = 0;
        }
        // Estimate other rendering costs separately so a burst of uploads
        // does not suppress future work indefinitely. Scale the decay with the frame interval.
        long base = Math.clamp(elapsed - uploads, 0L, period);
        recentBase = Math.max(base, recentBase - Timing.scale(fps, 50_000));
        long ceiling = Math.max(Timing.floor(fps), Math.min(period * 3 / 20, period - recentBase - Timing.scale(fps, 250_000)));
        // Shed load immediately after a costly frame; restore gradually to avoid bursts.
        if (elapsed > period - Timing.reserve(fps) || uploads > period / 5) {
            allowance = Math.max(Timing.floor(fps), allowance * 3 / 4);
        } else if (elapsed < period - 2 * Timing.reserve(fps)) {
            allowance += Timing.scale(fps, 25_000);
        }
        allowance = Math.min(allowance, ceiling);
    }
}
