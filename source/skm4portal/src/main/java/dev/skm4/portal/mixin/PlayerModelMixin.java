package dev.skm4.portal.mixin;

import dev.skm4.portal.client.Figure;
import dev.skm4.portal.client.Scenes;
import dev.skm4.portal.client.Show;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Last in line, so that no other animation mod moves an arm afterwards. */
@Mixin(value = PlayerModel.class, priority = 2600)
public abstract class PlayerModelMixin<T extends LivingEntity> {
    @Unique private boolean skm4portal$acted;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void skm4portal$straighten(T who, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        if (!skm4portal$acted) return;
        skm4portal$acted = false;
        Figure.straighten((PlayerModel<?>) (Object) this);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void skm4portal$act(T who, float swing, float amount, float age, float yaw, float pitch, CallbackInfo ci) {
        Show s = Scenes.acting(who);
        if (s == null) return;
        skm4portal$acted = true;
        Figure.act(s, (PlayerModel<?>) (Object) this);
    }
}
