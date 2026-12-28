package com.veloce.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.veloce.VeloceRuntime;
import org.lwjgl.opengl.GL15;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * Stages {@code GL_ARRAY_BUFFER} sub-data uploads through Veloce's persistent
 * mapped ring (OpenGL 4.4+) so the driver reads from already-mapped storage.
 * When the ring is disabled, unavailable, or too small for this upload, the
 * original vanilla upload runs unchanged.
 */
@Mixin(GlStateManager.class)
public class BufferStagingMixin {

    @Inject(method = "_glBufferSubData(IJLjava/nio/ByteBuffer;)V", at = @At("HEAD"), cancellable = true)
    private static void veloce$stageBufferSubData(int target, long offset, ByteBuffer data, CallbackInfo ci) {
        if (target != GL15.GL_ARRAY_BUFFER || !VeloceRuntime.isStagingRequested()) {
            return;
        }
        ByteBuffer staged = VeloceRuntime.stageBufferUpload(data);
        if (staged == null) {
            return;
        }
        RenderSystem.assertOnRenderThread();
        GL15.glBufferSubData(target, offset, staged);
        ci.cancel();
    }
}
