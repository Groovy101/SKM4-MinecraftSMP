package dev.skm4.intro.client;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Everything of the dream together: three islands with the school, the arena and the town, when each of them comes and how. Times in seconds of the scene. */
public final class Campus {
    private static final int ARENA_X = 63, ARENA_Y = 3, ARENA_Z = 18, TOWN_X = -66, TOWN_Y = -2, TOWN_Z = 16;

    private final Build isle, isleArena, isleTown, clouds, walls, roof, yard, arena, town;

    public Campus(Set set, boolean shut) {
        // Not quite where the real sun is: a little higher and more from the front, so that the front of the school isn't dark.
        Vec3 sun = new Vec3(0.66, 0.36, 0.6);
        Build.Plan land = plan(sun), landA = plan(sun), landT = plan(sun);
        Isle.land(land, 0, 0, 10, 42, 31, 17, 1);
        Isle.land(landA, ARENA_X, ARENA_Y, ARENA_Z, 20, 20, 12, 2);
        Isle.land(landT, TOWN_X, TOWN_Y, TOWN_Z, 23, 17, 12, 4);
        Build.Plan w = School.walls().sun(new Vec3(0.6, 0.24, 0.68)).lift(0.2F), r = School.roof().sun(sun), y = School.yard(land).sun(sun), a = Arena.plan(ARENA_X, ARENA_Y, ARENA_Z).sun(sun).lift(0.15F), t = Town.plan(TOWN_X, TOWN_Y, TOWN_Z, landT).sun(sun);
        for (Build.Plan p : new Build.Plan[] {land, landA, landT}) p.order(q -> -q.getY() + Ease.noise(q.getX() >> 2, q.getZ() >> 2) * 14);
        // From the left end to the right one, every storey a little after the one below it.
        w.order(q -> q.getX() + q.getY() * 1.3 + Ease.noise(q.getX() * 5 + q.getY(), q.getZ()) * 7);
        r.order(q -> q.getX() + Math.abs(q.getZ() + 1) * -0.7 + Ease.noise(q.getX(), q.getZ()) * 6);
        y.order(q -> q.getY() * 3 + Ease.noise(q.getX() >> 3, q.getZ() >> 3) * 30 + Ease.noise(q.getX(), q.getZ()) * 4);
        a.order(q -> q.getY() * 5 + Math.toDegrees(Math.atan2(q.getZ() - ARENA_Z, q.getX() - ARENA_X)) * 0.12 + 22);
        isle = land.beside(w, r, y).done();
        walls = w.beside(r).done();
        roof = r.beside(w).done();
        yard = y.beside(w, r).done();
        clouds = set.clouds(shut);
        isleArena = landA.beside(a).done();
        isleTown = landT.beside(t).done();
        arena = a.done();
        town = t.done();
        for (Build b : all()) b.haze(Heaven.NEAR, Heaven.FAR);
    }

    private static Build.Plan plan(Vec3 sun) { return new Build.Plan().sun(sun); }

    private Build[] all() { return new Build[] {isle, isleArena, isleTown, walls, roof, yard, arena, town}; }

    /** Called during the first pictures of the scene, when nothing of it can be seen yet. */
    public void warm() {
        int most = clouds.warm(2);
        for (Build b : all()) most = b.warm(most);
    }

    /** The clouds stay, the title needs them again. */
    public void close() {
        for (Build b : all()) b.close();
    }

    private static float up(float k) { float r = 1 - k; return r * r * r; }

    /** The way out is the same for all: into the light, as if the wind took it. */
    private abstract static class Dream implements Build.Flight {
        @Override public Vec3 leave(BlockPos p, int i, int n, float k) {
            float a = Ease.noise(i, 1);
            return new Vec3(k * k * (6 + 12 * a), k * (1 + 3 * Ease.noise(i, 2)) + k * k * (4 + 14 * Ease.noise(i, 3)), Mth.sin(k * 4 + a * 6) * 2.5F * k);
        }
        @Override public float leaveSize(BlockPos p, int i, float k) { return 1 - Ease.smooth(k); }
        @Override public float leaveTurn(BlockPos p, int i, float k) { return k * k * (1 + 4 * Ease.noise(i, 5)); }
    }

