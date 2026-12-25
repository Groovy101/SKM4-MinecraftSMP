package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.*;

import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The plan of an old battlefield: level ground in the middle, a fallen castle in the north, a watchtower on a rock in the west, broken walls in the east, and mountains all
 * around. One looks at it from the south; only little is there behind the camera.
 */
public final class Moor {
    private static final int WIDE = 134, BACK = -160, FRONT = 78;
    /** x, z, height, radius. */
    private static final double[][] PEAKS = {{-104, -118, 66, 62}, {-40, -146, 58, 54}, {34, -140, 80, 64}, {96, -112, 62, 58}, {-126, -44, 58, 52}, {-128, 24, 46, 46}, {128, -36, 58, 54}, {126, 38, 66, 56}, {92, 78, 40, 40}, {-92, 78, 34, 40}};
    /** The rock of the watchtower: x, z, radius, height. */
    private static final double[] CRAG = {-64, -26, 17, 17};
    /** Where the wall of the castle stands, and the height of its hill. */
    public static final int WALL = -50, HILL = 4;
    /** x, z, radius, height, how much of the top has fallen and to which side. */
    private static final double[][] TOWERS = {{-56, WALL, 6.5, 25, 0.9}, {-27, WALL, 5.5, 20, 0.2}, {-5, WALL, 5.5, 30, -0.3}, {30, WALL - 2, 7.5, 19, -1.7}, {-64, -26, 5.5, 24, 1.1}, {58, 36, 5.5, 23, 1.4}, {47, -14, 4.5, 11, -1.2}};

    private Moor() {}

    public static int high(int x, int z) {
        double r = Math.hypot(x, z * 1.05), wild = Mth.clamp((r - 23) / 22, 0, 1), y = wild * (5.5 * swell(x / 14F + 60, z / 14F + 60, 5) - 1.2);
        // The castle has a hill of its own.
        double castle = Math.max(Math.max(Math.abs(x + 12) - 48, 0), Math.max(Math.abs(z + 66) - 20, 0));
        if (castle < 12) y = Mth.lerp(Ease.smooth((float) (castle / 12)), HILL, Math.max(0, y));
        double rock = Math.hypot(x - CRAG[0], z - CRAG[1]) + 5 * swell(x / 4F + 30, z / 4F + 30, 9) - 2.5;
        if (rock < CRAG[2]) y = Math.max(y, rock < 8 ? CRAG[3] : CRAG[3] * (1 - Math.pow((rock - 8) / (CRAG[2] - 8), 1.7)));
        double ridge = 1 - Math.abs(2 * swell(x / 15F + 20, z / 15F + 20, 33) - 1), rough = swell(x / 5F + 60, z / 5F + 60, 47), up = Math.max(0, r - 84) * 0.45;
        for (double[] p : PEAKS) {
            double d = Math.hypot(x - p[0], z - p[1]) / p[3];
            if (d < 1) up = Math.max(up, p[2] * (1 - d) * (0.6 + 0.3 * d + 0.4 * Math.pow(1 - d, 2)) + (15 * ridge + 6 * rough) * Math.min(1, 3 * (1 - d)) * Math.min(1, 0.25 + 1.6 * d));
        }
        return (int) Math.max(Math.max(0, y), up < 12 ? up : 2 * (int) (up / 2) + (rough > 0.55 ? 1 : 0));
    }

