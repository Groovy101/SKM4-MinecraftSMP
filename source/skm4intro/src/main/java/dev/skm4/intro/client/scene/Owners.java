package dev.skm4.intro.client.scene;

import dev.skm4.intro.client.*;
import dev.skm4.intro.client.Bits.Box;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** The two principals lead a group of pupils up a ridge, out of the evening sun and to a lookout. Four shots: the empty trail, Mona, Melly, and everybody at the top: the whole school follows them with lanterns, and more of them rise into the sky. */
public final class Owners extends Scene {
    /** Mona's staff hits the ground together with the music, a few pictures after the cut. */
    private static final float HIT = 2.61F, MONA = HIT - 0.11F, MELLY = 3 * Film.BAR, ALL = 4 * Film.BAR;
    /** One whole cycle of walking, see Moves.walk. */
    private static final float STRIDE = Moves.STRIDE;

    /** staff, pole (the banner), light, jogs or nothing: what this one does with the arms. back, side: the place in the line behind the first two. x, z: the place at the lookout, reached after so many seconds of the last shot. */
    private record Hiker(String skin, boolean slim, String gear, double back, double side, double x, double z, float there, float seed, Warp.Prop pack) {}

    private static final Hiker[] GROUP = {
            new Hiker("mona", true, "staff", 0, 0.78, 2.7, 0.85, 2.6F, 0, null),
            new Hiker("melly", true, "light", 0, -0.78, 2.65, -0.85, 2.65F, 3, null),
            new Hiker("pupil_a", false, "pole", 2.0, 0.2, 0.2, -0.45, 2.8F, 1, Bits.pack(new Box(Blocks.BROWN_WOOL, 0, 1, 0, 7, 8, 3.5F), new Box(Blocks.BROWN_TERRACOTTA, 0, 4, 3.5F, 5, 4, 1.2F), new Box(Blocks.RED_WOOL, 0, -2.3F, 2.1F, 12, 3, 3))),
            new Hiker("pupil_b", true, "staff light", 4.7, -1.3, 1.5, -3.1, 3.0F, 2, Bits.pack(new Box(Blocks.GREEN_WOOL, 0, 1.5F, 0, 6.5F, 7, 3), new Box(Blocks.ORANGE_WOOL, 0, -2, 2.1F, 11.5F, 2.8F, 2.8F))),
            new Hiker("pupil_c", false, "staff", 3.4, 1.35, 1.0, 2.35, 2.9F, 4, Bits.pack(new Box(Blocks.BARREL, 0, 1, 0.1F, 10.5F, 9, 6), new Box(Blocks.CYAN_WOOL, 0, -2, 2.1F, 12, 2.8F, 2.8F))),
            new Hiker("pupil_d", true, "staff", 7.4, -1.2, -1.0, -2.3, 3.45F, 5, Bits.pack(new Box(Blocks.SPRUCE_PLANKS, 0, -0.5F, 0.2F, 11, 12, 1), new Box(Blocks.IRON_BLOCK, 0, 4.8F, 1.2F, 2.4F, 2.4F, 0.7F))),
            new Hiker("pupil_f", true, "waves", 6.1, 1.3, -0.9, 3.4, 3.2F, 6, Bits.pack(new Box(Blocks.YELLOW_WOOL, 0, 1.5F, 0, 6.5F, 7.5F, 3.2F), new Box(Blocks.BROWN_TERRACOTTA, 0, 4.5F, 3.2F, 4.5F, 3.5F, 1))),
            new Hiker("pupil_g", false, "staff", 8.7, -0.1, -0.2, -4.4, 3.6F, 7, Bits.pack(new Box(Blocks.BROWN_WOOL, 0, 1, 0, 7, 8, 3.2F), new Box(Blocks.LIME_WOOL, 0, -2.2F, 2.1F, 12, 3, 3))),
            new Hiker("pupil_e", false, "jogs", 11.2, 0.9, -2.6, 2.0, 3.4F, 8, Bits.pack(new Box(Blocks.CRAFTING_TABLE, 0, 0.5F, 0.1F, 11, 10, 7), new Box(Blocks.RED_WOOL, 0, -2.6F, 2.1F, 13, 3, 3.5F)))};

