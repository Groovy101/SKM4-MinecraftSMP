package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.*;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.BeetrootBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The plan of the farm valley: a hill of terraces in the south (z 34 and more) from which one looks over it, a level floor with fields, a road and a river, terraces up both
 * sides, and at the far end a village under a waterfall and high peaks. The hills in the west are lower, so that the sun gets in.
 */
public final class Valley {
    private static final int WEST = -122, EAST = 122, BACK = -236, FRONT = 66;
    /** Tiers are this high and this deep, and there are seven of them. */
    private static final int STEP = 3, DEEP = 6, TIERS = 42;
    /** x, z, height, and how far their slopes reach. Seen from the end of the shot the highest just fits into the picture. */
    private static final double[][] PEAKS = {{-88, -186, 50, 60}, {-46, -206, 66, 62}, {-8, -192, 50, 44}, {24, -186, 60, 48}, {58, -210, 84, 74}, {96, -178, 62, 66}, {112, -110, 58, 60}, {-112, -120, 44, 50}};
    /** The wall that the water falls from. */
    public static final int FALL = 24, CLIFF = -158, TOP = 43;

    private Valley() {}

    /** How far this place is outside of the level floor. */
    private static double outside(int x, int z) {
        double side = Math.abs(x + 8 * Math.sin(z / 41.0)) - 41 - 8 * swell(x / 17F + 40, z / 17F + 40, 3), end = CLIFF + 2 - z - 10 * Math.max(0, Math.abs(x - FALL) / 26.0 - 0.4), front = z - 34;
        return Math.max(Math.max(side, end), front) + 0.35 * Math.max(0, Math.min(side, end) + 6);
    }

    /** The height of the ground where one stands. */
    public static int high(int x, int z) {
        double out = outside(x, z);
        if (out <= 0) return 0;
        // The hill in front is as high as it has to be and no higher.
        if (z >= 34 && Math.abs(x) < 34) return Math.min(15, STEP * (1 + (int) ((z - 34) / (double) DEEP)));
        int tier = STEP * (1 + (int) (Math.min(out, TIERS - 1) / DEEP));
        boolean north = z < CLIFF + 2 && Math.abs(x) < 50;
        if (out < TIERS && !north) return tier;
        double wild = north ? 3 + 0.3 * out : tier + (out - TIERS) * (x < 0 ? 0.5 : 0.8) + 9 * swell(x / 9F + 90, z / 9F + 90, 21) * Math.min(1, (out - TIERS) / 8);
        // Ridges run down from the peaks.
        double ridge = 1 - Math.abs(2 * swell(x / 15F + 20, z / 15F + 20, 33) - 1), rough = swell(x / 5F + 60, z / 5F + 60, 47);
        for (double[] p : PEAKS) {
            double d = Math.hypot(x - p[0], z - p[1]) / p[3];
            if (d < 1) wild = Math.max(wild, p[2] * (1 - d) * (0.62 + 0.3 * d + 0.38 * Math.pow(1 - d, 2)) + (15 * ridge + 6 * rough) * Math.min(1, 3 * (1 - d)) * Math.min(1, 0.25 + 1.6 * d));
        }
        // The rock that the water falls from.
        int off = Math.abs(x - FALL);
        if (z <= CLIFF && off < 16) wild = Math.max(wild, TOP - Math.max(0, off - 4) * 3 + 5 * rough - 3 * Math.max(0, CLIFF - 12 - z));
        // Rock breaks in steps.
        return wild < 26 ? (int) wild : 3 * (int) (wild / 3) + (rough > 0.55 ? 1 : 0);
    }

