package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.*;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** A hint of a little town: one street with old shop houses on both sides. */
public final class Town {
    /** From left to right along the street, first one side and then the other. */
    static final int HOUSES = 8, WIDE = 8;
    private static final Block[] WALL = {Blocks.PINK_TERRACOTTA, Blocks.CYAN_CONCRETE, Blocks.SMOOTH_SANDSTONE, Blocks.WHITE_CONCRETE, Blocks.YELLOW_CONCRETE, Blocks.LIGHT_BLUE_CONCRETE, Blocks.WHITE_CONCRETE, Blocks.ORANGE_TERRACOTTA};
    private static final Block[] AWNING = {Blocks.RED_WOOL, Blocks.YELLOW_WOOL, Blocks.GREEN_WOOL, Blocks.RED_WOOL, Blocks.BLUE_WOOL, Blocks.ORANGE_WOOL, Blocks.CYAN_WOOL, Blocks.RED_WOOL};
    private static final int[] HIGH = {8, 7, 9, 7, 7, 9, 8, 7};

    private Town() {}

    /** cx, cz: the middle of the street, which runs along x. */
    public static Build.Plan plan(int cx, int y, int cz, Build.Plan land) {
        var p = new Build.Plan();
        for (int x = -18; x <= 17; x++) for (int z = -2; z <= 2; z++) land.set(cx + x, y - 1, cz + z, Math.abs(z) == 2 ? of(Blocks.STONE_BRICKS) : Ease.noise(x, z) < 0.3F ? of(Blocks.GRAVEL) : of(Blocks.DIRT_PATH));
        for (int i = 0; i < HOUSES; i++) house(p, cx - 16 + i % 4 * WIDE, y, i < 4 ? cz - 4 : cz + 4, i < 4 ? -1 : 1, i);
        for (int x = -16; x <= 16; x += 16) for (int z = -3; z <= 3; z += 6) School.lamp(p, cx + x, y, cz + z);
        return p.order(q -> house(q, cx, cz) * 1000 + q.getY() * 8 + Ease.noise(q.getX(), q.getZ()) * 6);
    }

    static int house(BlockPos q, int cx, int cz) {
        int i = Math.floorDiv(q.getX() - cx + 16, WIDE);
        // They come up on both sides in turn, along the street.
        return Math.clamp(i, 0, 3) * 2 + (q.getZ() > cz ? 1 : 0);
    }

    /** z: its front. back: which way it goes on from there. */
    private static void house(Build.Plan p, int x, int y, int z, int back, int i) {
        int w = WIDE - 2, deep = 6, high = HIGH[i];
        BlockState wall = of(WALL[i]), white = of(Blocks.SMOOTH_QUARTZ);
        Direction in = back < 0 ? Direction.NORTH : Direction.SOUTH, out = in.getOpposite();
        p.box(x, y, z, x + w, y + high - 1, z + back * deep, wall).box(x + 1, y, z + back, x + w - 1, y + high - 1, z + back * (deep - 1), of(Blocks.AIR));
        p.box(x + 1, y + 3, z + back, x + w - 1, y + 3, z + back * (deep - 1), of(Blocks.OCHRE_FROGLIGHT));
        for (int f = 4; f < high - 1; f += 3) for (int a = 1; a < w; a += 2) p.box(x + a, y + f + 1, z, x + a, y + Math.min(f + 2, high - 2), z, of(Blocks.GLASS_PANE)).set(x + a, y + f, z, white);
        for (int f = 1; f < high - 2; f += 3) for (int side : new int[] {x, x + w}) p.box(side, y + f + 1, z + back * 2, side, y + f + 1, z + back * 4, of(Blocks.GLASS_PANE));
        for (int f = 1; f < high - 2; f += 3) for (int a = 1; a < w; a += 2) p.box(x + a, y + f + 1, z + back * deep, x + a, y + Math.min(f + 2, high - 2), z + back * deep, of(Blocks.GLASS_PANE));
        // The shop: open wide, a door, an awning over the pavement.
        p.box(x + 1, y + 1, z, x + 3, y + 2, z, of(Blocks.GLASS_PANE));
        for (boolean up : new boolean[] {false, true}) p.set(x + w - 1, y + (up ? 1 : 0), z, of(i % 2 == 0 ? Blocks.DARK_OAK_DOOR : Blocks.WARPED_DOOR).setValue(DoorBlock.FACING, in).setValue(DoorBlock.HALF, up ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER));
        for (int a = 0; a <= w; a++) p.set(x + a, y + 3, z - back, of(a % 2 == 0 ? AWNING[i] : Blocks.WHITE_WOOL));
        p.box(x, y + 3, z, x + w, y + 3, z, white);
        for (int a : new int[] {0, 1, 2}) if (i % 3 != 1) p.set(x + a + 1, y, z - back, of(a == 1 ? Blocks.BARREL : Blocks.COMPOSTER));
        Block tile = i % 3 == 1 ? Blocks.DARK_OAK_STAIRS : i % 3 == 2 ? Blocks.BRICK_STAIRS : Blocks.WAXED_CUT_COPPER_STAIRS;
        for (int a = 0; a <= deep / 2; a++) {
            p.box(x, y + high + a, z + back * a, x + w, y + high + a, z + back * a, stair(tile, in, false));
            p.box(x, y + high + a, z + back * (deep - a), x + w, y + high + a, z + back * (deep - a), stair(tile, out, false));
            if (a > 0) for (int side : new int[] {x, x + w}) p.box(side, y + high, z + back * a, side, y + high + a - 1, z + back * a, wall).box(side, y + high, z + back * (deep - a), side, y + high + a - 1, z + back * (deep - a), wall);
        }
        p.box(x, y + high + deep / 2, z + back * deep / 2, x + w, y + high + deep / 2, z + back * deep / 2, of(Blocks.MANGROVE_PLANKS));
    }
}
