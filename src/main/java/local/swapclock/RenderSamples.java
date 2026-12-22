package local.swapclock;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import jdk.jfr.consumer.*;

/** All stack inspection runs off the render thread. Samples are hints, not attribution. */
final class RenderSamples {
    private static final boolean ENABLED = !Boolean.getBoolean("swapclock.disableSamples");
    private static final ArrayDeque<Sample> samples = new ArrayDeque<>();
    record Sample(long time, String method, String mod) {}

    static void register(RecordingStream stream) {
        if (!ENABLED) return;
        for (String event : new String[]{"jdk.ExecutionSample", "jdk.NativeMethodSample"}) {
            stream.enable(event).withPeriod(Duration.ofMillis(10)).withStackTrace();
            stream.onEvent(event, RenderSamples::accept);
        }
    }

    private static void accept(RecordedEvent e) {
        RecordedThread t = e.getThread("sampledThread");
        if (t == null || t.getJavaThreadId() != GcProbe.renderId()) return;
        RecordedStackTrace trace = e.getStackTrace();
        if (trace == null) return;
        String top = null, mod = null;
        for (RecordedFrame f : trace.getFrames()) {
            RecordedMethod m = f.getMethod();
            if (m == null) continue;
            RecordedClass type = m.getType();
            String name = type.getName();
            if (top == null) top = name + "." + m.getName();
            if (name.equals("local.swapclock.Pacer") && m.getName().equals("waitFor")) return;
            RecordedClassLoader loader = type.getClassLoader();
            if (loader == null || name.startsWith("local.swapclock.") || name.startsWith("java.") || name.startsWith("jdk.")
                    || name.startsWith("sun.") || name.startsWith("org.lwjgl.")
                    || name.startsWith("net.minecraft.") || name.startsWith("com.mojang.")
                    || name.startsWith("net.neoforged.") || name.startsWith("org.spongepowered.")) continue;
            if (mod == null) mod = name + "." + m.getName();
        }
        if (top == null) return;
        Instant at = e.getStartTime();
        Sample s = new Sample(at.getEpochSecond()*1_000_000_000L + at.getNano(), top, mod);
        synchronized (samples) {
            if (samples.size() >= 8192) samples.removeFirst();
            samples.addLast(s);
        }
    }

    static void report(long[] times, int fps) {
        if (!ENABLED) return;
        Sample[] copy;
        synchronized (samples) { copy = samples.toArray(Sample[]::new); }
        System.out.println("[SwapClock] " + compare(times, copy, fps));
    }

    private static String top(Map<String,Integer> hits) {
        return hits.entrySet().stream().sorted(Map.Entry.<String,Integer>comparingByValue().reversed())
                .limit(4).map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining(","));
    }

    record Hotspots(int fps, long endEpochMs, int lateSamples, int normalSamples, String lateMethods,
                    String lateExternal, String normalExternal) {}

    static Hotspots compare(long[] times, Sample[] data, int fps) {
        long threshold = Timing.late(fps);
        Map<String,Integer> methods = new HashMap<>(), external = new HashMap<>(), baseline = new HashMap<>();
        int late = 0, normal = 0;
        for (Sample s : data) {
            int pos = Arrays.binarySearch(times, s.time);
            int end = pos < 0 ? -pos - 1 : pos + 1;
            if (end <= 0 || end >= times.length) continue;
            if (times[end] - times[end-1] > threshold) {
                late++;
                methods.merge(s.method, 1, Integer::sum);
                if (s.mod != null) external.merge(s.mod, 1, Integer::sum);
            } else {
                normal++;
                if (s.mod != null) baseline.merge(s.mod, 1, Integer::sum);
            }
        }
        return new Hotspots(fps, times[times.length-1]/1_000_000, late, normal,
                top(methods), top(external), top(baseline));
    }
}