    /** The way of one person through one shot, seen from the ridge. */
    private static final class Way {
        final Rail rail;
        final float end;
        private static final float BRAKE = 0.9F;

        /** end: when they stand; 0 if they are still walking when the shot is over. */
        Way(float end, Vec3... p) { rail = Rail.through(p); this.end = end; }

        /** Blocks walked after u seconds: at an even pace, and gently to a stop. */
        float far(float u) {
            float v = rail.length / (end - BRAKE / 2), slow = Math.max(0, u - (end - BRAKE));
            return u >= end ? rail.length : v * u - v * slow * slow / (2 * BRAKE);
        }
        Vec3 at(float u) { return rail.at(far(u) / rail.length); }
        float pace(float u) { return (far(u + 0.02F) - far(u - 0.02F)) / 0.04F; }
    }

    /** All the others: two in a row, with a light, and a banner now and then. */
    private static final int FOLLOW = 46;
    private static final String[] SKINS = {"pupil_g", "pupil_b", "pupil_e", "pupil_d", "pupil_a", "pupil_f", "pupil_c"};
    private final Actor[] school = new Actor[FOLLOW];

    private Ridge ridge;
    private Air.Horizon horizon;
    private final Way[][] ways = new Way[3][GROUP.length];
    private final Actor[] cast = new Actor[GROUP.length];

    public Owners(float from, float to) { super("owners", from, to); }

    private static int shot(float t) { return t < MONA ? 0 : t < MELLY ? 1 : t < ALL ? 2 : 3; }
    private static final float[] BEGUN = {0, MONA, MELLY, ALL};

    @Override protected void prepare() {
        ridge = new Ridge(set.stage);
        horizon = new Air.Horizon(set.stage);
        for (int i = 0; i < GROUP.length; i++) {
            Hiker h = GROUP[i];
            // Up the slope, all at the same pace. The rail is longer than the shot.
            Vec3[] up = new Vec3[7];
            for (int j = 0; j < up.length; j++) { double x = -16.2 + j * 2 - h.back; up[j] = new Vec3(x, 0, Ridge.bend(x) + h.side); }
            ways[0][i] = new Way(5.45F, up);
            // While the two of them look ahead, the others come up behind them.
            double x = -8.4 - 0.55 * h.back, z = h.gear.equals("pole") ? -1.5 : h.side * 1.5 + (i % 2 == 0 ? -0.5 : 0.8);
            if (i > 1) ways[1][i] = new Way(6.0F, new Vec3(x - 6.5, 0, Ridge.bend(x - 6.5) + h.side), new Vec3(x - 3, 0, Ridge.bend(x - 3) + (h.side + z) / 2), new Vec3(x, 0, z));
            double from = -0.6 - h.back;
            ways[2][i] = i < 2 ? new Way(h.there, new Vec3(from, 0, h.side), new Vec3(h.x, 0, h.z)) : new Way(h.there, new Vec3(from, 0, h.side), new Vec3(Mth.lerp(0.5, from, h.x), 0, Mth.lerp(0.3, h.side, h.z)), new Vec3(h.x - 0.9, 0, Mth.lerp(0.85, h.side, h.z)), new Vec3(h.x, 0, h.z));
        }

        Vec3 top = ridge.at(-5, 0, 0);
        cue(0, () -> Score.sound(SoundEvents.ELYTRA_FLYING, 0.75F, 0.09F));
        cue(0.35F, () -> Score.sound(SoundEvents.GOAT_HORN_SOUND_VARIANTS.getFirst().value(), ridge.at(-16, 0, 0), 0.8F, 0.5F));
        for (int i = 0; i < 5; i++) cue(0.25F + i * 0.5F, () -> Score.sound(SoundEvents.GRAVEL_STEP, ridge.at(-9, 0, 0), 0.85F, 0.35F));
        cue(HIT, () -> {
            Score.sound(SoundEvents.BELL_BLOCK, top, 0.5F, 0.8F);
            Score.sound(SoundEvents.WOOD_PLACE, top, 0.6F, 1);
            Score.sound(SoundEvents.MACE_SMASH_GROUND, top, 0.7F, 0.45F);
        });
        for (int i = 0; i < 3; i++) cue(MELLY + 0.08F + i * 0.28F, () -> Score.sound(SoundEvents.GRASS_STEP, top, 1, 0.6F));
        cue(MELLY + 0.4F, () -> Score.sound(SoundEvents.SPYGLASS_USE, top, 1, 0.8F));
        cue(MELLY + 1.15F, () -> Score.sound(SoundEvents.SPYGLASS_STOP_USING, top, 0.9F, 0.7F));
        cue(ALL, () -> Score.sound(SoundEvents.BELL_BLOCK, top, 0.6F, 0.45F));
        for (int i = 0; i < 15; i++) {
            int n = i;
            cue(ALL + 0.05F + i * 0.2F, () -> {
                Score.sound(n % 3 == 0 ? SoundEvents.GRAVEL_STEP : SoundEvents.GRASS_STEP, ridge.at(n % 4 - 2, 0, 0), 0.85F + n % 4 * 0.08F, 0.5F);
                if (n % 5 == 1) Score.sound(SoundEvents.BAMBOO_WOOD_HIT, ridge.at(0, 0, 0), 0.7F, 0.45F);
            });
        }
        cue(ALL + 2.75F, () -> Score.sound(SoundEvents.WOOD_PLACE, ridge.at(2, 0, 0), 0.6F, 0.7F));
    }

