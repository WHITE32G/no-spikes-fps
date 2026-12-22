package local.swapclock;

public final class BudgetTest {
    public static void main(String[] args) {
        long normal = 2_000_000L;
        assert ChunkBudget.limit(normal) == normal;
        for (int i = 0; i < 50; i++) ChunkBudget.adapt(120, 4_000_000, 0);
        long relaxed = ChunkBudget.estimate(normal, 120, 1_000_000);
        assert relaxed == 1_249_999;
        assert ChunkBudget.estimate(normal, 120, 8_000_000) == 350_000;
        assert ChunkBudget.estimate(100_000, 120, 0) == 100_000;
        ChunkBudget.adapt(120, 5_000_000, 2_000_000);
        assert ChunkBudget.estimate(normal, 120, 0) < relaxed;
        for (int i = 0; i < 10; i++) ChunkBudget.adapt(120, 10_000_000, 0);
        assert ChunkBudget.estimate(normal, 120, 0) == 350_000;
        ChunkBudget.adapt(120, 4_000_000, 0);
        assert ChunkBudget.estimate(normal, 120, 0) == 350_000;
        for (int i = 0; i < 90; i++) ChunkBudget.adapt(120, 4_000_000, 0);
        assert ChunkBudget.estimate(normal, 120, 0) == relaxed;
        Pacer.beforeSwap();
        assert Pacer.captureLimit(120);
        long first = ChunkBudget.limit(normal);
        assert first <= 833_333 && first >= 350_000;
        assert ChunkBudget.limit(normal) == 350_000;
        Pacer.beforeSwap();
        assert ChunkBudget.limit(normal) == normal;
        assert Pacer.captureLimit(60);
        assert ChunkBudget.limit(normal) <= Timing.period(60)/10;
        System.out.println("Budget checks passed");
    }
}
