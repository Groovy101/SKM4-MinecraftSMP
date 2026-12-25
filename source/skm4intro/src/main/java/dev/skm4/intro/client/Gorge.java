package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.*;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The plan of a deep gorge and the bridge over it, of which only the last stone is missing. The gorge runs north to south, the bridge from west to east; its road is at 0,
 * the river 52 below. One looks at it from the south.
 */
public final class Gorge {
    private static final int WEST = -104, EAST = 104, BACK = -196, FRONT = 58, DEEP = -52;
    private static final double[][] PEAKS = {{-70, -176, 56, 58}, {-30, -196, 40, 46}, {34, -192, 46, 50}, {76, -170, 66, 66}};
    /** The stage on which the last stone lies at first: height, and how far south its middle is. */
    public static final int STAGE = -44, SOUTH = 11;
    /** Scaffolds: west end, floors. */
    public static final int[][] TOWERS = {{-27, -36, -28, -20, -12, -4}, {21, -32, -24, -16, -8}};
    /** The shaft along the stage lies this high, in this row; the wheels in the race behind it, and the shaft that goes all the way up stands at MAST, in the row of MAST_Z. */
    public static final int LINE = STAGE + 1, ROW = 4, MAST = 6, MAST_Z = 16, RAIL = 17, SIDE = 20;
    public static final int[] WHEELS = {-4, -10};

    private Gorge() {}

    private static double middle(int z) { return z > -30 ? 0 : 20 * Math.sin((z + 30) / 52.0); }

    /** The height of the ground where one stands, without the bridge. */
    public static int high(int x, int z) {
        double calm = Mth.clamp((Math.abs(z) - 12) / 14.0, 0, 1), off = Math.abs(x - middle(z)) - 35 - calm * (9 * swell(z / 13F + 30, x < 0 ? 3 : 9, 17) - 3 + 4 * swell(z / 4F + 30, x < 0 ? 5 : 11, 19));
        if (off < -13) return DEEP;
        // Fallen rock at the foot of the walls, and a ledge halfway up.
        if (off < -3) return DEEP + (int) ((off + 13) * 1.1 + 4 * swell(x / 4F + 9, z / 4F + 9, 23));
        if (off < 0) return (int) (-24 + 8 * swell(x / 6F + 9, z / 9F + 9, 29) + 1.5 * off);
        double wild = Math.max(0, off - 9) * 0.22 * Math.min(1, calm + Math.max(0, off - 20) / 30) + 7 * calm * swell(x / 12F + 50, z / 12F + 50, 31) * Math.min(1, off / 10);
        double ridge = 1 - Math.abs(2 * swell(x / 15F + 20, z / 15F + 20, 33) - 1), rough = swell(x / 5F + 60, z / 5F + 60, 47);
        for (double[] p : PEAKS) {
            double d = Math.hypot(x - p[0], z - p[1]) / p[3];
            if (d < 1) wild = Math.max(wild, p[2] * (1 - d) * (0.62 + 0.3 * d + 0.38 * Math.pow(1 - d, 2)) + (15 * ridge + 6 * rough) * Math.min(1, 3 * (1 - d)) * Math.min(1, 0.25 + 1.6 * d));
        }
        return wild < 14 ? (int) wild : 3 * (int) (wild / 3) + (rough > 0.55 ? 1 : 0);
    }

