package dev.skm4.light.client;

import dev.skm4.light.SKM4Light;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.shapes.Shapes;

/** One byte per block that says where light can pass, kept for the chunk sections that lights are in. */
final class Cells {
    /** Nothing passes. The bits below it are the sides that are closed (slabs, stairs), in the order of {@link Direction}. */
    static final int SOLID = 64;
    private static final byte[] AIR = new byte[4096];
    private static final int MOST = 2048;
    private static final Direction[] SIDES = Direction.values();

    private final Long2ObjectOpenHashMap<byte[]> sections = new Long2ObjectOpenHashMap<>();
    private final Reference2ByteOpenHashMap<BlockState> known = new Reference2ByteOpenHashMap<>();

    Cells() { known.defaultReturnValue((byte) -1); }

    void clear() {
        sections.clear();
        known.clear();
    }

    int at(Level level, int x, int y, int z) {
        return section(level, x >> 4, y >> 4, z >> 4)[(y & 15) << 8 | (z & 15) << 4 | x & 15];
    }

    /** Fills {@code out} with a box of cells: x runs fastest, then y, then z. */
    void copy(Level level, int x0, int y0, int z0, int w, int h, int d, byte[] out) {
        for (int z = z0; z < z0 + d; ) {
            int nz = Math.min(z0 + d, (z | 15) + 1);
            for (int y = y0; y < y0 + h; ) {
                int ny = Math.min(y0 + h, (y | 15) + 1);
                for (int x = x0; x < x0 + w; ) {
                    int nx = Math.min(x0 + w, (x | 15) + 1);
                    byte[] from = section(level, x >> 4, y >> 4, z >> 4);
                    for (int cz = z; cz < nz; cz++)
                        for (int cy = y; cy < ny; cy++)
                            System.arraycopy(from, (cy & 15) << 8 | (cz & 15) << 4 | x & 15, out, x - x0 + w * (cy - y0 + h * (cz - z0)), nx - x);
                    x = nx;
                }
                y = ny;
            }
            z = nz;
        }
    }

    void blockChanged(Level level, BlockPos pos, BlockState now) {
        long key = SectionPos.asLong(pos);
        byte[] cells = sections.get(key);
        if (cells == null) return;
        if (cells == AIR) sections.remove(key);
        else cells[(pos.getY() & 15) << 8 | (pos.getZ() & 15) << 4 | pos.getX() & 15] = of(level, pos, now);
    }

    void chunkChanged(Level level, int x, int z) {
        for (int y = level.getMinSection(); y < level.getMaxSection(); y++) sections.remove(SectionPos.asLong(x, y, z));
    }

    private byte[] section(Level level, int x, int y, int z) {
        long key = SectionPos.asLong(x, y, z);
        byte[] cells = sections.get(key);
        if (cells != null) return cells;
        if (!(level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk chunk)) return AIR;
        if (sections.size() >= MOST) sections.clear();
        cells = read(level, chunk, x, y, z);
        sections.put(key, cells);
        return cells;
    }

    private byte[] read(Level level, LevelChunk chunk, int x, int y, int z) {
        int index = level.getSectionIndexFromSectionY(y);
        if (index < 0 || index >= chunk.getSectionsCount()) return AIR;
        LevelChunkSection section = chunk.getSection(index);
        if (section.hasOnlyAir()) return AIR;
        byte[] cells = new byte[4096];
        var pos = new BlockPos.MutableBlockPos();
        BlockState last = null;
        byte cell = 0;
        for (int i = 0; i < 4096; i++) {
            BlockState state = section.getBlockState(i & 15, i >> 8, i >> 4 & 15);
            if (state != last) {
                last = state;
                cell = of(level, pos.set(x << 4 | i & 15, y << 4 | i >> 8, z << 4 | i >> 4 & 15), state);
            }
            cells[i] = cell;
        }
        return Arrays.equals(cells, AIR) ? AIR : cells;
    }

    private byte of(Level level, BlockPos pos, BlockState state) {
        if (state.isAir()) return 0;
        byte cell = known.getByte(state);
        if (cell >= 0) return cell;
        int bits = 0;
        try {
            if (state.getLightBlock(level, pos) >= 15) bits = SOLID;
            else if (state.canOcclude() && state.useShapeForLightOcclusion())
                for (Direction side : SIDES)
                    if (Shapes.faceShapeOccludes(Shapes.empty(), state.getFaceOcclusionShape(level, pos, side))) bits |= 1 << side.ordinal();
        } catch (RuntimeException e) {
            SKM4Light.LOG.warn("[SKM4 Light] {} does not say whether light can pass it, so it can: {}", state, e.toString());
        }
        known.put(state, (byte) bits);
        return (byte) bits;
    }
}
