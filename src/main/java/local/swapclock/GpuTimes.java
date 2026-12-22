package local.swapclock;

import org.lwjgl.opengl.GL;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL33.*;

/** Paired GPU timeline timestamps. Reuse eight pairs and skip unavailable results. */
final class GpuTimes {
    private static final int SIZE = 8;
    private static final int[] start = new int[SIZE], end = new int[SIZE];
    private static final boolean[] delayed = new boolean[SIZE];
    private static int head, size, writing = -1, pending = -1, normal, late, over;
    private static long sumNormal, sumLate;
    private static boolean disabled = Boolean.getBoolean("swapclock.disableGpuProbe");

    static void begin(int fps) {
        if (disabled || writing >= 0 || pending >= 0) return;
        if (!GL.getCapabilities().OpenGL33) { disabled = true; return; }
        if (size >= 4 && glGetQueryObjecti(end[head], GL_QUERY_RESULT_AVAILABLE) != 0
                && glGetQueryObjecti(start[head], GL_QUERY_RESULT_AVAILABLE) != 0) {
            long ns = glGetQueryObjectui64(end[head], GL_QUERY_RESULT)
                    - glGetQueryObjectui64(start[head], GL_QUERY_RESULT);
            if (ns >= 0) {
                GpuPressure.span(ns);
                if (delayed[head]) { late++; sumLate += ns; }
                else { normal++; sumNormal += ns; }
                if (ns > Timing.period(fps)) over++;
            }
            head = (head + 1) % SIZE;
            size--;
        }
        if (size == SIZE) return;
        writing = (head + size) % SIZE;
        if (start[writing] == 0) {
            start[writing] = glGenQueries();
            end[writing] = glGenQueries();
        }
        glQueryCounter(start[writing], GL_TIMESTAMP);
    }

    static void end() {
        if (writing < 0) return;
        glQueryCounter(end[writing], GL_TIMESTAMP);
        pending = writing;
        writing = -1;
    }

    static void mark(boolean isLate) {
        if (pending < 0) return;
        delayed[pending] = isLate;
        pending = -1;
        size++;
    }

    static String summary() {
        String s = "gpuSpanUs[normal=" + sumNormal/Math.max(1, normal)/1000
                + ",late=" + sumLate/Math.max(1, late)/1000 + ",overBudget=" + over
                + ",samples=" + (normal+late) + "]";
        reset();
        return s;
    }

    static void reset() {
        head = size = late = normal = over = 0;
        pending = writing = -1;
        sumLate = sumNormal = 0;
    }
}
