package dev.skm4.intro.client.scene;

import dev.skm4.intro.client.Moves;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.sounds.SoundEvents;
import java.util.function.Consumer;
import dev.skm4.intro.client.Score;
import dev.skm4.intro.client.Actor;
import dev.skm4.intro.client.Bits;
import dev.skm4.intro.client.Build;
import dev.skm4.intro.client.Dais;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Fx;
import dev.skm4.intro.client.Heaven;
import dev.skm4.intro.client.Letters;
import dev.skm4.intro.client.Lit;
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
    private Actor stranger;
    private Lit lit;

    private record Role(String skin, boolean slim, double x, double z, float in) {}
    /** A school photo: the two principals upright in the middle, lively pupils left and right of them. Close to the camera, below the letters. */
    private static final Role[] ROLES = {
            new Role("mona", true, -0.72, 23.6, 2.22F), new Role("melly", true, 0.72, 23.6, 2.78F),
            new Role("pupil_a", false, -4.9, 22.7, 3.33F), new Role("pupil_b", true, -3.5, 23.1, 3.61F), new Role("pupil_g", false, -2.2, 23.3, 3.89F),
            new Role("pupil_c", false, 2.2, 23.3, 3.47F), new Role("pupil_d", true, 3.5, 23.1, 3.75F), new Role("pupil_f", true, 4.9, 22.7, 4.03F)};
    /** The rest of the school behind them. They come running from both sides. */
    private static final int CROWD = 52;
    private static final String[] SKINS = {"pupil_g", "pupil_b", "pupil_e", "pupil_d", "pupil_a", "pupil_f", "pupil_c"};
    private Actor[] crowd = new Actor[0];

    /** Somebody stands on the M, dark against the sun. Nobody says who. */
    private static final int PERCH = 2;
    private static final float CROWN = 7.35F, AWAY = 10.15F;
    /** The crowd slows down for so long, in seconds. */
    private static final float BRAKE = 0.6F;

    /** On the beats: the first of them for everybody, then a few more. Time, place from left to right, height. */
    private static final float[][] ROCKETS = {{5.556F, -28, 15}, {5.695F, 29, 16}, {6.667F, 9, 20}, {7.222F, -30, 13}, {7.778F, 31, 14}, {8.333F, -10, 20}, {8.889F, 28, 17}, {9.028F, -27, 17}, {9.722F, 2, 20}};
    private static final int[] SPARK = {0xFFC23A, 0xFF6FA0, 0x6FD6E8};
    private static final float PARTY = ROCKETS[0][0], LATER = 6.667F, FLIP = 8.889F, FIVE = 7.778F;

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
        crane = Rail.through(at(-6.5, 2.4, 34.6), at(-4.2, 2.9, 34.0), at(-2.2, 3.1, 33.0), at(-0.4, 3.2, 31.8), at(1.3, 3.3, 30.9));
    }

    @Override protected void enter() {
        built = coming.join();
        cast = new Actor[ROLES.length];
        for (int i = 0; i < cast.length; i++) cast[i] = set.cast.actor(ROLES[i].skin, ROLES[i].slim);
        crowd = new Actor[CROWD];
        for (int i = 0; i < CROWD; i++) crowd[i] = set.cast.actor(SKINS[i * 3 % 7], i * 3 % 7 % 2 == 1);
        stranger = set.cast.actor("stranger", false);
        lit = new Lit("stranger");
    }

    @Override protected void leave() {
        if (built != null) for (Build b : built) b.close();
        built = null;
        cast = crowd = new Actor[0];
        stranger = null;
        if (lit != null) lit.close();
        lit = null;
    }

    /** How high somebody is at t who jumps off at each of these times. See Moves.leaps for the body. */
    private static float jumps(float t, float high, float air, float... at) {
        float hop = 0;
        for (float a : at) hop += Moves.hop(t - a, air, high);
        return hop;
    }

    /** Turned away by so many degrees while k is 1, in little steps on the spot. there: still on the way to it, not back. */
    private static Consumer<PlayerModel<?>> away(float k, float all, boolean there, Consumer<PlayerModel<?>> does) { return there ? Moves.turn(all * k, all, does) : Moves.turn(all * (k - 1), -all, does); }

    @Override protected void pose(float t) {
        Vec3 eye = camera(t).pos();
        for (int i = 0; i < cast.length; i++) {
            Role r = ROLES[i];
            float a = t - r.in;
            // Not in the picture before that.
            if (a < 0) { cast[i].away(); continue; }
            Consumer<PlayerModel<?>> idle = Moves.idle(t, i * 1.7F), does = idle;
            float hop = 0;
            float yaw = Mth.rotLerp(0.6F, YAW, View.at(at(r.x, 0, r.z), eye, 0).yaw()), lean = 0, party = Ease.window(t, PARTY - 0.15F, PARTY + 0.1F, PARTY + 0.9F, PARTY + 1.1F);
            Vec3 look = eye;
            switch (i) {
                case 0 -> {
                    // A calm wave, hands on the hips, and a nod to the other one.
                    does = Moves.mix(Moves.both(idle, Moves.hips()), Moves.both(idle, Moves.wave(t * 0.5F)), Ease.window(t, 3.7F, 4.2F, 6.0F, 6.6F));
                    float to = Ease.window(t, 7.5F, 7.9F, 8.7F, 9.1F), nod = Ease.window(t, 8.0F, 8.2F, 8.25F, 8.5F);
                    if (to > 0) look = eye.lerp(at(ROLES[1].x, 1.62 - 0.35 * nod, ROLES[1].z + 0.5), to);
                }
                case 1 -> {
                    // Looks up at the fireworks with his hands on his hips, nods back, and waves at the end.
                    float sky = Ease.window(t, PARTY + 0.1F, PARTY + 0.6F, 7.1F, 7.6F), to = Ease.window(t, 7.6F, 8.0F, 8.8F, 9.2F), nod = Ease.window(t, 8.3F, 8.5F, 8.55F, 8.8F);
                    does = Moves.mix(Moves.both(idle, Moves.hips()), Moves.both(idle, Moves.waveLeft(t * 0.5F)), Ease.window(t, 8.9F, 9.4F, 11, 12));
                    if (sky > 0) look = eye.lerp(eye.add(0, 5, 0), sky);
                    if (to > 0) look = eye.lerp(at(ROLES[0].x, 1.62 - 0.35 * nod, ROLES[0].z + 0.5), to);
                }
                case 2 -> {
                    // A somersault, because he can.
                    float over = Ease.smooth(t, FLIP + 0.04F, FLIP + 0.62F), tuck = Ease.window(t, FLIP, FLIP + 0.2F, FLIP + 0.42F, FLIP + 0.66F);
                    does = Moves.mix(Moves.mix(Moves.both(idle, wave(t, Ease.window(t, 4.3F, 4.6F, PARTY - 0.4F, PARTY - 0.1F))), Moves.both(idle, Moves.cheer(t)), party), Moves.dance(t - LATER, 1), Ease.window(t, LATER, LATER + 0.4F, FLIP - 0.6F, FLIP - 0.3F));
                    does = Moves.mix(Moves.leaps(Moves.mix(does, Moves.both(idle, Moves.cheer(t)), Ease.smooth(t, FLIP + 0.7F, FLIP + 1)), t, 0.66F, FLIP), Moves.tuck(1), tuck);
                    does = Moves.leaps(does, t, 0.5F, PARTY + 0.1F);
                    hop = t < LATER ? jumps(t, 0.5F, 0.5F, PARTY + 0.1F) : jumps(t, 1.25F, 0.66F, FLIP);
                    lean = 360 * over;
                }
                case 3 -> {
                    // Turns round to the fireworks and shows them to everybody.
                    float round = Ease.window(t, PARTY + 0.1F, PARTY + 0.7F, 8.1F, 8.8F);
                    does = Moves.mix(Moves.mix(idle, Moves.both(idle, Moves.raise()), round), Moves.both(idle, Moves.clap(t)), Ease.smooth(t, 8.7F, 9));
                    does = away(round, 150, t < 7, does);
                    yaw += 150 * round;
                    if (round > 0.4F) look = at(-9, 17, -6);
                }
                case 4 -> {
                    does = Moves.leaps(Moves.mix(Moves.mix(Moves.both(idle, Moves.clap(t)), Moves.both(idle, Moves.cheer(t)), party), Moves.dance(t - LATER, 0), Ease.smooth(t, LATER, LATER + 0.5F)), t, 0.5F, PARTY + 0.04F);
                    hop = jumps(t, 0.45F, 0.5F, PARTY + 0.04F);
                }
                case 5, 6 -> {
                    // These two slap hands, then they dance.
                    int side = i == 5 ? 1 : -1;
                    float five = Ease.window(t, FIVE - 0.45F, FIVE - 0.04F, FIVE + 0.3F, FIVE + 0.7F);
                    does = Moves.mix(Moves.both(idle, i == 5 ? Moves.clap(t) : wave(t, Ease.window(t, 4.4F, 4.7F, 7.0F, 7.3F))), Moves.both(idle, Moves.cheer(t)), party);
                    does = Moves.mix(Moves.mix(does, Moves.both(idle, slap(i == 6)), five), Moves.dance(t - FIVE, i == 5 ? 2 : 0), Ease.smooth(t, FIVE + 0.6F, FIVE + 1));
                    // They lean into it, and the blow goes through both.
                    does = away(five, -side * 62, t < FIVE + 0.1F, Moves.both(does, Moves.both(Moves.stoop(0.22F * five, 0), Moves.stamp(0, five * Moves.wobble(t - FIVE)))));
                    yaw -= side * 62 * five;
                    does = Moves.leaps(does, t, 0.5F, PARTY + 0.02F + 0.06F * (i - 5));
                    hop = jumps(t, 0.45F, 0.5F, PARTY + 0.02F + 0.06F * (i - 5));
                    if (five > 0.3F) look = at(ROLES[11 - i].x, 1.65, ROLES[11 - i].z);
                }
                default -> {
                    does = Moves.both(idle, wave(t, Ease.window(t, 4.9F, 5.2F, 10.8F, 11)));
                    float[] at = {PARTY + 0.03F, LATER + Moves.BEAT, FLIP};
                    does = Moves.leaps(does, t, 0.42F, at);
                    hop = jumps(t, 0.4F, 0.42F, at);
                }
            }
            // Out of the petals with a hop, arms out, down into the knees.
            if (a < 1.1F) {
                does = Moves.mix(Moves.fall(t), Moves.mix(Moves.leap(a, 0.42F), does, Ease.smooth(a, 0.8F, 1.1F)), Ease.smooth(a, 0.1F, 0.32F));
                hop = a < 0.42F ? 1.5F * (1 - a / 0.42F) * (1 + 1.6F * a / 0.42F) : 0;
            }
            cast[i].put(at(r.x, hop, r.z), yaw).gesture(does).squash(1).lookAt(look);
            cast[i].turn(lean, 0, 0, lean > 0 && lean < 360 ? 0.9F : 0);
            // The world up here is dark at this hour. They are drawn below in the light of the film.
            cast[i].setInvisible(true);
        }
        for (int i = 0; i < crowd.length; i++) {
            float n = Ease.noise(i, 61), there = arrives(i), run = there - t;
            if (t < there - 2) { crowd[i].away(); continue; }
            double x = seatX(i), z = seatZ(i), far = run <= 0 ? 0 : run < BRAKE ? 7.4 * run * run / (2 * BRAKE) : 7.4 * (run - BRAKE / 2), from = x + Math.signum(x) * far;
            boolean flag = banner(i);
            // They run in, slow down in a few steps, and turn to the camera when they are there.
            float faces = View.at(at(x, 0, z), eye, 0).yaw(), comes = YAW + (x > 0 ? 90 : -90), all = Mth.wrapDegrees(faces - comes), done = all * Ease.smooth(run, 0.12F, -0.42F), yaw = comes + done, going = Ease.smooth((float) far, 1.1F, 2.2F), cheer = Ease.window(t, PARTY - 0.1F + 0.03F * (float) Math.abs(x), PARTY + 0.2F + 0.03F * (float) Math.abs(x), PARTY + 1.2F + n, PARTY + 1.8F + n);
            // Then a wave goes through all of them, from left to right.
            float wave = 7.9F + 0.055F * ((float) x + 16), up = Ease.window(t, wave - 0.25F, wave, wave + 0.2F, wave + 0.6F);
            Consumer<PlayerModel<?>> idle = Moves.idle(t, i * 1.3F), does = i % 4 == 0 ? Moves.both(idle, Moves.clap(t)) : i % 4 == 1 ? Moves.both(idle, Moves.wave(t + i)) : i % 4 == 2 ? Moves.dance(t - PARTY, i % 3) : idle;
            does = Moves.mix(does, Moves.both(idle, Moves.cheer(t + n)), Math.max(cheer, up));
            float[] at = {PARTY + 0.03F * (float) Math.abs(x), wave - 0.1F};
            if (!flag) does = Moves.leaps(does, t, 0.5F, at);
            // The steps begin some way out, so that nobody starts to walk in the picture.
            does = Moves.turn(done, all, Moves.steps(5.7F - (float) far, 5.7F, 0, does));
            does = Moves.mix(does, Moves.run(-(float) far + 10.3F), going);
            if (flag) does = Moves.both(does, Moves.pole());
            crowd[i].put(at(from, flag ? 0 : jumps(t, 0.45F + 0.2F * n, 0.5F, at), z), yaw).gesture(does);
            if (run < 0.15F) crowd[i].lookAt(cheer > 0.4F && n > 0.5F ? eye.add(0, 6, 0) : eye);
            crowd[i].setInvisible(true);
        }
        if (t < AWAY) {
            // He rides down on the letter, stands and watches, and once a hand goes to the crown.
            float hand = Ease.window(t, CROWN, CROWN + 0.45F, CROWN + 1.0F, CROWN + 1.5F), nod = Ease.window(t, CROWN + 0.4F, CROWN + 0.65F, CROWN + 0.7F, CROWN + 1.0F);
            stranger.put(perch(t), YAW + 14).look(YAW + 14 - 20 * Mth.sin(t * 0.6F) * (1 - hand), 10 + 16 * nod);
            // The landing goes through the knees.
            var stands = Moves.both(Moves.idle(t, 3), Moves.stamp(Ease.window(t - hit(PERCH), -0.5F, -0.3F, -0.1F, 0), Moves.wobble(t - hit(PERCH))));
            stranger.gesture(Moves.mix(stands, Moves.both(stands, m -> { m.rightArm.xRot = -2.42F; m.rightArm.yRot = -0.46F; m.rightArm.zRot = -0.06F; }), hand));
            stranger.setInvisible(true);
        } else stranger.away();
    }

    /** Five rows with room for the ones in front. */
    private static double seatX(int i) { int row = i % 4, n = i / 4, side = n % 2 == 0 ? 1 : -1; return side * (1.1 + (n / 2) * 2.25 + 0.55 * row % 1.3 + 0.7 * Ease.noise(i, 62)); }
    private static double seatZ(int i) { return 19.4 - 2.5 * (i % 4) - 0.9 * Ease.noise(i, 63); }
    private static float arrives(int i) { return 3.1F + 1.9F * Ease.noise(i, 64); }
    private static boolean banner(int i) { return i == 13 || i == 22 || i == 35 || i == 44; }

    /** On top of the letter, wherever it is just now. */
    private Vec3 perch(float t) {
        float a = t - hit(PERCH);
        return at(left[PERCH] + Letters.width(PERCH) * SIZE * 0.5 + 2.35, height(a) + Letters.HIGH * SIZE * tall(a), 0.4);
    }

    /** Everybody but the one on the letter, in the morning light of the film. */
    private void people(WorldDraw w) {
        var pose = w.pose();
        for (Actor a : java.util.stream.Stream.concat(java.util.Arrays.stream(crowd), java.util.Arrays.stream(cast)).toList()) {
            if (a.getY() < middle.y - 5) continue;
            Vec3 p = a.position().subtract(w.cam());
            a.setInvisible(false);
            try {
                net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().render(a, p.x, p.y, p.z, a.getYRot(), 1, pose, w.buffers(), net.minecraft.client.renderer.LightTexture.pack(13, 15));
            } finally {
                a.setInvisible(true);
            }
        }
    }

    /** Waves with the right hand as strongly as k says. */
    private static Consumer<PlayerModel<?>> wave(float t, float k) { return Moves.mix(m -> { }, Moves.wave(t), k); }

    /** One hand up for a high five. */
    private static Consumer<PlayerModel<?>> slap(boolean right) { return m -> { var a = right ? m.rightArm : m.leftArm; a.xRot = -2.15F; a.yRot = a.zRot = 0; }; }

    @Override protected View camera(float t) {
        float go = (t + 0.4F) / (length + 0.5F), k = 0.3F * Ease.glide(go) + 0.7F * go, shake = 0, up = 1 - Ease.smooth(t, 0.9F, 3.0F);
        for (int i = 0; i < 4; i++) { float a = t - hit(i); if (a >= 0) shake += (0.55F + 0.15F * i) * (float) Math.exp(-6.5 * a) * Mth.cos(a * 46); }
        Vec3 eye = crane.at(k).add(0, shake * 0.16, 0);
        View v = View.at(eye, at(Mth.lerp(k, -1.4F, 0.5F), eye.y - middle.y + Mth.lerp(up, -2.5F, 5.0F), 0), Mth.lerp(up, 53, 62));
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
            // Where he stood a few petals are left.
            for (int i = 0; i < 22 && t > AWAY - 0.06F; i++) {
                float k = (t - AWAY + 0.06F) / (0.7F + 0.5F * Ease.noise(i, 71)), a = i * 2.4F + 2 * k;
                Vec3 p = perch(t).add(Mth.sin(a) * (0.3 + 1.6 * k), 0.1 + 1.8 * i / 22 + 1.1 * k, Mth.cos(a) * (0.3 + 1.6 * k));
                if (k < 1) Vision.petal(s, i, p.x, p.y, p.z, t, 1.7F * (1 - k * k));
            }
            // The petals of the buildings flew into the sun; here they come out of it again and become the letters.
            for (int i = 0; i < 560; i++) {
                int to = 1 + i % 4;
                float n = Ease.noise(i, 1), m = Ease.noise(i, 2), c = Ease.noise(i, 3), last = to < 4 ? hit(to) - FALL - 0.1F - 0.35F * n : 0.6F + 2.2F * n, k = (t - last) / (1.2F + 0.6F * m) + 1;
                if (k <= 0 || k >= 1) continue;
                float near = 1 - (1 - k) * (1 - k), a = i * 2.4F + 3.2F * k, r = (to < 4 ? 11 : 16 + 10 * m) * Mth.sin(k * Mth.PI * (to < 4 ? 1 : 0.6F));
                // The last ones pass the camera on all sides.
                Vec3 from = at(-3, 22, -120), goal = to < 4 ? at(left[to] + SIZE + Letters.width(to) * SIZE * m, HIGH * 0.62 + 9 * c, 1) : at((i / 4 % 2 == 0 ? -1 : 1) * (9 + 9 * m), 3 + 14 * c, 36);
                Vec3 p = from.lerp(goal, near).add(Math.sin(a) * 2, Math.cos(a) * r, Math.sin(a) * r);
                Vision.petal(s, i, p.x, p.y, p.z, t, (to < 4 ? 3.0F : 2.6F - 1.9F * k) * Ease.out(k * 4) * Math.min(1, (1 - k) * 5) * lens(p));
            }
        }
        if (w.solid()) for (int i = 0; i < ROCKETS.length; i++) sparks(s, i, t);
        s.draw();
        if (w.solid()) {
            people(w);
            if (t < AWAY && lit != null) {
                lit.from = new Vec3(0, 1, 0);
                lit.edge = 0.32F;
                lit.dim = 0;
                lit.crown = 0.12F + 0.5F * Ease.window(t, CROWN + 0.2F, CROWN + 0.45F, CROWN + 0.9F, CROWN + 1.3F);
                lit.draw(w, stranger, 1);
            }
        }
        Vec3 sun = Heaven.sun(sun(t));
        Heaven.burst(w, sun, 300, 230, t, 0xFFBE66, 0.4F + 0.1F * Ease.smooth(t, 1.5F, 3.5F));
        for (int i = 0; i < 4; i++) {
            Vec3 foot = at(left[i] + Letters.width(i) * SIZE / 2, 0.15, 1.5);
            Fx.ring(w, foot, 13, Ease.span(t, hit(i), hit(i) + 0.9F), Look.GOLD);
            Fx.burst(w, foot, 11, Ease.span(t, hit(i), hit(i) + 1.6F), 50, 0xFFC1D6);
        }
        for (int i = 0; i < ROLES.length; i++) {
            Role r = ROLES[i];
            if (t > r.in - 0.5F && t < r.in + 0.7F) Fx.whirl(w, at(r.x, 0, r.z), 1.9F, (t - r.in + 0.5F) / 1.2F, 0xFFC1D6);
            if (t > r.in) { float high = (float) (cast[i].getY() - middle.y); Fx.shadow(w, at(r.x, 0.01, r.z), 0.75F, 0.6F * Ease.span(t, r.in, r.in + 0.4F) / (1 + high)); }
        }
        for (int i = 0; i < crowd.length; i++) if (t > arrives(i) - 2) {
            Vec3 p = crowd[i].position();
            Fx.shadow(w, new Vec3(p.x, middle.y + 0.01, p.z), 0.7F, 0.5F / (1 + (float) (p.y - middle.y)));
            if (banner(i)) { float yaw = crowd[i].yBodyRot; Bits.banner(w, p.add(Vec3.directionFromRotation(0, yaw).scale(0.45)).add(0, 1.25, 0), yaw, t + i, 0.16F, net.minecraft.client.renderer.LightTexture.pack(13, 15)); }
        }
        for (float at : new float[] {2.5F, PARTY, FLIP}) gleam(w, (t - at) / 1.2F);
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

    /** How high a letter is, a seconds after it hits the ground. */
    private static float height(float a) { float k = 1 + a / FALL; return a >= 0 ? 0 : HIGH * (1 - Math.max(0, k) * Math.max(0, k)) + 0.8F * Mth.sin(Math.min(0, k) * 2); }

    /** Long while it falls, flat when it lands, then it springs until it is still. */
    private static float tall(float a) { return a >= 0 ? 1 - 0.30F * (float) Math.exp(-7.5 * a) * Mth.cos(a * 17) : 1 + 0.14F * Math.max(0, 1 + a / FALL); }

    private void letter(WorldDraw w, int i, float t) {
        float a = t - hit(i), y = height(a), tall = tall(a), broad = 1 / Mth.sqrt(tall);
        Vec3 at = at(left[i] + SIZE, y, 0), foot = at(left[i] + Letters.width(i) * SIZE / 2, y, 0).subtract(w.cam());
        w.pose().pushPose();
        w.pose().translate(foot.x, foot.y, foot.z);
        w.pose().scale(broad, tall, broad);
        w.pose().translate(-foot.x, -foot.y, -foot.z);
        built[i].draw(w, at, YAW, SIZE, i == 0 ? 1 : Ease.span(t, hit(i) - 2.0F, hit(i) - FALL - 0.05F), 0, GATHER);
        w.pose().popPose();
    }

    /** What flies past the lens gets smaller there: a single petal must not fill the picture. */
    private static float lens(Vec3 at) { return Ease.smooth((float) at.distanceTo(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()), 2.5F, 7); }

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
            Vec3 at = at(left[letter] + half + side * (half + out * 0.7F), y, (i % 2 == 0 ? 1.8 + out : -1.8 - out * 0.6F));
            if (size * lens(at) > 0.02F) s.block(what[cloud ? 2 + i % 2 : i % 2], at, i, t * (3 + 5 * m), size * lens(at), Swarm.DAY);
        }
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        // The name bigger and a little higher than the season under it.
        var pose = g.pose();
        float big = 1.3F, line = height * 0.835F;
        pose.pushPose();
        pose.translate(width / 2F, line + height * 0.008F, 0);
        pose.scale(big, big, 1);
        pose.translate(-width / 2F, -line, 0);
        Titles.line(g, Component.translatable("skm4intro.title.name"), t, 3.2F, 10.4F, width, height, 0.4F);
        pose.popPose();
        pose.pushPose();
        pose.translate(0, height * 0.056F, 0);
        Titles.line(g, Component.translatable("skm4intro.title.season"), t, 4.3F, 10.4F, width, height, 0);
        pose.popPose();
    }
}
