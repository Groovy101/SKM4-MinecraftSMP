package dev.skm4.intro.client.scene;

import dev.skm4.intro.client.Moves;
import net.minecraft.sounds.SoundEvents;
import dev.skm4.intro.client.Score;
import dev.skm4.intro.client.Arena;
import dev.skm4.intro.client.Build;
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
 * Then all of it turns into petals, because it is only what somebody could build here.
 * Bars: 0 the land, 2 the school rises, 4 through its corridor towards the sun, 6 everything, 7 it goes.
 */
public final class Vision extends Scene {
    private static final float RISE = 2 * Film.BAR, FLY = 4 * Film.BAR, WIDE = 6 * Film.BAR, GO = 15.5F;
    /** Where the light on the flying blocks comes from: not from the sun in the picture, or all of them would show their dark side. */
    private static final Vec3 SHINE = new Vec3(-0.35, 0.7, 0.5).normalize();
    private static final BlockState[] TOYS = {Blocks.BIRCH_PLANKS.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.WAXED_CUT_COPPER.defaultBlockState(), Blocks.MANGROVE_PLANKS.defaultBlockState(),
            Blocks.CYAN_CONCRETE.defaultBlockState(), Blocks.GOLD_BLOCK.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState(), Blocks.OCHRE_FROGLIGHT.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(), Blocks.BRICKS.defaultBlockState()};
    static final BlockState[] PETAL = {Blocks.PINK_CONCRETE.defaultBlockState(), Blocks.WHITE_CONCRETE.defaultBlockState(), Blocks.CHERRY_PLANKS.defaultBlockState(), Blocks.YELLOW_CONCRETE.defaultBlockState()};

    /** A block of the land that comes loose. */
    private record Loose(Vec3 from, BlockState what, float start, float size) {}

    private final List<Loose> loose = new ArrayList<>();
    private CompletableFuture<Campus> coming;
    private Campus campus;
    private Vec3 middle, focus;
    private Rail lift, circle, hall, wide;

