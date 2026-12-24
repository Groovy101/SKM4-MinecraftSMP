package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.*;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * A Malaysian government school: a long block of three storeys with open corridors and railings, cream with maroon and turquoise, a low roof of
 * red tiles, an entrance tower with a clock, a square to assemble on, a covered walkway. Its front looks to +z, x 0 is the middle.
 */
public final class School {
    static final int HALF = 24, STOREY = 5, TOP = 3 * STOREY;
    /** The floor of the upper corridor is walked on at this height; the corridor lies between z 1 and 3. */
    public static final float CORRIDOR_Y = 2 * STOREY + 1, CORRIDOR_Z = 2.5F;

    private static final BlockState CREAM = of(Blocks.SMOOTH_SANDSTONE), MAROON = of(Blocks.MANGROVE_PLANKS), DEEP = of(Blocks.RED_NETHER_BRICKS), TEAL = of(Blocks.CYAN_CONCRETE), RAIL = of(Blocks.WARPED_FENCE),
            WHITE = of(Blocks.SMOOTH_QUARTZ), GLASS = of(Blocks.GLASS_PANE), GOLD = of(Blocks.GOLD_BLOCK);
    private static final Block TILE = Blocks.WAXED_CUT_COPPER_SLAB;

    private School() {}

    /** Floors, columns, walls. */
    public static Build.Plan walls() {
        var p = new Build.Plan();
        for (int s = 0; s <= 3; s++) {
            int f = s * STOREY;
            p.box(-HALF, f, -6, HALF, f, 0, s == 3 ? CREAM : of(Blocks.BIRCH_PLANKS));
            p.box(-HALF, f, 1, HALF, f, 3, s == 3 ? CREAM : of(Blocks.RED_TERRACOTTA));
            p.box(-HALF, f, 4, HALF, f, 4, MAROON);
            p.box(-HALF, f, -6, HALF, f, -6, MAROON);
            for (int x : new int[] {-HALF, HALF}) p.box(x, f, -6, x, f, 4, MAROON);
            if (s == 3) break;
            for (int bay = -HALF; bay < HALF; bay += 4) {
                boolean door = Math.floorMod(bay, 8) == 0;
                p.box(bay, f + 1, 0, bay + 4, f + 1, 0, TEAL).box(bay, f + 2, 0, bay + 4, f + 4, 0, CREAM);
                p.box(bay + 2, f + 2, 0, bay + 3, f + 3, 0, GLASS);
                if (door) {
                    p.box(bay + 2, f + 1, 0, bay + 2, f + 3, 0, CREAM);
                    for (boolean up : new boolean[] {false, true}) p.set(bay + 2, f + (up ? 2 : 1), 0, of(Blocks.WARPED_DOOR).setValue(DoorBlock.FACING, Direction.NORTH).setValue(DoorBlock.OPEN, s == 2).setValue(DoorBlock.HALF, up ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER));
                    p.set(bay + 3, f + 2, 0, CREAM).set(bay + 3, f + 3, 0, CREAM);
                    p.box(bay + 1, f + 2, 0, bay + 1, f + 3, 0, GLASS);
                    p.set(bay + 1, f + 1, 1, of(s == 1 ? Blocks.POTTED_AZALEA : Blocks.POTTED_RED_TULIP));
                    p.set(bay + 2, f + 4, -3, of(Blocks.OCHRE_FROGLIGHT));
                }
                p.box(bay, f + 1, -6, bay + 4, f + 1, -6, TEAL).box(bay, f + 2, -6, bay + 4, f + 4, -6, CREAM).box(bay + 1, f + 2, -6, bay + 3, f + 3, -6, GLASS);
                if (bay % 8 == 0 && bay != -HALF) p.box(bay, f + 1, -5, bay, f + 4, -1, CREAM);
            }
            if (s == 2) for (int x = 0; x < HALF; x += 8) room(p, x, f);
            for (int x : new int[] {-HALF, HALF}) {
                p.box(x, f + 1, -6, x, f + 1, 0, TEAL).box(x, f + 2, -6, x, f + 4, 0, CREAM).box(x, f + 2, -4, x, f + 3, -2, GLASS);
                if (s > 0) p.box(x, f + 1, 1, x, f + 1, 3, RAIL);
            }
            for (int x = -HALF; x <= HALF; x += 4) {
                p.box(x, f + 1, 4, x, f + 4, 4, CREAM);
                if (x > -HALF) p.set(x - 1, f + 4, 4, stair(Blocks.SMOOTH_SANDSTONE_STAIRS, Direction.EAST, true));
                if (x < HALF) p.set(x + 1, f + 4, 4, stair(Blocks.SMOOTH_SANDSTONE_STAIRS, Direction.WEST, true));
                if (s > 0 && x < HALF) p.box(x + 1, f + 1, 4, x + 3, f + 1, 4, RAIL);
                if (s == 2 && Math.abs(x) < HALF) p.set(x, f + 1, 3, of(PLANTS[Math.floorMod(x / 4, PLANTS.length)]));
                if (s > 0 && x < HALF && Math.abs(x + 2) > 9) p.set(x + 2, f + 1, 5, leaves(x % 8 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.CHERRY_LEAVES));
                if (x < HALF && x % 8 == 0) p.set(x + 2, f + 4, 2, of(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
            }
        }
        tower(p);
        return p;
    }

    private static final Block[] PLANTS = {Blocks.POTTED_FERN, Blocks.POTTED_ALLIUM, Blocks.POTTED_FLOWERING_AZALEA, Blocks.POTTED_ORANGE_TULIP};

    /** What one sees through the doors of the upper floor: a green board, and tables with chairs in front of it. */
    private static void room(Build.Plan p, int x, int f) {
        p.box(x + 8, f + 2, -5, x + 8, f + 4, -1, of(Blocks.SPRUCE_PLANKS)).box(x + 8, f + 2, -4, x + 8, f + 3, -2, of(Blocks.GREEN_TERRACOTTA));
        for (int row = 2; row <= 4; row += 2) for (int z = -5; z <= -2; z += row == 2 ? 3 : 2) {
            p.set(x + row + 1, f + 1, z, slab(Blocks.BIRCH_SLAB, true)).set(x + row, f + 1, z, stair(Blocks.SPRUCE_STAIRS, Direction.WEST, false));
        }
        p.set(x + 5, f + 2, -3, of(Blocks.POTTED_DANDELION));
    }

    private static final String[][] LETTERS = {{".###", "#...", ".##.", "...#", "###."}, {"#..#", "#.#.", "##..", "#.#.", "#..#"}, {"#...#", "##.##", "#.#.#", "#...#", "#...#"}};

    /** The entrance: open below, the letters of the school and a clock above it. */
    private static void tower(Build.Plan p) {
        int w = 8, front = 9, top = 21;
        // The corridor goes on behind it.
        p.box(-w, 0, 5, w, 0, front, of(Blocks.POLISHED_DIORITE));
        p.box(-w, STOREY, 5, w, STOREY, front, WHITE);
        for (int x : new int[] {-w, w}) {
            p.box(x, 1, 5, x, top, front, CREAM).box(x, 1, 6, x, 4, 8, of(Blocks.AIR));
            p.box(x, 1, front, x, top, front, MAROON);
            for (int y : new int[] {7, 12, 17}) p.box(x, y, 6, x, y + 2, 7, GLASS);
        }
        for (int x : new int[] {-3, 3}) p.box(x, 1, front, x, 4, front, WHITE);
        for (int x : new int[] {-w, -3, 3, w}) {
            if (x < w) p.set(x + 1, 4, front, stair(Blocks.QUARTZ_STAIRS, Direction.WEST, true));
            if (x > -w) p.set(x - 1, 4, front, stair(Blocks.QUARTZ_STAIRS, Direction.EAST, true));
        }
        p.box(-w + 1, STOREY + 1, front, w - 1, top, front, CREAM);
        p.box(-w, STOREY, front, w, STOREY, front, MAROON).box(-w, top, front, w, top, front, MAROON);
        p.box(-w, TOP + 1, 2, w, top, 2, CREAM);
        for (int x : new int[] {-w, w}) p.box(x, TOP + 1, 2, x, top, 8, CREAM);
        // S K M, one block in front of the wall.
        int x0 = -7;
        for (String[] letter : LETTERS) {
            for (int row = 0; row < 5; row++) for (int c = 0; c < letter[row].length(); c++) if (letter[row].charAt(c) == '#') p.set(x0 + c, 11 - row, front, DEEP);
            x0 += letter[0].length() + 1;
        }
        // The clock: three o'clock, the time to go home.
        for (int x = -3; x <= 3; x++) for (int y = -3; y <= 3; y++) {
            float r = (float) Math.sqrt(x * x + y * y);
            if (r < 3.7F) p.set(x, 16 + y, front, r > 2.7F ? GOLD : of(Blocks.WHITE_CONCRETE));
        }
        for (int[] h : new int[][] {{0, 0}, {0, 1}, {0, 2}, {1, 0}}) p.set(h[0], 16 + h[1], front, of(Blocks.BLACK_CONCRETE));
        // The gable.
        for (int i = 0; i <= w + 1; i++) {
            int y = top + 1 + i / 2;
            for (int x : new int[] {-w - 1 + i, w + 1 - i}) {
                p.box(x, y, 1, x, y, front + 1, slab(TILE, i % 2 == 1));
                if (y > top + 1) p.box(x, top + 1, front, x, y - 1, front, CREAM).box(x, top + 1, 2, x, y - 1, 2, CREAM);
            }
        }
        p.box(0, top + 1, front, 0, top + 4, front, CREAM).set(0, top + 3, front, GOLD);
        p.box(0, top + 6, 1, 0, top + 6, front + 1, slab(Blocks.MANGROVE_SLAB, false));
        // The porch.
        p.box(-5, 0, 10, 5, 0, 13, of(Blocks.POLISHED_DIORITE));
        for (int x = -5; x <= 5; x++) p.set(x, 0, 14, stair(Blocks.QUARTZ_STAIRS, Direction.NORTH, false));
        for (int x : new int[] {-5, 5}) p.box(x, 1, 13, x, 4, 13, WHITE);
        p.box(-6, 5, 10, 6, 5, 14, WHITE).box(-6, 5, 14, 6, 5, 14, DEEP).box(-6, 5, 10, -6, 5, 14, DEEP).box(6, 5, 10, 6, 5, 14, DEEP);
        p.box(-1, 0, 5, 1, 0, 13, of(Blocks.RED_CONCRETE));
        for (int x : new int[] {-3, 3}) p.set(x, 4, 12, of(Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
    }

    /** The long roof, a block at a time from the eaves to the ridge. */
    public static Build.Plan roof() {
        var p = new Build.Plan();
        for (int i = 0; i < 8; i++) {
            int y = TOP + 1 + i / 2, x0 = -HALF - 2 + i, x1 = HALF + 2 - i, z0 = -8 + i, z1 = 6 - i;
            BlockState s = slab(i == 7 ? Blocks.MANGROVE_SLAB : TILE, i % 2 == 1);
            for (int x = x0; x <= x1; x++) for (int z : new int[] {z0, z1}) hole(p, x, y, z, s);
            for (int z = z0; z <= z1; z++) for (int x : new int[] {x0, x1}) hole(p, x, y, z, s);
        }
        return p.order(q -> q.getY() * 6 + Math.abs(q.getX()) * 0.35 + Ease.noise(q.getX(), q.getZ()) * 4);
    }

    /** Nothing where the tower goes through the roof. */
    private static void hole(Build.Plan p, int x, int y, int z, BlockState s) { if (Math.abs(x) > 8 || z < 2) p.set(x, y, z, s); }

    /** The square with its painted ring, paths, walkway, flower beds, trees. land: the lawn itself, gets its paving. */
    public static Build.Plan yard(Build.Plan land) {
        var p = new Build.Plan();
        for (int x = -19; x <= 19; x++) for (int z = 15; z <= 33; z++) {
            float r = (float) Math.sqrt(x * x + (z - 24) * (z - 24));
            boolean edge = Math.abs(x) == 19 || z == 15 || z == 33;
            BlockState s = edge ? of(Blocks.RED_TERRACOTTA) : r > 6.5F && r < 7.6F ? of(Blocks.YELLOW_CONCRETE) : r <= 6.5F ? DEEP : (x + z & 1) == 0 ? of(Blocks.POLISHED_ANDESITE) : of(Blocks.SMOOTH_STONE);
            land.set(x, -1, z, s);
        }
        // A 4 for the season, to be read from above.
        String[] four = {"#..#", "#..#", "####", "...#", "...#", "...#"};
        for (int row = 0; row < 6; row++) for (int c = 0; c < 4; c++) if (four[row].charAt(c) == '#') land.set(c * 2 - 4 + (c > 1 ? 1 : 0), -1, 21 + row, of(Blocks.YELLOW_CONCRETE)).set(c * 2 - 3 + (c > 1 ? 1 : 0), -1, 21 + row, of(Blocks.YELLOW_CONCRETE));
        // The walkway: posts and a flat roof, along the front and to the arena.
        for (int x = 9; x <= 38; x++) {
            land.set(x, -1, 9, of(Blocks.SMOOTH_STONE)).set(x, -1, 10, of(Blocks.SMOOTH_STONE)).set(x, -1, 11, of(Blocks.SMOOTH_STONE));
            for (int z = 8; z <= 12; z++) p.set(x, 4, z, z == 8 || z == 12 ? slab(Blocks.MANGROVE_SLAB, false) : slab(TILE, false));
            if (x % 4 == 1) for (int z : new int[] {8, 12}) p.box(x, 0, z, x, 3, z, of(Blocks.BIRCH_FENCE));
        }
        for (int x = -40; x <= -9; x++) for (int z = 9; z <= 11; z++) land.set(x, -1, z, of(Blocks.SMOOTH_STONE));
        for (int x = -36; x <= -12; x += 8) lamp(p, x, 0, 12);
        for (int x = 10; x <= 23; x++) for (int side = -1; side <= 1; side += 2) p.set(x * side, 0, 6, leaves(x % 3 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.AZALEA_LEAVES));
        for (int x : new int[] {-19, 19}) for (int z = 16; z <= 32; z += 4) p.set(x, 0, z, leaves(Blocks.FLOWERING_AZALEA_LEAVES));
        tree(p, -30, 0, 21, 6, 6, Blocks.OAK_LEAVES, Blocks.OAK_LOG, 3);
        tree(p, 29, 0, 24, 6, 5, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LOG, 5);
        tree(p, -32, 0, 2, 7, 5, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LOG, 8);
        tree(p, 33, 0, 0, 7, 6, Blocks.OAK_LEAVES, Blocks.OAK_LOG, 11);
        tree(p, -16, 0, -13, 9, 6, Blocks.OAK_LEAVES, Blocks.OAK_LOG, 17);
        tree(p, 12, 0, -13, 9, 5, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LOG, 23);
        tree(p, -23, 0, 35, 4, 4, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LOG, 29);
        for (int i = 0; i < 3; i++) p.set(FLAGS[i], 0, 17, WHITE);
        meadow(land, p, -44, -20, 44, 40, 0, 0.13F, 3);
        return p;
    }

    /** x of the three flag poles, which stand at z 17. */
    static final int[] FLAGS = {12, 15, 18};

    static void lamp(Build.Plan p, int x, int y, int z) { p.box(x, y, z, x, y + 3, z, of(Blocks.DARK_OAK_FENCE)).set(x, y + 4, z, of(Blocks.LANTERN)); }
}
