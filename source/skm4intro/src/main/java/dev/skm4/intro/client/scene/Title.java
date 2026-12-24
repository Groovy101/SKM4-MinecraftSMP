package dev.skm4.intro.client.scene;

import net.minecraft.sounds.SoundEvents;
import dev.skm4.intro.client.Score;
import dev.skm4.intro.client.Actor;
import dev.skm4.intro.client.Build;
import dev.skm4.intro.client.Dais;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Fx;
import dev.skm4.intro.client.Heaven;
import dev.skm4.intro.client.Letters;
import dev.skm4.intro.client.Look;
import dev.skm4.intro.client.Rail;
import dev.skm4.intro.client.Scene;
import dev.skm4.intro.client.Swarm;
import dev.skm4.intro.client.Titles;
import dev.skm4.intro.client.View;
import dev.skm4.intro.client.WorldDraw;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The four letters come down on four beats, the sun behind them, and everybody of the film stands in front of them. Seen from the west: x is to the right, z towards the camera. */
public final class Title extends Scene {
    private static final float BEAT = 0.5556F, SIZE = 0.75F, FALL = 0.36F, HIGH = 21, YAW = 90;
    /** Front and a little from above: that is where the gold gets its shine from, the sun itself stands behind. */
    private static final Vec3 LIGHT = new Vec3(-0.35, 0.62, 0.7);

    private CompletableFuture<Build[]> coming;
    /** The four letters, the island, the clouds. */
    private Build[] built;
    private final float[] left = new float[4];
    private Vec3 middle;
    private Rail crane;
    private Actor[] cast = new Actor[0];

    private record Role(String skin, boolean slim, double x, double z, float in) {}
    /** Like for a class photo: the three in the middle, pupils left and right. */
    private static final Role[] ROLES = {
            new Role("mona", true, -1.2, 16.4, 2.22F), new Role("melly", true, 1.1, 16.8, 2.78F), new Role("groovy101", false, 3.5, 16.3, 3.33F),
            new Role("pupil_a", false, -6.3, 15.8, 3.89F), new Role("pupil_b", true, -3.8, 16.2, 4.17F), new Role("pupil_c", false, 6.0, 15.9, 4.44F)};

