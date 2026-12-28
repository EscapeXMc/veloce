package com.veloce.mixin;

import com.veloce.VeloceRuntime;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Counts particles accepted by the vanilla particle manager so the debug HUD
 * can report spawn and batching totals.
 */
@Mixin(ParticleManager.class)
public class ParticleManagerMixin {

    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("TAIL"))
    private void veloce$countSpawnedParticle(Particle particle, CallbackInfo ci) {
        VeloceRuntime.onParticleSpawned();
    }
}