    public Vision(float from, float to) {
        super("vision", from, to);
        // The drop.
        cue(0, () -> { Score.sound(SoundEvents.GENERIC_EXPLODE.value(), 0.6F, 0.5F); Score.sound(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.7F, 0.5F); });
        cue(0.4F, () -> Score.sound(SoundEvents.ELYTRA_FLYING, 1.3F, 0.18F));
        // Blocks falling into place, sixteenth notes that never sound quite the same.
        for (int i = 0; i < 44; i++) {
            int n = i;
            cue(4.44F + i * Moves.BEAT / 4, () -> Score.sound(n % 3 == 0 ? SoundEvents.WOOD_PLACE : n % 3 == 1 ? SoundEvents.STONE_PLACE : SoundEvents.COPPER_PLACE, 0.8F + 0.5F * Ease.noise(n, 90), 0.10F + 0.14F * Ease.noise(n, 91)));
        }
        for (int i = 0; i < 6; i++) { int n = i; cue(12.22F + i * Moves.BEAT * 0.75F, () -> Score.sound(SoundEvents.WOOD_PLACE, 0.7F + n * 0.08F, 0.45F)); }
        cue(15.5F, () -> { Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 0.9F); Score.sound(SoundEvents.ELYTRA_FLYING, 1.6F, 0.12F); });
    }

    @Override protected void prepare() {
        var stage = set.stage;
        middle = new Vec3(Math.floor(stage.heart.x), Heaven.height(stage), Math.floor(stage.heart.z));
        // Some tens of thousands of blocks: there is more than a minute until they are needed.
        boolean shut = Heaven.shut(middle);
        coming = CompletableFuture.supplyAsync(() -> new Campus(set, shut), Util.backgroundExecutor());
        // Looking east, where the sun comes up; the open place lies in front of the camera.
        Vec3 p = stage.plaza.at(), eye = p.add(-15, 4.5, 3);
        focus = p.add(9, 0, -1);
        lift = Rail.through(eye, eye.add(1.5, 3, -1), eye.add(3, 9, -2)).over(stage, 2.5F);
        for (int i = 0; i < 1100; i++) {
            double a = Ease.noise(i, 1) * Math.PI * 2, r = 4 + 56 * Math.pow(Ease.noise(i, 2), 0.8), x = focus.x + Math.cos(a) * r, z = focus.z + Math.sin(a) * r;
            // Not right in front of the lens.
            if (Math.hypot(x - eye.x, z - eye.z) < 5) continue;
            float y = stage.top(x, z);
            BlockState s = set.level.getBlockState(net.minecraft.core.BlockPos.containing(x, y - 1, z));
            if (!s.getFluidState().isEmpty()) s = Blocks.PRISMARINE.defaultBlockState();
            else if (s.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL || !s.isSolidRender(set.level, net.minecraft.core.BlockPos.ZERO) && !(s.getBlock() instanceof LeavesBlock)) s = Blocks.GRASS_BLOCK.defaultBlockState();
            if (Ease.noise(i, 3) > 0.5F) s = TOYS[(int) (Ease.noise(i, 4) * TOYS.length)];
            // Some at the very moment of the drop, the others after them, from the middle outwards.
            float start = i % 4 == 0 ? Ease.noise(i, 5) * 0.5F - 1.1F : (float) r / 60 * 1.4F + Ease.noise(i, 5) * 2.3F - 0.3F;
            loose.add(new Loose(new Vec3(x, y - 0.5, z), s, start, 0.7F + 0.3F * Ease.noise(i, 6)));
        }
        circle = Rail.through(at(-52, 9, 60), at(-46, 13, 57), at(-37, 18, 53));
        hall = Rail.through(at(2, School.CORRIDOR_Y + 2.0F, School.CORRIDOR_Z), at(13, School.CORRIDOR_Y + 1.9F, School.CORRIDOR_Z), at(24, School.CORRIDOR_Y + 2.3F, School.CORRIDOR_Z), at(33, School.CORRIDOR_Y + 4, 4.5));
        wide = Rail.through(at(-88, 26, 90), at(-100, 31, 100), at(-111, 35, 110));
    }

    private Vec3 at(double x, double y, double z) { return middle.add(x, y, z); }

    @Override protected void enter() { campus = coming.join(); }

    @Override protected void leave() {
        if (campus != null) campus.close();
        campus = null;
    }

    @Override protected View camera(float t) {
        if (t < RISE) {
            float k = Ease.glide(t / RISE), shake = 0.5F * (float) Math.exp(-3.2 * t);
            Vec3 eye = lift.at(k);
            float pitch = Mth.lerp(Ease.smooth(t, 0.5F, RISE + 0.6F), -3, -46);
            return new View(eye, -84 + 5 * k + shake * Mth.sin(t * 41), pitch + shake * Mth.sin(t * 33), shake * Mth.sin(t * 27) - 1.5F * k, 66).breathe(t, 0.6F);
        }
        if (t < FLY) {
            float k = Ease.glide((t - RISE) / (FLY - RISE)) * 0.96F + 0.04F;
            return View.at(circle.at(k), at(Mth.lerp(k, -8, 3), Mth.lerp(k, 5, 9), 4), 55).breathe(t, 0.6F);
        }
        if (t < WIDE) {
            float u = (t - FLY) / (WIDE - FLY), k = 0.55F * u + 0.45F * u * u * (3 - 2 * u);
            Vec3 eye = hall.at(k);
            float out = Ease.smooth(k, 0.55F, 1.05F);
            Vec3 to = eye.add(20, Mth.lerp(out, -0.6F, -5.5F), Mth.lerp(out, 0.2F, 8.5F));
            return View.at(eye, to, Mth.lerp(out, 0, 2.5F) * (1 - out) * 3, 68).breathe(t, 0.5F);
        }
        float k = Ease.glide((t - WIDE) / (length - WIDE));
        return View.at(wide.at(k), at(Mth.lerp(k, -9, -4), Mth.lerp(k, -1, 1), 12), 49).breathe(t, 0.6F);
    }

    @Override protected float sun(float t) { return t < RISE ? Mth.lerp(Ease.out(t / 2.6F), 23150, 24050) : 24050 + (t - RISE) * 14; }

    @Override protected Look.Grade grade(float t) {
        float flash = t < 0.9F ? 0.95F * (1 - Ease.out(t / 0.9F)) : 0.55F * Ease.in(Ease.span(t, length - 1.1F, length));
        return new Look.Grade(0.25F, 0.95F, 0.16F + 0.4F * flash, 0.5F, flash, Look.CREAM, 0, 0);
    }

    @Override protected void draw(WorldDraw w, float t) {
        Vec3 sun = Heaven.sun(sun(t));
        float gone = Ease.span(t, GO, length);
        Heaven.depths(w, t < RISE ? 0 : 1);
        if (t < RISE) {
            if (w.solid()) campus.warm();
            Swarm s = new Swarm(w, SHINE);
            stream(s, w.cam(), t, w.solid());
            s.draw();
            Heaven.burst(w, sun, 190, 150, t, 0xFFC873, 0.42F + 0.6F * (float) Math.exp(-2.5 * t));
            Fx.ring(w, focus.add(0, 0.2, 0), 50, Ease.span(t, 0, 1.3F), Look.GOLD);
            Fx.beam(w, focus, 5, 140, Look.GOLD, 0.35F * Ease.window(t, 0, 0.4F, 3, RISE));
            Fx.burst(w, focus.add(0, 3, 0), 40, Ease.span(t, 0, 2.2F), 160, 0xFFC1D6);
        } else {
            campus.draw(w, middle, t, gone);
            if (w.solid() && t < FLY) { Swarm s = new Swarm(w, SHINE); rising(s, t); s.draw(); }
            if (gone > 0) { Swarm s = new Swarm(w, SHINE); if (w.solid()) petals(s, t); s.draw(); }
            Heaven.burst(w, sun, 330, 260, t, 0xFFC873, 0.5F + 0.4F * Ease.span(t, GO, length));
            campus.lights(w, middle, t, gone);
        }
        Fx.drift(w, t, 70, 0xFFC1D6);
    }

    /** Up from the land: first it only trembles, then it lets go, faster and faster, around the middle. */
    private void stream(Swarm s, Vec3 eye, float t, boolean solid) {
        for (int i = 0; i < loose.size(); i++) {
            Loose l = loose.get(i);
            float a = t - l.start;
            if (a <= 0) continue;
            float k = Math.max(0, a - 0.3F), up = 0.6F * Ease.out(a / 0.3F) + 2.5F * k + 4.6F * k * k, turn = 0.16F * k * k, in = 1 - 0.55F * Ease.smooth(k / 4);
            if (up > 95) continue;
            double x = l.from.x - focus.x, z = l.from.z - focus.z, c = Math.cos(turn), d = Math.sin(turn), shake = k > 0 ? 0 : 0.06 * Math.sin(a * 90 + i);
            Vec3 now = new Vec3(focus.x + (x * c - z * d) * in + shake, l.from.y + up, focus.z + (x * d + z * c) * in);
            // Close to the lens they get small instead of filling the picture.
            float size = l.size * Ease.out(a / 0.3F) * Ease.smooth((float) now.distanceTo(eye), 2.5F, 10);
            if (size > 0.02F) s.block(l.what, now, i, k * (0.8F + 1.8F * Ease.noise(i, 7)), size, Swarm.DAY);
            // Crumbs of earth fall off it.
            if (k > 0 && k < 1.1F && i % 2 == 0) for (int j = 0; j < 3; j++) {
                float g = 0.16F * (1 - k / 1.1F), f = Ease.noise(i, 20 + j) * 6.28F;
                s.block(Blocks.COARSE_DIRT.defaultBlockState(), l.from.x + Math.cos(f) * k * 1.6, l.from.y + 0.6 + 4 * k - 5 * k * k, l.from.z + Math.sin(f) * k * 1.6, i + j, k * 7, g, g, g, Swarm.DAY);
            }
        }
        if (solid) for (int i = 0; i < 260; i++) {
            float a = t - Ease.noise(i, 31) * 2.5F + 0.2F;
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
            s.block(TOYS[i % TOYS.length], at(Math.cos(angle) * r * 1.2, -48 + 74 * Ease.out(a) - 8 * a * a, 4 + Math.sin(angle) * r), i, a * 6, size, Swarm.DAY);
        }
    }

    /** What is left of every wall and roof. */
    private void petals(Swarm s, float t) {
        for (int i = 0; i < 900; i++) {
            float a = t - GO - Ease.noise(i, 61) * 1.7F;
            if (a <= 0) continue;
            Vec3 p = campus.somewhere(i);
            petal(s, i, middle.x + p.x + a * a * 3 + a * 4 * Ease.noise(i, 62), middle.y + p.y + 2 * a + a * a * 3.5 * Ease.noise(i, 63) + Math.sin(a * 3 + i) * 0.6, middle.z + p.z + Math.cos(a * 2.2 + i) * 1.5 * a, t, 2.6F * Ease.out(a * 2));
        }
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Titles.line(g, Component.translatable("skm4intro.vision.1"), t, 2.6F, 8.3F, width, height);
        Titles.line(g, Component.translatable("skm4intro.vision.2"), t, 10.1F, 15.3F, width, height);
    }
}
