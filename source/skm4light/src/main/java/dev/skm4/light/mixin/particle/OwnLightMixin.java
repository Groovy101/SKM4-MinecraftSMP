package dev.skm4.light.mixin.particle;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.skm4.light.client.Lights;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Particles of other mods that look up their light themselves instead of asking {@link Particle}. */
@Pseudo
@Mixin(targets = {
        "net.bettercombat.client.particle.SlashParticle",
        "com.simibubi.create.content.kinetics.fan.AirFlowParticle",
        "com.simibubi.create.content.kinetics.steamEngine.SteamJetParticle",
        "com.simibubi.create.foundation.particle.AirParticle",
        "net.mehvahdjukaar.supplementaries.client.particles.RotationTrailParticle"})
public abstract class OwnLightMixin extends Particle {
    private OwnLightMixin(ClientLevel level) { super(level, 0, 0, 0); }

    @ModifyReturnValue(method = "getLightColor", at = @At("RETURN"))
    private int skm4light$mix(int packed) { return Lights.mix(packed, level, x, y, z); }
}
