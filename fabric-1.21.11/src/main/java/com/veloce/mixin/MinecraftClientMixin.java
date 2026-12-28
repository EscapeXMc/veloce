package com.veloce.mixin;

import com.veloce.VeloceRuntime;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Drives the per-frame lifecycle: resets the GL shadow state and starts frame
 * timing at the head of {@code MinecraftClient.render(boolean)}, and records
 * frame duration before every return.
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {

    @Inject(method = "render(Z)V", at = @At("HEAD"))
    private void veloce$beginFrame(boolean tick, CallbackInfo ci) {
        VeloceRuntime.beginFrame();
    }

    @Inject(method = "render(Z)V", at = @At("RETURN"))
    private void veloce$endFrame(boolean tick, CallbackInfo ci) {
        VeloceRuntime.endFrame();
    }
}
