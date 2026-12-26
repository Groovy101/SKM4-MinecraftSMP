package dev.skm4.flags.compat;

import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** The only class that knows FTB Chunks. Never loaded without it. */
public final class Claims {
    private Claims() {}

    public static boolean mayNotEdit(ServerPlayer player, BlockPos at) {
        return FTBChunksAPI.api().isManagerLoaded() && FTBChunksAPI.api().getManager().shouldPreventInteraction(player, InteractionHand.MAIN_HAND, at, Protection.EDIT_BLOCK, null);
    }

    /** The team that has claimed this place, or null. */
    public static Component owner(net.minecraft.world.level.Level level, BlockPos at) {
        if (!FTBChunksAPI.api().isManagerLoaded()) return null;
        ClaimedChunk c = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level.dimension(), at.getX() >> 4, at.getZ() >> 4));
        return c == null ? null : c.getTeamData().getTeam().getColoredName();
    }
}
