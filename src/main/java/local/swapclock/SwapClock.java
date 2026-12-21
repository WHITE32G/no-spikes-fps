package local.swapclock;

import net.neoforged.fml.common.Mod;

@Mod(value = "swapclock", dist = net.neoforged.api.distmarker.Dist.CLIENT)
public final class SwapClock {
    public SwapClock() {
        System.getLogger("SwapClock").log(System.Logger.Level.INFO, "SwapClock loaded");
    }
}