    @Override protected void enter() {
        for (int i = 0; i < GROUP.length; i++) cast[i] = set.cast.actor(GROUP[i].skin, GROUP[i].slim);
        for (int i = 0; i < FOLLOW; i++) school[i] = set.cast.actor(SKINS[i % 7], i % 7 % 2 == 1);
        ridge.warm();
        horizon = horizon.now(set.stage);
    }

    @Override protected void leave() { ridge.close(); }

    @Override protected View camera(float t) {
        int n = shot(t);
        float u = t - BEGUN[n];
        View v = switch (n) {
            case 0 -> {
                float k = Ease.glide(u / MONA);
                yield see(4.4 - 1.5 * k, 0.5 + 0.35 * k, 2.0 - 0.4 * k, -9, 1.5 + 0.35 * k, -1.7, 44);
            }
            case 1 -> {
                // From the foot of the staff up to him, and then only a little nearer.
                float up = Ease.smooth(u, 0.45F, 1.75F), k = Ease.glide(u / (MELLY - MONA));
                yield see(Mth.lerp(up, -2.75, -1.85) + 0.3 * k, Mth.lerp(up, 0.3, 0.95) + 0.12 * k, Mth.lerp(up, 0.75, 1.0) - 0.15 * k, Mth.lerp(up, -4.4, -5), Mth.lerp(up, 0.3, 1.5), Mth.lerp(up, 0.35, -0.62), 43 - 2 * k);
            }
            case 2 -> {
                float k = Ease.glide(u / (ALL - MELLY));
                yield see(-0.75 - 0.35 * k, 1.12 + 0.08 * k, 1.35 - 0.2 * k, -5, 1.36, -1.0, 42);
            }
            default -> {
                // From the side, where the whole line can be seen winding up the trail, around and down to the feet of those who arrive.
                float x = Ease.clamp(u / 4), k = x * x * (3 - 2 * x), on = Ease.glide(u / (length - ALL));
                yield see(Mth.lerp(k, 6.6, 8.6) - 0.5 * on, Mth.lerp(k, 3.2, 0.8), Mth.lerp(k, 7.8, 1.6) - 0.1 * on, Mth.lerp(k, -3.8, 2.2), Mth.lerp(k, 0.1, 1.5), Mth.lerp(k, -0.2, 0), Mth.lerp(k, 49, 43));
            }
        };
        // The ground answers the staff.
        float dt = t - HIT, shake = dt > 0 ? (float) Math.exp(-6 * dt) : 0;
        return new View(v.pos(), v.yaw() + shake * 0.35F * Mth.sin(dt * 39 + 1), v.pitch() + shake * 0.9F * Mth.sin(dt * 47), v.roll(), v.fov()).breathe(t, 0.8F);
    }

    private View see(double x, double y, double z, double ax, double ay, double az, float fov) { return View.at(ridge.at(x, y, z), ridge.at(ax, ay, az), fov); }

    private static final float EAST = -90;