    /** The middle of the river. It leaves to the east, before it gets to the hill in front. */
    public static double brook(double z) { return FALL + 6 * Math.sin((z - CLIFF) / 24) * Math.min(1, (z - CLIFF) / 20) + (z > -16 ? (z + 16) * (z + 16) / 62 : 0); }
    /** The middle of the road, from the yard in front to the village. */
    public static double road(double z) { return 3 + 6 * Math.cos(z / 24.0) * Mth.clamp((z + 128) / 40, 0, 1); }
    /** Three mills along the road, further and further away, and three on the terraces. */
    public static final int[][] MILLS = {{-21, -20}, {33, -66}, {-22, -112}, {-76, -52}, {76, -56}, {60, -114}};
    /** Round fields on which an arm full of blades goes round, driven by the mill of the same number: x, z, radius. */
    public static final int[][] ROUNDS = {{-12, -46, 9}, {33, -44, 8}, {-20, -92, 8}};
    /** The shafts from the mills lie this high above the fields. */
    public static final int LINE = 3;
    /** Where the bales are pressed, the belt that takes them up to the cart, and the wheels in the river. */
    public static final int PRESS_X = -4, PRESS_Z = 14, WHEELS_Z = -31;

    private static double round(int x, int z) { double d = 99; for (int[] r : ROUNDS) d = Math.min(d, Math.hypot(x - r[0], z - r[1]) - r[2]); return d; }

    /** Someone works there in the picture: what they plant and cut is drawn by the scene. */
    static boolean bed(int x, int z) { return z >= 53 && z <= 55 && x >= -18 && x <= 6 || z >= 41 && z <= 44 && x >= -27 && x <= -3 || z >= 3 && z <= 5 && x >= -13 && x <= 1; }

