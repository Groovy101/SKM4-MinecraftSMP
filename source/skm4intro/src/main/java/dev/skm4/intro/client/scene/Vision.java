package dev.skm4.intro.client.scene;

import dev.skm4.intro.client.Moves;
import net.minecraft.sounds.SoundEvents;
import dev.skm4.intro.client.Score;
import dev.skm4.intro.client.Actor;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Film;
import dev.skm4.intro.client.Fx;
import dev.skm4.intro.client.Heaven;
import dev.skm4.intro.client.Look;
import dev.skm4.intro.client.Rail;
import dev.skm4.intro.client.Scene;
import dev.skm4.intro.client.School;
import dev.skm4.intro.client.Campus;
import dev.skm4.intro.client.Swarm;
import dev.skm4.intro.client.Titles;
import dev.skm4.intro.client.View;
import dev.skm4.intro.client.WorldDraw;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The drop of the music: the land lets go of its blocks, they stream up and become a school, an arena and a town above the clouds.
 * Then all of it turns into petals, and the title goes on from there. The words have to be true whether the real ones are built by now or not.
 * Bars: 0 the land, 2 the school rises, 4 through its corridor towards the sun, 6 everything, 7 it goes.
 */
public final class Vision extends Scene {
    private static final float RISE = 2 * Film.BAR, FLY = 4 * Film.BAR, WIDE = 6 * Film.BAR, GO = 15.5F;
    /** Where the light on the flying blocks comes from: not from the sun in the picture, or all of them would show their dark side. */
    private static final Vec3 SHINE = new Vec3(-0.35, 0.7, 0.5).normalize();
    private static final BlockState[] TOYS = {Blocks.BIRCH_PLANKS.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.WAXED_CUT_COPPER.defaultBlockState(), Blocks.MANGROVE_PLANKS.defaultBlockState(),
            Blocks.CYAN_CONCRETE.defaultBlockState(), Blocks.GOLD_BLOCK.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(), Blocks.OCHRE_FROGLIGHT.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.BRICKS.defaultBlockState()};
    static final BlockState[] PETAL = {Blocks.PINK_CONCRETE.defaultBlockState(), Blocks.WHITE_CONCRETE.defaultBlockState(), Blocks.CHERRY_PLANKS.defaultBlockState(), Blocks.YELLOW_CONCRETE.defaultBlockState()};

    /** The blow, then the blocks hang in the air for a moment, and on this beat they shoot up. */
    private static final float SHOOT = 2 * Moves.BEAT, WAVE = 62;
    private static final int RAYS = 72, STEPS = 30;

    /** A block of the land that comes loose. start: torn out, go: shoots up. top: what it leaves is a hole. */
    private record Loose(Vec3 from, BlockState what, float start, float go, float size, boolean hole) {}

    private final List<Loose> loose = new ArrayList<>();
    /** The height of the land on circles around the middle, for the wave that runs over it. */
    private final float[][] land = new float[STEPS + 1][RAYS];
    private CompletableFuture<Campus> coming;
    private Campus campus;
    private Vec3 middle, focus;
    private Rail lift, circle, hall, wide, late;
    private Actor[] pupils = new Actor[0];