    @Override protected void pose(float t) {
        int n = shot(t);
        float u = t - BEGUN[n];
        for (int i = 0; i < GROUP.length; i++) {
            if (n == 0) walk(i, ways[0][i], t, u);
            else if (n == 3) walk(i, ways[2][i], t, u);
            else if (i > 1) walk(i, ways[1][i], t, t - MONA + 0.8F);
        }
        for (int i = 0; i < FOLLOW; i++) if (n == 0 || n == 3) follow(i, n, t, u); else school[i].away();
        if (n == 1 || n == 2) mona(t);
        if (n == 1) cast[1].away();
        if (n == 2) melly(t, u);
    }

    private static boolean banner(int i) { return i % 9 == 4; }

    /** They come up behind the group, without an end. */
    private void follow(int i, int n, float t, float u) {
        float seed = i * 1.37F;
        double x = (n == 0 ? -29.7 + 2.4 * u : -13.2 + 2 * u) - (i / 2) * 1.55 - 0.4 * Ease.noise(i, 51), side = (i % 2 == 0 ? 0.72 : -0.72) + 0.25 * (Ease.noise(i, 52) - 0.5);
        if (x < -45) { school[i].away(); return; }
        // Up there they spread out a little.
        if (x > Ridge.CREST) side *= 1 + 0.16 * (x - Ridge.CREST);
        float far = (float) x + seed, yaw = Mark.towards(ridge.on(x, Ridge.bend(x)), ridge.on(x + 0.6, Ridge.bend(x + 0.6)));
        var body = Moves.walk(far, 0.9F + 0.2F * Ease.noise(i, 53));
        school[i].put(ridge.on(x, Ridge.bend(x) + side), yaw).gesture(Moves.both(body, banner(i) ? Moves.pole() : Moves.light(0.8F + 0.09F * Moves.whip(2 * far / STRIDE))));
        school[i].look(yaw + 14 * Mth.sin(seed * 2 + t * 0.4F), -6);
    }

    /** What they carry; and in the last shot the lanterns that rise from the land behind them. */
    private void lights(WorldDraw w, float t, int n, float u, Vec3 sun) {
        if (n == 0 || n == 3) for (int i = 0; i < FOLLOW; i++) {
            Actor a = school[i];
            Vec3 at = a.position();
            if (at.x < ridge.at(-46, 0, 0).x || at.x > ridge.at(8, 0, 0).x) continue;
            int light = Bits.light(w, at.add(0, 1, 0));
            Bits.rim(w, at, 0xFFC070, 0.08F);
            if (at.x > ridge.at(Ridge.CREST, 0, 0).x) Bits.shadow(w, at, sun, 1.7F, 0.42F, 0.4F);
            if (banner(i)) { Bits.banner(w, a.hand(true), a.yBodyRot, t + i, 0.24F, light); continue; }
            Vec3 hangs = a.hand(false).add(0, -0.36, 0);
            Bits.block(w, Blocks.LANTERN.defaultBlockState(), hangs, 0.62F, 0.62F, -a.yBodyRot, 0, 0xF000F0);
            Fx.glow(w, hangs.add(0, 0.16, 0), 0.9F, 0xFFB050, 0.4F + 0.05F * Mth.sin(t * 11 + i));
        }
        if (n != 3) return;
        for (int i = 0; i < 150; i++) {
            float a = Ease.noise(i, 91), b = Ease.noise(i, 92), c = Ease.noise(i, 93), up = u + 5.5F - 7.5F * Ease.noise(i, 94);
            if (up < 0) continue;
            double x = -9 - 62 * a, y = -10 + (1.5 + 0.9 * c) * up, z = (b - 0.5) * (26 + 60 * a) + 0.5 * Mth.sin(t * 0.7F + i) + 0.35 * up;
            float in = Ease.smooth(up * 1.5F);
            Vec3 at = ridge.at(x, y, z);
            Bits.block(w, Blocks.SHROOMLIGHT.defaultBlockState(), at, 0.46F * in, 0.62F * in, i * 40 + t * 9, 4 * Mth.sin(t + i), 0xF000F0);
            Fx.glow(w, at.add(0, 0.3, 0), 1.7F * in, 0xFFA040, 0.42F + 0.06F * Mth.sin(t * 9 + i));
        }
    }

    /** How dark the evening is in each shot. */
    private static final float[] DEEP = {1, 0.6F, 0.6F, 0.4F};

