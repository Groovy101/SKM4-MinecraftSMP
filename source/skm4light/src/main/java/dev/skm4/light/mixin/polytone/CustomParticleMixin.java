package dev.skm4.light.mixin.polytone;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.skm4.light.client.KeepsLight;
import dev.skm4.light.client.Lights;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** The particles of resource packs. They keep the light of their block, so ours goes on top of that each time. */
@Pseudo
@Mixin(targets = "net.mehvahdjukaar.polytone.content.particle.custom.CustomParticleInstance")
public abstract class CustomParticleMixin extends Particle implements KeepsLight {
    private CustomParticleMixin(ClientLevel level) { super(level, 0, 0, 0); }

    @ModifyReturnValue(method = "getLightColor", at = @At("RETURN"))
    private int skm4light$mix(int packed) { return Lights.mix(packed, level, x, y, z); }
}
