package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.*;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The small island under the letters of the title: lawn, a round of paving, blossoming trees at both ends. */
public final class Dais {
    private Dais() {}

    public static Build build(Vec3 sun) {
        var p = new Build.Plan().sun(sun);
        land(p, 0, 0, 10, 36, 28, 13, 21);
        for (int x = -20; x <= 20; x++) for (int z = -3; z <= 3; z++) p.set(x, -1, z, x == -20 || x == 20 || z == -3 || z == 3 ? of(Blocks.RED_TERRACOTTA) : of(Blocks.SMOOTH_SANDSTONE));
        tree(p, -24, 0, -3, 5, 4, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LOG, 31);
        tree(p, 24, 0, -2, 6, 4, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LOG, 37);
        meadow(p, p, -36, 5, 36, 13, 0, 0.12F, 9);
        meadow(p, p, -36, 14, -9, 38, 0, 0.3F, 5);
        meadow(p, p, 9, 14, 36, 38, 0, 0.3F, 6);
        meadow(p, p, -8, 14, 8, 20, 0, 0.12F, 7);
        meadow(p, p, -8, 28, 8, 38, 0, 0.12F, 7);
        meadow(p, p, -36, -18, 36, -4, 0, 0.3F, 12);
        tree(p, -29, 0, 12, 5, 4, Blocks.OAK_LEAVES, Blocks.OAK_LOG, 41);
        return p.done().haze(Heaven.NEAR, Heaven.FAR);
    }
}
