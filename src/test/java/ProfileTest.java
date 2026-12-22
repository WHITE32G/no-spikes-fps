package local.swapclock;

public class ProfileTest {
    private static volatile double output;
    public static void main(String[] args) throws Exception {
        GcProbe.start();
        Thread.sleep(3000);
        int fps = args.length > 0 ? Integer.parseInt(args[0]) : 120;
        long previous = System.nanoTime();
        for (int i = 0; i < Timing.window(fps); i++) {
            if (i%12==0) {
                double value = 0;
                do { value += Math.sin(value + 0.123); }
                while (System.nanoTime() - previous < Timing.period(fps) + 2_000_000);
                output = value;
            } else Thread.sleep(1);
            long now = System.nanoTime();
            GcProbe.frame(fps,previous,now);
            previous = now;
        }
        Thread.sleep(5600);
    }
}
