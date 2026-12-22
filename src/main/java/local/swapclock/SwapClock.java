package local.swapclock;

import net.neoforged.fml.common.Mod;

@Mod(value = "swapclock", dist = net.neoforged.api.distmarker.Dist.CLIENT)
public final class SwapClock {
    public SwapClock() {
        Pacer.initialize();
        try { GcProbe.start(); }
        catch (LinkageError | RuntimeException e) { System.out.println("[SwapClock] No JFR " + e); }
        System.getLogger("SwapClock").log(System.Logger.Level.INFO, "SwapClock loaded");
    }
}
