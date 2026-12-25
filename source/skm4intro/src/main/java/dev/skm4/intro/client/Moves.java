package dev.skm4.intro.client;

import java.util.function.Consumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * What the actors can do, for Actor.gesture(). Every move follows from t (seconds) or from a k between 0 and 1, so the same moment always looks the same.
 * Two kinds: moves of the whole body (rest, idle, walk, run, dance, sit, ride ...) set everything except where the head looks;
 * moves of the arms (wave, cheer, point ...) leave the rest of the body as it is, so they can be laid over the first kind:
 *   actor.gesture(Moves.both(Moves.sit(t), Moves.wave(t)))
 * Whole-body squash, tilting and somersaults are Actor.squash, tilt and turn; wobble() and arc() help with those.
 */
public final class Moves {
    /** One beat of the music in seconds. */
    public static final float BEAT = 0.55556F;
    private static final float PI = Mth.PI;

    private Moves() {}

    // ---- putting moves together ----

    /** One after the other: b goes over a. */
    public static Consumer<PlayerModel<?>> both(Consumer<PlayerModel<?>> a, Consumer<PlayerModel<?>> b) { return m -> { a.accept(m); b.accept(m); }; }

    /** From a (k 0) to b (k 1), for soft changes. k may go a little below 0 or above 1 to overshoot. */
    public static Consumer<PlayerModel<?>> mix(Consumer<PlayerModel<?>> a, Consumer<PlayerModel<?>> b, float k) {
        if (k == 0) return a;
        if (k == 1) return b;
        return m -> {
            float[] start = read(m);
            a.accept(m);
            float[] from = read(m);
            write(m, start);
            b.accept(m);
            float[] to = read(m);
            for (int i = 0; i < to.length; i++) to[i] = Mth.lerp(k, from[i], to[i]);
            write(m, to);
        };
    }

    private static ModelPart[] parts(PlayerModel<?> m) { return new ModelPart[] {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg}; }

    private static float[] read(PlayerModel<?> m) {
        float[] f = new float[36 + Stance.JOINTS.length];
        int i = 0;
        for (ModelPart p : parts(m)) { f[i++] = p.x; f[i++] = p.y; f[i++] = p.z; f[i++] = p.xRot; f[i++] = p.yRot; f[i++] = p.zRot; }
        System.arraycopy(Stance.JOINTS, 0, f, i, Stance.JOINTS.length);
        return f;
    }

    private static void write(PlayerModel<?> m, float[] f) {
        int i = 0;
        for (ModelPart p : parts(m)) { p.x = f[i++]; p.y = f[i++]; p.z = f[i++]; p.xRot = f[i++]; p.yRot = f[i++]; p.zRot = f[i++]; }
        System.arraycopy(f, i, Stance.JOINTS, 0, Stance.JOINTS.length);
    }

    // ---- numbers that move ----

    /** After a knock at dt = 0: 1, swinging out within about half a second. 0 before. For squash after a landing: squash(1 - 0.35F * wobble(dt)). */
    public static float wobble(float dt) { return dt < 0 ? 0 : (float) Math.exp(-6.5 * dt) * Mth.cos(dt * 17); }

    /** The height of a jump: 0, 1 in the middle, 0. */
    public static float arc(float k) { k = Ease.clamp(k); return 4 * k * (1 - k); }

    /** The squash and stretch of a jump that lasts from dt = 0 to air seconds: down before it, long in the air, flat at the landing. For Actor.squash. */
    public static float spring(float dt, float air) {
        if (dt < 0) return 1 - 0.22F * Ease.smooth(dt, -0.32F, -0.06F) * (1 - Ease.span(dt, -0.05F, 0));
        if (dt < air) return 1 + 0.16F * Math.abs(1 - 2 * dt / air);
        return 1 - 0.32F * wobble(dt - air);
    }

    /** A blow that lands at dt = 0: drawn back slowly, struck fast, 1 is fully drawn back, below 0 is past the mark. */
    public static float blow(float dt) {
        if (dt < -0.5F || dt > 0.45F) return 0;
        if (dt < -0.1F) return Ease.pop(Ease.span(dt, -0.5F, -0.16F));
        if (dt < 0) return Mth.lerp(Ease.in(Ease.span(dt, -0.1F, 0)), 1, -0.25F);
        return -0.25F * (1 - Ease.smooth(dt, 0.08F, 0.45F));
    }

