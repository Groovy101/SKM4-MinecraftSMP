package dev.skm4.props.mixin;

import dev.skm4.props.Props;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    /** Real barrels don't have a round shadow under them. */
    @Inject(method = "getShadowRadius(Lnet/minecraft/world/entity/LivingEntity;)F", at = @At("HEAD"), cancellable = true)
    private void skm4props$noShadow(LivingEntity entity, CallbackInfoReturnable<Float> cir) {
        if (entity instanceof Player p && Props.hidden(p)) {
            cir.setReturnValue(0F);
        }
    }

    /** Entity Culling asks this and draws the name through walls itself, without the name tag event. */
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("HEAD"), cancellable = true)
    private void skm4props$noName(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player p && Props.hidden(p)) {
            cir.setReturnValue(false);
        }
    }
}
