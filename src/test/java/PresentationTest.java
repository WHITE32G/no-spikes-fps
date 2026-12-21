package local.swapclock;

public class PresentationTest {
    public static void main(String[] args) {
        assert !Pacer.hasSlack(0, 0);
        assert !Pacer.hasSlack(60, 1_000_000);
        assert Pacer.hasSlack(120, 7_800_000);
        assert !Pacer.hasSlack(120, 7_900_000);
        assert !Pacer.hasSlack(120, 9_000_000);
        assert !Pacer.prepareFlush();
        Pacer.beforeSwap();
        assert Pacer.captureLimit(120);
        assert Pacer.prepareFlush() == !Boolean.getBoolean("swapclock.disableEarlyFlush");
        Pacer.beforeSwap();
        Pacer.startSwap();
        Pacer.endSwap();
        assert !Pacer.prepareFlush();
        System.out.println("Presentation checks passed");
    }
}
