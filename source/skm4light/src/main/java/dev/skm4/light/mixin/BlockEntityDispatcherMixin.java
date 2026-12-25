package dev.skm4.light.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.light.client.Lights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityDispatcherMixin {
    @WrapMethod(method = "render")
    private void skm4light$draw(BlockEntity block, float part, PoseStack pose, MultiBufferSource buffers, Operation<Void> draw) {
        boolean was = Lights.drawing;
        Lights.drawing = block.getLevel() == Minecraft.getInstance().level;
        try {
            draw.call(block, part, pose, buffers);
        } finally {
            Lights.drawing = was;
        }
    }
}
