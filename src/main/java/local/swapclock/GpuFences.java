package local.swapclock;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import static org.lwjgl.opengl.GL32.*;

/** At most three markers per context. Never ask the driver to wait or flush. */
final class GpuFences {
    private static final long[] sync = new long[3];
    private static int head, size;
    private static boolean failed;
    private static GLCapabilities owner;

    private GpuFences() {}

    static void poll(int fps) {
        if (!GpuPressure.ENABLED) return;
        GLCapabilities caps = GL.getCapabilities();
        if (owner != caps) {
            // Old syncs belong to the destroyed context. Never reuse their handles.
            owner = caps;
            head = size = 0;
            failed = !caps.OpenGL32;
            GpuPressure.reset();
        }
        while (!failed && size > 0) {
            int state = glClientWaitSync(sync[head], 0, 0L);
            if (state == GL_TIMEOUT_EXPIRED) break;
            if (state == GL_WAIT_FAILED) { disable(); break; }
            remove();
        }
        GpuPressure.update(size, fps);
    }

    static void insert() {
        if (!GpuPressure.ENABLED || failed || owner == null || size == sync.length
                || GL.getCapabilities() != owner) return;
        long marker = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        if (marker == 0) { disable(); return; }
        sync[(head + size) % sync.length] = marker;
        size++;
        GpuPressure.submitted();
    }

    private static void remove() {
        glDeleteSync(sync[head]);
        head = (head + 1) % sync.length;
        size--;
    }

    private static void disable() {
        failed = true;
        reset();
        System.out.println("[SwapClock] GPU fence unavailable, using timing feedback only");
    }

    static void reset() {
        if (size > 0 && GL.getCapabilities() == owner) while (size > 0) remove();
        head = size = 0;
        GpuPressure.reset();
    }
}
