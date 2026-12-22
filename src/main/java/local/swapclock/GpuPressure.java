package local.swapclock;

/** Render thread only. No clock reads or driver calls in Sodium's scheduling path. */
final class GpuPressure {
    static final boolean ENABLED = !Boolean.getBoolean("swapclock.disableGpuControl");
    private static final boolean BUDGET = !Boolean.getBoolean("swapclock.disableGpuBudget");
    private static int pressure, pending, cuts, busyFrames, backoffs, peak, signals;
    private static long span;

    private GpuPressure() {}

    static void span(long ns) { span = ns; }

    static void update(int depth, int fps) {
        long period = Timing.period(fps);
        pending = depth;
        peak = Math.max(peak, depth);
        if (depth > 0) busyFrames++;
        // One outstanding submission is normal on a pipelined GPU. Require
        // repeated long spans or an actual backlog before shedding work.
        if (depth >= 2) pressure = 12;
        else if (span >= period * 96 / 100) pressure = Math.min(12, pressure + 3);
        else if (span < period * 876 / 1000) pressure = Math.max(0, pressure - 1);
        span = 0;
    }

    static boolean holdCpu() {
        if (!ENABLED || pending < 2) return false;
        backoffs++;
        return true;
    }

    static long budget(long target, int fps) {
        if (!ENABLED || !BUDGET || fps <= 0 || pressure < 5) return target;
        long cap = pressure >= 10 ? Timing.floor(fps) : Timing.reserve(fps);
        if (target > cap) cuts++;
        return Math.min(target, cap);
    }

    static void submitted() { signals++; }

    record Stats(int fences, int unfinishedFrames, int peakPending, int cpuBackoffs, int budgetClamps) {}

    static Stats snapshot() {
        Stats result = new Stats(signals, busyFrames, peak, backoffs, cuts);
        signals = busyFrames = peak = backoffs = cuts = 0;
        return result;
    }

    static void reset() {
        span = pressure = pending = 0;
        signals = busyFrames = peak = backoffs = cuts = 0;
    }
}
