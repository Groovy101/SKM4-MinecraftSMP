package dev.skm4.core.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.core.client.ArrestClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cuffed hands hold nothing, or a sword would stick out behind the back. */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true)
    private void skm4core$emptyHands(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity,
                                     float a, float b, float c, float d, float e, float f, CallbackInfo ci) {
        if (ArrestClient.hidesHeldItems(entity)) ci.cancel();
    }
}
