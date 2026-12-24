package dev.skm4.intro.client;

import static dev.skm4.intro.client.Isle.of;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The letters of the logo: thick gold in front, a dark red edge around and behind it. Each one stands on y 0 and begins at x 0, its front looks to +z. */
public final class Letters {
    private static final String[] S = {".########", "#########", "#########", "###......", "########.", "#########", ".########", "......###", "......###", "#########", "#########", "########."};
    private static final String[] K = {"###...###", "###..####", "###.####.", "#######..", "######...", "#####....", "######...", "#######..", "###.####.", "###..####", "###...###", "###...###"};
    private static final String[] M = {"###.....###", "####...####", "#####.#####", "###########", "###########", "###.###.###", "###..#..###", "###.....###", "###.....###", "###.....###", "###.....###", "###.....###"};
    private static final String[] FOUR = {"....#####", "...######", "..#######", ".####.###", "####..###", "###...###", "#########", "#########", "#########", "......###", "......###", "......###"};
    private static final String[][] ALL = {S, K, M, FOUR};

    /** Rows, and the edge below and above them. */
    public static final int HIGH = 14;

    private Letters() {}

    /** Without the edge. */
    public static int width(int letter) { return ALL[letter][0].length(); }

    public static Build build(int letter, Vec3 sun) {
        String[] g = ALL[letter];
        int w = width(letter), h = g.length;
        BlockState edge = of(Blocks.RED_NETHER_BRICKS), dark = of(Blocks.NETHER_BRICKS), light = of(Blocks.OCHRE_FROGLIGHT);
        var p = new Build.Plan().sun(sun);
        for (int x = -1; x <= w; x++) for (int y = -1; y <= h; y++) {
            boolean near = false;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) near |= on(g, x + a, y + b);
            if (!near) continue;
            p.box(x, y + 1, -2, x, y + 1, 1, edge).set(x, y + 1, -3, dark);
            if (!on(g, x, y)) continue;
            // Lighter at the top, like metal under an open sky, with a gleam running across.
            int gleam = Math.floorMod(x + y + letter * 3, 9);
            boolean up = !on(g, x, y + 1);
            BlockState gold = y >= h / 2 ? of(Blocks.GOLD_BLOCK) : y >= 2 ? of(Blocks.RAW_GOLD_BLOCK) : of(Blocks.HONEYCOMB_BLOCK);
            if (gleam == 0 && y > 2) gold = of(Blocks.YELLOW_CONCRETE);
            p.set(x, y + 1, 2, up ? light : gold);
        }
        return p.order(q -> q.getY() + Ease.noise(q.getX() * 7 + q.getZ(), q.getY()) * 3).done().haze(Heaven.NEAR, Heaven.FAR);
    }

    /** Whether there is gold at this place of the letter. Its front is the plane z 3, and y starts one higher than the rows. */
    public static boolean gold(int letter, int x, int y) { return on(ALL[letter], x, y); }

    private static boolean on(String[] g, int x, int y) { return y >= 0 && y < g.length && x >= 0 && x < g[0].length() && g[g.length - 1 - y].charAt(x) == '#'; }
}