    public Title(float from, float to) {
        super("title", from, to);
        for (int i = 0; i < 4; i++) {
            int n = i;
            cue(hit(i), () -> { Score.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.7F + n * 0.06F, 0.7F); Score.sound(SoundEvents.ANVIL_LAND, 0.5F + n * 0.06F, 0.12F); });
        }
        cue(hit(3) + 0.1F, () -> Score.sound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.9F, 0.5F));
    }

    private static float hit(int letter) { return letter * BEAT; }

    /** From the axes of the letters to the world. */
    private Vec3 at(double x, double y, double z) { return middle.add(-z, y, x); }

    @Override protected void prepare() {
        var stage = set.stage;
        middle = new Vec3(Math.floor(stage.heart.x) + 0.5, Heaven.height(stage), Math.floor(stage.heart.z) + 0.5);
        float wide = 0;
        for (int i = 0; i < 4; i++) {
            left[i] = wide;
            wide += (Letters.width(i) + 2.6F) * SIZE;
        }
        for (int i = 0; i < 4; i++) left[i] -= (wide - 2.6F * SIZE) / 2;
        boolean shut = Heaven.shut(middle);
        coming = CompletableFuture.supplyAsync(() -> {
            Build[] all = new Build[6];
            for (int i = 0; i < 4; i++) all[i] = Letters.build(i, LIGHT);
            all[4] = Dais.build(LIGHT);
            all[5] = set.clouds(shut);
            return all;
        }, Util.backgroundExecutor());
        crane = Rail.through(at(-7.5, 2.6, 33), at(-4.5, 3.7, 32.2), at(0, 4.4, 31.8), at(4.5, 4.9, 31.8));
    }

    @Override protected void enter() {
        built = coming.join();
        cast = new Actor[ROLES.length];
        for (int i = 0; i < cast.length; i++) cast[i] = set.cast.actor(ROLES[i].skin, ROLES[i].slim);
    }

    @Override protected void leave() {
        if (built != null) for (Build b : built) b.close();
        built = null;
        cast = new Actor[0];
    }

    @Override protected void pose(float t) {
        View v = camera(t);
        for (int i = 0; i < cast.length; i++) {
            Role r = ROLES[i];
            float a = t - r.in;
            // Before that they wait where no camera looks.
            if (a < 0) { cast[i].put(at(r.x, -120, r.z), 0); continue; }
            // They drop in with a little hop, and hop again when they begin to wave.
            float hop = a < 0.42F ? 1.5F * (1 - a / 0.42F) * (1 + 1.6F * a / 0.42F) : 0, wave = 5.4F + i * 0.13F, w = t - wave;
            if (w > 0) hop += 0.32F * Math.max(0, Mth.sin(w * 5.655F * 2)) * (1 - Ease.smooth(w, 1.1F, 2.2F));
            Vec3 at = at(r.x, hop, r.z);
            float yaw = Mth.rotLerp(0.7F, YAW, View.at(at, v.pos(), 0).yaw()), bend = Mth.sin(t * 2.83F + i) * 0.05F, k = Ease.window(t, wave - 0.25F, wave + 0.2F, 9.6F + i * 0.1F, 10.3F + i * 0.1F), land = a < 0.42F ? 1 : (float) Math.exp(-6 * (a - 0.42F));
            boolean both = i == 1 || i == 3;
            int n = i;
            cast[i].put(at, yaw).lookAt(v.pos());
            cast[i].gesture(m -> {
                float swing = Mth.sin(t * 11.31F * (n % 2 == 0 ? 1 : 0.5F) + n) * 0.42F * k;
                m.rightArm.zRot += 0.05F + land * 1.6F + bend + k * (2.45F + swing);
                m.leftArm.zRot -= 0.05F + land * 1.6F + bend + (both ? k * (2.45F + swing) : 0);
                m.rightArm.xRot -= 0.12F * k;
                m.head.zRot += k * 0.12F * Mth.sin(t * 5.655F + n);
                m.rightLeg.zRot += land * 0.25F;
                m.leftLeg.zRot -= land * 0.25F;
            });
        }
    }

    @Override protected View camera(float t) {
        float k = Ease.glide((t + 0.4F) / (length + 0.9F)), shake = 0, up = 1 - Ease.smooth(t, 0.9F, 3.2F);
        for (int i = 0; i < 4; i++) { float a = t - hit(i); if (a >= 0) shake += (0.55F + 0.15F * i) * (float) Math.exp(-6.5 * a) * Mth.cos(a * 46); }
        Vec3 eye = crane.at(k).add(0, shake * 0.16, 0);
        View v = View.at(eye, at(Mth.lerp(k, -0.9F, 0.6F), eye.y - middle.y + Mth.lerp(up, -2.2F, 5.0F), 0), Mth.lerp(up, 50, 62));
        return new View(v.pos(), v.yaw() + shake * 0.2F, v.pitch() + shake * 0.9F, v.roll() + shake * 0.5F, v.fov()).breathe(t, 0.7F);
    }

    @Override protected float sun(float t) { return 23890 + t * 8; }

    @Override protected Look.Grade grade(float t) {
        float flash = 0.55F * (1 - Ease.out(t / 0.6F));
        return new Look.Grade(0.22F, 0.95F, 0.16F + 0.5F * flash, 0.5F, flash, Look.CREAM, 0, 0);
    }

    @Override protected void draw(WorldDraw w, float t) {
        Heaven.depths(w, 1);
        Heaven.draw(w, built[5], middle, 20 + t);
        Heaven.mist(w, middle);
        built[4].draw(w, middle, YAW, 1, 1, 0, GATHER);
        for (int i = 0; i < 4; i++) letter(w, i, t);
        Swarm s = new Swarm(w, new Vec3(0.6, 0.6, 0.2).normalize());
        if (w.solid()) {
            for (int i = 0; i < 4; i++) dust(s, i, t - hit(i));
            for (int i = 0; i < 300; i++) {
                // The last petals of the buildings are drawn towards the letters.
                float a = (t + 0.7F + Ease.noise(i, 1)) / (1.6F + Ease.noise(i, 2)), angle = i * 2.4F + a * 2.2F, r = Mth.lerp(Ease.smooth(a), 34, 5);
                if (a > 0 && a < 1) Vision.petal(s, i, middle.x + Math.sin(angle) * r * 0.3, middle.y + 3 + 16 * Ease.noise(i, 3) + 4 * Math.sin(a * 5 + i), middle.z + Math.cos(angle) * r, t, 1.6F * Math.min(1, (1 - a) * 4));
            }
        }
        s.draw();
        Vec3 sun = Heaven.sun(sun(t));
        Heaven.burst(w, sun, 300, 230, t, 0xFFBE66, 0.4F + 0.1F * Ease.smooth(t, 1.5F, 3.5F));
        for (int i = 0; i < 4; i++) {
            Vec3 foot = at(left[i] + Letters.width(i) * SIZE / 2, 0.15, 1.5);
            Fx.ring(w, foot, 13, Ease.span(t, hit(i), hit(i) + 0.9F), Look.GOLD);
            Fx.burst(w, foot, 11, Ease.span(t, hit(i), hit(i) + 1.6F), 50, 0xFFC1D6);
        }
        for (Role r : ROLES) if (t > r.in - 0.5F && t < r.in + 0.7F) Fx.whirl(w, at(r.x, 0, r.z), 1.9F, (t - r.in + 0.5F) / 1.2F, 0xFFC1D6);
        Fx.drift(w, t, 80, 0xFFC1D6);
    }

    private static final Build.Flight GATHER = new Build.Flight() {
        @Override public Vec3 offset(net.minecraft.core.BlockPos p, int i, int n, float k) {
            float r = (1 - k) * (1 - k), a = Ease.noise(i, 1) * 6.28F + r * 4;
            return new Vec3(Mth.cos(a) * 26 * r, (Ease.noise(i, 2) - 0.6F) * 24 * r, Mth.sin(a) * 15 * r);
        }
        @Override public float share() { return 0.45F; }
    };

    private void letter(WorldDraw w, int i, float t) {
        float a = t - hit(i), k = 1 + a / FALL, y = a >= 0 ? 0 : HIGH * (1 - Math.max(0, k) * Math.max(0, k)) + 0.8F * Mth.sin(Math.min(0, k) * 2);
        // Long while it falls, flat when it lands, then it springs until it is still.
        float tall = a >= 0 ? 1 - 0.30F * (float) Math.exp(-7.5 * a) * Mth.cos(a * 17) : 1 + 0.14F * Math.max(0, k), broad = 1 / Mth.sqrt(tall);
        Vec3 at = at(left[i] + SIZE, y, 0), foot = at(left[i] + Letters.width(i) * SIZE / 2, y, 0).subtract(w.cam());
        w.pose().pushPose();
        w.pose().translate(foot.x, foot.y, foot.z);
        w.pose().scale(broad, tall, broad);
        w.pose().translate(-foot.x, -foot.y, -foot.z);
        built[i].draw(w, at, YAW, SIZE, i == 0 ? 1 : Ease.span(t, hit(i) - 2.0F, hit(i) - FALL - 0.05F), 0, GATHER);
        w.pose().popPose();
    }

    /** What a heavy thing throws up when it lands on a lawn. */
    private void dust(Swarm s, int letter, float t) {
        if (t < 0 || t > 1.3F) return;
        BlockState[] what = {Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.WHITE_CONCRETE_POWDER.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState()};
        float half = Letters.width(letter) * SIZE / 2;
        for (int i = 0; i < 90; i++) {
            float n = Ease.noise(i, letter), m = Ease.noise(i + 300, letter), k = t / (0.6F + 0.7F * m), side = n * 2 - 1;
            if (k >= 1) continue;
            boolean cloud = i % 3 == 0;
            float out = Ease.out(k) * (3 + 6 * m), size = cloud ? 0.55F * (1 - k) * Ease.out(k * 5) : 0.3F * (1 - k * k), y = cloud ? 0.3F + 1.6F * k : (6 + 9 * Ease.noise(i + 600, letter)) * t - 15 * t * t;
            if (y < 0) continue;
            s.block(what[cloud ? 2 + i % 2 : i % 2], at(left[letter] + half + side * (half + out * 0.7F), y, (i % 2 == 0 ? 1.8 + out : -1.8 - out * 0.6F)), i, t * (3 + 5 * m), size, Swarm.DAY);
        }
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        // The name bigger and a little higher than the season under it.
        var pose = g.pose();
        float big = 1.5F, line = height * 0.815F;
        pose.pushPose();
        pose.translate(width / 2F, line + height * 0.008F, 0);
        pose.scale(big, big, 1);
        pose.translate(-width / 2F, -line, 0);
        Titles.line(g, Component.translatable("skm4intro.title.name"), t, 3.2F, 10.4F, width, height);
        pose.popPose();
        pose.pushPose();
        pose.translate(0, height * 0.062F, 0);
        Titles.line(g, Component.translatable("skm4intro.title.season"), t, 4.3F, 10.4F, width, height);
        pose.popPose();
    }
}