    static Build[] build(Vec3 sun) {
        Build.Plan land = new Build.Plan().sun(sun).lift(0.16F).slice(1024), grows = new Build.Plan().sun(sun).lift(0.2F).slice(1024);
        int wide = EAST - WEST + 3, deep = FRONT - BACK + 3;
        int[] all = new int[wide * deep];
        for (int i = 0; i < all.length; i++) all[i] = high(i % wide + WEST - 1, i / wide + BACK - 1);
        for (int x = WEST; x <= EAST; x++) for (int z = BACK; z <= FRONT; z++) {
            if (z > 6 && Math.abs(x) > 62) continue;
            int i = (z - BACK + 1) * wide + x - WEST + 1, y = all[i], low = Math.min(Math.min(all[i - 1], all[i + 1]), Math.min(all[i - wide], all[i + wide])), steep = y - low;
            float n = Ease.noise(x * 57 + z, 9);
            for (int k = y - 2; k >= low; k--) {
                float m = Ease.noise(x * 57 + z, k + 30);
                int band = Math.floorMod(k + (int) (6 * swell(x / 19F, z / 19F, 5)), 13);
                land.set(x, k, z, of(k > y - 4 && y > -4 && y < 26 ? m < 0.5F ? Blocks.DIRT : Blocks.COARSE_DIRT : band < 3 ? m < 0.3F ? Blocks.STONE : Blocks.ANDESITE : band == 7 ? Blocks.CALCITE : m < 0.16F ? Blocks.MOSSY_COBBLESTONE : m > 0.8F ? Blocks.TUFF : Blocks.STONE));
            }
            boolean river = y == DEEP && Math.abs(x - middle(z)) < 11 + 4 * swell(z / 6F + 30, 4, 37), road = Math.abs(z) < 2.6 + swell(x / 3F + 60, 5, 41) && y >= 0 && y < 9 && Math.abs(x) > 34;
            BlockState top = of(river ? Blocks.BLUE_ICE : y == DEEP ? n < 0.5F ? Blocks.GRAVEL : Blocks.STONE : road ? Blocks.DIRT_PATH : y > 34 + 10 * n ? Blocks.SNOW_BLOCK : steep > 3 && y > 12 || y > 24 + 10 * n ? n < 0.3F ? Blocks.ANDESITE : Blocks.STONE : y < -3 ? n < 0.55F ? Blocks.MOSS_BLOCK : Blocks.STONE : Blocks.GRASS_BLOCK);
            land.set(x, y - 1, z, top);
            if ((top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.MOSS_BLOCK)) && n < 0.24F) grows.set(x, y, z, of(n < 0.2F ? Blocks.SHORT_GRASS : n < 0.22F ? Blocks.CORNFLOWER : Blocks.OXEYE_DAISY));
        }
        for (int x = WEST + 4; x < EAST - 3; x += 6) for (int z = BACK + 4; z < FRONT - 3; z += 6) {
            float n = Ease.noise(x + 300, z);
            int a = x + (int) (n * 40) % 5, b = z + (int) (n * 170) % 5, y = high(a, b);
            if (n > 0.72F || y < 0 || y > 26 || Math.abs(b) < 7 || land.get(a, y - 1, b) == null || Math.abs(high(a + 1, b) - y) > 3 || high(a + 2, b) < -2 || high(a - 2, b) < -2) continue;
            if (n < 0.5F) Valley.fir(land, a, y, b, 8 + (int) (n * 90) % 5); else tree(land, a, y, b, 5, 3, Blocks.OAK_LEAVES, Blocks.OAK_LOG, (int) (n * 1000));
        }
        bridge(land);
        for (int[] t : TOWERS) scaffold(land, t);
        stage(land);
        gantry(land);
        works(land);
        land.each((p, s) -> { if (grows.get(p.getX(), p.getY(), p.getZ()) != null) grows.set(p.getX(), p.getY(), p.getZ(), of(Blocks.AIR)); });
        return new Build[] {land.done(), grows.beside(land).done(), stone(sun)};
    }

    /** The lower and the upper edge of the arch at this distance from the middle. */
    private static double under(int x) { return Math.abs(x) > 28 ? DEEP - 1 : -34 + Math.sqrt(28.4 * 28.4 - x * x); }
    private static double over(int x) { return Math.abs(x) > 32 ? DEEP - 1 : -34 + Math.sqrt(32.6 * 32.6 - x * x); }

    private static BlockState masonry(int x, int y, int z) {
        float m = Ease.noise(x * 31 + y, z + 5);
        return of(m < 0.1F ? Blocks.CRACKED_STONE_BRICKS : m < 0.1F + 0.012F * Math.max(0, -y - 14) ? Blocks.MOSSY_STONE_BRICKS : m > 0.93F ? Blocks.ANDESITE : Blocks.STONE_BRICKS);
    }

    /** The arch itself is of pale stone, so that one sees its line from far away. */
    private static BlockState ring(int x, int y) { return of(Mth.floor((Math.atan2(y + 34, x) + 4) * 9.4) % 2 == 0 ? Blocks.CALCITE : Blocks.POLISHED_DIORITE); }

    private static void bridge(Build.Plan p) {
        for (int x = -42; x <= 42; x++) {
            // Here the last stone goes in.
            boolean gap = Math.abs(x) <= 2;
            for (int z = -4; z <= 4; z++) for (int y = DEEP; y <= -1; y++) {
                boolean face = Math.abs(z) == 4, arch = Math.abs(x) <= 32 && y >= under(x) - 0.5 && y <= over(x), pier = Math.abs(x) > 28 && Math.abs(x) <= 35, open = Math.abs(x) <= 28 && y > over(x) && y < -4 && Math.floorMod(Math.abs(x) - 1, 7) > 2;
                if (gap && y >= -6 && (Math.abs(x) < 2 || y > -4)) continue;
                if (arch && y < -1) { p.set(x, y, z, face ? ring(x, y) : masonry(x, y, z)); continue; }
                if (Math.abs(x) > 35 && y < -1 || !pier && y < under(x) || open) continue;
                p.set(x, y, z, y == -1 ? Math.abs(z) < 3 ? of(Ease.noise(x, z) < 0.25F ? Blocks.ANDESITE : Blocks.POLISHED_ANDESITE) : of(Blocks.STONE_BRICKS) : y == -2 && face ? of(Blocks.POLISHED_DIORITE) : masonry(x, y, z));
            }
            for (int z = -4; z <= 4; z += 8) if (Math.abs(x) > 7) {
                p.set(x, 0, z, of(Math.floorMod(x, 8) == 0 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS));
                if (Math.floorMod(x, 8) == 0) { p.set(x, 1, z, of(Blocks.STONE_BRICKS)); p.set(x, 2, z, of(Blocks.LANTERN)); }
            }
        }
        // Buttresses at the piers.
        for (int s = -1; s <= 1; s += 2) for (int x = 29; x <= 34; x++) for (int out = 1; out <= 4; out++) for (int side = -1; side <= 1; side += 2)
            for (int y = DEEP; y < -6 - out * 6; y++) p.set(x * s, y, side * (4 + out), masonry(x, y, out));
    }

    private static void scaffold(Build.Plan p, int[] t) {
        int x0 = t[0], x1 = x0 + 6;
        BlockState post = Gears.block("metal_girder", of(Blocks.STRIPPED_SPRUCE_LOG)), plank = of(Blocks.SPRUCE_PLANKS), rim = Gears.block("andesite_scaffolding", slab(Blocks.SPRUCE_SLAB, true));
        for (int x = x0; x <= x1; x += 6) for (int z = 6; z <= 9; z += 3) for (int y = DEEP; y <= t[t.length - 1] + 3; y++) if (p.get(x, y, z) == null) p.set(x, y, z, post);
        for (int f = 1; f < t.length; f++) {
            int y = t[f] - 1;
            for (int x = x0 - 1; x <= x1 + 1; x++) for (int z = 5; z <= 10; z++) p.set(x, y, z, z == 5 || z == 10 || x < x0 || x > x1 ? rim : plank);
            for (int x = x0; x <= x1; x++) p.set(x, y + 1, 10, of(Blocks.OAK_FENCE));
            // What they need lies around.
            int out = x0 < 0 ? x0 + 1 : x1 - 1, in = x0 < 0 ? -SIDE - 1 : SIDE + 1;
            p.set(out, y + 1, 6, of(f % 3 == 0 ? Blocks.BARREL : Blocks.CALCITE));
            p.set(out, y + 2, 9, of(Blocks.LANTERN));
            p.set(out, y + 1, 9, of(Blocks.STRIPPED_SPRUCE_LOG));
            // The shaft goes through every floor and drives a mixer for the mortar.
            p.set(x0 < 0 ? -SIDE : SIDE, y, 10, of(Blocks.AIR));
            p.set(in, y + 1, 9, Gears.block("basin", of(Blocks.CAULDRON)));
            p.set(in, y + 3, 9, Gears.block("mechanical_mixer", of(Blocks.STRIPPED_SPRUCE_LOG)));
            p.set(in, y + 4, 9, casing());
        }
    }

    /** A floor of wood over the river. */
    private static void stage(Build.Plan p) {
        for (int x = -10; x <= 10; x++) for (int z = 3; z <= 26; z++) {
            boolean rim = Math.abs(x) == 10 || z == 3 || z == 26;
            p.set(x, STAGE - 1, z, rim ? of(Blocks.STRIPPED_SPRUCE_LOG).setValue(RotatedPillarBlock.AXIS, Math.abs(x) == 10 ? Direction.Axis.Z : Direction.Axis.X) : of(Math.floorMod(x, 5) == 0 ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS));
            if (rim && (x % 5 == 0 && (z == 3 || z == 26) || Math.abs(x) == 10 && z % 6 == 3)) for (int y = DEEP; y < STAGE - 1; y++) p.set(x, y, z, of(Blocks.SPRUCE_LOG));
        }
        for (int[] b : new int[][] {{7, 0, 7}, {8, 0, 7}, {7, 0, 8}, {7, 1, 7}, {8, 0, 14}, {-8, 0, 19}, {-8, 0, 20}, {-8, 1, 20}, {8, 0, 20}, {7, 0, 21}, {8, 1, 20}}) p.set(b[0], STAGE + b[1], b[2], of(b[2] > 12 ? Blocks.BARREL : Ease.noise(b[0], b[2]) < 0.5F ? Blocks.CALCITE : Blocks.STONE_BRICKS));
        for (int[] b : new int[][] {{9, 4}, {-9, 4}, {9, 25}, {-9, 25}}) { p.set(b[0], STAGE, b[1], of(Blocks.OAK_FENCE)); p.set(b[0], STAGE + 1, b[1], of(Blocks.LANTERN).setValue(LanternBlock.HANGING, false)); }
    }

    private static BlockState casing() { return Gears.block("andesite_casing", of(Blocks.STRIPPED_SPRUCE_WOOD)); }
    private static BlockState pole() { return Gears.block("metal_girder", of(Blocks.STRIPPED_DARK_OAK_LOG)); }
    private static BlockState box(String axis) { return Gears.block("gearbox", of(Blocks.STRIPPED_SPRUCE_WOOD), "axis", axis); }

    /** The wheels hang in a mill race behind the stage. A shaft leads from them along the stage, up to the road, and to both scaffolds. What turns is drawn by the scene. */
    private static void works(Build.Plan p) {
        // Water comes in a wooden channel, and falls down between the wheels.
        for (int z = -30; z <= -1; z++) {
            for (int x = -8; x <= -6; x++) p.set(x, STAGE + 4, z, x == -7 ? of(Blocks.BLUE_ICE) : of(Blocks.STRIPPED_SPRUCE_LOG).setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
            for (int x = -8; x <= -6; x += 2) p.set(x, STAGE + 5, z, slab(Blocks.SPRUCE_SLAB, false));
            p.set(-7, STAGE + 3, z, of(Blocks.SPRUCE_PLANKS));
            if (z % 7 == 0) for (int y = DEEP; y < STAGE + 3; y++) p.set(-7, y, z, of(Blocks.SPRUCE_LOG));
        }
        for (int x : WHEELS) { p.set(x, LINE, ROW, box("y")); for (int y = STAGE; y < LINE; y++) p.set(x, y, ROW, casing()); }
        for (int x : new int[] {MAST, -SIDE, SIDE}) p.set(x, LINE, ROW, box("y"));
        for (int x : new int[] {-15, 1, 12, 17}) for (int y = Math.abs(x) > 10 ? DEEP : STAGE; y < LINE; y++) p.set(x, y, ROW, pole());
        // Where the machine is put into gear.
        p.set(-4, LINE, 15, box("y")).set(-4, STAGE, 15, casing()).set(-4, STAGE, 14, casing());
        // To the scaffolds.
        for (int s = -1; s <= 1; s += 2) { p.set(s * SIDE, LINE, 10, box("x")); for (int y = DEEP; y < LINE; y++) { p.set(s * SIDE, y, 10, pole()); p.set(s * SIDE, y, ROW, pole()); } }
        // The long way up, with a girder beside it that holds it.
        p.set(MAST, LINE, MAST_Z, box("x")).set(MAST, STAGE, MAST_Z, casing()).set(MAST, RAIL, MAST_Z, box("y")).set(-MAST, RAIL, MAST_Z, box("y"));
        for (int y = STAGE; y <= RAIL; y++) p.set(MAST + 1, y, MAST_Z, Math.floorMod(y, 8) == 4 ? casing() : pole());
        for (int x = -MAST; x <= MAST; x++) p.set(x, RAIL + 1, MAST_Z, Gears.block("metal_girder", of(Blocks.STRIPPED_DARK_OAK_LOG), "x", "true", "z", "false"));
    }

    /** Two frames on the road, and beams that reach out to the south, along which the hoist runs. */
    private static void gantry(Build.Plan p) {
        BlockState post = pole(), wood = of(Blocks.STRIPPED_DARK_OAK_LOG);
        for (int s = -1; s <= 1; s += 2) {
            for (int z = -4; z <= 4; z += 8) for (int y = 0; y < RAIL; y++) p.set(MAST * s, y, z, y == 0 || y == RAIL - 1 ? casing() : post);
            for (int z = -8; z <= 15; z++) p.set(MAST * s, RAIL - 1, z, z % 4 == 0 ? casing() : Gears.block("metal_girder", wood, "x", "false", "z", "true"));
            for (int i = 1; i < 6; i++) p.set(MAST * s, 10 + i, 4 + i, casing());
        }
        for (int x = -MAST; x <= MAST; x++) p.set(x, RAIL, -9, Gears.block("metal_girder", wood, "x", "true", "z", "false"));
    }

    /** The last stone, a little wider at the top. Its lower edge is at 0. */
    private static Build stone(Vec3 sun) {
        var p = new Build.Plan().sun(sun).lift(0.16F);
        for (int x = -2; x <= 2; x++) for (int y = 0; y <= 5; y++) for (int z = -4; z <= 4; z++) {
            if (Math.abs(x) == 2 && y < 3) continue;
            boolean face = Math.abs(z) == 4;
            p.set(x, y, z, of(face && x == 0 && y >= 1 && y <= 3 ? Blocks.GOLD_BLOCK : face ? y == 5 ? Blocks.POLISHED_DIORITE : Blocks.CALCITE : y == 5 ? Math.abs(z) < 3 ? Blocks.POLISHED_ANDESITE : Blocks.STONE_BRICKS : Blocks.POLISHED_DIORITE));
        }
        return p.done();
    }
}
