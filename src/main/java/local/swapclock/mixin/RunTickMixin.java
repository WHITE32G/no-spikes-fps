package local.swapclock.mixin;

import local.swapclock.PresentQueue;
import local.swapclock.Stages;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.Minecraft", remap = false)
abstract class RunTickMixin {
    private static final String TASKS = "Lnet/minecraft/client/Minecraft;runAllTasks()V";
    private static final String TICK = "Lnet/minecraft/client/Minecraft;tick()V";
    private static final String DISPLAY = "Lcom/mojang/blaze3d/platform/Window;updateDisplay()V";

    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE", target = DISPLAY), require = 1)
    private void swapclock$arm(boolean normal, CallbackInfo ci) { PresentQueue.arm(normal); }

    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE", target = DISPLAY, shift = At.Shift.AFTER), require = 1)
    private void swapclock$disarm(boolean normal, CallbackInfo ci) { PresentQueue.arm(false); }

    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE", target = TASKS), require = 1)
    private void swapclock$tasks(boolean normal, CallbackInfo ci) { PresentQueue.beforeTasks(); }

    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE", target = TASKS, shift = At.Shift.AFTER), require = 1)
    private void swapclock$tasksDone(boolean normal, CallbackInfo ci) { PresentQueue.afterTasks(); }

    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE", target = TICK), require = 1)
    private void swapclock$tick(boolean normal, CallbackInfo ci) { PresentQueue.beforeTick(); }

    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE", target = TICK, shift = At.Shift.AFTER), require = 1)
    private void swapclock$tickDone(boolean normal, CallbackInfo ci) { PresentQueue.afterTick(); }

    private static final String RENDER = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V";

    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE", target = RENDER), require = 0)
    private void swapclock$render(boolean normal, CallbackInfo ci) { Stages.beginRender(); }

    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE", target = RENDER, shift = At.Shift.AFTER), require = 0)
    private void swapclock$renderDone(boolean normal, CallbackInfo ci) { Stages.endRender(); }

    // Second setErrorSection is the start of rendering, even when ticks are skipped.
    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcom/mojang/blaze3d/platform/Window;setErrorSection(Ljava/lang/String;)V"), require = 1)
    private void swapclock$drain(boolean normal, CallbackInfo ci) { PresentQueue.drain(); }
}
