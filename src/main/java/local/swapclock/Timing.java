package local.swapclock;

/** Nanoseconds. Scale work budgets with the frame period, bounding absolute costs. */
final class Timing {
    private Timing() {}
    static final long TOLERANCE = 500_000L;

    static long period(int fps) { return 1_000_000_000L / fps; }
    static long late(int fps) { return period(fps) + TOLERANCE; }
    static int window(int fps) { return (int)Math.min(30L * fps, 60_000L); }

    // Retain the tested 120 Hz tuning as the calibration point.
    static long scale(int fps, long ns) {
        return Math.clamp(ns * 120L / fps, ns / 2, ns * 2);
    }

    static long floor(int fps) { return scale(fps, 350_000); }
    static long reserve(int fps) { return scale(fps, 650_000); }
    static long slack(int fps) { return scale(fps, 500_000); }
    static long minSpin(int fps) {
        return Math.min(period(fps) / 2, Math.clamp(scale(fps, 1_350_000), 1_050_000L, 1_550_000L));
    }
    static long maxSpin(int fps) {
        return Math.max(minSpin(fps), Math.min(period(fps) / 2, 3_000_000L));
    }
}
