package dev.skm4.intro.client;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Land that no map has: a gorge, a battlefield, a valley full of fields, a dry plain. All of them lie above every hill around the spawn, with hills of their own around them,
 * so that one never sees where they end. Places on them: x is east, z is south, feet stand at 0.
 */
public final class Vale {
    /** A growing plant needs this part of the whole time. */
    private static final float SHARE = 0.06F;
    /** Comes up slowly, like in a film that runs too fast. */
    private static final Build.Flight GROW = new Build.Flight() {
        @Override public Vec3 offset(BlockPos p, int i, int n, float k) { return new Vec3(0, (size(p, i, k) - 1) * 0.5, 0); }
        @Override public float share() { return SHARE; }
        @Override public float turn(BlockPos p, int i, float k) { return 0; }
        @Override public float size(BlockPos p, int i, float k) { return Ease.smooth(k); }
    };
    private static final Build.Flight STANDS = (p, i, n, k) -> Vec3.ZERO;

    /** The corner of the block 0 0 0. */
    private final Vec3 origin;
    private static CompletableFuture<?> before = CompletableFuture.completedFuture(null);
    private final CompletableFuture<Build[]> coming;

    /** deep: how far it goes down below 0. Even there it has to be above the clouds of the game. */
    private Vale(Stage stage, int deep, Supplier<Build[]> how) {
        origin = new Vec3(Math.floor(stage.heart.x), Math.max(Heaven.height(stage), 200 + deep), Math.floor(stage.heart.z));
        // One after the other: working one out takes a lot of memory for a moment.
        coming = before.handleAsync((done, failed) -> how.get(), Util.backgroundExecutor());
        // Without the land itself, which would stay in memory otherwise.
        before = coming.handle((done, failed) -> null);
    }

    /** sun: where the light comes from. */
    public static Vale fields(Stage stage, Vec3 sun) { return new Vale(stage, 0, () -> Valley.build(sun)); }
    public static Vale gorge(Stage stage, Vec3 sun) { return new Vale(stage, 54, () -> Gorge.build(sun)); }
    public static Vale steppe(Stage stage, Vec3 sun) { return new Vale(stage, 16, () -> Steppe.build(sun)); }
    public static Vale moor(Stage stage) { return new Vale(stage, 0, Moor::build); }

    public Vec3 at(double x, double y, double z) { return origin.add(x + 0.5, y, z + 0.5); }
    /** Feet on the ground of the valley. */
    public Vec3 on(double x, double z) { return at(x, Valley.high(Mth.floor(x + 0.5), Mth.floor(z + 0.5)), z); }

    /** Sends some of it to the graphics card when it is ready. Called for every picture while something else is on. most: how many slices, returns how many are left of that. */
    public int warm(int most) { if (coming.isDone()) for (Build b : coming.join()) most = b.warm(most); return most; }
    /** Haze over all of it, from here on. Distances in blocks. */
    public void haze(float from, float to, int rgb) { for (Build b : coming.join()) b.haze(from, to, rgb); }
    /** grown: how much of what grows here is there, 0 to 1. */
    public void draw(WorldDraw w, float grown) {
        Build[] all = coming.join();
        for (int i = 0; i < Math.min(3, all.length); i++) all[i].draw(w, origin, 0, 1, i < 2 ? 1 : grown, 0, i < 2 ? STANDS : GROW);
    }
    /** Only what stands from the beginning, which are the first two. */
    public void land(WorldDraw w) { land(w, 0); }
    /** yaw: turned around the middle, so that its south looks this way. */
    public void land(WorldDraw w, float yaw) { Build[] all = coming.join(); for (int i = 0; i < 2; i++) all[i].draw(w, yaw == 0 ? origin : origin.add(0.5, 0, 0.5), yaw, 1, 1, 0, STANDS); }
    /** One of them somewhere else. */
    public void piece(WorldDraw w, int i, double x, double y, double z) { coming.join()[i].draw(w, origin.add(x, y, z), 0, 1, 1, 0, STANDS); }
    /** One of them that turns like a wheel around the middle of its block 0 0 0, which is here. */
    public void wheel(WorldDraw w, int i, Vec3 at, float turn) { coming.join()[i].spin(turn).draw(w, at, 0, 1, 1, 0, STANDS); }
    public void close() { if (coming.isDone()) for (Build b : coming.join()) b.close(); }
}