    // ---- the parts ----

    /** Radians. forward: 0 hangs down, PI/2 points ahead, PI straight up. out: away from the body. in: a raised arm turned towards the middle. */
    static void arm(PlayerModel<?> m, boolean right, float forward, float out, float in) {
        ModelPart a = right ? m.rightArm : m.leftArm;
        a.xRot = -forward;
        a.yRot = right ? -in : in;
        a.zRot = right ? out : -out;
        Stance.JOINTS[right ? 0 : 1] = Stance.JOINTS[right ? 4 : 5] = 0;
    }

    /** After arm(): how far the lower arm is bent up. */
    private static void elbows(float right, float left) { Stance.JOINTS[0] = right; Stance.JOINTS[1] = left; }
    /** After legs(): how far the lower legs are bent back. */
    private static void knees(float right, float left) { Stance.JOINTS[2] = Math.max(0, right); Stance.JOINTS[3] = Math.max(0, left); }

    private static void legs(PlayerModel<?> m, float right, float left, float out) {
        m.rightLeg.xRot = -right;
        m.leftLeg.xRot = -left;
        m.rightLeg.zRot = out;
        m.leftLeg.zRot = -out;
        knees(0, 0);
    }

    /** Bends the upper body over the hips and takes head and arms along. bend: forward, turn: to its right, side: to its left. */
    static void torso(PlayerModel<?> m, float bend, float turn, float side) {
        var q = new org.joml.Quaternionf().rotationZYX(side, turn, bend);
        var top = q.transform(new org.joml.Vector3f(0, -12, 0));
        m.body.setPos(top.x, 12 + top.y, top.z);
        m.body.setRotation(bend, turn, side);
        m.head.setPos(top.x, 12 + top.y, top.z);
        m.head.zRot = side * 0.6F;
        var arm = q.transform(new org.joml.Vector3f(-5, -10, 0));
        m.rightArm.setPos(arm.x, 12 + arm.y, arm.z);
        q.transform(arm.set(5, -10, 0));
        m.leftArm.setPos(arm.x, 12 + arm.y, arm.z);
        for (ModelPart a : new ModelPart[] {m.rightArm, m.leftArm}) { a.yRot += turn; a.zRot += side; }
    }

    /** The whole model, in sixteenths of a block. down: into the ground. */
    static void shift(PlayerModel<?> m, float down, float back) { for (ModelPart p : parts(m)) { p.y += down; p.z += back; } }

    static void clear(PlayerModel<?> m) {
        arm(m, true, 0, 0, 0);
        arm(m, false, 0, 0, 0);
        m.rightLeg.setPos(-1.9F, 12, 0);
        m.leftLeg.setPos(1.9F, 12, 0);
        m.rightLeg.yRot = m.leftLeg.yRot = 0;
        legs(m, 0, 0, 0);
        torso(m, 0, 0, 0);
    }

    // ---- the whole body ----

    /** Stands straight like a tin soldier. */
    public static Consumer<PlayerModel<?>> rest() { return Moves::clear; }

    /** Stands and breathes, shifting its weight. A different seed for everybody, so they don't breathe in step. */
    public static Consumer<PlayerModel<?>> idle(float t, float seed) {
        float s = Mth.sin(t * 2.1F + seed * 2.3F), slow = Mth.sin(t * 0.8F + seed);
        return m -> {
            clear(m);
            arm(m, true, 0.04F * slow, 0.09F + 0.035F * s, 0);
            arm(m, false, -0.04F * slow, 0.09F + 0.035F * s, 0);
            elbows(0.2F + 0.03F * s, 0.2F - 0.03F * s);
            legs(m, 0.03F, -0.03F, 0.045F);
            torso(m, 0.015F + 0.02F * s, 0.05F * slow, 0.025F * slow);
        };
    }

    /** way: blocks walked so far (then the feet don't slide). pace: 0 stands, 1 walks briskly. */
    public static Consumer<PlayerModel<?>> walk(float way, float pace) { return stride(way * 2 * PI / 2.3F, 0.62F * pace, 0.7F * pace, 0.04F * pace, 0.1F * pace, 0.6F * pace, 0.95F * pace, 0.15F + 0.2F * pace); }

    /** The same, faster: big steps, leaning forward, in the air between two steps. */
    public static Consumer<PlayerModel<?>> run(float way) { return stride(way * 2 * PI / 3.7F, 0.98F, 0.95F, 0.36F, 0.2F, 2.4F, 1.75F, 1.45F); }

