package dev.skm4.light;

import net.minecraft.core.BlockPos;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * The old Dynamic Light mod put real light blocks into the world and remembered them with marker entities. Whatever it had placed
 * when it was taken out is still saved in the chunks. Each marker is removed together with its own light blocks, and nothing else.
 */
final class Leftovers {
    private Leftovers() {}

    static void found(EntityJoinLevelEvent e) {
        if (!e.loadedFromDisk() || e.getEntity().getType() != EntityType.MARKER || !(e.getLevel() instanceof ServerLevel level)) return;
        var tags = e.getEntity().getTags();
        int light = tags.contains("dyl.light") ? 10 : tags.contains("dyl.light_5") ? 5 : 0;
        if (light == 0) return;
        BlockPos at = e.getEntity().blockPosition();
        e.setCanceled(true);
        // the chunk is still being loaded now
        level.getServer().tell(new TickTask(level.getServer().getTickCount(), () -> {
            BlockState placed = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, light);
            for (BlockPos p : new BlockPos[] {at, at.above()})
                if (level.isLoaded(p) && level.getBlockState(p) == placed) level.removeBlock(p, false);
        }));
    }
}
