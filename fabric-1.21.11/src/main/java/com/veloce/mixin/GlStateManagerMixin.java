package com.veloce.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.veloce.GlStateCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Feeds buffer / vertex-array bindings through {@link GlStateCache} so
 * consecutive identical binds are skipped before reaching the GL driver.
 * Only {@code GL_ARRAY_BUFFER} is deduplicated; see {@link GlStateCache}.
 */
@Mixin(GlStateManager.class)
public class GlStateManagerMixin {

    @Inject(method = "_glBindBuffer(II)V", at = @At("HEAD"), cancellable = true)
    private static void veloce$cacheBindBuffer(int target, int buffer, CallbackInfo ci) {
        if (!GlStateCache.shouldBindBuffer(target, buffer)) {
            RenderSystem.assertOnRenderThread();
            ci.cancel();
        }
    }

    @Inject(method = "_glBindVertexArray(I)V", at = @At("HEAD"), cancellable = true)
    private static void veloce$cacheBindVertexArray(int array, CallbackInfo ci) {
        if (!GlStateCache.shouldBindVertexArray(array)) {
            RenderSystem.assertOnRenderThread();
            ci.cancel();
        }
    }

    @Inject(method = "_glDeleteBuffers(I)V", at = @At("HEAD"))
    private static void veloce$invalidateDeletedBuffer(int buffer, CallbackInfo ci) {
        GlStateCache.invalidateBuffer(buffer);
    }
}
