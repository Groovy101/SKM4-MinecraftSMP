package dev.skm4.props.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.skm4.props.Props;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    /** Somebody bumping into a barrel doesn't move it. */
    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void skm4props$heavy(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player p && Props.hidden(p)) {
            cir.setReturnValue(false);
        }
    }

    /** No potion swirls from a barrel. */
    @WrapWithCondition(method = "tickEffects", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean skm4props$noSwirls(Level level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
        return !((Object) this instanceof Player p && Props.hidden(p));
    }
}
