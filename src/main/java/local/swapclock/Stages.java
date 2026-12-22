package local.swapclock;

import java.util.concurrent.CompletableFuture;

/** Render-thread durations between two swap requests. Upload is a nested measurement. */
public final class Stages {
    private static long tasks, tick, render, level, renderStart, levelStart;
    private static int count;
    private static Batch batch = new Batch();

    private Stages() {}

    static void tasks(long ns) { tasks += ns; }
    static void tick(long ns) { tick += ns; }
    public static void beginRender() {
        if (Pacer.currentLimit() == 120) {
            GpuTimes.begin();
            GpuFences.poll();
        }
        renderStart = System.nanoTime();
    }
    public static void endRender() {
        if (renderStart != 0) render += System.nanoTime() - renderStart;
        renderStart = 0;
        GpuTimes.end();
    }
    public static void beginLevel() { levelStart = System.nanoTime(); }
    public static void endLevel() {
        if (levelStart != 0) level += System.nanoTime() - levelStart;
        levelStart = 0;
    }

    static void frame(int fps, long elapsed, long swap, long upload) {
        if (fps == 120) {
            boolean late = elapsed > 8_833_333L;
            GpuTimes.mark(late);
            Group group = late ? batch.late : batch.normal;
            long rest = Math.max(0, elapsed - tasks - tick - render - swap);
            group.add(tasks, tick, level, Math.max(0, render - level), swap, rest, upload);
            if (elapsed > batch.max) {
                batch.max = elapsed;
                batch.worst.clear();
                batch.worst.add(tasks, tick, level, Math.max(0, render - level), swap, rest, upload);
            }
            if (++count == 3600) {
                batch.gpu = GpuTimes.summary();
                batch.pressure = GpuPressure.snapshot();
                CompletableFuture.runAsync(batch);
                batch = new Batch();
                count = 0;
            }
        } else if (count != 0) {
            count = 0;
            batch = new Batch();
            GpuTimes.reset();
        }
        tasks = tick = render = level = renderStart = levelStart = 0;
    }

    static final class Group {
        int frames, withTick;
        long task, ticks, world, otherRender, swap, rest, uploads;
        void clear() {
            frames = withTick = 0;
            task = ticks = world = otherRender = swap = rest = uploads = 0;
        }
        void add(long t, long k, long w, long r, long s, long extra, long u) {
            frames++;
            if (k > 0) withTick++;
            task += t; ticks += k; world += w; otherRender += r;
            swap += s; rest += extra; uploads += u;
        }
        public String toString() {
            long d = Math.max(1, frames) * 1000L;
            return "[frames=" + frames + ",withTick=" + withTick + ",tasks=" + task/d
                    + ",tick=" + ticks/d + ",world=" + world/d + ",otherRender=" + otherRender/d
                    + ",swap=" + swap/d + ",rest=" + rest/d + ",nestedUpload=" + uploads/d + "]";
        }
    }

    private static final class Batch implements Runnable {
        final Group late = new Group(), normal = new Group(), worst = new Group();
        long max;
        String gpu;
        GpuPressure.Stats pressure;
        public void run() {
            System.out.println("[SwapClock] Stages meanUs normal" + normal + " late" + late
                    + " worst" + worst + " maxBeforeWaitUs=" + max/1000 + " " + gpu + " " + pressure);
        }
    }
}