    /** What the group does on the way and at the lookout. */
    private void walk(int i, Way way, float t, float u) {
        Hiker h = GROUP[i];
        Actor a = cast[i];
        Vec3 p = way.at(u), next = way.at(u + 0.06F), before = way.at(u - 0.06F);
        float far = way.far(u) + h.seed * 0.37F, pace = Math.max(0, way.pace(u)), going = Ease.clamp(pace / 1.6F);
        boolean last = u > way.end - 1.2F && t > ALL;
        float yaw = Mark.towards(ridge.on(before.x, before.z), ridge.on(next.x, next.z));
        // Those at the sides turn a little to the middle.
        float rest = EAST - (float) h.z * (i < 2 ? 3 : 5);
        a.put(ridge.on(p.x, p.z), way.far(u) >= way.rail.length - 0.01F ? rest : Mth.rotLerp(last ? 1 - going : 0, yaw, rest));
        boolean jogs = h.gear.equals("jogs") && t > ALL;
        // They are in the middle of it when the shot begins, so there were some steps before.
        var body = Moves.steps(way.far(u) + STRIDE, way.rail.length + STRIDE, 0, Moves.idle(t, h.seed));
        if (jogs) body = Moves.mix(body, Moves.run(far), Ease.smooth(pace, 1.6F, 2.6F));
        a.gesture(arms(h, body, t, far, going, i == 0));
        a.back(i < 2 ? Bits.cape(t + i, 0.28F + 0.2F * going + 0.08F * Mth.sin(t * 1.7F + i)) : h.pack);
        // Over the land, each a little differently; some look at each other on the way.
        float to = i == 0 ? 8 : i == 1 ? -10 : 9 * Mth.sin(h.seed * 2.1F), side = 0;
        if (h.gear.equals("waves")) side = -45 * Ease.window(t, ALL + 0.6F, ALL + 0.9F, ALL + 2.0F, ALL + 2.4F);
        if (i == 3) side = 35 * Ease.window(t, ALL + 1.2F, ALL + 1.5F, ALL + 2.1F, ALL + 2.5F);
        if (i < 2) side = (i == 0 ? -32 : 32) * Ease.window(t, ALL + 0.7F + i * 0.15F, ALL + 1.1F, ALL + 1.7F, ALL + 2.1F);
        a.look(Mth.rotLerp(last ? 1 - going : 0, a.yBodyRot, EAST + to) + side, (i < 2 ? -4 : -7) + (going > 0.5F ? 3 : 0));
        if (jogs) { float puff = Ease.window(u, way.end - 0.1F, way.end + 0.05F, way.end + 0.15F, way.end + 0.5F); a.squash(1 - 0.05F * puff); }
    }

    private Consumer<PlayerModel<?>> arms(Hiker h, Consumer<PlayerModel<?>> body, float t, float far, float going, boolean first) {
        if (h.gear.equals("pole")) return Moves.both(body, Moves.pole());
        if (h.gear.contains("staff")) body = Moves.both(body, Moves.staff(reach(far, going)));
        if (h.gear.contains("light")) body = Moves.both(body, Moves.light(0.75F + 0.09F * going * Moves.whip(2 * far / STRIDE)));
        // He stands like somebody who has arrived.
        if (first) body = Moves.mix(body, Moves.both(body, m -> { m.leftArm.xRot = 0.42F; m.leftArm.yRot = -0.5F; m.leftArm.zRot = -0.62F; }), 1 - going);
        if (h.gear.equals("waves")) body = Moves.mix(body, Moves.both(body, Moves.wave(t)), Ease.window(t, ALL + 0.6F, ALL + 0.95F, ALL + 1.9F, ALL + 2.3F));
        return body;
    }

    /** The staff goes with every whole stride: set down in front, passed, swung forward again. */
    private static final float DOWN = 0.35F;
    private static float cycle(float far) { return Mth.frac(far / STRIDE + 0.5F); }
    private static float reach(float far, float going) { return Mth.lerp(going, 0.92F, 0.64F + 0.38F * Mth.cos(cycle(far) * Mth.TWO_PI)); }

