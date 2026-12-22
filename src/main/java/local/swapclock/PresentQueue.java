package local.swapclock;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

/** One outstanding default back buffer. No context migration or texture copies. */
public final class PresentQueue {
    private static final boolean ENABLED = !Boolean.getBoolean("swapclock.disableBuffer");
    private static final boolean LEGACY = Boolean.getBoolean("swapclock.legacyGuards");
    private static boolean armed, queuedTasks, queuedTick;
    private static long window;
    private static int target;
    private static long taskGuard, tickGuard;
    private static long taskStart, tickStart;

    private PresentQueue() {}

    public static void arm(boolean normal) { armed = normal && ENABLED; }

    static long guard(long old, long cost) {
        return Math.clamp(Math.max(old - 25_000, cost + 500_000), 1_000_000L, 7_000_000L);
    }

    public static void submit(long handle) {
        int fps = Pacer.currentLimit();
        if (target != fps) {
            target = fps;
            if (fps > 0) {
                taskGuard = Timing.scale(fps, 1_400_000);
                tickGuard = Timing.scale(fps, 2_800_000);
            }
        }
        if (LEGACY && fps > 0) {
            taskGuard = Math.max(Timing.scale(fps, 1_400_000), taskGuard - 10_000);
            tickGuard = Math.max(Timing.scale(fps, 2_800_000), tickGuard - 10_000);
        }
        boolean allow = armed;
        armed = false;
        // A nested display update can replace an outstanding image.
        if (window != 0) {
            window = 0;
            Pacer.cancelDeferred();
        }
        if (fps > 0) {
            GpuFences.insert();
            if (allow && GpuPressure.holdCpu()) allow = false;
        } else GpuFences.reset();
        if (Pacer.prepareFlush()) GL11.glFlush();
        Pacer.finishFlush();
        if (allow && handle != 0 && Pacer.defer(taskGuard)) {
            window = handle;
            return;
        }
        Pacer.beforeSwap();
        swap(handle);
    }

    private static void swap(long handle) {
        Pacer.startSwap();
        GLFW.glfwSwapBuffers(handle);
        Pacer.endSwap();
    }

    // Observe work even when it did not fit. A costly outlier must not prevent
    // the scheduler from learning that subsequent ticks are cheap again.
    static long predict(long previous, long cost, long floor, int fps) {
        return Math.clamp(Math.max(previous - Timing.scale(fps, 125_000), cost + Timing.slack(fps)),
                Timing.scale(fps, floor), Timing.scale(fps, 7_000_000));
    }

    public static void beforeTasks() {
        if (window != 0 && !Pacer.room(taskGuard)) drain();
        queuedTasks = window != 0;
        taskStart = System.nanoTime();
    }

    public static void afterTasks() {
        if (taskStart == 0) return;
        long cost = System.nanoTime() - taskStart;
        taskStart = 0;
        Stages.tasks(cost);
        if (LEGACY && queuedTasks) taskGuard = guard(taskGuard, cost);
        if (!LEGACY && target > 0) taskGuard = predict(taskGuard, cost, 950_000, target);
    }

    public static void beforeTick() {
        if (window != 0 && !Pacer.room(tickGuard)) drain();
        queuedTick = window != 0;
        tickStart = System.nanoTime();
    }

    public static void afterTick() {
        if (tickStart == 0) return;
        long cost = System.nanoTime() - tickStart;
        tickStart = 0;
        Stages.tick(cost);
        if (LEGACY && queuedTick) tickGuard = guard(tickGuard, cost);
        if (!LEGACY && target > 0) tickGuard = predict(tickGuard, cost, 1_600_000, target);
    }

    public static void drain() {
        if (window == 0) return;
        long handle = window;
        window = 0;
        if (GLFW.glfwGetCurrentContext() != handle) {
            Pacer.cancelDeferred();
            return;
        }
        Pacer.presentDeferred();
        swap(handle);
    }
}
