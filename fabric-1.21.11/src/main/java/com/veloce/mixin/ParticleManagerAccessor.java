package com.veloce.mixin;

import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleGroup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Invoker for {@code ParticleManager.addTo(ParticleGroup, int)}, used when the
 * SoA particle loop removes dead particles from the vanilla queue.
 */
@Mixin(ParticleManager.class)
public interface ParticleManagerAccessor {

    @Invoker("addTo")
    void veloce$addTo(ParticleGroup group, int count);
}
