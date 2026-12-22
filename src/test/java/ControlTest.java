package local.swapclock;

public final class ControlTest {
    public static void main(String[] args) {
        GpuPressure.reset();
        GpuPressure.update(1, 120);
        assert !GpuPressure.holdCpu();
        GpuPressure.span(9_000_000);
        GpuPressure.update(0, 120);
        assert GpuPressure.budget(1_200_000,120) == 1_200_000;
        GpuPressure.span(9_000_000);
        GpuPressure.update(0, 120);
        assert GpuPressure.budget(1_200_000,120) == 650_000;
        GpuPressure.update(2, 120);
        assert GpuPressure.holdCpu();
        assert GpuPressure.budget(1_200_000,120) == 350_000;
        assert GpuPressure.budget(100_000,120) == 100_000;
        assert GpuPressure.budget(1_200_000,144) == Timing.floor(144);
        for (int i=0; i<10; ++i) GpuPressure.update(0, 120);
        assert !GpuPressure.holdCpu();
        assert GpuPressure.budget(1_200_000,120) == 1_200_000;
        var stats = GpuPressure.snapshot();
        assert stats.peakPending()==2 && stats.cpuBackoffs()==1 && stats.budgetClamps()==3;
        var result = RenderSamples.compare(new long[]{0,8_000_000,18_000_000},
                new RenderSamples.Sample[]{
                    new RenderSamples.Sample(-1,"outside",null),
                    new RenderSamples.Sample(0,"first","fast"),
                    new RenderSamples.Sample(8_000_000,"slow","candidate"),
                    new RenderSamples.Sample(10_000_000,"slow",null),
                    new RenderSamples.Sample(18_000_000,"outside",null)}, 120);
        assert result.normalSamples()==1 && result.lateSamples()==2;
        assert result.lateMethods().equals("slow=2");
        assert result.lateExternal().equals("candidate=1");
        assert result.normalExternal().equals("fast=1");
        System.out.println("GPU pressure, recovery and hotspot checks passed");
    }
}
