package dev.skm4.light.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.skm4.light.client.Lights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Chests, signs and the machines of other mods ask here for their light while they are drawn. Flywheel asks too, but keeps the answer
 * for as long as the machine stands, so it must never get ours: it reads the moving light in its shader.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @ModifyReturnValue(method = "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
            at = @At("RETURN"))
    private static int skm4light$mix(int packed, BlockAndTintGetter level, BlockState state, BlockPos pos) {
        if (!Lights.drawing || !RenderSystem.isOnRenderThread()) return packed;
        return Lights.mix(packed, Minecraft.getInstance().level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }
}