    public Vision(float from, float to) {
        super("vision", from, to);
        // The drop: a blow, silence for a breath, and up.
        cue(0, () -> { Score.sound(SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 0.6F); Score.sound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.7F, 0.5F); Score.sound(SoundEvents.ROOTED_DIRT_BREAK, 0.5F, 0.8F); });
        cue(SHOOT, () -> { Score.sound(SoundEvents.ELYTRA_FLYING, 1.3F, 0.18F); Score.sound(SoundEvents.WIND_CHARGE_BURST.value(), 0.7F, 0.6F); });
        // Blocks falling into place, sixteenth notes that never sound quite the same.
        for (int i = 0; i < 44; i++) {
            int n = i;
            cue(4.44F + i * Moves.BEAT / 4, () -> Score.sound(n % 3 == 0 ? SoundEvents.WOOD_PLACE : n % 3 == 1 ? SoundEvents.STONE_PLACE : SoundEvents.COPPER_PLACE, 0.8F + 0.5F * Ease.noise(n, 90), 0.10F + 0.14F * Ease.noise(n, 91)));
        }
        for (int i = 0; i < 6; i++) { int n = i; cue(12.22F + i * Moves.BEAT * 0.75F, () -> Score.sound(SoundEvents.WOOD_PLACE, 0.7F + n * 0.08F, 0.45F)); }
        cue(8.9F, () -> Score.sound(SoundEvents.BELL_BLOCK, 1.2F, 0.5F));
        for (int i = 0; i < 4; i++) { int n = i; cue(Campus.LAMPS_ON + i * Moves.BEAT / 4, () -> Score.sound(SoundEvents.LEVER_CLICK, 0.7F + n * 0.05F, 0.5F)); }
        cue(15.5F, () -> { Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 0.9F); Score.sound(SoundEvents.ELYTRA_FLYING, 1.6F, 0.12F); });
    }

    @Override protected void prepare() {
        var stage = set.stage;
        middle = new Vec3(Math.floor(stage.heart.x), Heaven.height(stage), Math.floor(stage.heart.z));
        // Some tens of thousands of blocks: there is more than a minute until they are needed.
        boolean shut = Heaven.shut(middle);
        coming = CompletableFuture.supplyAsync(() -> new Campus(set, shut), Util.backgroundExecutor());
        // Looking east, where the sun comes up; the open place lies in front of the camera.
        Vec3 p = stage.plaza.at(), eye = p.add(-15, 7, 3);
        focus = p.add(9, 0, -1);
        lift = Rail.through(eye, eye.add(1.5, 3, -1), eye.add(3, 9, -2)).over(stage, 4);
        for (int i = 0; i <= STEPS; i++) for (int j = 0; j < RAYS; j++) {
            double a = j * Math.PI * 2 / RAYS, r = i * WAVE / STEPS;
            land[i][j] = stage.top(focus.x + Math.cos(a) * r, focus.z + Math.sin(a) * r);
        }
        for (int i = 0; i < 1100; i++) {
            double a = Ease.noise(i, 1) * Math.PI * 2, r = 4 + 56 * Math.pow(Ease.noise(i, 2), 0.8), x = focus.x + Math.cos(a) * r, z = focus.z + Math.sin(a) * r;
            // Not right in front of the lens.
            if (Math.hypot(x - eye.x, z - eye.z) < 5) continue;
            float y = stage.top(x, z);
            BlockState s = set.level.getBlockState(net.minecraft.core.BlockPos.containing(x, y - 1, z));
            boolean wet = !s.getFluidState().isEmpty();
            if (wet) s = Blocks.PRISMARINE.defaultBlockState();
            else if (s.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL || !s.isSolidRender(set.level, net.minecraft.core.BlockPos.ZERO) && !(s.getBlock() instanceof LeavesBlock)) s = Blocks.GRASS_BLOCK.defaultBlockState();
            if (Ease.noise(i, 3) > 0.5F) s = TOYS[(int) (Ease.noise(i, 4) * TOYS.length)];
            // Torn out as the wave runs over them. Half of them go on the first beat, the others beat by beat after them.
            float wave = when(r), go = SHOOT + (i % 2 == 0 ? 0 : 1 + i / 2 % 5) * Moves.BEAT + 0.12F * Ease.noise(i, 5) + (float) r * 0.003F;
            float start = i % 2 == 0 ? wave : Math.max(wave, go - 0.55F - 0.25F * Ease.noise(i, 5));
            loose.add(new Loose(new Vec3(x, y - 0.5, z), s, start, go, 0.7F + 0.3F * Ease.noise(i, 6), !wet && y - Math.floor(y) < 0.01 && !(set.level.getBlockState(net.minecraft.core.BlockPos.containing(x, y - 1, z)).getBlock() instanceof LeavesBlock)));
        }
        circle = Rail.through(at(YAW, -52, 7, 60), at(YAW, -46, 11, 57), at(YAW, -37, 16, 53));
        // Along the corridor, out over the railing at its end, and up until one can look into the arena.
        hall = Rail.through(at(0, 6, School.CORRIDOR_Y + 1.9, School.CORRIDOR_Z), at(0, 15, School.CORRIDOR_Y + 1.85, 2.15), at(0, 24, School.CORRIDOR_Y + 2.1, 2.2), at(0, 31.5, School.CORRIDOR_Y + 6.5, 4), at(0, 41, School.CORRIDOR_Y + 13.5, 9.5));
        wide = Rail.through(at(YAW, -95, 14, 86), at(YAW, -105, 17, 95), at(YAW, -114, 21, 103));
        // The way of somebody who is late: down the corridor and in at the door.
        late = Rail.through(at(0, 9.5, School.CORRIDOR_Y, 2.2), at(0, 16.6, School.CORRIDOR_Y, 2.1), at(0, 18.4, School.CORRIDOR_Y, 1.0), at(0, 18.6, School.CORRIDOR_Y, -1.6));
    }

    private static final float YAW = Campus.TURNED;

    /** From the axes of the buildings to the world. */
    private Vec3 at(float yaw, double x, double y, double z) { return Campus.turned(middle, yaw, x, y, z); }

    /** When the wave comes by. */
    private static float when(double r) { return 0.02F + 0.62F * (float) Math.pow(r / WAVE, 1.25); }

    @Override protected void enter() {
        campus = coming.join();
        pupils = new Actor[7];
        String[] skins = {"pupil_b", "pupil_e", "pupil_a", "pupil_c", "pupil_d", "pupil_f", "pupil_g"};
        for (int i = 0; i < pupils.length; i++) pupils[i] = set.cast.actor(skins[i], i == 0 || i == 4 || i == 5);
    }

    @Override protected void leave() {
        if (campus != null) campus.close();
        campus = null;
        pupils = new Actor[0];
    }

    @Override protected void pose(float t) {
        for (Actor a : pupils) a.away();
        if (t < FLY - 0.05F || t >= WIDE) return;
        // One is late, one leans on the railing and turns round.
        float run = (t - 8.85F) / 1.55F, way = late.length * run;
        if (run > -0.3F && run < 1) {
            Vec3 p = late.at(run), q = late.at(run + 0.02F);
            pupils[0].put(p, View.at(p, q, 0).yaw()).gesture(Moves.run(way));
        }
        if (t < 11.6F) {
            float turn = Ease.smooth(t, 9.0F, 9.6F);
            pupils[1].put(at(0, 18.2, School.CORRIDOR_Y, 3.6), Mth.lerp(turn, 0, 75)).gesture(Moves.turn(75 * turn, 75, Moves.both(Moves.idle(t, 4), Moves.mix(Moves.fish(0), Moves.waveLeft(t), turn))));
            if (turn > 0.2F) pupils[1].lookAt(camera(t).pos());
        }
        // A team in the ring: heads and one hand each together, three times down with them on the beat, and then everybody jumps.
        for (int i = 0; i < 5; i++) {
            float a = i * 72 + 25, jump = t - Campus.LAMPS_ON - 0.5556F, up = Ease.span(jump, 0, 0.5F), again = Ease.span(jump, 0.65F, 1.1F);
            Vec3 p = Rail.around(at(0, Campus.RING.x, Campus.RING.y, Campus.RING.z), a, 1.15 + 0.5 * Ease.smooth(up), 0.9 * Moves.arc(up) + 0.6 * Moves.arc(again));
            float pump = 0.5F + 0.5F * Moves.whip(jump / Moves.BEAT + 0.5F);
            var ring = Moves.both(Moves.both(Moves.idle(t, i), Moves.point(1.05F + 0.35F * pump)), Moves.both(Moves.stoop(0.34F, 0), Moves.stamp(0.5F * pump, 0)));
            var free = Moves.both(Moves.idle(t, i), Moves.cheer(t + i));
            pupils[2 + i].put(p, a + 180).gesture(Moves.leaps(jump < 0.3F ? ring : free, jump, jump < 0.57F ? 0.5F : 0.45F, jump < 0.57F ? 0 : 0.65F));
        }
    }

    @Override protected View camera(float t) {
        if (t < RISE) {
            float k = Ease.glide(t / RISE), after = Math.max(0, t - SHOOT), shake = 1.25F * (float) Math.exp(-4.2 * t) + (t > SHOOT ? 0.5F * (float) Math.exp(-4 * after) : 0);
            // Down at the land first, then after the blocks into the sky.
            float pitch = Mth.lerp(Ease.smooth(t, SHOOT - 0.35F, RISE + 0.5F), 13, -47);
            return new View(lift.at(k), -84 + 5 * k + shake * Mth.sin(t * 41), pitch + shake * Mth.sin(t * 33), shake * Mth.sin(t * 27) - 1.5F * k, 66 + 9 * (float) Math.exp(-5 * t) + 5 * Ease.window(t, SHOOT, SHOOT + 0.35F, SHOOT + 0.6F, RISE)).breathe(t, 0.6F);
        }
        if (t < FLY) {
            float k = Ease.glide((t - RISE) / (FLY - RISE)) * 0.96F + 0.04F;
            return View.at(circle.at(k), at(YAW, Mth.lerp(k, -5, 5), Mth.lerp(k, 6, 9), 4), 55).breathe(t, 0.6F);
        }
        if (t < WIDE) {
            float u = (t - FLY) / (WIDE - FLY);
            Vec3 eye = hall.at(0.62F * u + 0.38F * u * u * (3 - 2 * u));
            float out = Ease.smooth(u, 0.5F, 0.86F);
            Vec3 ahead = eye.add(20, -0.6, 0.1), ring = at(0, Campus.RING.x - 1, Campus.RING.y + 1.5, Campus.RING.z);
            return View.at(eye, ahead.lerp(ring, out), 3 * Mth.sin(out * Mth.PI), Mth.lerp(out, 68, 58)).breathe(t, 0.5F);
        }
        float k = Ease.glide((t - WIDE) / (length - WIDE));
        View v = View.at(wide.at(k), at(YAW, Mth.lerp(k, -7, -2), Mth.lerp(k, 2, 5), 14), 50);
        // In the end the camera looks after the petals, into the sun.
        View sun = View.at(v.pos(), v.pos().add(Heaven.sun(sun(t))), 50);
        return v.mix(new View(v.pos(), sun.yaw(), sun.pitch() + 7, 0, 54), Ease.smooth(t, GO - 0.2F, length + 0.9F)).breathe(t, 0.6F);
    }

    @Override protected float sun(float t) { return t < RISE ? Mth.lerp(Ease.out(t / 2.6F), 23150, 24050) : 24050 + (t - RISE) * 12; }

    @Override protected Look.Grade grade(float t) {
        float flash = t < RISE ? (float) Math.exp(-7 * t) + 0.12F * Ease.window(t, SHOOT - 0.02F, SHOOT + 0.03F, SHOOT + 0.05F, SHOOT + 0.4F) : 0.8F * Ease.in(Ease.span(t, length - 0.6F, length));
        boolean inside = t >= FLY && t < WIDE;
        return new Look.Grade(inside ? 0.6F : 0.25F, 0.95F + 0.3F * (t < RISE ? (float) Math.exp(-5 * t) : 0), (inside ? 0.3F : 0.16F) + 0.4F * flash, 0.5F, flash > 0.01F ? flash : 0, t < RISE ? 0xFFEDBB : Look.CREAM, 0, 0);
    }

    @Override protected void draw(WorldDraw w, float t) {
        Vec3 sun = Heaven.sun(sun(t));
        float gone = Ease.span(t, GO, length), yaw = t >= FLY && t < WIDE ? 0 : YAW;
        Heaven.depths(w, t < RISE ? 0 : 1);
        if (t < RISE) {
            if (w.solid()) campus.warm();
            Swarm s = new Swarm(w, SHINE);
            stream(s, w.cam(), t, w.solid());
            s.draw();
            Heaven.burst(w, sun, 190, 150, t, 0xFFC873, 0.32F + 0.7F * (float) Math.exp(-4 * t));
            wave(w, t);
            Fx.glow(w, focus.add(0, 2, 0), 26, 0xFFE6A8, 0.9F * (float) Math.exp(-5 * t));
            Fx.beam(w, focus, 5, 140, Look.GOLD, 0.30F * Ease.window(t, SHOOT - 0.1F, SHOOT + 0.15F, 3, RISE));
            Fx.burst(w, focus.add(0, 3, 0), 26, Ease.span(t, SHOOT, SHOOT + 2.2F), 160, 0xFFC1D6);
        } else {
            campus.draw(w, middle, yaw, t, gone);
            if (w.solid() && t < FLY) { Swarm s = new Swarm(w, SHINE); rising(s, t); s.draw(); }
            if (w.solid() && gone > 0) { Swarm s = new Swarm(w, SHINE); petals(s, t, sun); s.draw(); }
            Heaven.burst(w, sun, 330, 260, t, 0xFFC873, t >= WIDE ? 0.62F + 0.2F * Ease.smooth(t, GO, length) : 0.5F);
            campus.lights(w, middle, yaw, t, gone);
            if (t >= FLY && t < WIDE) {
                if (w.solid()) campus.corridor(w, middle, t);
                campus.shafts(w, middle, t, 1 - 0.6F * Ease.smooth(t, 11.6F, 12.6F));
            }
        }
        Fx.drift(w, t, 70, 0xFFC1D6);
    }

    private Vec3 onLand(float r, int ray, float up) {
        float f = Mth.clamp(r / WAVE * STEPS, 0, STEPS), a = (ray % RAYS) * Mth.TWO_PI / RAYS;
        int i = Math.min((int) f, STEPS - 1);
        return new Vec3(focus.x + Mth.cos(a) * r, Mth.lerp(f - i, land[i][ray % RAYS], land[i + 1][ray % RAYS]) + up, focus.z + Mth.sin(a) * r);
    }

    /** A wave of light that runs over hills and trees, as a glowing edge on the ground with a low wall of light on it. */
    private void wave(WorldDraw w, float t) {
        float r = WAVE * (float) Math.pow(Math.max(0, t - 0.02F) / 0.62F, 0.8), fade = 1 - Ease.smooth(r / WAVE, 0.55F, 1);
        if (w.solid() || r <= 0.5F || fade <= 0) return;
        float in = Math.max(0, r - 9), high = 2.5F + 3 * fade;
        for (int j = 0; j < RAYS; j++) {
            Vec3 a = onLand(r, j, 0.4F), b = onLand(r, j + 1, 0.4F), c = onLand(in, j, 0.4F);
            // Not up the side of a tree.
            float flat = fade * (1 - Ease.smooth((float) Math.max(Math.abs(a.y - b.y), Math.abs(a.y - c.y)), 1.5F, 4.5F));
            Fx.sheet(w, Look.GOLD, c, 0, a, 0.8F * flat, b, 0.8F * flat, onLand(in, j + 1, 0.4F), 0);
            // Close to the camera there is only the light on the ground.
            flat *= Ease.smooth((float) a.distanceTo(w.cam()), 12, 24);
            Fx.sheet(w, 0xFFE3A0, a, 0.8F * flat, a.add(0, high, 0), 0, b.add(0, high, 0), 0, b, 0.8F * flat);
        }
    }

    /** Near enough to see that it is a hole. */
    private static boolean near(Loose l, Vec3 eye) { return l.from.distanceToSqr(eye) < 34 * 34; }

    /** Torn out of the ground, a short breath in the air, and then up, faster and faster, around the middle. */
    private void stream(Swarm s, Vec3 eye, float t, boolean solid) {
        for (int i = 0; i < loose.size(); i++) {
            Loose l = loose.get(i);
            float a = t - l.start;
            if (a <= 0) continue;
            float out = Ease.pop(a / 0.38F), k = Math.max(0, t - l.go), high = 1.8F + 4.4F * Ease.noise(i, 8), dip = 0.4F * Ease.window(t, l.go - 0.22F, l.go - 0.03F, l.go - 0.02F, l.go + 0.1F);
            float up = high * out - dip + 5 * k + 8.5F * k * k, turn = 0.2F * k * k, in = 1 - 0.55F * Ease.smooth(k / 3.4F);
            // What is left is a hole, for as long as the camera looks at the ground.
            float open = 1 - Ease.smooth(t, 2.4F, 3);
            if (l.hole && open > 0 && i % 2 == 0 && near(l, eye)) s.block(Blocks.COARSE_DIRT.defaultBlockState(), Math.floor(l.from.x) + 0.5, l.from.y + 0.505, Math.floor(l.from.z) + 0.5, 0, 0, open, 0.02F, open, 0x700000);
            if (up > 95) continue;
            double x = l.from.x - focus.x, z = l.from.z - focus.z, c = Math.cos(turn), d = Math.sin(turn), shake = k > 0 ? 0 : 0.05 * Math.sin(a * 70 + i) * (1 - Ease.span(a, 0, 0.5F));
            Vec3 now = new Vec3(focus.x + (x * c - z * d) * in + shake, l.from.y + up, focus.z + (x * d + z * c) * in);
            // Close to the lens they get small instead of filling the picture.
            float size = l.size * Ease.out(a / 0.12F) * Ease.smooth((float) now.distanceTo(eye), 2.5F, 10);
            if (size > 0.02F) s.block(l.what, now, i, (0.35F * out + 0.25F * Math.min(a, 2) + k * (1.2F + 2.2F * Ease.noise(i, 7))) * (i % 3 == 0 ? -1 : 1), size, Swarm.DAY);
            // Crumbs of earth fall off it.
            if (a < 0.8F && i % 5 == 0) for (int j = 0; j < 4; j++) {
                float g = 0.2F * (1 - a / 0.8F), f = Ease.noise(i, 20 + j) * 6.28F;
                s.block(Blocks.COARSE_DIRT.defaultBlockState(), l.from.x + Math.cos(f) * a * 2.4, l.from.y + 0.6 + (4 + 3 * Ease.noise(j, i)) * a - 9 * a * a, l.from.z + Math.sin(f) * a * 2.4, i + j, a * 7, g, g, g, Swarm.DAY);
            }
        }
        if (solid) for (int i = 0; i < 260; i++) {
            float a = t - SHOOT + 0.3F - Ease.noise(i, 31) * 2;
            if (a > 0) petal(s, i, focus.x + Math.cos(i * 2.4 + a * 0.9) * (3 + 16 * Ease.noise(i, 32)), focus.y + a * a * 3 + 3 * a - 1, focus.z + Math.sin(i * 2.4 + a * 0.9) * (3 + 16 * Ease.noise(i, 32)), t, Ease.out(a));
        }
    }

    static void petal(Swarm s, int i, double x, double y, double z, float t, float size) {
        float big = size * (0.2F + 0.14F * Ease.noise(i, 41));
        s.block(PETAL[i & 3], x, y, z, i >> 2, t * (1.5F + 2 * Ease.noise(i, 42)) + i, big, 0.05F * size, big * 1.3F, Swarm.BRIGHT);
    }

    /** They come up through the clouds and turn in towards the school. */
    private void rising(Swarm s, float t) {
        for (int i = 0; i < 420; i++) {
            float a = (t - RISE + 2 + Ease.noise(i, 51) * 2.6F) / 2.6F - (i % 3) * 0.8F;
            if (a <= 0 || a >= 1) continue;
            float angle = Ease.noise(i, 52) * Mth.TWO_PI + a * 2.4F, r = Mth.lerp(Ease.smooth(a), 30 + 34 * Ease.noise(i, 53), 14 + 14 * Ease.noise(i, 54)), size = 0.8F * Math.min(1, (1 - a) * 5);
            s.block(TOYS[i % TOYS.length], at(YAW, Math.cos(angle) * r * 1.2, -48 + 74 * Ease.out(a) - 8 * a * a, 4 + Math.sin(angle) * r), i, a * 6, size, Swarm.DAY);
        }
    }

    /** What is left of every wall and roof flies into the sun, slowly first. The title goes on from there. */
    private void petals(Swarm s, float t, Vec3 sun) {
        Vec3 to = wide.at(1).add(sun.scale(230));
        for (int i = 0; i < 800; i++) {
            float n = Ease.noise(i, 62), a = t - GO + 0.1F - Ease.noise(i, 61) * 1.3F, k = a / (2 + 0.5F * n), far = 0.03F * Ease.clamp(k * 3) + 0.8F * (float) Math.pow(Ease.clamp(k), 2.4), wind = Math.min(1, a) * (1 - far);
            if (a <= 0) continue;
            Vec3 p = campus.somewhere(i), at = at(YAW, p.x, p.y, p.z).lerp(to, far);
            petal(s, i, at.x, at.y + (Math.sin(a * 3 + i) * 1.6 + 5 * a * n) * wind, at.z + Math.cos(a * 2.6 + i) * 5 * wind, t, 3.6F * Ease.out(a * 2) * (1 + 0.8F * far));
        }
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Titles.line(g, Component.translatable("skm4intro.vision.1"), t, 2.6F, 8.3F, width, height);
        Titles.line(g, Component.translatable("skm4intro.vision.2"), t, 10.1F, 15.3F, width, height);
    }
}