    private static Consumer<PlayerModel<?>> stride(float phase, float leg, float arm, float bend, float turn, float hop, float knee, float elbow) {
        float c = Mth.cos(phase), s = Mth.sin(phase), late = Mth.cos(phase - 0.35F);
        return m -> {
            clear(m);
            // The arms come a little later than the legs, that looks looser.
            arm(m, true, -late * arm, 0.08F + hop * 0.05F, 0);
            arm(m, false, late * arm, 0.08F + hop * 0.05F, 0);
            elbows(elbow, elbow);
            // The leg that swings forward is bent, the one on the ground is straight.
            legs(m, c * leg + 0.3F * knee * Math.max(0, -s), -c * leg + 0.3F * knee * Math.max(0, s), 0);
            knees(knee * Math.max(0, -s) + 0.12F * knee, knee * Math.max(0, s) + 0.12F * knee);
            torso(m, bend, -c * turn, s * turn * 0.35F);
            // With the legs apart the feet would hang in the air, so the body sinks; between two steps it hops.
            shift(m, 12 * (1 - Mth.cos(c * leg)) * 0.85F - s * s * hop, 0);
        };
    }

    /** Ducks: k 0 stands, 1 is as low as sneaking. */
    public static Consumer<PlayerModel<?>> duck(float k) {
        return m -> {
            clear(m);
            m.body.xRot = 0.5F * k;
            m.body.y = 3.2F * k;
            m.head.y = 4.2F * k;
            m.rightArm.y = m.leftArm.y = 2 + 3.2F * k;
            arm(m, true, -0.4F * k, 0.1F, 0);
            arm(m, false, -0.4F * k, 0.1F, 0);
            m.rightLeg.setPos(-1.9F, 12.2F, 4 * k);
            m.leftLeg.setPos(1.9F, 12.2F, 4 * k);
            shift(m, 1.6F * k, -1.5F * k);
        };
    }

    /** In the air: arms and legs row about. */
    public static Consumer<PlayerModel<?>> fall(float t) {
        float a = Mth.sin(t * 19), b = Mth.cos(t * 17);
        return m -> {
            clear(m);
            arm(m, true, 0.25F * b, 2.25F + 0.45F * a, 0);
            arm(m, false, -0.25F * b, 2.25F - 0.45F * a, 0);
            elbows(0.5F + 0.3F * b, 0.5F - 0.3F * b);
            legs(m, 0.3F + 0.55F * b, 0.3F - 0.55F * b, 0.18F);
            knees(0.7F - 0.4F * b, 0.7F + 0.4F * b);
            torso(m, 0.05F * a, 0, 0.06F * b);
        };
    }

    /** Knees to the chest, for a somersault (Actor.turn). k 0 to 1. */
    public static Consumer<PlayerModel<?>> tuck(float k) {
        return mix(rest(), m -> {
            clear(m);
            legs(m, 1.95F, 1.85F, 0.05F);
            knees(1.9F, 1.8F);
            m.rightLeg.z = m.leftLeg.z = -2;
            arm(m, true, 1.25F, 0.05F, 0.35F);
            arm(m, false, 1.25F, 0.05F, 0.35F);
            elbows(0.6F, 0.6F);
            torso(m, 0.55F, 0, 0);
            m.head.xRot += 0.5F;
        }, k);
    }

    /** Sits with the legs forward. The place given to put() is the seat itself. hang: how far the feet hang down, 0 on flat ground, about 0.5 on a slab. */
    public static Consumer<PlayerModel<?>> sit(float t, float hang) {
        float s = Mth.sin(t * 2);
        return m -> {
            clear(m);
            // On a seat the thighs lie on it and the lower legs hang down.
            float fold = Ease.clamp(hang * 2);
            legs(m, 1.5F - hang * (1 - fold), 1.44F - hang * (1 - fold), 0);
            knees(1.35F * fold, 1.25F * fold);
            m.rightLeg.yRot = 0.2F;
            m.leftLeg.yRot = -0.16F;
            arm(m, true, -0.35F, 0.28F, 0);
            arm(m, false, -0.35F, 0.28F, 0);
            torso(m, -0.1F + 0.02F * s, 0, 0);
            shift(m, 10.2F, 1);
        };
    }