    /** Clumps of land rise and lock into each other. */
    private static final Build.Flight LAND = new Dream() {
        @Override public Vec3 offset(BlockPos p, int i, int n, float k) {
            float r = up(k), a = Ease.noise(p.getX() >> 2, p.getZ() >> 2);
            return new Vec3(Mth.cos(a * 6.28F + r) * 14 * r, -(34 + 26 * a) * r, Mth.sin(a * 6.28F + r) * 14 * r);
        }
        @Override public float share() { return 0.24F; }
        @Override public float leaveSize(BlockPos p, int i, float k) { return 1 - Ease.out(k * 1.6F); }
        @Override public float turn(BlockPos p, int i, float k) { return 0; }
        @Override public float size(BlockPos p, int i, float k) { return Ease.out(k * 2.5F); }
    };

    /** Walls: out of a whirl around the school. */
    private static final Build.Flight WHIRL = new Dream() {
        @Override public Vec3 offset(BlockPos p, int i, int n, float k) {
            float r = up(k), a = Ease.noise(i, 11) * 6.28F + r * 2.6F, wide = 9 + 16 * Ease.noise(i, 12);
            return new Vec3(Mth.cos(a) * wide * r + 5 * r, (Ease.noise(i, 13) - 0.35F) * 34 * r, Mth.sin(a) * wide * r + 9 * r);
        }
        @Override public float share() { return 0.2F; }
        @Override public float size(BlockPos p, int i, float k) { return Ease.out(k * 3) + 0.14F * Mth.sin(Mth.PI * Ease.span(k, 0.72F, 1)); }
    };

    /** Tiles: they come down like cards, one behind the other. */
    private static final Build.Flight TILES = new Dream() {
        @Override public Vec3 offset(BlockPos p, int i, int n, float k) {
            float r = up(k);
            return new Vec3(16 * r, 20 * r + 5 * Mth.sin(k * Mth.PI) * r, (p.getZ() + 1) * 1.5F * r);
        }
        @Override public float share() { return 0.17F; }
        @Override public float turn(BlockPos p, int i, float k) { return up(k) * 6; }
        @Override public float size(BlockPos p, int i, float k) { return Ease.out(k * 4) + 0.12F * Mth.sin(Mth.PI * Ease.span(k, 0.7F, 1)); }
    };

    /** Trees and flowers grow. */
    private static final Build.Flight GROW = new Dream() {
        @Override public Vec3 offset(BlockPos p, int i, int n, float k) { return new Vec3(0, -Math.min(9, p.getY() + 0.6F) * up(k), 0); }
        @Override public float share() { return 0.3F; }
        @Override public float turn(BlockPos p, int i, float k) { return 0; }
        @Override public float size(BlockPos p, int i, float k) { return Math.max(0, Ease.pop(k)); }
    };

    /** The arena turns into its place like a wheel, ring after ring. */
    private static final Build.Flight WHEEL = new Dream() {
        @Override public Vec3 offset(BlockPos p, int i, int n, float k) {
            float r = up(k), a = r * 2.8F, c = Mth.cos(a), s = Mth.sin(a), out = 1 + r * 1.1F, x = p.getX() + 0.5F - ARENA_X, z = p.getZ() + 0.5F - ARENA_Z;
            return new Vec3((x * c - z * s) * out - x, 22 * r, (x * s + z * c) * out - z);
        }
        @Override public float share() { return 0.34F; }
        @Override public float turn(BlockPos p, int i, float k) { return 0; }
    };

    /** The houses jump up out of the ground, one after the other. */
    private static final Build.Flight JUMP = new Dream() {
        @Override public Vec3 offset(BlockPos p, int i, int n, float k) { return new Vec3(0, (Ease.pop(k) - 1) * 11, 0); }
        @Override public float share() { return 0.14F; }
        @Override public float turn(BlockPos p, int i, float k) { return 0; }
        @Override public float size(BlockPos p, int i, float k) { return Ease.out(k * 2.5F); }
    };

