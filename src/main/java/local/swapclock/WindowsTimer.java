package local.swapclock;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.LongByReference;
import com.sun.jna.win32.StdCallLibrary;

/** Single auto-reset timer for the render thread. No system-wide timer changes. */
final class WindowsTimer implements AutoCloseable {
    public interface Api extends StdCallLibrary {
        Pointer CreateWaitableTimerExW(Pointer attributes, Pointer name, int flags, int access);
        int SetWaitableTimer(Pointer timer, LongByReference due, int period, Pointer callback,
                             Pointer argument, int resume);
        int WaitForSingleObject(Pointer timer, int timeout);
        int CloseHandle(Pointer handle);
    }
    private final Api api = Native.load("kernel32", Api.class);
    private final LongByReference due = new LongByReference();
    private Pointer handle;

    WindowsTimer() {
        // CREATE_WAITABLE_TIMER_HIGH_RESOLUTION, SYNCHRONIZE | TIMER_MODIFY_STATE
        handle = api.CreateWaitableTimerExW(null, null, 2, 0x100002);
        if (handle == null) throw new IllegalStateException("Timer unsupported");
    }

    synchronized boolean sleep(long ns) {
        if (handle == null) return false;
        due.setValue(-Math.max(1, ns / 100));
        return api.SetWaitableTimer(handle, due, 0, null, null, 0) != 0
                && api.WaitForSingleObject(handle, (int)(ns / 1_000_000) + 5) == 0;
    }

    public synchronized void close() {
        if (handle != null) api.CloseHandle(handle);
        handle = null;
    }
}
