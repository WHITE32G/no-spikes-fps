package local.swapclock;

import java.time.Instant;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import jdk.jfr.consumer.RecordingStream;

/** Match measured presentation intervals against JFR events on a background thread. */
final class GcProbe {
    private static final int N = 3600;
    private static final ArrayDeque<Span> spans = new ArrayDeque<>();
    private static volatile boolean ready;
    private static volatile long renderer;
    private static long[] boundaries = new long[N+1];
    private static int n;
    private static long base, epoch;
    private static final long LATE = 1_000_000_000L / 120 + 500_000;

    record Span(long start, long end, boolean stall) {}

    static long renderId() { return renderer; }

    static void start() {
        if (Boolean.getBoolean("swapclock.disableProbe")) return;
        Thread.ofPlatform().daemon().name("SwapClock GC listener").start(() -> {
            try (RecordingStream stream = new RecordingStream()) {
                stream.setMaxSize(16L << 20);
                stream.setMaxAge(Duration.ofMinutes(2));
                stream.enable("jdk.GCPhasePause").withoutStackTrace().withoutThreshold();
                stream.enable("jdk.ZAllocationStall").withoutStackTrace().withoutThreshold();
                stream.onEvent("jdk.GCPhasePause", e -> add(e.getStartTime(), e.getEndTime(), false));
                stream.onEvent("jdk.ZAllocationStall", e -> {
                    if (e.getThread() != null && e.getThread().getJavaThreadId() == renderer)
                        add(e.getStartTime(), e.getEndTime(), true);
                });
                RenderSamples.register(stream);
                stream.onFlush(() -> {
                    if (!ready) System.out.println("[SwapClock] JFR listener active");
                    ready = true;
                });
                stream.start();
            } catch (Exception | LinkageError e) {
                System.out.println("[SwapClock] GC monitor unavailable " + e);
            } finally { ready = false; }
        });
    }

    private static long ns(Instant t) { return t.getEpochSecond()*1_000_000_000L + t.getNano(); }

    private static void add(Instant from, Instant to, boolean stall) {
        synchronized (spans) {
            if (spans.size() == 16384) spans.removeFirst();
            spans.addLast(new Span(ns(from), ns(to), stall));
        }
    }

    static void frame(int fps, long previous, long current) {
        if (fps != 120 || !ready) { n = 0; return; }
        if (n == 0) {
            renderer = Thread.currentThread().threadId();
            Instant now = Instant.now();
            base = System.nanoTime();
            epoch = ns(now);
            boundaries[0] = epoch + (previous - base);
        }
        boundaries[++n] = epoch + (current - base);
        if (n == N) {
            long[] batch = boundaries;
            boundaries = new long[N+1];
            n = 0;
            CompletableFuture.delayedExecutor(4, TimeUnit.SECONDS).execute(() -> {
                Span[] events;
                synchronized (spans) { events = spans.toArray(Span[]::new); }
                System.out.println("[SwapClock] " + compare(batch, events));
                RenderSamples.report(batch);
            });
        }
    }

    record GcWindow(long endEpochMs, int frames, int late, int lateWithPause,
                    int lateWithRenderStall, int lateWithEither, int onTimeWithEither,
                    long maxOverlapUs) {}

    static GcWindow compare(long[] b, Span[] events) {
        int late = 0, pauses = 0, stalls = 0, either = 0, normal = 0;
        long longest = 0;
        for (int i=1; i<b.length; i++) {
            boolean pause = false, stall = false;
            for (Span s : events) {
                long overlap = Math.min(b[i], s.end) - Math.max(b[i-1], s.start);
                if (overlap <= 0) continue;
                longest = Math.max(longest, overlap);
                if (s.stall) stall = true;
                else pause = true;
            }
            if (b[i]-b[i-1] > LATE) {
                late++;
                if (pause) pauses++;
                if (stall) stalls++;
                if (pause || stall) either++;
            } else if (pause || stall) normal++;
        }
        return new GcWindow(b[b.length-1]/1_000_000, b.length-1, late, pauses, stalls,
                either, normal, longest/1000);
    }
}
