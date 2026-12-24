package dev.skm4.intro.mixin;

import dev.skm4.intro.client.Actor;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Acting. Last in line, so no other animation mod moves an actor's arm afterwards. */
@Mixin(value = PlayerModel.class, priority = 2500)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void skm4intro$act(T who, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        if (who instanceof Actor a) a.act((PlayerModel<?>) (Object) this);
    }
}
