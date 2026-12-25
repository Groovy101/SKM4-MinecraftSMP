package dev.skm4.light.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.skm4.light.client.KeepsLight;
import dev.skm4.light.client.Lights;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Particle.class)
public abstract class ParticleMixin {
    @Shadow @Final protected ClientLevel level;
    @Shadow protected double x, y, z;

    @ModifyReturnValue(method = "getLightColor", at = @At("RETURN"))
    private int skm4light$mix(int packed) { return this instanceof KeepsLight ? packed : Lights.mix(packed, level, x, y, z); }
}
