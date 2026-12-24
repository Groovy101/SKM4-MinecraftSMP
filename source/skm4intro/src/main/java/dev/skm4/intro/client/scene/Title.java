package dev.skm4.intro.client.scene;

import dev.skm4.intro.client.Bits;
import dev.skm4.intro.client.Moves;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.sounds.SoundEvents;
import java.util.function.Consumer;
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
    /** Like for a class photo: the three in the middle, pupils left and right. Close to the camera, below the letters. */
    private static final Role[] ROLES = {
            new Role("mona", true, -1.45, 23.6, 2.22F), new Role("melly", true, -0.05, 23.9, 2.78F), new Role("groovy101", false, 1.6, 23.5, 3.33F),
            new Role("pupil_a", false, -4.7, 22.9, 3.61F), new Role("pupil_b", true, -3.1, 23.2, 3.89F), new Role("pupil_c", false, 3.05, 23.3, 4.17F), new Role("pupil_f", true, 4.6, 22.9, 4.44F)};

    /** On the beats: the first of them for everybody, then a few more. Time, place from left to right, height. */
    private static final float[][] ROCKETS = {{5.556F, -28, 15}, {5.695F, 29, 16}, {6.667F, 9, 20}, {7.222F, -30, 13}, {7.778F, 31, 14}, {8.333F, -10, 20}, {8.889F, 28, 17}, {9.028F, -27, 17}, {9.722F, 2, 20}};
    private static final int[] SPARK = {0xFFC23A, 0xFF6FA0, 0x6FD6E8};
    private static final float PARTY = ROCKETS[0][0], REACH = 6.667F, GOT = 8.889F, FIVE = 7.778F;

    public Title(float from, float to) {
        super("title", from, to);
        for (int i = 0; i < 4; i++) {
            int n = i;
            cue(hit(i), () -> { Score.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.7F + n * 0.06F, 0.7F); Score.sound(SoundEvents.ANVIL_LAND, 0.5F + n * 0.06F, 0.12F); });
        }
        for (int i = 0; i < ROCKETS.length; i++) {
            int n = i;
            if (i != 1 && i != 7) cue(ROCKETS[i][0] - 0.55F, () -> Score.sound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.9F + 0.04F * n, 0.25F));
            cue(ROCKETS[i][0], () -> { Score.sound(n % 2 == 0 ? SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR : SoundEvents.FIREWORK_ROCKET_BLAST_FAR, 0.85F + 0.05F * (n % 4), 0.45F); });
            cue(ROCKETS[i][0] + 0.4F, () -> Score.sound(SoundEvents.FIREWORK_ROCKET_TWINKLE_FAR, 1, 0.25F));
        }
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
        crane = Rail.through(at(-6.5, 2.4, 33.2), at(-3.6, 2.9, 33), at(-1.2, 3.1, 32.6), at(1.2, 3.2, 32.2), at(3.4, 3.4, 31.6));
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

    /** How high somebody is at t who jumps off at each of these times. Also gives the squash. */
    private static float[] jumps(float t, float high, float air, float... at) {
        float hop = 0, squash = 1;
        for (float a : at) {
            float dt = t - a;
            hop += high * Moves.arc(Ease.span(dt, 0, air));
            if (dt > -0.32F && dt < air + 0.5F) squash = Moves.spring(dt, air);
        }
        return new float[] {hop, squash};
    }

    @Override protected void pose(float t) {
        Vec3 eye = camera(t).pos();
        for (int i = 0; i < cast.length; i++) {
            Role r = ROLES[i];
            float a = t - r.in;
            // Not in the picture before that.
            if (a < 0) { cast[i].away(); continue; }
            Consumer<PlayerModel<?>> idle = Moves.idle(t, i * 1.7F), does = idle;
            float[] jump = {0, 1};
            float yaw = Mth.rotLerp(0.6F, YAW, View.at(at(r.x, 0, r.z), eye, 0).yaw()), lean = 0, roll = 0, party = Ease.window(t, PARTY - 0.15F, PARTY + 0.1F, PARTY + 0.9F, PARTY + 1.1F), x = 0;
            Vec3 look = eye;
            switch (i) {
                case 0 -> {
                    // Waves, holds the pizza up out of reach, and in the end it is gone.
                    float up = Ease.pop(Ease.span(t, REACH - 0.25F, REACH)) * (1 - Ease.smooth(t, GOT, GOT + 0.25F)), sad = Ease.pop(Ease.span(t, GOT + 0.3F, GOT + 0.6F));
                    does = Moves.both(Moves.both(idle, Moves.showLeft(0.95F)), wave(t, Ease.window(t, 3.3F, 3.6F, PARTY + 0.9F, REACH - 0.2F)));
                    if (up > 0) does = Moves.mix(does, Moves.both(idle, Moves.raiseLeft()), up);
                    if (sad > 0) does = Moves.mix(idle, Moves.both(idle, Moves.shrug(1)), sad);
                    jump = jumps(t, 0.45F, 0.5F, PARTY);
                    roll = 9 * up;
                    if (t > REACH && t < GOT + 1.1F) look = at(ROLES[1].x, 1.5, ROLES[1].z + 0.4);
                }
                case 1 -> {
                    // Has eyes for the pizza only. Three tries, and then the big jump.
                    boolean wants = t > REACH - 0.3F && t < GOT + 0.2F;
                    float turn = Ease.window(t, 3.4F, 3.8F, 4.6F, 5.0F) * 0.6F + Ease.window(t, REACH - 0.4F, REACH - 0.1F, GOT + 0.2F, GOT + 0.6F), got = Ease.pop(Ease.span(t, GOT + 0.02F, GOT + 0.3F));
                    jump = t < REACH - 0.4F ? jumps(t, 0.5F, 0.5F, PARTY + 0.05F) : t < GOT - 0.35F ? jumps(t, 0.42F, 0.4F, REACH, REACH + Moves.BEAT, REACH + 2 * Moves.BEAT) : jumps(t, 0.85F, 0.55F, GOT - 0.27F);
                    var beg = Moves.both(idle, Moves.both(Moves.hips(), Moves.show(1.2F)));
                    does = Moves.mix(Moves.mix(idle, beg, Ease.window(t, 3.4F, 3.7F, 4.6F, 5)), Moves.both(idle, Moves.cheer(t)), party);
                    if (wants) does = Moves.mix(does, Moves.both(idle, Moves.highFive()), Ease.smooth(t, REACH - 0.3F, REACH));
                    if (got > 0) does = Moves.mix(does, Moves.both(idle, Moves.raise()), got);
                    yaw += 62 * turn;
                    if (turn > 0.3F) look = at(ROLES[0].x + 0.4, 2.2, ROLES[0].z + 0.3);
                }
                case 2 -> {
                    // He conducts the fireworks, then a high five to his left, then he dances.
                    float baton = Ease.window(t, PARTY - 0.6F, PARTY - 0.25F, REACH, REACH + 0.4F), five = Ease.window(t, FIVE - 0.45F, FIVE - 0.05F, FIVE + 0.3F, FIVE + 0.7F), dance = Ease.smooth(t, FIVE + 0.6F, FIVE + 1);
                    does = Moves.mix(idle, Moves.both(idle, Moves.cheer(t)), baton * (t < PARTY ? 0.55F : 1));
                    does = Moves.mix(Moves.mix(does, Moves.both(idle, Moves.highFiveLeft()), five), Moves.dance(t - FIVE, 2), dance);
                    yaw -= 66 * five;
                    x = 0.33F * five;
                    jump = jumps(t, 0.3F, 0.45F, PARTY + 0.02F);
                    if (five > 0.3F) look = at(ROLES[5].x, 1.6, ROLES[5].z);
                }
                case 3 -> {
                    // A somersault, because he can.
                    float roll2 = Ease.smooth(t, GOT + 0.04F, GOT + 0.62F), tuck = Ease.window(t, GOT, GOT + 0.2F, GOT + 0.42F, GOT + 0.66F);
                    does = Moves.mix(Moves.mix(Moves.both(idle, wave(t, Ease.window(t, 4.3F, 4.6F, PARTY - 0.4F, PARTY - 0.1F))), Moves.both(idle, Moves.cheer(t)), party), Moves.dance(t - REACH, 1), Ease.window(t, REACH, REACH + 0.4F, GOT - 0.6F, GOT - 0.3F));
                    does = Moves.mix(Moves.mix(does, Moves.both(idle, Moves.cheer(t)), Ease.smooth(t, GOT + 0.7F, GOT + 1)), Moves.tuck(1), tuck);
                    jump = t < REACH ? jumps(t, 0.5F, 0.5F, PARTY + 0.1F) : jumps(t, 1.25F, 0.66F, GOT);
                    lean = 360 * roll2;
                }
                case 4 -> {
                    // Turns round to the fireworks and shows them to everybody.
                    float round = Ease.window(t, PARTY + 0.15F, PARTY + 0.6F, 8.2F, 8.8F);
                    does = Moves.mix(Moves.mix(idle, Moves.both(idle, Moves.raise()), round), Moves.both(idle, Moves.clap(t)), Ease.smooth(t, 8.7F, 9));
                    yaw += 150 * round;
                    if (round > 0.4F) look = at(-9, 17, -6);
                }
                case 5 -> {
                    float five = Ease.window(t, FIVE - 0.4F, FIVE - 0.02F, FIVE + 0.3F, FIVE + 0.7F);
                    does = Moves.mix(Moves.both(idle, Moves.clap(t)), Moves.both(idle, Moves.cheer(t)), party);
                    does = Moves.mix(Moves.mix(does, Moves.both(idle, Moves.highFive()), five), Moves.dance(t - FIVE, 0), Ease.smooth(t, FIVE + 0.6F, FIVE + 1));
                    yaw += 66 * five;
                    x = -0.3F * five;
                    jump = jumps(t, 0.45F, 0.5F, PARTY + 0.08F);
                    if (five > 0.3F) look = at(ROLES[2].x, 1.7, ROLES[2].z);
                }
                default -> {
                    does = Moves.both(idle, wave(t, Ease.window(t, 4.9F, 5.2F, 9.6F, 10)));
                    jump = jumps(t, 0.4F, 0.42F, PARTY + 0.03F, PARTY + Moves.BEAT, REACH + Moves.BEAT, GOT);
                }
            }
            // Out of the petals with a hop, arms out, down into the knees.
            if (a < 1.1F) {
                does = Moves.mix(Moves.fall(t), does, Ease.smooth(a, 0.3F, 0.8F));
                jump = new float[] {a < 0.42F ? 1.5F * (1 - a / 0.42F) * (1 + 1.6F * a / 0.42F) : 0, a < 0.42F ? 1.1F : 1 - 0.3F * Moves.wobble(a - 0.42F)};
            }
            cast[i].put(at(r.x + x, jump[0], r.z), yaw).gesture(does).squash(jump[1]).lookAt(look);
            cast[i].turn(lean, roll, 0, lean > 0 && lean < 360 ? 0.9F : 0);
            if (i == 0 && t < GOT) cast[i].carry(null, t > REACH - 0.15F ? Bits.pizzaUp(1) : Bits.pizza(1));
            if (i == 1 && t >= GOT) cast[i].carry(Bits.pizzaUp(1), null);
        }
    }

    /** Waves with the right hand as strongly as k says. */
    private static Consumer<PlayerModel<?>> wave(float t, float k) { return Moves.mix(m -> { }, Moves.wave(t), k); }

    @Override protected View camera(float t) {
        float k = Ease.glide((t + 0.4F) / (length + 0.9F)), shake = 0, up = 1 - Ease.smooth(t, 0.9F, 3.0F);
        for (int i = 0; i < 4; i++) { float a = t - hit(i); if (a >= 0) shake += (0.55F + 0.15F * i) * (float) Math.exp(-6.5 * a) * Mth.cos(a * 46); }
        Vec3 eye = crane.at(k).add(0, shake * 0.16, 0);
        View v = View.at(eye, at(Mth.lerp(k, -1.6F, 1.2F), eye.y - middle.y + Mth.lerp(up, -0.6F, 5.0F), 0), Mth.lerp(up, 53, 62));
        return new View(v.pos(), v.yaw() + shake * 0.2F, v.pitch() + shake * 0.9F, v.roll() + shake * 0.5F, v.fov()).breathe(t, 0.7F);
    }

    @Override protected float sun(float t) { return 23950 + t * 8; }

    @Override protected Look.Grade grade(float t) {
        float flash = 0.75F * (1 - Ease.out(t / 0.6F));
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
            // The petals of the buildings flew into the sun; here they come out of it again and become the letters.
            for (int i = 0; i < 560; i++) {
                int to = 1 + i % 4;
                float n = Ease.noise(i, 1), m = Ease.noise(i, 2), c = Ease.noise(i, 3), last = to < 4 ? hit(to) - FALL - 0.1F - 0.35F * n : 0.6F + 2.2F * n, k = (t - last) / (1.2F + 0.6F * m) + 1;
                if (k <= 0 || k >= 1) continue;
                float near = 1 - (1 - k) * (1 - k), a = i * 2.4F + 3.2F * k, r = (to < 4 ? 11 : 16 + 10 * m) * Mth.sin(k * Mth.PI * (to < 4 ? 1 : 0.6F));
                // The last ones pass the camera on all sides.
                Vec3 from = at(-3, 22, -120), goal = to < 4 ? at(left[to] + SIZE + Letters.width(to) * SIZE * m, HIGH * 0.62 + 9 * c, 1) : at((i / 4 % 2 == 0 ? -1 : 1) * (9 + 9 * m), 3 + 14 * c, 36);
                Vec3 p = from.lerp(goal, near).add(Math.sin(a) * 2, Math.cos(a) * r, Math.sin(a) * r);
                Vision.petal(s, i, p.x, p.y, p.z, t, 3.0F * Ease.out(k * 4) * Math.min(1, (1 - k) * 5));
            }
        }
        if (w.solid()) for (int i = 0; i < ROCKETS.length; i++) sparks(s, i, t);
        s.draw();
        Vec3 sun = Heaven.sun(sun(t));
        Heaven.burst(w, sun, 300, 230, t, 0xFFBE66, 0.4F + 0.1F * Ease.smooth(t, 1.5F, 3.5F));
        for (int i = 0; i < 4; i++) {
            Vec3 foot = at(left[i] + Letters.width(i) * SIZE / 2, 0.15, 1.5);
            Fx.ring(w, foot, 13, Ease.span(t, hit(i), hit(i) + 0.9F), Look.GOLD);
            Fx.burst(w, foot, 11, Ease.span(t, hit(i), hit(i) + 1.6F), 50, 0xFFC1D6);
        }
        for (Role r : ROLES) if (t > r.in - 0.5F && t < r.in + 0.7F) Fx.whirl(w, at(r.x, 0, r.z), 1.9F, (t - r.in + 0.5F) / 1.2F, 0xFFC1D6);
        for (float at : new float[] {2.5F, PARTY, GOT}) gleam(w, (t - at) / 1.2F);
        for (int i = 0; i < ROCKETS.length; i++) rocket(w, ROCKETS[i], i, t);
        Fx.drift(w, t, 130, 0xFFC1D6);
    }

    /** A sweep of light across the gold, from left to right. */
    private void gleam(WorldDraw w, float k) {
        if (w.solid() || k <= 0 || k >= 1) return;
        float at = Mth.lerp(k, -26, 24);
        for (int i = 0; i < 4; i++) for (int x = 0; x < Letters.width(i); x++) for (int y = 0; y < Letters.HIGH - 2; y++) {
            if (!Letters.gold(i, x, y)) continue;
            double x0 = left[i] + SIZE * (x + 1), x1 = x0 + SIZE, y0 = SIZE * (y + 1), y1 = y0 + SIZE, z = SIZE * 3 + 0.02;
            Fx.sheet(w, 0xFFF0C0, at(x0, y0, z), band(x0, y0, at), at(x1, y0, z), band(x1, y0, at), at(x1, y1, z), band(x1, y1, at), at(x0, y1, z), band(x0, y1, at));
        }
    }

    private static float band(double x, double y, float at) { float d = (float) (x + y * 0.55 - at) / 2.6F; return Math.max(0, 0.75F * (1 - d * d)); }

    private static final BlockState[][] BALL = {{Blocks.GOLD_BLOCK.defaultBlockState(), Blocks.RED_CONCRETE.defaultBlockState()}, {Blocks.PINK_CONCRETE.defaultBlockState(), Blocks.MAGENTA_CONCRETE.defaultBlockState()}, {Blocks.CYAN_CONCRETE.defaultBlockState(), Blocks.YELLOW_CONCRETE.defaultBlockState()}};
    private static final int SPARKS = 100;

    /** Where spark i of rocket n is, this long after the bang. */
    private static Vec3 spark(int n, int i, float a) {
        float v = 1 - 2 * (i + 0.5F) / SPARKS, flat = Mth.sqrt(1 - v * v), turn = i * 2.39996F, far = (i % 4 == 0 ? 5.5F : 10) * (1 - (float) Math.exp(-3.4 * a)) * (0.88F + 0.12F * Ease.noise(n, i));
        return new Vec3(Mth.cos(turn) * flat * far, v * far - 1.5 * a * a, Mth.sin(turn) * flat * far);
    }

    /** Small blocks in full colour: against a bright sky light alone could hardly be seen. */
    private void sparks(Swarm s, int n, float t) {
        float a = t - ROCKETS[n][0];
        if (a <= 0 || a > 1.9F) return;
        for (int i = 0; i < SPARKS; i++) {
            float size = 0.5F * (1 - a / (1.2F + 0.7F * Ease.noise(i, n)));
            if (size > 0.02F) s.block(BALL[n % 3][i % 4 == 0 ? 1 : 0], at(ROCKETS[n][1], ROCKETS[n][2], -11).add(spark(n, i, a)), i, a * 6 + i, size, Swarm.BRIGHT);
        }
    }

    /** Up with a trail, and then a ball of sparks that sinks and goes out. */
    private void rocket(WorldDraw w, float[] r, int n, float t) {
        float a = t - r[0];
        if (w.solid() || a < -0.6F || a > 2.2F) return;
        Vec3 top = at(r[1], r[2], -11);
        int rgb = SPARK[n % 3];
        if (a < 0) {
            for (int i = 0; i < 9; i++) {
                float k = Ease.out(1 + (a - i * 0.025F) / 0.6F);
                if (a - i * 0.025F > -0.6F) Fx.glow(w, at(r[1] + 1.5 * (1 - k), r[2] * k, -11), 0.5F - 0.04F * i, 0xFFE0A0, 0.9F - 0.09F * i);
            }
            return;
        }
        Fx.glow(w, top, 11, rgb, 0.8F * (float) Math.exp(-6 * a));
        Fx.burst(w, top, 9, a / 2.2F, 60, rgb);
        for (int i = 0; i < SPARKS; i++) {
            float light = 1 - a / (1.2F + 0.7F * Ease.noise(i, n));
            for (int j = 0; j < 3 && light > 0; j++) Fx.glow(w, top.add(spark(n, i, Math.max(0, a - j * 0.06F))), 0.75F - 0.15F * j, j == 0 ? 0xFFF4DC : rgb, light * (1 - 0.3F * j) * (a > 0.7F ? 0.6F + 0.4F * Mth.sin(a * 40 + i * 3) : 1));
        }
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
        float big = 1.5F, line = height * 0.822F;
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