    /** In the saddle. bounce -1 to 1: up and down with the horse. */
    public static Consumer<PlayerModel<?>> ride(float bounce) {
        return m -> {
            clear(m);
            // One on each side of the animal. In the middle, where they usually hang, they would be inside it.
            legs(m, 0.5F, 0.5F, 0.26F);
            m.rightLeg.x = -6.3F;
            m.leftLeg.x = 6.3F;
            arm(m, true, 0.7F + 0.12F * bounce, 0, 0.22F);
            arm(m, false, 0.7F + 0.12F * bounce, 0, 0.22F);
            elbows(0.55F, 0.55F);
            torso(m, 0.16F - 0.07F * bounce, 0, 0);
            shift(m, 10 - 0.6F * bounce, 0);
        };
    }

    /** Lies on its back, together with Actor.tilt(-90, 0): hands behind the head, one foot tapping with the music. */
    public static Consumer<PlayerModel<?>> lie(float t, float seed) {
        float tap = Math.max(0, Mth.sin(t * 2 * PI / BEAT / 2 + seed));
        return m -> {
            clear(m);
            arm(m, true, 2.75F, -0.45F, -0.35F);
            arm(m, false, 2.75F, -0.45F, -0.35F);
            legs(m, 0.08F + 0.3F * tap, 0.02F, 0.08F + 0.05F * Mth.sin(seed));
        };
    }

    /** Four ways to dance in time with the music (style 0 to 3). t counts from a beat. */
    public static Consumer<PlayerModel<?>> dance(float t, int style) {
        float beat = t / BEAT, down = Math.abs(Mth.cos(beat * PI)), sway = Mth.sin(beat * PI), slow = Mth.sin(beat * PI / 2);
        return switch (style & 3) {
            // Hips left, hips right, the arms in the air follow.
            case 0 -> m -> {
                clear(m);
                arm(m, true, 0.1F, 2.55F + 0.35F * sway, 0);
                arm(m, false, 0.1F, 2.55F - 0.35F * sway, 0);
                legs(m, 0, 0, 0.12F);
                torso(m, 0.05F, 0.25F * sway, 0.24F * sway);
                m.head.zRot -= 0.35F * sway;
                shift(m, 1.2F * down, 0);
            };
            // Both arms swing across, the legs kick.
            case 1 -> m -> {
                clear(m);
                arm(m, true, 0.9F + 0.5F * slow, 0.5F * sway, 0.5F * sway);
                arm(m, false, 0.9F - 0.5F * slow, -0.5F * sway, -0.5F * sway);
                legs(m, Math.max(0, sway) * 0.95F, Math.max(0, -sway) * 0.95F, 0.05F);
                torso(m, 0.1F, 0.4F * sway, 0.08F * sway);
                shift(m, 1.4F * down, 0);
            };
            // Pumps one fist, nods.
            case 2 -> m -> {
                clear(m);
                arm(m, true, 2.6F + 0.5F * (down - 0.5F), 0.15F, 0.2F);
                arm(m, false, 0.7F + 0.45F * down, 0.1F, 0.45F);
                legs(m, 0.12F, -0.12F, 0.08F);
                torso(m, 0.12F + 0.16F * down, 0.12F * slow, 0.1F * slow);
                m.head.xRot += 0.35F * down;
                shift(m, 1.3F * down, 0);
            };
            // Up and down on the spot as fast as the shift key goes.
            default -> m -> duck(0.5F - 0.5F * Mth.cos(beat * 4 * PI)).accept(m);
        };
    }

    // ---- the arms ----

    /** Waves with the right hand. */
    public static Consumer<PlayerModel<?>> wave(float t) {
        float s = Mth.sin(t * 11);
        return m -> { arm(m, true, 0.15F, 2.6F + 0.38F * s, 0); m.head.zRot += 0.07F + 0.03F * s; };
    }

    /** Waves with the left hand. */
    public static Consumer<PlayerModel<?>> waveLeft(float t) {
        float s = Mth.sin(t * 11);
        return m -> { arm(m, false, 0.15F, 2.6F + 0.38F * s, 0); m.head.zRot -= 0.07F + 0.03F * s; };
    }

    /** Both arms up. */
    public static Consumer<PlayerModel<?>> cheer(float t) {
        float s = Mth.sin(t * 13);
        return m -> { arm(m, true, 0.1F, 2.65F + 0.22F * s, 0); arm(m, false, 0.1F, 2.65F - 0.22F * s, 0); m.head.xRot -= 0.12F; };
    }

