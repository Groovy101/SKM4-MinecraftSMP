package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A crag with a trail that climbs out of the evening sun up to a lookout. It grows out of whatever land there is, made of what that land is made of, so there is one on every map.
 * Places on it: x along the trail to the lookout (east in the world), z to the right of those who walk there (south), 0 0 is on the flat top.
 */
public final class Ridge {
    /** The trail begins at LOW, is level from CREST on and ends at the TIP. */
    private static final int LOW = -46, TIP = 6, WIDE = 24;
    public static final int CREST = -8;

    /** The corner of the block 0 0 0; the top is at its height. */
    private final Vec3 origin;
    private CompletableFuture<Build> coming;

    public Ridge(Stage stage) {
        origin = site(stage);
        float[][] ground = new float[TIP + WIDE - LOW + 1][WIDE * 2 + 1];
        for (int i = 0; i < ground.length; i++) for (int j = 0; j <= WIDE * 2; j++) ground[i][j] = (float) (stage.ground(origin.x + LOW + i, origin.z + j - WIDE) - origin.y);
        BlockState on = Blocks.GRASS_BLOCK.defaultBlockState();
        for (Stage.Spot s : new Stage.Spot[] {stage.plaza, stage.spots.getFirst()}) {
            BlockState b = stage.level.getBlockState(net.minecraft.core.BlockPos.containing(s.at().x, stage.ground(s.at().x, s.at().z) - 0.5, s.at().z));
            if (b.is(BlockTags.SAND) || b.is(BlockTags.SNOW) || b.is(BlockTags.ICE)) on = b;
        }
        BlockState land = on;
        coming = CompletableFuture.supplyAsync(() -> build(ground, land), Util.backgroundExecutor());
    }

    /** How high the trail is here. */
    public static double high(double x) { return Math.min(0, (x - CREST) * 0.35); }
    /** Its middle: it winds a little on the way up. */
    public static double bend(double x) { return x > CREST ? 0 : -1.7 * Math.sin((x - CREST) / 8.5); }

    public Vec3 at(double x, double y, double z) { return origin.add(x + 0.5, y, z + 0.5); }
    /** Feet on the ground. */
    public Vec3 on(double x, double z) { return at(x, high(x) - 0.05, z); }

    // ---- where ----

    /** Over the trees, but not much, and with an open view to where the sun goes down. */
    private static Vec3 site(Stage s) {
        record Site(double x, double z, float y, double cost) {}
        List<Site> all = new ArrayList<>();
        int far = (int) Math.min(s.reach * 0.6F, 54);
        for (int dx = -far; dx <= far; dx += 6) for (int dz = -far; dz <= far; dz += 6) {
            double x = Math.floor(s.heart.x) + dx, z = Math.floor(s.heart.z) + dz;
            float need = -1000, sum = 0;
            for (int i = -44; i <= 14; i += 3) for (int j = -8; j <= 10; j += 3) {
                if (i < CREST - 2 && Math.abs(j) > 4) continue;
                need = Math.max(need, s.top(x + i, z + j) - (float) high(i));
                if (i > CREST) sum += s.ground(x + i, z + j) / 56;
            }
            all.add(new Site(x, z, need + 1, (need - sum) * 0.3 + Math.sqrt(dx * dx + dz * dz) * 0.04 + Math.abs(need - s.heart.y) * 0.05));
        }
        all.sort(Comparator.comparingDouble(Site::cost));
        Site best = all.getFirst();
        double least = Double.MAX_VALUE;
        for (Site o : all.subList(0, Math.min(70, all.size()))) for (int up = 0; up <= 16; up += 4) {
            double hills = 0, cost = o.cost + up * 0.3;
            if (cost >= least) break;
            // A little north and south of west. In the east, where they look, it should be open too.
            for (int b = 165; b <= 215; b += 10) hills = Math.max(hills, skyline(s, new Vec3(o.x + 4, o.y + up + 1, o.z), b));
            cost += Math.max(0, hills - 5) * 1.3;
            if (cost < least) { least = cost; best = new Site(o.x, o.z, o.y + up, cost); }
        }
        return new Vec3(best.x, Math.ceil(best.y), best.z);
    }

    /** How high the land stands against the sky, in degrees. bearing: 0 is east, 90 south. */
    private static double skyline(Stage s, Vec3 eye, float bearing) {
        double c = Math.cos(bearing * Mth.DEG_TO_RAD), q = Math.sin(bearing * Mth.DEG_TO_RAD), most = -1;
        for (double d = 8; d < 200; d += 4) {
            double x = eye.x + c * d, z = eye.z + q * d;
            if (Math.hypot(x - s.heart.x, z - s.heart.z) > s.land) break;
            most = Math.max(most, (s.top(x, z) - eye.y) / d);
        }
        return Math.toDegrees(Math.atan(most));
    }

    // ---- what of ----

    /** How far this place is outside of the level top. */
    private static double outside(int x, int z) {
        double wide = 5.4, side = z - bend(x);
        if (x > 0) wide -= 0.21 * Math.pow(x, 1.6);
        if (x < CREST) wide -= 2.7 * Ease.smooth((CREST - x) / 5F);
        // Room for the tree.
        if (side < 0) wide += 4.6 * Math.exp(-(x + 4) * (x + 4) / 16.0);
        double out = Math.abs(side) - wide + 1.1 * Ease.noise(x / 2 + 70, z / 2 + 70) - 0.5;
        return x > TIP ? Math.max(out, x - TIP) : out;
    }

