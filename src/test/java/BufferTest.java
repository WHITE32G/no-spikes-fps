package local.swapclock;

public final class BufferTest {
    public static void main(String[] args) throws Exception {
        assert PresentQueue.guard(1_500_000, 10_000_000) == 7_000_000;
        assert PresentQueue.guard(1_500_000, 1_500_000) == 2_000_000;
        assert !Pacer.defer(0);
        Pacer.beforeSwap();
        assert Pacer.captureLimit(120);
        assert !Pacer.defer(9_000_000);
        assert Pacer.defer(1_000_000);
        assert !Pacer.defer(0);
        assert Pacer.captureLimit(60);
        Pacer.presentDeferred();
        assert Pacer.currentLimit() == 60;
        assert !Pacer.captureLimit(120);
        assert !Pacer.defer(0);
        Pacer.beforeSwap();
        assert Pacer.captureLimit(120);
        assert Pacer.defer(0);
        Pacer.presentDeferred();
        assert Pacer.currentLimit() == 0;
        var result = GcProbe.compare(new long[]{0, 8_000_000, 18_000_000, 30_000_000},
            new GcProbe.Span[]{new GcProbe.Span(7_000_000, 8_000_000, false),
                new GcProbe.Span(10_000_000,11_000_000,true),
                new GcProbe.Span(9_000_000,11_000_000,false)});
        assert result.late() == 2 && result.lateWithEither() == 1 && result.lateWithPause() == 1;
        assert result.lateWithRenderStall() == 1 && result.onTimeWithEither() == 1;
        System.out.println("Buffer and pause correlation checks passed");
        if (args.length == 0) return;
        GcProbe.start();
        Thread.sleep(3000);
        long time = System.nanoTime();
        for (int i=0; i<3600; i++) {
            if (i % 900 == 1) System.gc();
            Thread.sleep(1);
            long now = System.nanoTime();
            GcProbe.frame(120, time, now);
            time = now;
        }
        Thread.sleep(5500);
    }
}
