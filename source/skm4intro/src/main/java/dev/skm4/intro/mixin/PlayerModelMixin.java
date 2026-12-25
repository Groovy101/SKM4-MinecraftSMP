package dev.skm4.intro.mixin;

import dev.skm4.intro.client.Actor;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Acting. Last in line, so no other animation mod moves an actor's arm afterwards. */
@Mixin(value = PlayerModel.class, priority = 2500)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Unique private boolean skm4intro$bent;
    @Unique private Actor skm4intro$now;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void skm4intro$act(T who, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        skm4intro$now = null;
        if (who instanceof Actor a && a.act((PlayerModel<?>) (Object) this)) { skm4intro$bent = true; skm4intro$now = a; }
    }

    /** All players share one model, and the game doesn't put every angle back by itself. Without this a dancer's tilted head stays on whoever comes next. */
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void skm4intro$straighten(T who, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        skm4intro$now = null;
        if (!skm4intro$bent) return;
        skm4intro$bent = false;
        Actor.straighten((PlayerModel<?>) (Object) this);
    }

    @Inject(method = "translateToHand(Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("TAIL"))
    private void skm4intro$elbow(net.minecraft.world.entity.HumanoidArm arm, com.mojang.blaze3d.vertex.PoseStack p, CallbackInfo ci) {
        if (skm4intro$now != null) skm4intro$now.hand(arm, p);
    }
}
