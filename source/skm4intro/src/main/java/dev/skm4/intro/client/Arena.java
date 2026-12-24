package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.*;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A round arena with rows of seats, arches, long banners and four towers of lights. The gate is on the side of -x. */
public final class Arena {
    static final int FIELD = 9, WALL = 16;

    private Arena() {}

    public static Build.Plan plan(int cx, int y, int cz) {
        var p = new Build.Plan();
        BlockState cream = of(Blocks.SMOOTH_SANDSTONE), maroon = of(Blocks.MANGROVE_PLANKS), deep = of(Blocks.RED_NETHER_BRICKS), gold = of(Blocks.GOLD_BLOCK), red = of(Blocks.RED_CONCRETE), yellow = of(Blocks.YELLOW_CONCRETE);
        for (int x = -WALL - 1; x <= WALL + 1; x++) for (int z = -WALL - 1; z <= WALL + 1; z++) {
            double r = Math.sqrt(x * x + z * z), a = Math.toDegrees(Math.atan2(z, x));
            if (r > WALL + 0.5) continue;
            boolean gate = x < 0 && Math.abs(z) <= 2;
            int tooth = (int) Math.floor((a + 360) / 15);
            if (r <= FIELD + 0.5) {
                p.set(cx + x, y - 1, cz + z, r < 2.6 ? gold : r < 3.6 ? deep : r > FIELD - 0.6 ? of(Blocks.WHITE_CONCRETE) : of(Blocks.SMOOTH_RED_SANDSTONE));
            } else if (gate) {
                p.set(cx + x, y - 1, cz + z, of(Blocks.SMOOTH_STONE));
                if (r > WALL - 0.8) p.box(cx + x, y + 6, cz + z, cx + x, y + 9, cz + z, z == 0 ? gold : maroon);
            } else if (r <= WALL - 0.8) {
                int high = (int) (r - FIELD);
                BlockState seat = tooth % 2 == 0 ? cream : tooth % 4 == 1 ? of(Blocks.CYAN_CONCRETE) : maroon;
                p.box(cx + x, y - 1, cz + z, cx + x, y + high - 1, cz + z, high == 0 ? cream : seat);
                if (high == 0) p.set(cx + x, y, cz + z, of(Blocks.WARPED_FENCE));
            } else {
                double in = (a + 360) % 15;
                boolean pillar = in < 5;
                p.box(cx + x, y - 1, cz + z, cx + x, y + 10, cz + z, cream);
                if (!pillar) p.box(cx + x, y + 1, cz + z, cx + x, y + 3, cz + z, of(Blocks.AIR));
                p.set(cx + x, y + 5, cz + z, maroon).set(cx + x, y + 10, cz + z, maroon);
                if (pillar) p.set(cx + x, y + 11, cz + z, tooth % 2 == 0 ? of(Blocks.OCHRE_FROGLIGHT) : maroon);
            }
        }
        // Banners inside and outside, all around.
        for (int i = 0; i < 12; i++) {
            double a = Math.toRadians(i * 30 + 10);
            for (double r : new double[] {WALL + 1.3, WALL - 1.4}) {
                int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
                if (x < 0 && Math.abs(z) <= 3) continue;
                for (int h = 0; h < 5; h++) if (p.get(cx + x, y + 9 - h, cz + z) == null) p.set(cx + x, y + 9 - h, cz + z, h == 1 ? gold : i % 2 == 0 ? red : yellow);
            }
        }
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {
            int x = cx + sx * 13, z = cz + sz * 13;
            p.box(x, y - 1, z, x, y + 17, z, deep).set(x - sx, y - 1, z, deep).set(x, y - 1, z - sz, deep);
            p.box(x - 1, y + 18, z - 1, x + 1, y + 18, z + 1, maroon);
            for (int dx = -1; dx <= 1; dx++) for (int h = 19; h <= 21; h++) p.set(x + dx, y + h, z + dx * -sx * sz, of(Blocks.SEA_LANTERN));
            p.set(x, y + 22, z, gold);
        }
        return p;
    }

    /** From the middle of the arena, the four tops of the light towers. */
    static final int LAMPS = 13, LAMPS_Y = 20;
}
