package dev.skm4.fair.client;

import dev.skm4.fair.mixin.sodium.RenderSectionManagerAccessor;
import dev.skm4.fair.mixin.sodium.SodiumWorldRendererAccessor;
import java.util.function.Predicate;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSection;
import net.caffeinemc.mods.sodium.client.render.chunk.RenderSectionFlags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The last word on x-ray: a 16x16x16 piece of ground without a single gap, walled in by more of the same, has nothing to draw. If
 * Sodium did draw something in there, ores are being shown, no matter which trick was used. Render thread only.
 */
final class MeshProbe {
    private static final int AROUND = 3;
    /** Odd, so it still visits all 4096 blocks, but all over the place: a cave ends the search after a few. */
    private static final int STEP = 1237;

    private MeshProbe() {
    }

    /**
     * How many sealed pieces around the player have something drawn in them; stops counting at enough.
     *
     * @param solid blocks that fill their space and hide what is behind them
     */
    static int drawnInSealed(Predicate<BlockState> solid, int enough) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        SodiumWorldRenderer r = SodiumWorldRenderer.instanceNullable();
        if (level == null || mc.player == null || r == null) {
            return 0;
        }
        if (!(r instanceof SodiumWorldRendererAccessor a)) {
            throw new IllegalStateException("Sodium has changed");
        }
        if (a.skm4fair$sections() == null) {
            return 0;
        }
        if (!((Object) a.skm4fair$sections() instanceof RenderSectionManagerAccessor m)) {
            throw new IllegalStateException("Sodium has changed");
        }
        var sections = m.skm4fair$all();
        SectionPos me = SectionPos.of(mc.player.blockPosition());
        int found = 0;
        for (int x = me.x() - AROUND; x <= me.x() + AROUND; x++) {
            for (int z = me.z() - AROUND; z <= me.z() + AROUND; z++) {
                for (int y = level.getMinSection() + 1; y < level.getMaxSection() - 1; y++) {
                    RenderSection s = sections.get(SectionPos.asLong(x, y, z));
                    if (s != null && s.isBuilt() && s.getPendingUpdate() == 0 && s.getRunningJob() == null
                        && (s.getFlags() & RenderSectionFlags.MASK_HAS_BLOCK_GEOMETRY) != 0 && sealed(level, x, y, z, solid)
                        && !alwaysDraws(level, x, y, z) && ++found >= enough) {
                        return found;
                    }
                }
            }
        }
        return found;
    }

    private static boolean sealed(ClientLevel level, int x, int y, int z, Predicate<BlockState> solid) {
        LevelChunkSection s = section(level, x, y, z);
        if (s == null || s.hasOnlyAir()) {
            return false;
        }
        LevelChunkSection w = section(level, x - 1, y, z);
        LevelChunkSection e = section(level, x + 1, y, z);
        LevelChunkSection d = section(level, x, y - 1, z);
        LevelChunkSection u = section(level, x, y + 1, z);
        LevelChunkSection n = section(level, x, y, z - 1);
        LevelChunkSection t = section(level, x, y, z + 1);
        if (w == null || e == null || d == null || u == null || n == null || t == null) {
            return false;
        }
        // The blocks themselves, not the section's list of kinds: that one still names air in ground that was made just now.
        for (int k = 0; k < 4096; k++) {
            int i = k * STEP & 4095;
            if (!solid.test(s.getBlockState(i & 15, i >> 8, i >> 4 & 15))) {
                return false;
            }
        }
        for (int a = 0; a < 16; a++) {
            for (int b = 0; b < 16; b++) {
                if (!solid.test(w.getBlockState(15, a, b)) || !solid.test(e.getBlockState(0, a, b))
                    || !solid.test(d.getBlockState(a, 15, b)) || !solid.test(u.getBlockState(a, 0, b))
                    || !solid.test(n.getBlockState(a, b, 15)) || !solid.test(t.getBlockState(a, b, 0))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Does a block in here have parts that the game draws even when it is buried? 3D ore packs do. That is no x-ray. */
    private static boolean alwaysDraws(ClientLevel level, int x, int y, int z) {
        var models = Minecraft.getInstance().getBlockRenderer();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        RandomSource random = RandomSource.create();
        for (int n = 0; n < 4096; n++) {
            int i = n * STEP & 4095;
            p.set((x << 4) + (i & 15), (y << 4) + (i >> 8), (z << 4) + (i >> 4 & 15));
            BlockState s = level.getBlockState(p);
            BakedModel model = models.getBlockModel(s);
            long seed = s.getSeed(p);
            ModelData data = model.getModelData(level, p, s, ModelData.EMPTY);
            random.setSeed(seed);
            for (RenderType type : model.getRenderTypes(s, random, data)) {
                random.setSeed(seed);
                if (!model.getQuads(s, null, random, data, type).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static LevelChunkSection section(ClientLevel level, int x, int y, int z) {
        ChunkAccess c = level.getChunk(x, z, ChunkStatus.FULL, false);
        return c == null ? null : c.getSection(level.getSectionIndexFromSectionY(y));
    }
}
