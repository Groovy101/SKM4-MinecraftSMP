package dev.skm4.peek.mixin;

import dev.skm4.peek.client.Poser;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** After Not Enough Animations, Better Combat and the like, before SKM4 Core's handcuffs (2000). */
@Mixin(value = PlayerModel.class, priority = 1900)
public abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void skm4peek$pose(LivingEntity entity, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        Poser.pose((PlayerModel<?>) (Object) this, entity);
    }
}
