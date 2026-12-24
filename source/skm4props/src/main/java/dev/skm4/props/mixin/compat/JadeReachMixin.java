package dev.skm4.props.mixin.compat;

import dev.skm4.props.client.PropAim;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import snownee.jade.overlay.RayTracing;

/** Jade sees blocks from further away than players. JadeProps then turns the player into the block. */
@Pseudo
@Mixin(value = RayTracing.class, remap = false)
public abstract class JadeReachMixin {
    @Inject(method = "rayTrace", at = @At("RETURN"), cancellable = true)
    private void skm4props$seeProps(Entity viewer, double blockReach, double entityReach, CallbackInfoReturnable<HitResult> cir) {
        if (!(cir.getReturnValue() instanceof EntityHitResult)) {
            var prop = PropAim.at(1F);
            if (prop != null) {
                cir.setReturnValue(new EntityHitResult(prop));
            }
        }
    }
}
