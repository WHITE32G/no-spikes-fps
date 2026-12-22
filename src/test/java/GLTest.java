package local.swapclock;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import org.lwjgl.opengl.GL;
import java.util.Arrays;

public final class GLTest {
    static void work(long ns) {
        long end = System.nanoTime() + ns;
        while (System.nanoTime() < end) Thread.onSpinWait();
    }
    public static void main(String[] args) throws Exception {
        var dispatch = Pacer.class.getDeclaredField("lastSwap");
        dispatch.setAccessible(true);
        var entries = FrameStats.class.getDeclaredField("lateOnEntry");
        entries.setAccessible(true);
        var waits = FrameStats.class.getDeclaredField("lateDuringWait");
        waits.setAccessible(true);
        if (!glfwInit()) throw new AssertionError("GLFW");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        long w = glfwCreateWindow(320, 180, "SwapClock test", 0, 0);
        if (w == 0) throw new AssertionError("window");
        try {
            glfwMakeContextCurrent(w);
            GL.createCapabilities();
            glfwSwapInterval(0);
            System.out.println(glGetString(GL_RENDERER));
            if (GpuPressure.ENABLED) {
                // Rapid submissions exercise the bounded ring with no intentional wait.
                for (int i=0; i<96; i++) {
                    GpuFences.poll(120);
                    for (int k=0; k<16; k++) {
                        glClearColor(k/16f, 0, 0, 1);
                        glClear(GL_COLOR_BUFFER_BIT);
                    }
                    GpuFences.insert();
                    GpuPressure.holdCpu();
                    GpuPressure.budget(1_200_000, 120);
                    if ((i & 7) == 7) glFlush();
                }
                var stress = GpuPressure.snapshot();
                System.out.println("Rapid submission " + stress);
                assert stress.peakPending() <= 3 && stress.fences() > 0;
                GpuFences.reset();
                assert glGetError() == GL_NO_ERROR;
            }
            for (int fps : new int[]{30,60,75,100,120,144,165,240,60}) {
                long period = Timing.period(fps);
                boolean buffer = true;
                long[] intervals = new long[120];
                long last = 0;
                int late = 0, priorEntry = 0, priorWait = 0;
                for (int i=-10; i<intervals.length; i++) {
                    PresentQueue.beforeTasks();
                    work(period * 3/100);
                    PresentQueue.afterTasks();
                    if (i%6 == 0) {
                        PresentQueue.beforeTick();
                        work(period * 19/100);
                        PresentQueue.afterTick();
                    }
                    PresentQueue.drain();
                    if (i == 0) {
                        priorEntry = entries.getInt(null);
                        priorWait = waits.getInt(null);
                    }
                    long time = dispatch.getLong(null);
                    if (i > -10 && last != 0 && i >= 1) intervals[i-1] = time - last;
                    last = time;
                    Stages.beginRender();
                    Stages.beginLevel();
                    work(period * (i%6 == 0 ? (args.length == 0 ? 90 : 120) : 67) / 100);
                    glClearColor((i & 1),0,0,1);
                    glClear(GL_COLOR_BUFFER_BIT);
                    if (args.length > 1) {
                        for (int k=0; k<32; k++) {
                            glClearColor(k/32f, 0, 0, 1);
                            glClear(GL_COLOR_BUFFER_BIT);
                        }
                    }
                    Stages.endLevel();
                    Stages.endRender();
                    PresentQueue.arm(buffer);
                    PresentQueue.submit(w);
                    assert Pacer.captureLimit(fps);
                    assert glGetError() == GL_NO_ERROR;

                    glfwPollEvents();
                }
                PresentQueue.drain();
                intervals[intervals.length-1] = dispatch.getLong(null) - last;
                System.out.println(GpuTimes.summary());
                var stats = GpuPressure.snapshot();
                System.out.println(stats);
                if (GpuPressure.ENABLED) assert stats.fences() > 0;
                else assert stats.fences() == 0;
                assert glGetError() == GL_NO_ERROR;
                Arrays.sort(intervals);
                assert intervals[0] >= period;
                for (long value : intervals) if (value > Timing.late(fps)) late++;
                System.out.printf("FPS=%d frames=%d late=%d before=%d waiting=%d median=%.3f p99=%.3f ms%n",
                        fps, intervals.length, late, entries.getInt(null)-priorEntry,
                        waits.getInt(null)-priorWait, intervals[60]/1e6, intervals[118]/1e6);
            }
            for (int i=0; i<3; i++) {
                PresentQueue.drain();
                Stages.beginRender();
                glClear(GL_COLOR_BUFFER_BIT);
                Stages.endRender();
                PresentQueue.arm(true);
                PresentQueue.submit(w);
                assert Pacer.currentLimit()==0;
                assert glGetError()==GL_NO_ERROR;
            }
        } finally {
            glfwDestroyWindow(w);
            glfwTerminate();
        }
    }
}
