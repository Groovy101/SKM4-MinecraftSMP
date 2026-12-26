package dev.skm4.quick.models.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import dev.skm4.quick.models.BakeAhead;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;

/** bakeQuad shrinks the texture corners inside the shared model face and puts them back afterwards. Work on a copy instead, so two threads can bake the same face. */
@Mixin(FaceBakery.class)
abstract class FaceBakeryMixin {
    @ModifyExpressionValue(method = "bakeQuad", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/block/model/BlockElementFace;uv()Lnet/minecraft/client/renderer/block/model/BlockFaceUV;"))
    private BlockFaceUV skm4quick$copy(BlockFaceUV uv) {
        if (!BakeAhead.facesSafe) BakeAhead.facesSafe = true;
        return new BlockFaceUV(uv.uvs.clone(), uv.rotation);
    }
}