    public void draw(WorldDraw w, Vec3 at, float t, float gone) {
        Heaven.draw(w, clouds, at, t);
        Heaven.mist(w, at);
        isle.draw(w, at, 0, 1, Ease.span(t, 1.6F, 6.2F), Ease.span(gone, 0.32F, 0.92F), LAND);
        walls.draw(w, at, 0, 1, Ease.span(t, 4.2F, 10.2F), Ease.span(gone, 0.06F, 0.85F), WHIRL);
        roof.draw(w, at, 0, 1, Ease.span(t, 5.8F, 10.8F), Ease.span(gone, 0, 0.6F), TILES);
        yard.draw(w, at, 0, 1, Ease.span(t, 5.6F, 9.6F), Ease.span(gone, 0.1F, 0.8F), GROW);
        isleArena.draw(w, at, 0, 1, Ease.span(t, 7.5F, 10.6F), Ease.span(gone, 0.32F, 0.92F), LAND);
        arena.draw(w, at, 0, 1, Ease.span(t, 9.8F, 13.9F), Ease.span(gone, 0.02F, 0.75F), WHEEL);
        isleTown.draw(w, at, 0, 1, Ease.span(t, 9.2F, 12.5F), Ease.span(gone, 0.32F, 0.92F), LAND);
        town.draw(w, at, 0, 1, Ease.span(t, 12.2F, 14.7F), Ease.span(gone, 0.05F, 0.8F), JUMP);
        if (w.solid()) flags(w, at, t, gone);
    }

    /** Three flags in the colours of SKM4 on the square. Not a real country's flag. */
    private void flags(WorldDraw w, Vec3 at, float t, float gone) {
        if (gone > 0.5F) return;
        BlockState pole = Blocks.WHITE_CONCRETE.defaultBlockState(), cream = Blocks.SMOOTH_SANDSTONE.defaultBlockState(), maroon = Blocks.RED_NETHER_BRICKS.defaultBlockState(), gold = Blocks.GOLD_BLOCK.defaultBlockState(), red = Blocks.RED_CONCRETE.defaultBlockState();
        Swarm s = new Swarm(w, new Vec3(0.72, 0.5, 0.5).normalize());
        for (int f = 0; f < 3; f++) {
            float k = Ease.pop(Ease.span(t, 7.2F + f * 0.25F, 8.4F + f * 0.25F)) * (1 - Ease.smooth(gone, 0.1F, 0.4F));
            if (k <= 0.01F) continue;
            float high = (f == 1 ? 15 : 13) * k;
            double x = at.x + School.FLAGS[f] + 0.5, z = at.z + 17.5;
            s.block(pole, x, at.y + 1 + high / 2, z, 0, 0, 0.18F, high, 0.18F, Swarm.DAY);
            s.block(gold, x, at.y + 1.15 + high, z, 0, 0, 0.36F, 0.36F, 0.36F, Swarm.DAY);
            float cell = 0.42F * k;
            for (int c = 0; c < 10; c++) for (int r = 0; r < 6; r++) {
                float a = c * 0.62F - t * 5.5F + f + r * 0.12F, swing = Mth.sin(a) * (0.1F + c * 0.075F);
                BlockState b = f == 1 ? (c >= 2 && c <= 4 && r >= 2 && r <= 3 ? gold : r < 3 ? maroon : cream) : f == 0 ? (r % 2 == 0 ? red : cream) : r == 2 || r == 3 ? gold : maroon;
                s.block(b, x + 0.1 + (c + 0.5) * cell * 0.96, at.y + 1 + high - (r + 0.6) * cell - 0.012 * c * c * cell, z + swing * cell * 2, 0, -Mth.cos(a) * 0.55F, cell * 1.02F, cell * 1.02F, 0.1F, Swarm.DAY);
            }
        }
        s.draw();
    }

    /** The lamps of the arena go on when it stands. */
    public void lights(WorldDraw w, Vec3 at, float t, float gone) {
        float on = Ease.span(t, 14.1F, 14.4F) * (1 - Ease.span(gone, 0, 0.3F));
        if (on <= 0) return;
        for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2) Fx.glow(w, at.add(ARENA_X + x * Arena.LAMPS + 0.5, ARENA_Y + Arena.LAMPS_Y + 0.5, ARENA_Z + z * Arena.LAMPS + 0.5), 7, 0xFFF1C8, 0.8F * on);
    }

    /** A place on one of the buildings, always the same for the same number. */
    public Vec3 somewhere(int i) {
        Build b = switch (i % 8) { case 0, 1 -> roof; case 2, 3 -> walls; case 4 -> arena; case 5 -> town; case 6 -> yard; default -> isle; };
        return b.place((int) (Ease.noise(i, 81) * b.size));
    }
}
