package local.swapclock.mixin;

import local.swapclock.ChunkBudget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
abstract class SodiumBudgetMixin {
    // Change only the duration argument. Keep the staging-buffer size and urgent queues intact.
    @ModifyArg(method = "updateChunks(Z)V", index = 0, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/estimation/LimitedResourceBudget;<init>(JJ)V"))
    private long swapclock$limitMeshWork(long duration) {
        return ChunkBudget.limit(duration);
    }

    @Inject(method = "uploadChunks()V", at = @At("HEAD"), require = 0)
    private void swapclock$startUploads(CallbackInfo ci) {
        ChunkBudget.beginUpload();
    }

    @Inject(method = "uploadChunks()V", at = @At("RETURN"), require = 0)
    private void swapclock$finishUploads(CallbackInfo ci) {
        ChunkBudget.endUpload();
    }
}
