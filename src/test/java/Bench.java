import local.swapclock.Pacer;
import java.util.Arrays;

public class Bench {
    public static void main(String[] args) {
        Pacer.beforeSwap();
        // A missed deadline must not accumulate debt, and uncapped frames must not wait.
        Pacer.captureLimit(1);
        Pacer.beforeSwap();
        long uncapped = System.nanoTime();
        for (int i=0; i<50; i++) Pacer.beforeSwap();
        if (System.nanoTime()-uncapped > 100_000_000L) throw new AssertionError("Uncapped");
        for (int fps : new int[]{100, 120, 144}) {
            long[] times = new long[240];
            for (int i=0; i<times.length; i++) {
                long start = System.nanoTime();
                if (!Pacer.captureLimit(fps)) throw new AssertionError();
                long work = 1000000L + (i * 100003L) % 5000000L;
                while (System.nanoTime()-start < work) Thread.onSpinWait();
                Pacer.beforeSwap();
                times[i] = System.nanoTime()-start;
            }
            Arrays.sort(times);
            System.out.printf("%d fps: median %.3f ms, p95 %.3f ms, max %.3f ms%n",
                fps, times[120]/1e6, times[227]/1e6, times[239]/1e6);
        }
    }
}

