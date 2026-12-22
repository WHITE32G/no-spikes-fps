package local.swapclock;

/**
 * Limits the estimated upload cost of newly scheduled Sodium mesh jobs.
 * All access is on the render thread. Finished mesh data stays owned by Sodium.
 */
public final class ChunkBudget {
    private static final boolean ENABLED = !Boolean.getBoolean("swapclock.disableChunkBudget");
    private static final long FLOOR_NS = 350_000;
    private static final long RESERVE_NS = 650_000;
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
        if (!ENABLED || fps < 90 || original <= FLOOR_NS) return original;
        long age = Pacer.frameAge();
        long result = estimate(original, fps, age);
        if (result < original) limitedCalls++;
        issued += result;
        return result;
    }

    static long estimate(long original, int fps, long age) {
        long period = 1_000_000_000L / fps;
        long target = fps == lastLimit ? allowance : period / 10;
        target = GpuPressure.budget(target, fps);
        // Additional terrain passes share the same frame, even with shaders.
        long available = Math.min(target - issued, period - age - RESERVE_NS);
        return Math.min(original, Math.max(FLOOR_NS, available));
    }

    static void finish(int fps, long elapsed) {
        if (fps >= 90) {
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
        long period = 1_000_000_000L / fps;
        if (lastLimit != fps) {
            lastLimit = fps;
            allowance = period / 10;
            recentBase = 0;
        }
        // Estimate other rendering costs separately so a burst of uploads
        // does not suppress future work indefinitely. Decay by 50 us/frame.
        long base = Math.clamp(elapsed - uploads, 0L, period);
        recentBase = Math.max(base, recentBase - 50_000);
        long ceiling = Math.max(FLOOR_NS, Math.min(period * 3 / 20, period - recentBase - 250_000));
        // Shed load immediately after a costly frame; restore gradually to avoid bursts.
        if (elapsed > period - RESERVE_NS || uploads > period / 5) {
            allowance = Math.max(FLOOR_NS, allowance * 3 / 4);
        } else if (elapsed < period - 2 * RESERVE_NS) {
            allowance += 25_000;
        }
        allowance = Math.min(allowance, ceiling);
    }
}
