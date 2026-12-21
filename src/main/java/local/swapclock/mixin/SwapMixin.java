package local.swapclock.mixin;

import local.swapclock.Pacer;
import local.swapclock.PresentQueue;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.mojang.blaze3d.systems.RenderSystem", remap = false)
abstract class SwapMixin {
    @Redirect(method = "flipFrame(J)V", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwSwapBuffers(J)V"), require = 1)
    private static void swapclock$submit(long window) {
        PresentQueue.submit(window);
    }
    // Minecraft supplies the effective limit after the swap. Use it on the next frame.
    @Inject(method = "limitDisplayFPS(I)V", at = @At("HEAD"), cancellable = true, require = 1)
    private static void swapclock$captureLimit(int fps, CallbackInfo ci) {
        if (Pacer.captureLimit(fps)) {
            ci.cancel();
        }
    }
}
