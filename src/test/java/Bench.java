import local.swapclock.Pacer;
import java.util.Arrays;
import java.util.concurrent.locks.LockSupport;

public class Bench {
    public static void main(String[] args) {
        Pacer.beforeSwap();
        if (Pacer.captureLimit(0)) throw new AssertionError("Invalid cap");
        Thread.currentThread().interrupt();
        Pacer.captureLimit(1);
        Pacer.beforeSwap();
        if (!Thread.interrupted()) throw new AssertionError("Lost interrupt");
        long start = System.nanoTime();
        for (int i = 0; i < 50; i++) Pacer.beforeSwap();
        if (System.nanoTime() - start > 100_000_000L) throw new AssertionError("Uncapped");

        for (int fps : new int[]{30, 60, 75, 100, 120, 144, 165, 240}) {
            long[] times = new long[fps == 120 ? 480 : 120];
            Pacer.beforeSwap();
            long previous = System.nanoTime();
            for (int i = 0; i < times.length; i++) {
                if (!Pacer.captureLimit(fps)) throw new AssertionError("Missing swap");
                long work = (1_000_000_000L / fps) * (15 + (i * 17) % 60) / 100;
                while (System.nanoTime() - previous < work) Thread.onSpinWait();
                Pacer.beforeSwap();
                long now = System.nanoTime();
                times[i] = now - previous;
                previous = now;
            }
            Arrays.sort(times);
            System.out.printf("%d FPS median %.3f ms, p99 %.3f ms, max %.3f ms%n",
                    fps, times[times.length / 2] / 1e6,
                    times[times.length * 99 / 100] / 1e6, times[times.length - 1] / 1e6);
        }

        Pacer.captureLimit(120);
        LockSupport.parkNanos(25_000_000L);
        Pacer.beforeSwap();
        long late = System.nanoTime();
        Pacer.captureLimit(120);
        Pacer.beforeSwap();
        if (System.nanoTime() - late < 8_000_000L) throw new AssertionError("Catch-up burst");
    }
}