    /** Shows the way with the right arm, a little to the side. */
    public static Consumer<PlayerModel<?>> point(float high) { return m -> arm(m, true, high, 0, -0.28F); }

    /** Hands on the hips. */
    public static Consumer<PlayerModel<?>> hips() {
        return m -> { arm(m, true, -0.42F, 0.62F, -0.5F); arm(m, false, -0.42F, 0.62F, -0.5F); };
    }

    /** "No idea." k 0 to 1. */
    public static Consumer<PlayerModel<?>> shrug(float k) {
        return m -> {
            arm(m, true, 0.55F * k, 0.95F * k, -0.3F * k);
            arm(m, false, 0.55F * k, 0.95F * k, -0.3F * k);
            m.rightArm.y -= 1.1F * k;
            m.leftArm.y -= 1.1F * k;
            m.head.zRot += 0.2F * k;
        };
    }

    /** Holds up what is in the right hand, for everybody to see. */
    public static Consumer<PlayerModel<?>> raise() { return m -> arm(m, true, 2.75F, 0.2F, 0); }

    /** Carries something big over the head with both hands. */
    public static Consumer<PlayerModel<?>> carry() { return m -> { arm(m, true, 3.0F, -0.06F, 0); arm(m, false, 3.0F, -0.06F, 0); }; }

    /** With both hands from above, like with a hammer or a hoe. raised: see blow(). */
    public static Consumer<PlayerModel<?>> hammer(float raised) {
        return m -> { arm(m, true, 0.95F + 1.85F * raised, 0, 0.22F); arm(m, false, 0.85F + 1.7F * raised, 0, 0.48F); elbows(0.15F + 0.6F * Math.max(0, raised), 0.15F + 0.6F * Math.max(0, raised)); };
    }

    /** With a sword in the right hand, from above and across. raised: see blow(). */
    public static Consumer<PlayerModel<?>> slash(float raised) {
        return m -> arm(m, true, 1.05F + 1.75F * raised, 0.35F * raised, 0.35F - 0.6F * raised);
    }

    /** A straight thrust with the right hand. raised: see blow(). */
    public static Consumer<PlayerModel<?>> thrust(float raised) { return m -> arm(m, true, 1.2F - 1.0F * raised, 0.1F, 0.12F - 0.2F * raised); }

    /** Aims with a bow in the right hand at what the head looks at. pull 0 to 1: how far the string is drawn. */
    public static Consumer<PlayerModel<?>> bow(float pull) {
        return m -> {
            arm(m, true, 1.45F - m.head.xRot, 0, 0.1F - m.head.yRot);
            arm(m, false, 1.45F - m.head.xRot, 0, 0.75F - 0.25F * pull + m.head.yRot);
            m.leftArm.z += 2.2F * pull;
        };
    }

    /** Holds up the shield in the left hand. k 0: at the side, 1: in front of the body. */
    public static Consumer<PlayerModel<?>> guard(float k) { return m -> arm(m, false, 0.4F + 0.6F * k, 0.15F * (1 - k), 0.55F * k); }

    /** Both hands on a fishing rod. pull 0 to 1. */
    public static Consumer<PlayerModel<?>> fish(float pull) { return m -> { arm(m, true, 1.05F + 0.95F * pull, 0, 0.18F); arm(m, false, 0.95F + 0.9F * pull, 0, 0.55F); }; }

    /** The arm with a walking staff or a pole. forward: like arm(), about 0.45 to 1. */
    public static Consumer<PlayerModel<?>> staff(float forward) { return m -> arm(m, true, forward, 0.27F, 0); }

    /** The left hand carries a light in front, a little to the side. */
    public static Consumer<PlayerModel<?>> light(float high) { return m -> arm(m, false, high, 0.22F, 0); }

    /** Both hands on a pole in front of the chest. */
    public static Consumer<PlayerModel<?>> pole() { return m -> { arm(m, true, 1.3F, 0, 0.3F); arm(m, false, 0.85F, 0, 0.5F); }; }

    /** Looks through a spyglass in the right hand. */
    public static Consumer<PlayerModel<?>> spy() { return m -> arm(m, true, 1.92F - m.head.xRot, 0, 0.26F - m.head.yRot); }
}
