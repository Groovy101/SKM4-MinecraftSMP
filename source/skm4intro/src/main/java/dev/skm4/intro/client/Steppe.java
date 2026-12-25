package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.*;

import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The plan of a dry plain for riders. They come from the south (z 40) and go north; one looks at them from the east, against the evening sun. A ravine lies across their way,
 * an old aqueduct runs beside it, and far out stand mesas.
 */
public final class Steppe {
    private static final int WEST = -164, EAST = 34, BACK = -178, FRONT = 52;
    /** The ravine: its middle, half as wide as it is, and its floor. */
    public static final int CLEFT = -74, HALF = 4, FLOOR = -14;
    /** x, z, radius, height. */
    private static final double[][] MESAS = {{-74, -22, 15, 25}, {-112, -112, 23, 41}, {-66, -122, 12, 21}, {-134, -14, 22, 35}, {-126, -146, 25, 32}, {-92, 30, 13, 19}, {-50, -98, 4, 17}, {-70, -60, 5, 13}, {-150, -98, 16, 27}};
    private static final Block[] LAYERS = {Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.YELLOW_TERRACOTTA};

    private Steppe() {}

    public static int high(int x, int z) {
        double wild = Mth.clamp((Math.abs(x) - 15) / 9.0, 0, 1), way = CLEFT + wild * (9 * swell(x / 13F + 40, 5, 3) - 4.5), wide = HALF + 0.5 + wild * 2.5 * swell(x / 5F + 40, 9, 7), in = Math.abs(z - way) - wide;
        if (in < 0) return in < -2 ? FLOOR : FLOOR + 3 + (int) (4 * swell(x / 3F + 20, z / 3F + 20, 13));
        double y = wild * 2.6 * swell(x / 11F + 60, z / 11F + 60, 23) + Math.max(0, -x - 146) * 0.9;
        for (double[] m : MESAS) {
            double d = Math.hypot(x - m[0], z - m[1]) + 7 * swell(x / 6F + 80, z / 6F + 80, 31) - 3.5;
            if (d < m[2]) y = Math.max(y, m[3] - (d > m[2] * 0.72 ? m[3] * 0.24 : 0) + 1.5 * swell(x / 4F, z / 4F, 37));
            else if (d < m[2] + 9) y = Math.max(y, m[3] * 0.36 * (1 - (d - m[2]) / 9));
        }
        return (int) y;
    }

    static Build[] build(Vec3 sun) {
        Build.Plan land = new Build.Plan().sun(sun).lift(0.16F).slice(1024), grows = new Build.Plan().sun(sun).lift(0.2F).slice(1024);
        BlockState straw = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
        int wide = EAST - WEST + 3, deep = FRONT - BACK + 3;
        int[] all = new int[wide * deep];
        for (int i = 0; i < all.length; i++) all[i] = high(i % wide + WEST - 1, i / wide + BACK - 1);
        for (int x = WEST; x <= EAST; x++) for (int z = BACK; z <= FRONT; z++) {
            int i = (z - BACK + 1) * wide + x - WEST + 1, y = all[i], low = Math.min(Math.min(all[i - 1], all[i + 1]), Math.min(all[i - wide], all[i + wide]));
            float n = Ease.noise(x * 57 + z, 9), patch = swell(x / 6F + 90, z / 9F + 90, 43) * 0.75F + 0.25F * n;
            for (int k = y - 2; k >= low; k--) land.set(x, k, z, of(LAYERS[Math.floorMod(k + (int) (3 * swell(x / 21F + 5, z / 21F + 5, 5)), LAYERS.length)]));
            boolean flat = y - low < 2;
            land.set(x, y - 1, z, of(y < 0 ? Blocks.TERRACOTTA : y > 8 ? n < 0.5F ? Blocks.ORANGE_TERRACOTTA : Blocks.TERRACOTTA : patch < 0.36F ? Blocks.COARSE_DIRT : patch < 0.52F ? Blocks.PACKED_MUD : patch < 0.66F ? Blocks.SAND : Blocks.SMOOTH_SANDSTONE));
            float thick = 0.05F + 0.2F * Math.max(0, swell(x / 8F + 30, z / 8F + 30, 51) - 0.45F) * 2;
            // The last rider stops where nothing hides him, and the camera has a lane of its own.
            if (flat && y >= 0 && y < 6 && (x < -1 || x > 2) && (Math.abs(x) > 7 || z > CLEFT - 7 || z < CLEFT - 24) && n < (Math.abs(x) < 3 ? 0.03F : thick)) grows.set(x, y, z, n < 0.02F ? of(Blocks.DEAD_BUSH) : straw);
        }
        aqueduct(land);
        // Boulders, and big ones that have fallen into the ravine.
        for (int i = 0; i < 46; i++) {
            float a = Ease.noise(i, 71), b = Ease.noise(i, 72), c = Ease.noise(i, 73);
            int x = (int) (-16 - 90 * a * a), z = i < 10 ? CLEFT - 1 + i % 3 : (int) (36 - 190 * b), y = high(x, z), r = 1 + (int) (2 * c);
            if (y > 6) continue;
            for (int dx = -r; dx <= r; dx++) for (int dy = -1; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) if (dx * dx + dy * dy + dz * dz <= r * r + 0.8F) land.set(x + dx, y + dy, z + dz, of(Ease.noise(x + dx, dy * 9 + z + dz) < 0.5F ? Blocks.TERRACOTTA : Blocks.BROWN_TERRACOTTA));
        }
        land.each((p, s) -> { if (grows.get(p.getX(), p.getY(), p.getZ()) != null) grows.set(p.getX(), p.getY(), p.getZ(), of(Blocks.AIR)); });
        return new Build[] {land.done(), grows.beside(land).done()};
    }

    /** Two rows of arches on tall pillars, partly fallen. */
    private static void aqueduct(Build.Plan p) {
        int x0 = -32, far = 12;
        for (int n = 0; n < 16; n++) {
            int z0 = 46 - n * far;
            float age = Ease.noise(n, 91);
            // The one over the ravine has gone.
            boolean gone = Math.abs(z0 - CLEFT) < 9 || age < 0.12F, broken = age < 0.34F;
            int foot = Math.min(high(x0, z0), 3) - 1, top = gone ? foot + 4 + (int) (30 * age) : broken ? 13 : 20;
            for (int x = x0 - 1; x <= x0 + 1; x++) for (int z = z0 - 1; z <= z0 + 1; z++) for (int y = foot; y < top - (int) (3 * Ease.noise(x * 7 + z, n) * (gone || broken ? 1 : 0)); y++) p.set(x, y, z, brick(x, y, z));
            boolean next = Math.abs(z0 - far - CLEFT) >= 9 && Ease.noise(n + 1, 91) >= 0.34F;
            if (gone || broken || !next) continue;
            for (int i = 0; i < far; i++) for (int x = x0 - 1; x <= x0 + 1; x++) for (int y = 13; y < 23; y++) {
                double from = 13.4 + Math.sqrt(Math.max(0, 5.4 * 5.4 - (i - 6) * (i - 6)));
                if (y < from || y == 22 && x == x0) continue;
                p.set(x, y, z0 - i, brick(x, y, z0 - i));
            }
        }
    }

    private static BlockState brick(int x, int y, int z) { float m = Ease.noise(x * 31 + y, z + 5); return of(m < 0.2F ? Blocks.CHISELED_SANDSTONE : m < 0.5F ? Blocks.SANDSTONE : Blocks.CUT_SANDSTONE); }
}
