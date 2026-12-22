package local.swapclock;

public final class DynamicCapTest {
    public static void main(String[] args) throws Exception {
        for (int fps = 1; fps <= 1000; fps++) {
            long period = Timing.period(fps);
            assert Timing.minSpin(fps) <= Timing.maxSpin(fps);
            assert Pacer.hasSlack(fps, 0);
            assert !Pacer.hasSlack(fps, period);
            assert Timing.window(fps) == fps * 30;
            long[] frames = {0, period, period * 2 + 500_001};
            assert GcProbe.compare(frames, new GcProbe.Span[0], fps).late() == 1;
            assert RenderSamples.compare(frames, new RenderSamples.Sample[]{
                    new RenderSamples.Sample(period, "late", null)}, fps).lateSamples() == 1;
            GpuPressure.reset();
            GpuPressure.span(period);
            GpuPressure.update(0, fps);
            GpuPressure.span(period);
            GpuPressure.update(0, fps);
            assert GpuPressure.budget(period, fps) == Timing.reserve(fps);
            GpuPressure.update(2, fps);
            assert GpuPressure.budget(period, fps) == Timing.floor(fps);
            assert ChunkBudget.estimate(period, fps, period) == Timing.floor(fps);
            assert ChunkBudget.estimate(1000, fps, 0) == 1000;
        }
        GpuPressure.reset();
        var last = Pacer.class.getDeclaredField("lastSwap");
        last.setAccessible(true);
        Pacer.beforeSwap();
        int[] limits = {60, 240, 30, 75, 165, 144, 100, 120, 0};
        assert Pacer.captureLimit(limits[0]);
        for (int i=0; i<limits.length-1; i++) {
            long from = last.getLong(null);
            int next = limits[i+1];
            assert Pacer.defer(0);
            if (next > 0) assert Pacer.captureLimit(next);
            Pacer.presentDeferred();
            assert last.getLong(null)-from >= Timing.period(limits[i]);
            assert Pacer.currentLimit() == next;
        }
        assert !Pacer.defer(0);
        Pacer.beforeSwap();
        assert ChunkBudget.limit(2_000_000) == 2_000_000;
        System.out.println("Dynamic budgets, thresholds, queued cap changes and uncapped mode passed");
    }
}
