package com.veloce.mixin;

import com.veloce.SoaParticlePool;
import com.veloce.VeloceRuntime;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.particle.ParticleRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Iterator;
import java.util.Queue;

/**
 * Replaces the vanilla particle tick loop with a Structure-of-Arrays fast path
 * for particles whose {@code tick()} and {@code move(DDD)} both resolve to the
 * base {@link Particle} implementation. All other particles keep the exact
 * vanilla {@code tickParticle} path, including vanilla's crash reporting.
 */
@Mixin(ParticleRenderer.class)
public abstract class ParticleRendererMixin {

    @Shadow
    protected ParticleManager particleManager;

    @Shadow
    protected Queue<Particle> particles;

    @Shadow
    private void tickParticle(Particle particle) {
        throw new AssertionError("shadow");
    }

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
    private void veloce$tickSoa(CallbackInfo ci) {
        SoaParticlePool pool = VeloceRuntime.getParticlePool();
        if (pool == null || particles.isEmpty()) {
            return;
        }
        pool.reset();
        ParticleManagerAccessor managerAccessor = (ParticleManagerAccessor) (Object) particleManager;
        Iterator<Particle> iterator = particles.iterator();
        while (iterator.hasNext()) {
            Particle particle = iterator.next();
            if (VeloceRuntime.isSoaEligible(particle)) {
                int slot = pool.allocate();
                if (slot >= 0) {
                    VeloceRuntime.tickParticleSoa(pool, slot, particle);
                } else {
                    tickParticle(particle);
                    VeloceRuntime.onParticleVanillaTicked();
                }
            } else {
                tickParticle(particle);
                VeloceRuntime.onParticleVanillaTicked();
            }
            if (!particle.isAlive()) {
                particle.getGroup().ifPresent(group -> managerAccessor.veloce$addTo(group, -1));
                iterator.remove();
            }
        }
        ci.cancel();
    }
}
