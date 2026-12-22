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
                    GpuFences.poll();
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
            for (int round=0; round<2; round++) {
                boolean buffer = true;
                long[] intervals = new long[360];
                long last = 0;
                int late = 0;
                for (int i=-30; i<intervals.length; i++) {
                    PresentQueue.beforeTasks();
                    work(250_000);
                    PresentQueue.afterTasks();
                    if (i%6 == 0) {
                        PresentQueue.beforeTick();
                        work(1_600_000);
                        PresentQueue.afterTick();
                    }
                    PresentQueue.drain();
                    long time = dispatch.getLong(null);
                    if (i > -30 && last != 0 && i >= 1) intervals[i-1] = time - last;
                    last = time;
                    Stages.beginRender();
                    Stages.beginLevel();
                    work(i%6 == 0 ? (args.length == 0 ? 7_500_000 : 10_000_000) : 5_600_000);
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
                    assert Pacer.captureLimit(120);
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
                GpuFences.reset();
                assert glGetError() == GL_NO_ERROR;
                Arrays.sort(intervals);
                assert intervals[0] >= 8_333_333;
                for (long value : intervals) if (value > 8_833_333) late++;
                System.out.printf("Buffer=%b frames=%d late=%d p99=%.3f ms%n",
                        buffer, intervals.length, late, intervals[356]/1e6);
            }
        } finally {
            glfwDestroyWindow(w);
            glfwTerminate();
        }
    }
}
