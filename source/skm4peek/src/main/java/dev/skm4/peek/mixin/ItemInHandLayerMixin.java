package dev.skm4.peek.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.peek.client.Poser;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hands that hold a panel do not hold a sword through it as well. */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void skm4peek$handsTaken(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float swing, float amount, float partial, float age,
                                     float yaw, float pitch, CallbackInfo ci) {
        if (Poser.handsTaken(entity)) ci.cancel();
    }
}