    static Build[] build() {
        // No sun of its own: it gets dark here when the day does.
        Build.Plan land = new Build.Plan().slice(1024), grows = new Build.Plan().slice(1024);
        int wide = 2 * WIDE + 3, deep = FRONT - BACK + 3;
        int[] all = new int[wide * deep];
        for (int i = 0; i < all.length; i++) all[i] = high(i % wide - WIDE - 1, i / wide + BACK - 1);
        for (int x = -WIDE; x <= WIDE; x++) for (int z = BACK; z <= FRONT; z++) {
            int i = (z - BACK + 1) * wide + x + WIDE + 1, y = all[i], low = Math.min(Math.min(all[i - 1], all[i + 1]), Math.min(all[i - wide], all[i + wide])), steep = y - low;
            float n = Ease.noise(x * 57 + z, 9), burnt = swell(x / 5F + 90, z / 5F + 90, 43) * 0.8F + 0.2F * n, patch = swell(x / 8F + 40, z / 8F + 40, 51) * 0.7F + 0.3F * n;
            for (int k = y - 2; k >= low; k--) { float m = Ease.noise(x * 57 + z, k + 30); land.set(x, k, z, of(k > y - 3 && y < 16 ? Blocks.COARSE_DIRT : m < 0.2F ? Blocks.TUFF : m < 0.36F ? Blocks.ANDESITE : m > 0.86F ? Blocks.COBBLESTONE : Blocks.STONE)); }
            land.set(x, y - 1, z, of(y > 40 + 12 * n && steep < 4 ? Blocks.SNOW_BLOCK : steep > 2 || y > 22 + 14 * n ? n < 0.4F ? Blocks.ANDESITE : n < 0.6F ? Blocks.TUFF : Blocks.STONE
                    : burnt < 0.24F ? n < 0.5F ? Blocks.COARSE_DIRT : Blocks.GRAVEL : patch < 0.36F ? Blocks.PODZOL : patch > 0.66F ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK));
            // No grass before the lens and between the feet.
            if (y < 20 && steep < 2 && Math.hypot(x, z) > 15 && patch >= 0.36F && patch <= 0.66F && n < 0.3F) grows.set(x, y, z, of(n < 0.25F ? Blocks.SHORT_GRASS : n < 0.27F ? Blocks.FERN : n < 0.285F ? Blocks.POPPY : Blocks.DEAD_BUSH));
        }
        for (int x = -WIDE + 5; x < WIDE - 4; x += 6) for (int z = BACK + 5; z < FRONT - 4; z += 6) {
            float n = Ease.noise(x + 300, z);
            int a = x + (int) (n * 40) % 5, b = z + (int) (n * 170) % 5, y = high(a, b);
            double r = Math.hypot(a, b);
            if (r < 44 || n > 0.12F + 0.5F * Mth.clamp((r - 60) / 40, 0, 1) || y > 34 || Math.abs(high(a + 1, b) - y) > 2 || Math.abs(a + 12) < 56 && b < -40 && b > -92 || land.get(a, y - 1, b) == null) continue;
            if (r < 66 && n < 0.07F) dead(land, a, y, b, n); else Valley.fir(land, a, y, b, 8 + (int) (n * 90) % 6);
        }
        for (double[] t : TOWERS) tower(land, t);
        walls(land);
        keep(land);
        // What has fallen, half in the ground.
        for (int i = 0; i < 70; i++) {
            float a = Ease.noise(i, 71), b = Ease.noise(i, 72), c = Ease.noise(i, 73);
            int x = i < 44 ? (int) (-60 + 96 * a) : (int) (30 + 30 * a), z = i < 44 ? (int) (WALL + 5 + 17 * b * b) : (int) (-26 + 72 * b), y = high(x, z), r = c > 0.75F ? 2 : 1;
            for (int dx = -r; dx <= r; dx++) for (int dy = -1; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) if (dx * dx + dy * dy + dz * dz <= r * r + 0.4F && Ease.noise(x + dx * 3 + dy, z + dz * 5) > 0.15F) land.set(x + dx, y + dy, z + dz, brick(x + dx, y + dy, z + dz));
        }
        // Pillars of something that is long gone.
        int[][] pillars = {{-32, -15, 9}, {-38, -4, 6}, {-31, 9, 4}, {-45, 12, 8}, {33, 12, 7}, {38, 24, 10}, {29, 27, 4}, {-20, -30, 6}, {14, -31, 8}, {22, -27, 3}};
        for (int[] c : pillars) for (int y = -1; y <= c[2]; y++) for (int dx = 0; dx < 2; dx++) for (int dz = 0; dz < 2; dz++) if (y < c[2] - 2 * Ease.noise(dx + c[0], dz)) land.set(c[0] + dx, high(c[0], c[1]) + y, c[1] + dz, brick(c[0] + dx, y, c[1] + dz));
        land.each((p, s) -> { if (grows.get(p.getX(), p.getY(), p.getZ()) != null) grows.set(p.getX(), p.getY(), p.getZ(), of(Blocks.AIR)); });
        return new Build[] {land.done(), grows.beside(land).done()};
    }

    private static BlockState brick(int x, int y, int z) {
        float m = Ease.noise(x * 31 + y * 7, z + 5);
        return of(m < 0.16F ? Blocks.CRACKED_STONE_BRICKS : m < 0.3F ? Blocks.MOSSY_STONE_BRICKS : m < 0.4F ? Blocks.COBBLESTONE : m < 0.46F ? Blocks.MOSSY_COBBLESTONE : m > 0.9F ? Blocks.ANDESITE : Blocks.STONE_BRICKS);
    }

