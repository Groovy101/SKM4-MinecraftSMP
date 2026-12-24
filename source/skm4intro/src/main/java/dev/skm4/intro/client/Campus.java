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
        int most = clouds.warm(4);
        for (Build b : all()) most = b.warm(most);
    }

    /** The clouds stay, the title needs them again. */
    public void close() {
        for (Build b : all()) b.close();
    }

    private static float up(float k) { float r = 1 - k; return r * r * r; }

    /** How far everything is turned in the wide picture at the end, so that the sun stands behind it. Degrees. */
    public static final float TURNED = 24;
    private static final float SUN_X = Mth.cos(TURNED * Mth.DEG_TO_RAD), SUN_Z = -Mth.sin(TURNED * Mth.DEG_TO_RAD);

    /** The way out is the same for all: into the sun, as if the wind took it. */
    private abstract static class Dream implements Build.Flight {
        @Override public Vec3 leave(BlockPos p, int i, int n, float k) {
            float a = Ease.noise(i, 1);
            float far = k * k * (10 + 26 * a), sway = Mth.sin(k * 4 + a * 6) * 2.5F * k;
            return new Vec3(far * SUN_X - sway * SUN_Z, k * (1 + 3 * Ease.noise(i, 2)) + k * k * (4 + 12 * Ease.noise(i, 3)), far * SUN_Z + sway * SUN_X);
        }
        /** Only some of the blocks fly, the others are petals at once: that looks the same and is much less to draw. */
        @Override public float leaveSize(BlockPos p, int i, float k) { return i % 5 == 0 ? 1 - Ease.smooth(k) : 0; }
        @Override public float leaveTurn(BlockPos p, int i, float k) { return k * k * (1 + 4 * Ease.noise(i, 5)); }
    }

    /** Clumps of land rise and lock into each other. */
    private static final Build.Flight LAND = new Dream() {
        @Override public Vec3 offset(BlockPos p, int i, int n, float k) {
            float r = up(k), a = Ease.noise(p.getX() >> 2, p.getZ() >> 2);
            return new Vec3(Mth.cos(a * 6.28F + r) * 14 * r, -(34 + 26 * a) * r, Mth.sin(a * 6.28F + r) * 14 * r);
        }
        @Override public float share() { return 0.17F; }
        @Override public float leaveSize(BlockPos p, int i, float k) { return i % 5 == 0 ? 1 - Ease.out(k * 1.6F) : 0; }
        @Override public float turn(BlockPos p, int i, float k) { return 0; }
        @Override public float size(BlockPos p, int i, float k) { return Ease.out(k * 2.5F); }
    };

    /** Walls: out of a whirl around the school. */
    private static final Build.Flight WHIRL = new Dream() {
        @Override public Vec3 offset(BlockPos p, int i, int n, float k) {
            float r = up(k), a = Ease.noise(i, 11) * 6.28F + r * 2.6F, wide = 9 + 16 * Ease.noise(i, 12);
            return new Vec3(Mth.cos(a) * wide * r + 5 * r, (Ease.noise(i, 13) - 0.35F) * 34 * r, Mth.sin(a) * wide * r + 9 * r);
        }
        @Override public float share() { return 0.13F; }
        // A third of them comes out of nowhere shortly before they arrive.
        @Override public float size(BlockPos p, int i, float k) { return Ease.out((i % 3 == 0 ? k - 0.35F : k) * 3) + 0.14F * Mth.sin(Mth.PI * Ease.span(k, 0.72F, 1)); }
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

    /** yaw: how far all of it is turned around its middle. */
    public void draw(WorldDraw w, Vec3 at, float yaw, float t, float gone) {
        // From the inside of the corridor nobody sees the roof grow.
        boolean unseen = t > 8.88F;
        Heaven.draw(w, clouds, at, t);
        Heaven.mist(w, at);
        isle.draw(w, at, yaw, 1, Ease.span(t, 1.6F, 6.2F), Ease.span(gone, 0.32F, 0.92F), LAND);
        // The walls of the corridor close just ahead of the camera.
        walls.draw(w, at, yaw, 1, 0.89F * Ease.span(t, 4.2F, 8.88F) + 0.11F * Ease.span(t, 8.88F, 11.2F), Ease.span(gone, 0.06F, 0.85F), WHIRL);
        roof.draw(w, at, yaw, 1, unseen ? 1 : Ease.span(t, 5.8F, 10.8F), Ease.span(gone, 0, 0.6F), TILES);
        yard.draw(w, at, yaw, 1, unseen ? 1 : Ease.span(t, 5.6F, 9.6F), Ease.span(gone, 0.1F, 0.8F), GROW);
        isleArena.draw(w, at, yaw, 1, unseen ? 1 : Ease.span(t, 7.4F, 10.6F), Ease.span(gone, 0.32F, 0.92F), LAND);
        arena.draw(w, at, yaw, 1, Ease.span(t, 9.2F, 12.5F), Ease.span(gone, 0.02F, 0.75F), WHEEL);
        isleTown.draw(w, at, yaw, 1, t < 13.3F ? 0 : 1, Ease.span(gone, 0.32F, 0.92F), LAND);
        town.draw(w, at, yaw, 1, Ease.span(t, 12.2F, 14.7F), Ease.span(gone, 0.05F, 0.8F), JUMP);
        if (w.solid()) flags(w, at, yaw, t, gone);
    }

    /** Three flags in the colours of SKM4 on the square. Not a real country's flag. */
    private void flags(WorldDraw w, Vec3 at, float yaw, float t, float gone) {
        if (gone > 0.5F) return;
        BlockState pole = Blocks.WHITE_CONCRETE.defaultBlockState(), cream = Blocks.SMOOTH_SANDSTONE.defaultBlockState(), maroon = Blocks.RED_NETHER_BRICKS.defaultBlockState(), gold = Blocks.GOLD_BLOCK.defaultBlockState(), red = Blocks.RED_CONCRETE.defaultBlockState();
        Swarm s = new Swarm(w, new Vec3(0.72, 0.5, 0.5).normalize()).in(at, yaw, 1);
        for (int f = 0; f < 3; f++) {
            float k = Ease.pop(Ease.span(t, 7.2F + f * 0.25F, 8.4F + f * 0.25F)) * (1 - Ease.smooth(gone, 0.1F, 0.4F));
            if (k <= 0.01F) continue;
            float high = (f == 1 ? 15 : 13) * k;
            double x = School.FLAGS[f] + 0.5, z = 17.5;
            s.block(pole, x, 1 + high / 2, z, 0, 0, 0.18F, high, 0.18F, Swarm.DAY);
            s.block(gold, x, 1.15 + high, z, 0, 0, 0.36F, 0.36F, 0.36F, Swarm.DAY);
            float cell = 0.42F * k;
            for (int c = 0; c < 10; c++) for (int r = 0; r < 6; r++) {
                float a = c * 0.62F - t * 5.5F + f + r * 0.12F, swing = Mth.sin(a) * (0.1F + c * 0.075F);
                BlockState b = f == 1 ? (c >= 2 && c <= 4 && r >= 2 && r <= 3 ? gold : r < 3 ? maroon : cream) : f == 0 ? (r % 2 == 0 ? red : cream) : r == 2 || r == 3 ? gold : maroon;
                s.block(b, x + 0.1 + (c + 0.5) * cell * 0.96, 1 + high - (r + 0.6) * cell - 0.012 * c * c * cell, z + swing * cell * 2, 0, -Mth.cos(a) * 0.55F, cell * 1.02F, cell * 1.02F, 0.1F, Swarm.DAY);
            }
        }
        s.draw();
    }

    /** The lamps of the arena go on one after the other when it stands, and light up the ring. */
    public void lights(WorldDraw w, Vec3 at, float yaw, float t, float gone) {
        float all = 0;
        for (int i = 0; i < 4; i++) {
            float since = t - LAMPS_ON - i * 0.13889F, on = Ease.span(since, 0, 0.08F) * (1 - Ease.span(gone, 0, 0.3F));
            if (on <= 0) continue;
            all += on / 4;
            int x = i == 0 || i == 3 ? 1 : -1, z = i < 2 ? -1 : 1;
            Vec3 lamp = turned(at, yaw, ARENA_X + x * Arena.LAMPS + 0.5, ARENA_Y + Arena.LAMPS_Y + 0.5, ARENA_Z + z * Arena.LAMPS + 0.5), ring = turned(at, yaw, ARENA_X + 0.5, ARENA_Y + 0.1, ARENA_Z + 0.5);
            Fx.glow(w, lamp, 7 + 9 * (float) Math.exp(-5 * since), 0xFFF1C8, 0.85F * on);
            // Its beam, down to the ring.
            Vec3 side = w.cam().subtract(lamp).cross(ring.subtract(lamp)).normalize();
            for (int h = -1; h <= 1; h += 2) Fx.sheet(w, 0xFFF1C8, lamp, 0.32F * on, lamp.add(side.scale(0.8 * h)), 0, ring.add(side.scale(6 * h)), 0, ring, 0.05F * on);
        }
        Vec3 ring = turned(at, yaw, ARENA_X + 0.5, ARENA_Y + 0.05, ARENA_Z + 0.5);
        Fx.circle(w, ring, 0, 11, 0xFFE2A0, 0.3F * all);
        Fx.ring(w, ring, 13, Ease.span(t, LAMPS_ON + 0.5F, LAMPS_ON + 1.6F), 0xFFE2A0);
    }

    public static final float LAMPS_ON = 12.22F;
    /** The middle of the ring. */
    public static final Vec3 RING = new Vec3(ARENA_X + 0.5, ARENA_Y, ARENA_Z + 0.5);

    /** From the axes of the buildings to the world. */
    public static Vec3 turned(Vec3 middle, float yaw, double x, double y, double z) {
        double c = Math.cos(yaw * Mth.DEG_TO_RAD), s = Math.sin(yaw * Mth.DEG_TO_RAD);
        return middle.add(x * c - z * s, y, x * s + z * c);
    }

    // ---- the corridor ----

    private static final float FLOOR = School.CORRIDOR_Y;

    /** What hangs on the walls of the corridor: notice boards full of paper, and the bell, which rings. */
    public void corridor(WorldDraw w, Vec3 at, float t) {
        Swarm s = new Swarm(w, new Vec3(0.3, 0.5, 0.8).normalize()).in(at, 0, 1);
        BlockState wood = Blocks.SPRUCE_PLANKS.defaultBlockState(), cork = Blocks.TERRACOTTA.defaultBlockState(), gold = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState[] paper = {Blocks.WHITE_CONCRETE.defaultBlockState(), Blocks.YELLOW_CONCRETE.defaultBlockState(), Blocks.PINK_CONCRETE.defaultBlockState(), Blocks.LIGHT_BLUE_CONCRETE.defaultBlockState()};
        for (int b = 0; b < 3; b++) {
            float x = 5 + b * 8, k = Ease.pop(Ease.span(t, 8.2F + b * 0.55F, 8.7F + b * 0.55F));
            if (k <= 0.01F) continue;
            s.block(wood, x, FLOOR + 2, 1.03, 0, 0, 1.9F * k, 1.4F * k, 0.08F, Swarm.DAY);
            s.block(cork, x, FLOOR + 2, 1.05, 0, 0, 1.72F * k, 1.22F * k, 0.1F, Swarm.DAY);
            for (int i = 0; i < 8; i++) s.block(paper[(i * 3 + b) % 4], x + (i % 4 - 1.5) * 0.41 * k + 0.05 * (Ease.noise(i, b) - 0.5), FLOOR + 2 + (i < 4 ? 0.28 : -0.28) * k + 0.08 * (Ease.noise(b, i) - 0.5), 1.11, 6, 0.3F * (Ease.noise(i, b + 9) - 0.5F),
                    0.3F * k, (0.34F + 0.1F * Ease.noise(i, b + 5)) * k, 0.02F, Swarm.DAY);
        }
        // The bell swings over the railing side.
        float ring = 0.55F * Mth.sin((t - 8.9F) * 11) * (float) Math.exp(-0.5 * Math.max(0, t - 8.9F));
        double bx = 14.5, by = FLOOR + 3.95, bz = 3.55, sx = Math.sin(ring), sy = Math.cos(ring);
        s.block(wood, bx, by, bz, 0, 0, 0.6F, 0.12F, 0.2F, Swarm.DAY);
        s.block(gold, bx + sx * 0.36, by - sy * 0.36, bz, 6, ring, 0.34F, 0.42F, 0.34F, Swarm.DAY);
        s.block(gold, bx + sx * 0.6, by - sy * 0.6, bz, 6, ring, 0.5F, 0.12F, 0.5F, Swarm.DAY);
        s.draw();
    }

    /** The morning sun falls in between the columns: light in the air, light on the wall and on the floor, dust in it. */
    public void shafts(WorldDraw w, Vec3 at, float t, float strength) {
        if (w.solid() || strength <= 0) return;
        final double back = 0.75, down = 0.62, out = 4.4, wall = 1.02;
        float[] high = {0, 0.25F, 0.7F, 1}, soft = {0, 1, 1, 0};
        for (int bay = -4; bay < 24; bay += 4) {
            float k = strength * Ease.smooth(t, 8.4F + (bay + 4) * 0.075F, 9.4F + (bay + 4) * 0.075F) * (0.9F + 0.1F * Mth.sin(t * 1.3F + bay));
            for (int j = 0; j < 6; j++) for (int r = 0; r < 3; r++) {
                double x = bay + 1.3 + j * 0.48, y0 = FLOOR + 1.2 + 2.6 * high[r], y1 = FLOOR + 1.2 + 2.6 * high[r + 1], deep = out - 0.2;
                Fx.sheet(w, 0xFFC36A, at.add(x, y0, out), 0.13F * k * soft[r], at.add(x, y1, out), 0.13F * k * soft[r + 1], at.add(x - back * deep, y1 - down * deep, out - deep), 0.045F * k * soft[r + 1],
                        at.add(x - back * deep, y0 - down * deep, out - deep), 0.045F * k * soft[r]);
            }
            // On the wall and on the floor.
            double l = bay + 1 - back * 3.4, h = bay + 4 - back * 3.4, top = FLOOR + 3.9 - down * 3.4;
            for (int c = 0; c < 3; c++) {
                double a = Mth.lerp(high[c], l, h), b = Mth.lerp(high[c + 1], l, h);
                float sa = 0.5F * k * soft[c], sb = 0.5F * k * soft[c + 1];
                Fx.sheet(w, 0xFFB65C, at.add(a - 0.25, top + 0.3, wall), 0, at.add(b - 0.25, top + 0.3, wall), 0, at.add(b, top - 0.1, wall), sb, at.add(a, top - 0.1, wall), sa);
                Fx.sheet(w, 0xFFB65C, at.add(a, top - 0.1, wall), sa, at.add(b, top - 0.1, wall), sb, at.add(b, FLOOR + 0.02, wall), sb, at.add(a, FLOOR + 0.02, wall), sa);
                double near = 2.75, na = back * (near - 1);
                Fx.sheet(w, 0xFFA850, at.add(a, FLOOR + 0.02, wall), sa, at.add(b, FLOOR + 0.02, wall), sb, at.add(b + na, FLOOR + 0.02, near), sb, at.add(a + na, FLOOR + 0.02, near), sa);
                Fx.sheet(w, 0xFFA850, at.add(a + na, FLOOR + 0.02, near), sa, at.add(b + na, FLOOR + 0.02, near), sb, at.add(b + na + 0.3, FLOOR + 0.02, near + 0.35), 0, at.add(a + na + 0.3, FLOOR + 0.02, near + 0.35), 0);
            }
        }
        for (int i = 0; i < 90; i++) {
            float a = Ease.noise(i, 91), b = Ease.noise(i, 92), c = Ease.noise(i, 93);
            Fx.glow(w, at.add(26 * a + 0.3 * Mth.sin(t * 0.7F + i), FLOOR + 0.3 + 3.2 * b + 0.2 * Mth.sin(t * 0.5F + i * 2), 1.2 + 2.8 * c), 0.035F + 0.03F * b, 0xFFE0A0, strength * (0.35F + 0.35F * Mth.sin(t * 2 + i)));
        }
    }

    /** A place on one of the buildings, always the same for the same number. */
    public Vec3 somewhere(int i) {
        Build b = switch (i % 8) { case 0, 1 -> roof; case 2, 3 -> walls; case 4 -> arena; case 5 -> town; case 6 -> yard; default -> isle; };
        return b.place((int) (Ease.noise(i, 81) * b.size));
    }
}
