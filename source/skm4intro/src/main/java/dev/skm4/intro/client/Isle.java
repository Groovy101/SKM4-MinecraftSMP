package dev.skm4.intro.client;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Pieces of land that float in the sky, and what grows on them. The grass is at y -1, so things stand at 0. */
final class Isle {
    private Isle() {}

    static BlockState of(Block b) { return b.defaultBlockState(); }
    static BlockState slab(Block b, boolean top) { return of(b).setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM); }
    /** full: the direction of its high side. */
    static BlockState stair(Block b, Direction full, boolean upsideDown) { return of(b).setValue(StairBlock.FACING, full).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM); }
    static BlockState leaves(Block b) { return of(b).setValue(LeavesBlock.PERSISTENT, true).setValue(LeavesBlock.DISTANCE, 1); }

    private static float swell(float x, float z, int seed) {
        int a = Mth.floor(x), b = Mth.floor(z);
        float u = Ease.smooth(x - a), v = Ease.smooth(z - b);
        return Mth.lerp(v, Mth.lerp(u, Ease.noise(a + seed, b), Ease.noise(a + 1 + seed, b)), Mth.lerp(u, Ease.noise(a + seed, b + 1), Ease.noise(a + 1 + seed, b + 1)));
    }

    /** How deep the rock hangs here; 0 beside the island. */
    private static int depth(int x, int z, int rx, int rz, int deep, int seed) {
        float dx = (float) x / rx, dz = (float) z / rz, d = Mth.sqrt(dx * dx + dz * dz) * (0.92F + 0.22F * swell(x / 7F + 50, z / 7F + 50, seed));
        if (d >= 1) return 0;
        float rock = swell(x / 5F + 90, z / 5F + 90, seed + 7), spikes = swell(x / 2.2F + 30, z / 2.2F + 30, seed + 13);
        return 2 + Math.round(deep * (float) Math.pow(1 - d * d, 0.8) * (0.35F + 0.75F * rock) + 3 * spikes * (1 - d));
    }

    static void land(Build.Plan p, int cx, int y, int cz, int rx, int rz, int deep, int seed) {
        for (int x = -rx - 1; x <= rx + 1; x++) for (int z = -rz - 1; z <= rz + 1; z++) {
            int d = depth(x, z, rx, rz, deep, seed);
            if (d == 0) continue;
            // Only the skin: nobody looks inside.
            int least = Math.min(Math.min(depth(x + 1, z, rx, rz, deep, seed), depth(x - 1, z, rx, rz, deep, seed)), Math.min(depth(x, z + 1, rx, rz, deep, seed), depth(x, z - 1, rx, rz, deep, seed)));
            p.set(cx + x, y - 1, cz + z, of(Blocks.GRASS_BLOCK));
            for (int i = 1; i < d; i++) {
                if (i < least && i < d - 1) continue;
                float n = Ease.noise(x * 57 + z, i + seed);
                BlockState s = i <= 1 + (int) (n * 2) ? of(Blocks.DIRT) : n < 0.12F ? of(Blocks.COARSE_DIRT) : n > 0.93F ? of(Blocks.GOLD_ORE) : i % 7 < 2 ? of(Blocks.TERRACOTTA) : n > 0.6F ? of(Blocks.STONE) : of(Blocks.ANDESITE);
                p.set(cx + x, y - 1 - i, cz + z, s);
            }
        }
    }

    /** A wide old shade tree, or a blossoming one. */
    static void tree(Build.Plan p, int x, int y, int z, int high, int wide, Block leaves, Block log, int seed) {
        for (int i = 0; i < high; i++) p.set(x, y + i, z, of(log));
        for (Direction d : Direction.Plane.HORIZONTAL) if (Ease.noise(seed, d.ordinal()) > 0.35F)
            for (int i = 1; i < wide - 1; i++) p.set(x + d.getStepX() * i, y + high - 1 + (i - 1) / 2, z + d.getStepZ() * i, of(log).setValue(RotatedPillarBlock.AXIS, d.getAxis()));
        for (int dx = -wide; dx <= wide; dx++) for (int dz = -wide; dz <= wide; dz++) for (int dy = -1; dy <= 3; dy++) {
            float f = (dx * dx + dz * dz) / (wide * wide + 0.5F) + (dy < 0 ? 0.55F : dy * dy / 9F) + 0.35F * Ease.noise(seed + dx * 13 + dy, dz);
            if (f < 1.08F && p.get(x + dx, y + high + dy, z + dz) == null) p.set(x + dx, y + high + dy, z + dz, leaves(leaves));
        }
    }

    /** Grass and flowers on the free part of the lawn. */
    static void meadow(Build.Plan land, Build.Plan into, int x0, int z0, int x1, int z1, int y, float dense, int seed, Build.Plan... taken) {
        Block[] kinds = {Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.SHORT_GRASS, Blocks.DANDELION, Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.ALLIUM, Blocks.ORANGE_TULIP};
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            BlockState under = land.get(x, y - 1, z);
            if (under == null || !under.is(Blocks.GRASS_BLOCK) || into.get(x, y, z) != null || Ease.noise(x * 91 + seed, z) > dense) continue;
            boolean free = true;
            for (Build.Plan t : taken) free &= t.get(x, y, z) == null;
            if (free) into.set(x, y, z, of(kinds[(int) (Ease.noise(z * 17 + seed, x) * kinds.length)]));
        }
    }
}
