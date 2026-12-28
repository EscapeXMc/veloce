package com.veloce.mixin;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Field accessors for {@link Particle}. Required because the mixin package
 * cannot read protected fields directly.
 */
@Mixin(Particle.class)
public interface ParticleAccessor {

    @Accessor("x")
    double veloce$getX();

    @Accessor("y")
    double veloce$getY();

    @Accessor("z")
    double veloce$getZ();

    @Accessor("velocityX")
    double veloce$getVelocityX();

    @Accessor("velocityY")
    double veloce$getVelocityY();

    @Accessor("velocityZ")
    double veloce$getVelocityZ();

    @Accessor("onGround")
    boolean veloce$isOnGround();

    @Accessor("age")
    int veloce$getAge();

    @Accessor("maxAge")
    int veloce$getMaxAge();

    @Accessor("gravityStrength")
    float veloce$getGravityStrength();

    @Accessor("velocityMultiplier")
    float veloce$getVelocityMultiplier();

    @Accessor("ascending")
    boolean veloce$isAscending();

    @Accessor("lastX")
    void veloce$setLastX(double value);

    @Accessor("lastY")
    void veloce$setLastY(double value);

    @Accessor("lastZ")
    void veloce$setLastZ(double value);

    @Accessor("age")
    void veloce$setAge(int value);

    @Accessor("velocityX")
    void veloce$setVelocityX(double value);

    @Accessor("velocityY")
    void veloce$setVelocityY(double value);

    @Accessor("velocityZ")
    void veloce$setVelocityZ(double value);

    @Accessor("onGround")
    void veloce$setOnGround(boolean value);
}