    /** Only a trunk and a few boughs are left. */
    private static void dead(Build.Plan p, int x, int y, int z, float n) {
        int tall = 5 + (int) (n * 700) % 4;
        for (int i = 0; i < tall; i++) p.set(x, y + i, z, of(Blocks.STRIPPED_DARK_OAK_WOOD));
        for (int i = 0; i < 3; i++) { int side = i % 2 == 0 ? 1 : -1, at = y + tall - 1 - i; p.set(x + (i < 2 ? side : 0), at, z + (i < 2 ? 0 : 1), of(Blocks.STRIPPED_DARK_OAK_WOOD)); if (i < 2) p.set(x + 2 * side, at + 1, z, of(Blocks.STRIPPED_DARK_OAK_WOOD)); }
    }

    private static void tower(Build.Plan p, double[] t) {
        int r = (int) Math.ceil(t[2]) + 1, foot = high((int) t[0], (int) t[1]) - 3;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            double d = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
            int x = (int) t[0] + dx, z = (int) t[1] + dz, top = foot + 3 + (int) (t[3] - t[4] * (dx + r) * 1.2 - 2.5 * Ease.noise(x, z));
            for (int y = foot; y < top; y++) {
                boolean crown = y > foot + t[3] - 2, whole = d <= t[2] + (crown || y < foot + 5 ? 0.8 : 0), hollow = d < t[2] - 1.6;
                if (!whole || hollow && y > foot + 3 && (y - foot) % 8 != 0) continue;
                // Slits, and battlements where they still are.
                if (!hollow && Math.floorMod(y - foot, 8) >= 5 && Math.floorMod(y - foot, 8) <= 6 && Math.abs(Math.floorMod((int) Math.round(a / Math.PI * 12), 6)) == 0 && y > foot + 5) continue;
                if (y >= foot + t[3] + 1 && Math.floorMod((int) Math.round(a / Math.PI * 9), 2) == 0) continue;
                p.set(x, y, z, brick(x, y, z));
            }
        }
    }

    /** The wall with its gate, breached in two places; and pieces of another one in the east. */
    private static void walls(Build.Plan p) {
        for (int x = -56; x <= 30; x++) {
            double gone = 11 * Math.exp(-(x - 16) * (x - 16) / 40.0) + 8 * Math.exp(-(x + 43) * (x + 43) / 14.0);
            for (int z = WALL - 1; z <= WALL + 1; z++) {
                int top = HILL + (int) (12 - gone - 2 * Ease.noise(x, z + 9));
                for (int y = HILL - 5; y < top; y++) {
                    double g = Math.abs(x + 16);
                    if (g < 4 && y < HILL + 5 || Math.hypot(g, y - HILL - 5) < 4) continue;
                    boolean arch = Math.hypot(g, Math.max(0, y - HILL - 5)) < 5.3 && y < HILL + 11;
                    if (y == HILL + 11 && (z != WALL + 1 || Math.floorMod(x, 4) > 1)) continue;
                    p.set(x, y, z, arch ? of(Ease.noise(x, y) < 0.3F ? Blocks.CRACKED_DEEPSLATE_BRICKS : Blocks.DEEPSLATE_BRICKS) : brick(x, y, z));
                }
            }
        }
        for (int z = 2; z <= 36; z++) for (int x = 56; x <= 58; x++) {
            int foot = high(x, z), top = foot + (int) (10 - 9 * Math.exp(-(z - 17) * (z - 17) / 22.0) - 3 * Ease.noise(z, x));
            for (int y = foot - 3; y < top; y++) p.set(x, y, z, brick(x, y, z));
        }
    }

    /** The great house in the middle. Its corner has come down, one sees the floors. */
    private static void keep(Build.Plan p) {
        int x0 = -25, x1 = -1, z0 = -88, z1 = -70, high = 44;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
            boolean wall = x < x0 + 2 || x > x1 - 2 || z < z0 + 2 || z > z1 - 2, corner = (x < x0 + 4 || x > x1 - 4) && (z < z0 + 4 || z > z1 - 4);
            double fallen = Math.max(0, (x - x0) * 1.5 + (z - z0) * 0.7 - 21) + 3 * Ease.noise(x / 2 + 80, z / 2 + 80);
            int top = HILL + (int) (high + (corner ? 5 : 0) - fallen);
            for (int y = HILL - 5; y < top; y++) {
                int in = y - HILL;
                if (!wall && in % 9 != 0) continue;
                boolean window = z == z1 || z == z1 - 1 || x == x1 || x == x1 - 1;
                int along = z >= z1 - 1 ? x - x0 : z - z0;
                if (window && !corner && in % 9 >= 3 && in % 9 <= 6 && along % 6 >= 2 && along % 6 <= 3) continue;
                if (in > high && (x + z) % 3 == 0) continue;
                p.set(x, y, z, in % 9 == 0 && wall ? of(Blocks.DEEPSLATE_BRICKS) : brick(x, y, z));
            }
        }
    }
}
