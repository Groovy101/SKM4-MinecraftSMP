package dev.skm4.tv.compat;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** The only class that knows FTB Chunks. Never loaded without it. */
public final class Claims {
    private Claims() {}

    public static boolean mayNotEdit(ServerPlayer player, BlockPos at) {
        return FTBChunksAPI.api().isManagerLoaded() && FTBChunksAPI.api().getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND, at, Protection.EDIT_BLOCK, null);
    }
}