    /** Where the staff of somebody who walks touches the ground, or how high it is lifted on the way to the next place. */
    private static Vec3 foot(Actor a, float far, float going) {
        float c = cycle(far), swing = Ease.smooth(c, DOWN, 1), ahead = c < DOWN ? 0.52F - STRIDE * c : Mth.lerp(swing, 0.52F - STRIDE * DOWN, 0.52F), up = c < DOWN ? 0 : 0.2F * Moves.arc((c - DOWN) / (1 - DOWN));
        Vec3 f = Vec3.directionFromRotation(0, a.yBodyRot);
        return a.position().add(f.scale(Mth.lerp(going, 0.5F, ahead))).add(new Vec3(-f.z, 0, f.x).scale(0.52)).add(0, up * going, 0);
    }

    /** Down comes the staff; then he stands and looks out over the land. */
    private void mona(float t) {
        Actor a = cast[0];
        float dt = t - HIT, lifted = dt < 0 ? 1 : 0, up = Ease.smooth(dt, 0.7F, 2.2F), look = t - MELLY;
        float z = t < MELLY ? 0.05F : 0.72F;
        a.put(ridge.on(-5, z), EAST + 7);
        var stand = Moves.both(Moves.mix(Moves.rest(), Moves.idle(t, 0), 0.6F), Moves.staff(0.95F + 0.45F * lifted * Math.min(Ease.smooth(dt, -0.6F, -0.25F), Ease.clamp(-dt / 0.11F))));
        // The whole body goes up with it and comes down on it.
        float lift = Ease.window(dt, -0.6F, -0.25F, -0.1F, 0), thump = dt < 0 ? 0 : Moves.wobble(dt);
        // Later a deep breath of the evening.
        stand = Moves.both(stand, Moves.stamp(lift + 0.9F * Ease.window(dt, 2.4F, 3.3F, 3.5F, 4.6F), thump));
        a.gesture(Moves.both(stand, m -> { m.leftArm.xRot = 0.42F; m.leftArm.yRot = -0.5F; m.leftArm.zRot = -0.62F; }));
        a.back(Bits.cape(t, 0.42F + 0.1F * Mth.sin(t * 1.7F)));
        // From the ground up to the far hills, slowly along them; then to where Melly points.
        float along = t < MELLY ? Mth.lerp(Ease.smooth(dt, 1.4F, 3.9F), -20, 20) : 0;
        a.look(EAST + 7 + along, Mth.lerp(up, 16, -5));
        if (t >= MELLY) {
            float meet = Ease.window(look, 0.25F, 0.65F, 1.15F, 1.6F), nod = Ease.window(look, 1.65F, 1.8F, 1.82F, 2.0F);
            a.look(EAST + 7 + 13 * (1 - Ease.smooth(look, 0.1F, 0.5F)) - 48 * meet - 10 * Ease.smooth(look, 1.2F, 1.6F), -5 + 9 * nod + 4 * meet);
        }
    }

    /** Steps up beside him, looks through the spyglass, and shows the way. */
    private void melly(float t, float u) {
        Actor a = cast[1];
        float k = Ease.clamp(u / 0.75F), far = 1.5F * (1 - (1 - k) * (1 - k)), spy = Ease.window(u, 0.4F, 0.72F, 1.1F, 1.4F), show = Ease.smooth(u, 1.15F, 1.6F);
        a.put(ridge.on(-6.45 + far, -0.62), EAST - 4);
        a.look(EAST - 4 + 24 * Ease.window(u, 0.05F, 0.25F, 0.35F, 0.6F) - 7 * show, -4);
        var body = Moves.both(Moves.steps(far, 1.5F, 0, Moves.idle(t, 3)), Moves.light(0.7F));
        a.gesture(Moves.mix(Moves.mix(body, Moves.both(body, Moves.point(1.27F)), show), Moves.both(body, Moves.spy()), spy));
        a.back(Bits.cape(t + 1, 0.4F + 0.1F * Mth.sin(t * 1.7F + 1)));
    }

    // ---- drawing ----

