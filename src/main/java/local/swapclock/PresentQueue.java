package local.swapclock;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

/** One outstanding default back buffer. No context migration or texture copies. */
public final class PresentQueue {
    private static final boolean ENABLED = !Boolean.getBoolean("swapclock.disableBuffer");
    private static boolean armed;
    private static long window;
    private static long taskGuard = 1_400_000, tickGuard = 2_800_000;
    private static long taskStart, tickStart;

    private PresentQueue() {}

    public static void arm(boolean normal) { armed = normal && ENABLED; }

    static long guard(long old, long cost) {
        return Math.clamp(Math.max(old - 25_000, cost + 500_000), 1_000_000L, 7_000_000L);
    }

    public static void submit(long handle) {
        taskGuard = Math.max(1_400_000, taskGuard - 10_000);
        tickGuard = Math.max(2_800_000, tickGuard - 10_000);
        boolean allow = armed;
        armed = false;
        // A nested display update can replace an outstanding image.
        if (window != 0) {
            window = 0;
            Pacer.cancelDeferred();
        }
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

    public static void beforeTasks() {
        if (window == 0) return;
        if (!Pacer.room(taskGuard)) drain();
        else taskStart = System.nanoTime();
    }

    public static void afterTasks() {
        if (taskStart != 0) {
            taskGuard = guard(taskGuard, System.nanoTime() - taskStart);
            taskStart = 0;
        }
    }

    public static void beforeTick() {
        if (window == 0) return;
        if (!Pacer.room(tickGuard)) drain();
        else tickStart = System.nanoTime();
    }

    public static void afterTick() {
        if (tickStart != 0) {
            tickGuard = guard(tickGuard, System.nanoTime() - tickStart);
            tickStart = 0;
        }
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