    private static BlockState wheat(int age) { return Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, age); }

    /** What is there besides wheat. */
    private static BlockState crop(float n, int x, int z) {
        boolean every = (x + z & 1) == 0 && (z & 1) == 0;
        return n < 0.35F ? wheat(3) : n < 0.52F ? of(Blocks.CARROTS).setValue(CropBlock.AGE, 7) : n < 0.64F ? of(Blocks.BEETROOTS).setValue(BeetrootBlock.AGE, 3)
                : n < 0.74F ? of(every ? Blocks.PUMPKIN : Blocks.SHORT_GRASS) : n < 0.82F ? of(every ? Blocks.MELON : Blocks.SHORT_GRASS) : n < 0.9F ? of(Blocks.ORANGE_TULIP) : of(Blocks.ALLIUM);
    }

    /** The land, what grows on it from the start, and the wheat that ripens from the front to the back. */
    static Build[] build(Vec3 sun) {
        Build.Plan land = new Build.Plan().sun(sun).lift(0.13F).slice(1024), green = new Build.Plan().sun(sun).lift(0.2F).slice(1024), gold = new Build.Plan().sun(sun).lift(0.22F).slice(512);
        BlockState soil = of(Blocks.FARMLAND).setValue(FarmBlock.MOISTURE, 7);
        int wide = EAST - WEST + 3, deep = FRONT - BACK + 3;
        int[] all = new int[wide * deep];
        for (int i = 0; i < all.length; i++) all[i] = high(i % wide + WEST - 1, i / wide + BACK - 1);
        for (int x = WEST; x <= EAST; x++) for (int z = BACK; z <= FRONT; z++) {
            double out = outside(x, z), wet = Math.abs(x - brook(z));
            // Nobody ever sees what is behind the ridges, or beside the hill in front.
            if (out > (x < 0 ? 74 : 82) && z > -130 || z > 22 && Math.abs(x) > 72) continue;
            int i = (z - BACK + 1) * wide + x - WEST + 1, y = all[i], low = Math.min(Math.min(all[i - 1], all[i + 1]), Math.min(all[i - wide], all[i + wide])), steep = y - low;
            float n = Ease.noise(x * 57 + z, 9);
            boolean north = z < CLIFF + 2 && Math.abs(x) < 50, tiers = out > 0 && out < TIERS && !north, snow = y > 43 + 12 * n;
            for (int k = y - 2; k >= low; k--) {
                float m = Ease.noise(x * 57 + z, k + 30);
                land.set(x, k, z, of(tiers ? m < 0.3F ? Blocks.MOSSY_COBBLESTONE : m < 0.55F ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT : snow && k > y - 3 ? Blocks.SNOW_BLOCK : Math.floorMod(k + (int) (6 * swell(x / 19F, z / 19F, 5)), 11) < 3 ? m < 0.3F ? Blocks.STONE : Blocks.ANDESITE : m < 0.12F ? Blocks.COBBLESTONE : m > 0.8F ? Blocks.TUFF : Blocks.STONE));
            }
            BlockState top = of(Blocks.GRASS_BLOCK), plant = null;
            boolean ripens = false;
            if (out <= 0) {
                int px = Math.floorDiv(x + 9, 19), pz = Math.floorDiv(z + 8, 16), lx = Math.floorMod(x + 9, 19), lz = Math.floorMod(z + 8, 16);
                float kind = Ease.noise(px * 31 + 4, pz * 17 + 2);
                boolean road = Math.abs(x - road(z)) < 1.8 + 0.8 * swell(x / 2F + 70, z / 2F + 70, 12) && z < 26 && z > -150;
                if (wet < 3.3) top = of(Blocks.BLUE_ICE);
                else if (wet < 4.6) plant = n < 0.3F ? of(Blocks.SUGAR_CANE) : n < 0.6F ? of(Blocks.BLUE_ORCHID) : of(Blocks.SHORT_GRASS);
                else if (road) top = of(Blocks.DIRT_PATH);
                else if (yard(x, z) && z > 4 && z < 28 && x > 0 && swell(x / 4F + 11, z / 4F + 11, 61) > 0.42F) top = of(Blocks.DIRT_PATH);
                else if (yard(x, z)) plant = n < 0.14F && z < 0 ? of(Blocks.SHORT_GRASS) : null;
                else if (bed(x, z)) top = soil;
                else if (round(x, z) < 1.7) top = round(x, z) < 0.4 ? soil : of(Blocks.DIRT_PATH);
                else if (lx == 0 || lz == 0) top = of(Blocks.DIRT_PATH);
                else { top = soil; ripens = kind < 0.62F || z > -14 && x < 22; plant = ripens ? wheat(n < 0.1F ? 6 : 7) : crop((kind - 0.62F) / 0.38F, x, z); }
            } else if (tiers) {
                boolean front = z >= 34 && Math.abs(x) < 34;
                double in = (front ? z - 34 : out) % DEEP;
                int piece = Math.floorDiv(Math.abs(x) > 36 ? z : x, 23);
                float kind = Ease.noise(y * 13 + (x < 0 ? 5 : 50), piece + 3);
                if (front && z >= 52) { if (bed(x, z)) top = soil; else plant = Math.abs(x) > 10 && n < 0.25F ? of(Blocks.SHORT_GRASS) : null; }
                else if (bed(x, z)) top = of(Blocks.COARSE_DIRT);
                else if (in > 0.9 && steep <= 1) { top = soil; ripens = kind < 0.66F; plant = ripens ? wheat(7) : crop((kind - 0.66F) / 0.34F, x, z); }
                else plant = n < 0.3F ? of(Blocks.SHORT_GRASS) : null;
            } else if (snow) top = of(Blocks.SNOW_BLOCK);
            else if (steep > 3 || y > 30 + 14 * n) top = of(n < 0.3F ? Blocks.ANDESITE : Blocks.STONE);
            else plant = n < 0.2F ? of(Blocks.SHORT_GRASS) : n < 0.22F ? of(Blocks.OXEYE_DAISY) : null;
            if (top == soil && plant != null && !(plant.getBlock() instanceof CropBlock)) top = of(plant.is(Blocks.PUMPKIN) || plant.is(Blocks.MELON) ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK);
            land.set(x, y - 1, z, top);
            if (plant != null) (ripens ? gold : green).set(x, y, z, plant);
        }
        for (int[] m : MILLS) mill(land, m[0], m[1]);
        machines(land);
        barn(land, -31, -46, Blocks.RED_TERRACOTTA);
        fence(land, -37, -36, -22, -25);
        // The village, and the place where all of the harvest goes.
        barn(land, 3, -150, Blocks.WHITE_TERRACOTTA);
        Block[] walls = {Blocks.YELLOW_TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA};
        int[][] homes = {{-9, -124}, {13, -126}, {-11, -134}, {14, -136}, {-21, -130}, {-13, -145}, {-24, -141}, {-33, -134}, {13, -146}, {-35, -146}};
        for (int i = 0; i < homes.length; i++) house(land, homes[i][0], homes[i][1], 3 + i % 2, 4 + i % 3, walls[i % walls.length], i % 3 == 0 ? Blocks.DARK_OAK_STAIRS : i % 3 == 1 ? Blocks.BRICK_STAIRS : Blocks.SPRUCE_STAIRS);
        for (int[] h : new int[][] {{-28, -21}, {-28, -18}, {17, -3}, {-33, 6}, {14, -38}, {-14, -62}, {31, -92}, {16, -104}, {-30, -86}, {18, 9}}) for (int dy = 0; dy < 3; dy++) for (int dx = -2 + dy; dx <= 2 - dy; dx++) for (int dz = -1; dz <= 0; dz++)
            if (high(h[0] + dx, h[1] + dz) == 0) land.set(h[0] + dx, dy, h[1] + dz, of(Blocks.HAY_BLOCK).setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
        // The yard where the cart stands.
        for (int[] h : new int[][] {{17, 13, 0}, {17, 14, 0}, {17, 13, 1}, {18, 14, 0}, {5, 17, 0}, {5, 18, 0}, {6, 18, 0}, {5, 18, 1}}) land.set(h[0], h[2], h[1], of(Blocks.BARREL).setValue(net.minecraft.world.level.block.BarrelBlock.FACING, Direction.UP));
        for (int[] h : new int[][] {{16, 16, 0}, {17, 16, 0}, {17, 17, 0}, {17, 16, 1}, {4, 20, 0}, {6, 20, 0}}) land.set(h[0], h[2], h[1], of(Ease.noise(h[0], h[1]) < 0.5F ? Blocks.PUMPKIN : Blocks.MELON));
        for (int z = 8; z <= 27; z++) if (z % 7 != 0) land.set(20, 0, z, of(Blocks.OAK_FENCE));
        // The water comes down between two steps of rock.
        for (int x = FALL - 3; x <= FALL + 3; x++) for (int y = 0; y < TOP + 1; y++) land.set(x, y, CLIFF + 1, of(Ease.noise(x, y / 7) < 0.45F ? Blocks.PACKED_ICE : Blocks.BLUE_ICE));
        for (int i = 0; i < 26; i++) {
            float a = Ease.noise(i, 51) * Mth.PI, r = 4 + 4 * Ease.noise(i, 52);
            int x = FALL + Math.round(Mth.cos(a) * r), z = CLIFF + 1 + Math.round(Mth.sin(a) * r * 0.5F);
            for (int y = 0; y < 1 + 3 * Ease.noise(i, 53); y++) land.set(x, y, z, of(i % 3 == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE));
        }
        woods(land);
        // The camera begins in here, behind the one who sows. It must not fly through the edge of a block.
        for (int x = -16; x <= 12; x++) for (int z = 57; z <= FRONT; z++) for (int y = 13; y < 24; y++) for (Build.Plan p : new Build.Plan[] {land, green, gold}) if (p.get(x, y, z) != null) p.set(x, y, z, of(Blocks.AIR));
        // Nothing grows where something stands.
        land.each((p, s) -> { if (green.get(p.getX(), p.getY(), p.getZ()) != null) green.set(p.getX(), p.getY(), p.getZ(), of(Blocks.AIR)); if (gold.get(p.getX(), p.getY(), p.getZ()) != null) gold.set(p.getX(), p.getY(), p.getZ(), of(Blocks.AIR)); });
        // One wave from the front to the back and up the sides, not quite even.
        gold.order(p -> 52 - p.getZ() + 0.3 * Math.abs(p.getX()) + 0.8 * p.getY() + 16 * Ease.noise(p.getX(), p.getZ() + 77)).beside(land);
        return new Build[] {land.done(), green.beside(land).done(), gold.done(), sails(sun)};
    }

    /** Grass instead of a field. */
    private static boolean yard(int x, int z) {
        for (int[] m : MILLS) if (Math.hypot(x - m[0], z - m[1]) < 8.5) return true;
        return x > 3 && x < 20 && z > 6 && z < 28 || z > 28 || x > -39 && x < -17 && z > -55 && z < -23 || z < -118;
    }

    private static void woods(Build.Plan land) {
        for (int x = WEST + 4; x < EAST - 3; x += 6) for (int z = BACK + 4; z < FRONT - 3; z += 6) {
            float n = Ease.noise(x + 300, z);
            int a = x + (int) (n * 40) % 5, b = z + (int) (n * 170) % 5, y = high(a, b);
            if (outside(a, b) < (b < CLIFF && Math.abs(a) < 50 ? 6 : TIERS + 2) || n > 0.7F || b <= CLIFF + 4 && Math.abs(a - FALL) < 17 || y > 40 || land.get(a, y - 1, b) == null || Math.abs(high(a + 1, b) - y) > 3) continue;
            if (y > 30 || b < -140 || n < 0.25F) fir(land, a, y, b, 7 + (int) (n * 90) % 4); else tree(land, a, y, b, 4 + (int) (n * 90) % 3, 3, n < 0.33F ? Blocks.CHERRY_LEAVES : Blocks.OAK_LEAVES, Blocks.OAK_LOG, (int) (n * 1000));
        }
        // Single ones between the fields and at the river; the first one stands at the edge of the first picture.
        tree(land, -13, 12, 54, 5, 4, Blocks.OAK_LEAVES, Blocks.OAK_LOG, 77);
        for (int[] t : new int[][] {{-36, -58}, {34, -22}, {13, -22}, {-37, -4}, {31, -52}, {12, -92}, {-34, -76}, {30, -112}, {-9, -96}, {33, -134}, {-38, 18}, {-29, 27}, {24, 26}, {34, 14}, {-16, 29}}) if (high(t[0], t[1]) == 0 && Math.abs(t[0] - brook(t[1])) > 4)
            tree(land, t[0], 0, t[1], 5, 4, t[0] % 3 == 0 ? Blocks.CHERRY_LEAVES : Blocks.OAK_LEAVES, Blocks.OAK_LOG, t[0] + 90);
    }

    static void fir(Build.Plan p, int x, int y, int z, int high) {
        for (int i = 0; i < high; i++) p.set(x, y + i, z, of(Blocks.SPRUCE_LOG));
        for (int i = 2; i <= high + 1; i++) {
            int r = i > high - 1 ? 0 : (high - i) % 2 == 0 ? 1 : Math.min(2, (high - i) / 2 + 1);
            for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) if ((Math.abs(a) + Math.abs(b) <= r || r == 1) && p.get(x + a, y + i, z + b) == null) p.set(x + a, y + i, z + b, leaves(Blocks.SPRUCE_LEAVES));
        }
    }

    /** The hub of the sails of a mill. They turn, so they are not a part of the valley. */
    public static Vec3 hub(int i) { return new Vec3(MILLS[i][0], high(MILLS[i][0], MILLS[i][1]) + 15.5, MILLS[i][1] + 6); }

    private static BlockState casing() { return Gears.block("andesite_casing", of(Blocks.STRIPPED_SPRUCE_WOOD)); }
    private static BlockState post() { return Gears.block("metal_girder", of(Blocks.STRIPPED_DARK_OAK_LOG)); }
    private static BlockState beam(boolean x) { return Gears.block("metal_girder", of(Blocks.STRIPPED_DARK_OAK_LOG).setValue(RotatedPillarBlock.AXIS, x ? Direction.Axis.X : Direction.Axis.Z), "x", "" + x, "z", "" + !x); }
    private static BlockState box() { return Gears.block("gearbox", of(Blocks.STRIPPED_SPRUCE_WOOD), "axis", "y"); }

    /** What stands still of the machines between the mills and the fields. What turns in them is drawn by the scene. */
    private static void machines(Build.Plan p) {
        // From the first mill to the press at the road, and to its field.
        for (int x : new int[] {-12, PRESS_X}) p.set(x, LINE, -20, box());
        for (int[] at : new int[][] {{-8, -20}, {PRESS_X, -14}, {PRESS_X, -7}, {PRESS_X, 0}, {PRESS_X, 8}, {-12, -27}, {-12, -33}, {33, -57}, {-20, -104}}) for (int y = 0; y < LINE; y++) p.set(at[0], y, at[1], post());
        for (int[] r : ROUNDS) {
            for (int z = r[1] - r[2] - 2; z <= r[1] + r[2] + 2; z++) p.set(r[0], 2, z, beam(false));
            for (int s = -1; s <= 1; s += 2) for (int y = 0; y < 2; y++) p.set(r[0], y, r[1] + s * (r[2] + 2), post());
            p.set(r[0], LINE, r[1], box());
            p.set(r[0], 1, r[1], Gears.block("mechanical_bearing", of(Blocks.STRIPPED_SPRUCE_WOOD), "facing", "down"));
        }
        // The press over its basin, and what holds the belt.
        int x = PRESS_X, z = PRESS_Z;
        p.set(x, 0, z, casing()).set(x, 1, z, Gears.block("basin", of(Blocks.CAULDRON))).set(x, LINE, z, Gears.block("mechanical_press", of(Blocks.STRIPPED_SPRUCE_WOOD), "facing", "north"));
        for (int y = 0; y < 5; y++) p.set(x - 1, y, z, post());
        p.set(x - 1, 5, z, casing()).set(x, 5, z, casing());
        p.set(x, 4, z, post());
        for (int y = 0; y < 2; y++) p.set(x + 9, y, z, post());
        p.set(x + 9, 2, z, casing());
        for (int[] h : new int[][] {{-6, 12, 0}, {-7, 13, 0}, {-6, 13, 0}, {-6, 13, 1}, {-7, 16, 0}}) p.set(h[0], h[2], h[1], of(Blocks.HAY_BLOCK));
        // Three wheels in the river on one shaft, and the saw mill that it drives.
        int west = (int) brook(WHEELS_Z) - 5;
        p.set(west, 1, WHEELS_Z, box()).set(west, 0, WHEELS_Z, casing());
        for (int i = 0; i < 4; i++) p.set(west - 1 - i % 2, 0, WHEELS_Z - 2 + i, of(Blocks.STRIPPED_OAK_LOG).setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        p.set(west - 1, 1, WHEELS_Z, Gears.block("mechanical_saw", of(Blocks.STONECUTTER), "facing", "up"));
    }

    private static void mill(Build.Plan p, int cx, int cz) {
        int y0 = high(cx, cz);
        for (int y = y0 == 0 ? 0 : -9; y < 19; y++) {
            double r = 5 - y * 0.12;
            for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > Math.min(5, r) || d < r - 1.5) continue;
                boolean window = z > 2 && x == 0 && y == 6, door = z > 2 && x == 0 && y < 2 && y >= 0;
                p.set(cx + x, y0 + y, cz + z, door ? of(Blocks.SPRUCE_PLANKS) : window ? of(Blocks.SHROOMLIGHT) : y < 3 ? of(Blocks.COBBLESTONE) : y == 10 ? casing() : y == 18 ? of(Blocks.STRIPPED_SPRUCE_WOOD) : of(Blocks.WHITE_TERRACOTTA));
            }
        }
        for (int y = 19; y < 24; y++) for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (Math.sqrt(x * x + z * z) < 4.5 - (y - 19) * 0.95) p.set(cx + x, y0 + y, cz + z, of(Blocks.DARK_OAK_PLANKS));
        // The bearing that the sails hang on.
        for (int x = -1; x <= 1; x++) for (int y = 14; y <= 16; y++) for (int z = 3; z <= 4; z++) p.set(cx + x, y0 + y, cz + z, casing());
        p.set(cx, y0 + 15, cz + 5, Gears.block("windmill_bearing", of(Blocks.STRIPPED_DARK_OAK_WOOD), "facing", "south"));
    }

    /** Four sails of real sailcloth on the bearing of a mill, around the middle of the block 0 0 0. */
    static Build sails(Vec3 sun) {
        Build.Plan p = new Build.Plan().sun(sun).lift(0.2F).slice(1024);
        BlockState white = Gears.block("white_sail", of(Blocks.WHITE_WOOL), "facing", "south"), red = Gears.block("red_sail", of(Blocks.RED_WOOL), "facing", "south"), frame = Gears.block("sail_frame", of(Blocks.STRIPPED_OAK_LOG), "facing", "south");
        p.set(0, 0, 0, casing());
        for (int arm = 0; arm < 4; arm++) for (int i = 1; i <= 13; i++) for (int j = 0; j <= 3; j++) {
            if (j > 0 && i < 3) continue;
            int x = arm == 0 ? j : arm == 1 ? i : arm == 2 ? -j : -i, y = arm == 0 ? i : arm == 1 ? -j : arm == 2 ? -i : j;
            p.set(x, y, 0, j == 0 ? of(Blocks.STRIPPED_DARK_OAK_LOG).setValue(RotatedPillarBlock.AXIS, arm % 2 == 0 ? Direction.Axis.Y : Direction.Axis.X) : i == 13 ? frame : i % 4 == 0 ? red : white);
        }
        return p.done();
    }

    private static void barn(Build.Plan p, int cx, int cz, Block wall) {
        int y0 = high(cx, cz);
        for (int x = -6; x <= 6; x++) for (int z = -8; z <= 8; z++) for (int y = 0; y < 5 + 6 - Math.abs(x); y++) {
            if (Math.abs(x) < 6 && Math.abs(z) < 8) continue;
            boolean corner = Math.abs(x) == 6 && Math.abs(z) == 8, gate = z == 8 && Math.abs(x) <= 1 && y < 4;
            p.set(cx + x, y0 + y, cz + z, corner || Math.abs(z) == 8 && y == 5 ? of(Blocks.BIRCH_PLANKS) : gate ? of(Blocks.DARK_OAK_PLANKS) : z == 8 && x == 0 && (y == 7 || y == 8) ? of(Blocks.SHROOMLIGHT) : of(wall));
        }
        roof(p, cx, y0 + 5, cz, 7, 9, Blocks.DARK_OAK_STAIRS, Blocks.DARK_OAK_PLANKS);
    }

    private static void house(Build.Plan p, int cx, int cz, int wide, int deep, Block wall, Block roof) {
        if (high(cx, cz) != 0) return;
        for (int x = -wide; x <= wide; x++) for (int z = -deep; z <= deep; z++) for (int y = 0; y < 4 + wide - Math.abs(x); y++) {
            if (Math.abs(x) < wide && Math.abs(z) < deep) continue;
            boolean corner = Math.abs(x) == wide && Math.abs(z) == deep, window = y == 2 && (Math.abs(x) == wide ? Math.floorMod(z, 3) == 0 : Math.abs(x) == 2);
            p.set(cx + x, y, cz + z, of(corner ? Blocks.STRIPPED_SPRUCE_WOOD : window ? Blocks.SHROOMLIGHT : z == deep && x == 0 && y < 2 ? Blocks.SPRUCE_PLANKS : y == 0 ? Blocks.COBBLESTONE : wall));
        }
        roof(p, cx, 4, cz, wide + 1, deep + 1, roof, Blocks.SPRUCE_PLANKS);
        for (int y = 5; y < 7 + wide; y++) p.set(cx + wide - 1, y, cz - deep + 2, of(Blocks.BRICKS));
    }

    private static void roof(Build.Plan p, int cx, int y0, int cz, int wide, int deep, Block stairs, Block ridge) {
        for (int x = -wide; x <= wide; x++) for (int z = -deep; z <= deep; z++) p.set(cx + x, y0 + wide - 1 - Math.abs(x), cz + z, x == 0 ? of(ridge) : stair(stairs, x < 0 ? Direction.EAST : Direction.WEST, false));
    }

    private static void fence(Build.Plan p, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if ((x == x0 || x == x1 || z == z0 || z == z1) && high(x, z) == 0) p.set(x, 0, z, of(Blocks.OAK_FENCE));
    }
}
