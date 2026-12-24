package dev.skm4.core.mixin;

import dev.skm4.core.client.ArrestClient;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An arrested player's arms: up, or cuffed behind the back. Late priority, so it comes after other animation mods. */
@Mixin(value = PlayerModel.class, priority = 2000)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void skm4core$arrestPose(LivingEntity entity, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        ArrestClient.pose((PlayerModel<?>) (Object) this, entity);
    }
}