    @Override protected void draw(WorldDraw w, float t) {
        Vec3 sun = Look.sun(set.level);
        int n = shot(t);
        float u = t - BEGUN[n];
        if (w.solid()) {
            // Straight into the sun the sky has to be darker, or there is nothing left but white.
            float d = DEEP[n];
            Bits.sky(w, Air.mix(0xEE9040, 0xD86A24, d), Air.mix(0xD8707C, 0xC65A60, d), Air.mix(0x4654A8, 0x3C4690, d), 0.93F + 0.04F * d);
            Air.glow(w, sun, 24, 0xFF7A28, 0.20F - 0.10F * d);
            Air.glow(w, sun, 6 - 2 * d, 0xFFD890, 0.4F - 0.15F * d);
            horizon.draw(w);
            ridge.draw(w);
        } else {
            horizon.edge(w, 0.8F);
            Air.rays(w, t, sun, ridge.at(0, 1, 0).add(sun.scale(24)), 22, 0xFFB868, n == 0 ? 0.015F : 0.035F);
            // Mist that the wind carries over the crest.
            for (int i = 0; i < 9; i++) {
                float k = Mth.frac(t * 0.07F + Ease.noise(i, 71)), x = -20 + 24 * k;
                Fx.glow(w, ridge.at(x, Ridge.high(x) + 0.3 + 0.5 * Ease.noise(i, 72), 9 * Ease.noise(i, 73) - 5.5), 2.6F + 1.6F * Ease.noise(i, 74), 0xFFA860, (n == 0 ? 0.035F : 0.08F) * Moves.arc(k));
            }
            // Birds far out, on their way home.
            Air.birds(w, t, ridge.at(-60 + 2.2 * t, 13, -32 + 1.5 * t), new Vec3(2.2, 0.1, 1.5), 9, 0.8F, 0x3A2430, 0.9F);
            gust(w, t);
        }
        for (int i = 0; i < GROUP.length; i++) if (n != 1 || i != 1) gear(w, i, t, n, u, sun);
        lights(w, t, n, u, sun);
        if (n == 1) {
            Vec3 foot = ridge.on(-4.42, 0.55);
            float dt = t - HIT;
            Fx.ring(w, foot.add(0, 0.06, 0), 1.6F, Ease.out(dt / 1.1F), Look.GOLD);
            Bits.dust(w, foot, 1.0F, dt / 1.1F, 18, 3, 0xE6D2AE);
            if (dt > 0 && dt < 1.6F) Fx.burst(w, foot.add(0, 0.1, 0), 2.2F, dt / 1.6F, 26, 0xFFC4D2);
        }
        Fx.drift(w, t, 70, 0xFFC4D2);
    }

    /** Petals that the wind takes out of the tree and along the trail. */
    private void gust(WorldDraw w, float t) {
        for (int i = 0; i < 90; i++) {
            float a = Ease.noise(i, 81), b = Ease.noise(i, 82), c = Ease.noise(i, 83), life = 3.4F + 2 * a, k = Mth.frac((t + 20) / life + b);
            float x = -7 + 6 * c + 13 * k, y = 4.6F + 1.8F * a - 4.6F * k + 0.5F * Mth.sin(k * 9 + i), z = -8.5F + 5 * b + (3 + 8 * a) * k * k + 0.4F * Mth.sin(k * 7 + i * 2);
            Air.petal(w, ridge.at(x, Math.max(y, 0.05), z), t * (3 + 3 * a) + i, 0.07 + 0.03 * c, i % 4 == 0 ? 0xFFF0DC : 0xFFB3CC, Math.min(1, 6 * Moves.arc(k)));
        }
    }