    private static Build build(float[][] ground, BlockState land) {
        boolean sand = land.is(BlockTags.SAND), red = land.is(Blocks.RED_SAND), snow = !sand && !land.is(Blocks.GRASS_BLOCK);
        Block top = red ? Blocks.RED_SAND : sand ? Blocks.SAND : snow ? Blocks.SNOW_BLOCK : Blocks.GRASS_BLOCK, under = red ? Blocks.RED_SANDSTONE : sand ? Blocks.SANDSTONE : snow ? Blocks.STONE : Blocks.DIRT;
        Block[] rock = red ? new Block[] {Blocks.RED_SANDSTONE, Blocks.TERRACOTTA, Blocks.ORANGE_TERRACOTTA} : sand ? new Block[] {Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.CUT_SANDSTONE} : new Block[] {Blocks.STONE, Blocks.ANDESITE, Blocks.COBBLESTONE};
        Block slab = red ? Blocks.RED_SANDSTONE_SLAB : sand ? Blocks.SANDSTONE_SLAB : Blocks.COBBLESTONE_SLAB, step = red ? Blocks.CUT_RED_SANDSTONE : sand ? Blocks.CUT_SANDSTONE : Blocks.COBBLESTONE;
        var p = new Build.Plan().sun(new Vec3(-0.93, 0.36, 0)).lift(0.12F);
        int[][] high = new int[ground.length][WIDE * 2 + 1];
        for (int i = 0; i < ground.length; i++) for (int j = 0; j <= WIDE * 2; j++) {
            int x = LOW + i, z = j - WIDE;
            double out = outside(x, z), h = Math.floor(high(x));
            // Steep, with a ledge now and then.
            if (out > 0) h -= 1 + Math.floor(out * 2.3 + 2.4 * Ease.noise(x / 3, z / 3 + 40) * Math.min(1, out));
            high[i][j] = h < ground[i][j] - 1 || out > WIDE - 6 ? Integer.MIN_VALUE : (int) h;
        }
        for (int i = 0; i < ground.length; i++) for (int j = 0; j <= WIDE * 2; j++) {
            int y = high[i][j], x = LOW + i, z = j - WIDE, foot = Math.round(ground[i][j]) - 2, low = y;
            if (y == Integer.MIN_VALUE) continue;
            // Only the skin: nobody looks inside.
            for (int d = 0; d < 4; d++) {
                int a = i + (d == 0 ? 1 : d == 1 ? -1 : 0), b = j + (d == 2 ? 1 : d == 3 ? -1 : 0);
                low = Math.min(low, a < 0 || b < 0 || a >= ground.length || b > WIDE * 2 || high[a][b] == Integer.MIN_VALUE ? foot : high[a][b]);
            }
            double out = outside(x, z), side = Math.abs(z - bend(x));
            boolean trail = side < 1.45 && x <= TIP - 2 && Ease.noise(x * 13 + 3, z * 7 + 1) > (x - TIP + 7) / 5F + 0.12F * side;
            for (int k = y - 1; k >= Math.max(low - 1, foot); k--) {
                float n = Ease.noise(x * 57 + z, k + 9);
                boolean first = k == y - 1;
                Block b = first ? (out < 0.8 || n > 0.72F ? top : rock[(int) (n * 4) % 3]) : k > y - 2 - 2 * n && out < 2 ? under : rock[Math.floorMod(k, 7) < 2 ? 1 : n > 0.8F ? 2 : 0];
                if (first && trail) b = x < CREST ? step : sand || snow ? (n < 0.6F ? step : top) : Blocks.DIRT_PATH;
                p.set(x, k, z, of(b));
            }
            // Every second step of the trail is half a block.
            if (trail && x < CREST && high(x) - Math.floor(high(x)) >= 0.5) p.set(x, y, z, slab(slab, false));
            if (out > -0.4 || trail || side < 2.6 && x > -5 || x > 1) continue;
            float n = Ease.noise(x * 91 + 5, z);
            if (!sand && !snow && n < 0.42F) p.set(x, y, z, of(n < 0.3F ? Blocks.SHORT_GRASS : n < 0.34F ? Blocks.OXEYE_DAISY : n < 0.38F ? Blocks.ALLIUM : Blocks.DANDELION));
        }
        tree(p, -4, 0, -6, 5, 4, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LOG, 31);
        // Its boughs would show their cut ends.
        for (int x = -8; x <= 0; x++) for (int z = -10; z <= -2; z++) for (int y = 3; y < 9; y++) if ((x != -4 || z != -6) && p.get(x, y, z) != null && p.get(x, y, z).is(Blocks.CHERRY_LOG)) p.set(x, y, z, leaves(Blocks.CHERRY_LEAVES));
        int[][] lamps = {{-9, 4}, {-11, 2}, {-19, -2}, {-28, 2}};
        for (int[] l : lamps) {
            int z = l[1] + (int) Math.round(bend(l[0])), y = (int) Math.floor(high(l[0]));
            p.set(l[0], y, z, of(Blocks.DARK_OAK_FENCE)).set(l[0], y + 1, z, of(Blocks.DARK_OAK_FENCE)).set(l[0], y + 2, z, of(Blocks.LANTERN));
        }
        // Stones that others have piled up here before.
        p.set(-7, 0, 4, of(rock[1])).set(-6, 0, 4, slab(slab, false)).set(-7, 0, -4, of(rock[1]));
        return p.done();
    }

    public void warm() { coming.join().warm(3); }
    public void draw(WorldDraw w) { coming.join().draw(w, origin, 0, 1, 1, 0, (p, i, n, k) -> Vec3.ZERO); }
    public void close() { coming.join().close(); }
}
