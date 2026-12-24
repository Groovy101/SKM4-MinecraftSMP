package dev.skm4.fair.mixin;

import dev.skm4.fair.server.FairServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Digging by hand posts an event that the mining check listens to. Some special tools break blocks this way instead. */
@Mixin(Level.class)
abstract class LevelMixin {
    @Inject(method = "destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z", at = @At("HEAD"))
    private void skm4fair$tool(BlockPos pos, boolean drop, Entity by, int depth, CallbackInfoReturnable<Boolean> cir) {
        if (by instanceof ServerPlayer sp && (Object) this instanceof ServerLevel level) {
            FairServer.dugByTool(sp, level, pos);
        }
    }
}