    /** What they hold, and their light and shadow. */
    private void gear(WorldDraw w, int i, float t, int n, float u, Vec3 sun) {
        Hiker h = GROUP[i];
        Actor a = cast[i];
        Vec3 right = a.hand(true), left = a.hand(false), f = Vec3.directionFromRotation(0, a.yBodyRot), at = a.position();
        int light = Bits.light(w, at.add(0, 1, 0));
        if (at.x > ridge.at(Ridge.CREST, 0, 0).x) Bits.shadow(w, at, sun, 1.7F, 0.42F, 0.5F);
        Bits.rim(w, at, 0xFFC070, i < 2 ? 0.18F : 0.10F);
        if (h.gear.contains("staff")) {
            Way way = n == 0 ? ways[0][i] : n == 3 ? ways[2][i] : i > 1 ? ways[1][i] : null;
            float dt = t - HIT;
            Vec3 foot = way == null ? ridge.on(-4.42, n == 1 ? 0.55 : 1.22).add(0, 0.05 + Math.max(0, -dt) * 4, 0)
                    : foot(a, way.far(n == 1 || n == 2 ? t - MONA + 0.8F : u) + h.seed * 0.37F, Ease.clamp(Math.max(0, way.pace(n == 1 || n == 2 ? t - MONA + 0.8F : u)) / 1.6F));
            Vec3 way2 = right.subtract(foot).normalize(), top = foot.add(way2.scale(i == 0 ? 2.05 : 1.8));
            Bits.rod(w, foot, top, i == 0 ? 0.085F : 0.075F, (i == 0 ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.STRIPPED_SPRUCE_LOG).defaultBlockState(), light);
            if (i == 0) {
                Bits.rod(w, top, top.add(way2.scale(0.13)), 0.15F, Blocks.GOLD_BLOCK.defaultBlockState(), light);
                Bits.rod(w, foot.add(way2.scale(0.02)), foot.add(way2.scale(0.12)), 0.11F, Blocks.GOLD_BLOCK.defaultBlockState(), light);
            }
        }
        if (h.gear.contains("light")) {
            Vec3 hangs = left.add(0, -0.36, 0).add(f.scale(0.03 * Mth.sin(t * 4 + i)));
            Bits.block(w, Blocks.LANTERN.defaultBlockState(), hangs, 0.62F, 0.62F, -a.yBodyRot, 0, 0xF000F0);
            Fx.glow(w, hangs.add(0, 0.16, 0), 0.95F, 0xFFB050, 0.42F + 0.05F * Mth.sin(t * 11 + i));
        }
        if (h.gear.equals("pole")) {
            Bits.banner(w, right, a.yBodyRot, t, 0.22F + 0.12F * Mth.sin(t * 1.3F), light);
        }
        if (i == 1) {
            float spy = n == 2 ? Ease.window(u, 0.4F, 0.72F, 1.1F, 1.4F) : 0, show = n == 2 ? Ease.smooth(u, 1.15F, 1.6F) : 0;
            Vec3 look = Vec3.directionFromRotation(a.getXRot(), a.getYHeadRot()), dir = f.scale(0.6).add(0, -0.5, 0).normalize().lerp(look, Math.max(spy, show)).normalize(), eye = right.add(0, 0.05 * spy, 0);
            Bits.rod(w, eye.subtract(dir.scale(0.30)), eye.add(dir.scale(0.06)), 0.07F, Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState(), light);
            Bits.rod(w, eye.add(dir.scale(0.04)), eye.add(dir.scale(0.34)), 0.095F, Blocks.GOLD_BLOCK.defaultBlockState(), light);
            if (n == 2) Bits.glint(w, eye.add(dir.scale(0.4)), 0.75F, 0xFFF0C8, Ease.window(u, 0.72F, 0.84F, 0.9F, 1.15F));
        }
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Component role = Component.translatable("skm4intro.owners.role");
        Titles.card(g, Component.translatable("skm4intro.owners.mona"), role, t, HIT + 1.3F, MELLY - 0.02F, true, width, height);
        Titles.card(g, Component.translatable("skm4intro.owners.melly"), role, t, MELLY + 0.3F, ALL - 0.02F, true, width, height);
        Titles.line(g, Component.translatable("skm4intro.owners.1"), t, ALL + 0.3F, ALL + 2.15F, width, height);
        Titles.line(g, Component.translatable("skm4intro.owners.2"), t, ALL + 2.2F, length - 0.05F, width, height);
    }

    /** The sun stands a little over the hills and goes down slowly. */
    private static final float EARLY = 36000 - Air.when(10), LATE = 36000 - Air.when(7);
    @Override protected float sun(float t) { return Mth.lerp(t / length, EARLY, LATE); }

    @Override protected Look.Grade grade(float t) {
        int n = shot(t);
        Vec3 sharp = n == 0 ? ridge.at(-7, 1, 0) : n < 3 ? ridge.at(-5, 1.3, 0.1) : ridge.at(1, 1, 0);
        float far = (float) camera(t).pos().distanceTo(sharp);
        return new Look.Grade(0.45F + 0.2F * DEEP[n], n == 0 ? 0.78F : n < 3 ? 0.95F : 1.02F, 0.34F - 0.22F * DEEP[n], 0.5F, 0, 0, far, n == 0 ? 0.25F : n == 3 ? 0.3F : 0.75F);
    }
}
