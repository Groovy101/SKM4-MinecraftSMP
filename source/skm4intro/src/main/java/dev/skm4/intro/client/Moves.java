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
 * They do take the upper body along: whoever waves leans away from the hand, whoever strikes goes down with the blow.
 * The style is that of the loading screen: arms and legs are solid blocks, poses are held and the way between them is short, the chest and the head squash a little,
 * and a foot that carries somebody never moves over the ground (see Gait).
 * Whole-body squash, tilting and somersaults are Actor.squash, tilt and turn; wobble() and arc() help with those.
 */
public final class Moves {
    /** One beat of the music in seconds. */
    public static final float BEAT = 0.55556F;
    /** Blocks in one whole cycle of walk(): the right foot is set down once in it. */
    public static final float STRIDE = Gait.WALK;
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
        float[] f = new float[38 + Stance.JOINTS.length];
        int i = 0;
        for (ModelPart p : parts(m)) { f[i++] = p.x; f[i++] = p.y; f[i++] = p.z; f[i++] = p.xRot; f[i++] = p.yRot; f[i++] = p.zRot; }
        f[i++] = m.head.yScale;
        f[i++] = m.body.yScale;
        System.arraycopy(Stance.JOINTS, 0, f, i, Stance.JOINTS.length);
        return f;
    }

    private static void write(PlayerModel<?> m, float[] f) {
        int i = 0;
        for (ModelPart p : parts(m)) { p.x = f[i++]; p.y = f[i++]; p.z = f[i++]; p.xRot = f[i++]; p.yRot = f[i++]; p.zRot = f[i++]; }
        Gait.swell(m.head, f[i++]);
        Gait.swell(m.body, f[i++]);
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

    /** Swings from 1 to -1 and back once in x = 1: held at both ends, quick in between. Better than a sine for everything that somebody does on purpose. */
    public static float whip(float x) { return Gait.whip(x); }

    /** The body gives in on every beat and comes up again. x counts beats: 1 at whole numbers, 0 half way, and it is up for longer than it is down. */
    private static float dip(float x) { float c = Math.abs(Mth.cos(x * PI)); return c * Mth.sqrt(c); }

    // ---- the parts ----

    /** Radians. forward: 0 hangs down, PI/2 points ahead, PI straight up. out: away from the body. in: a raised arm turned towards the middle. */
    static void arm(PlayerModel<?> m, boolean right, float forward, float out, float in) {
        ModelPart a = right ? m.rightArm : m.leftArm;
        a.xRot = -forward;
        a.yRot = right ? -in : in;
        a.zRot = right ? out : -out;
        Stance.JOINTS[right ? 0 : 1] = Stance.JOINTS[right ? 4 : 5] = 0;
    }

    private static void legs(PlayerModel<?> m, float right, float left, float out) {
        m.rightLeg.xRot = -right;
        m.leftLeg.xRot = -left;
        m.rightLeg.zRot = out;
        m.leftLeg.zRot = -out;
        Stance.JOINTS[2] = Stance.JOINTS[3] = 0;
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

    /** Turns the upper body a little further over the hips, together with everything on it. Angles as in torso(). */
    static void lean(PlayerModel<?> m, float bend, float turn, float side) {
        var by = new org.joml.Quaternionf().rotationZYX(side, turn, bend);
        var hip = hip(m);
        for (ModelPart p : new ModelPart[] {m.body, m.head, m.rightArm, m.leftArm}) {
            var at = by.transform(new org.joml.Vector3f(p.x, p.y, p.z).sub(hip)).add(hip);
            p.setPos(at.x, at.y, at.z);
            if (p == m.head) continue;
            var e = new org.joml.Quaternionf(by).rotateZYX(p.zRot, p.yRot, p.xRot).getEulerAnglesZYX(new org.joml.Vector3f());
            p.setRotation(e.x, e.y, e.z);
        }
    }

    private static org.joml.Vector3f hip(PlayerModel<?> m) { return new org.joml.Quaternionf().rotationZYX(m.body.zRot, m.body.yRot, m.body.xRot).transform(new org.joml.Vector3f(0, 12 * m.body.yScale, 0)).add(m.body.x, m.body.y, m.body.z); }

    /** Squashes (below 1) or stretches the chest, and half as much the head. Shoulders and head go up and down with it. */
    static void squeeze(PlayerModel<?> m, float tall) {
        var up = new org.joml.Quaternionf().rotationZYX(m.body.zRot, m.body.yRot, m.body.xRot).transform(new org.joml.Vector3f(0, -12 * m.body.yScale * (tall - 1), 0));
        for (ModelPart p : new ModelPart[] {m.body, m.head, m.rightArm, m.leftArm}) { p.x += up.x; p.y += up.y; p.z += up.z; }
        Gait.swell(m.body, m.body.yScale * tall);
        Gait.swell(m.head, m.head.yScale * (1 + (tall - 1) * 0.5F));
    }

    /** Everything but the legs sinks: they slide up into the body, the feet stay. */
    static void sink(PlayerModel<?> m, float down) { m.body.y += down; m.head.y += down; m.rightArm.y += down; m.leftArm.y += down; }

    /** Two feet side by side on the ground under hips that are somewhere else. */
    private static void feet(PlayerModel<?> m, float hip, float left, float apart) {
        Gait.sole(m, true, 0, apart, 0, hip, left, 0, 0);
        Gait.sole(m, false, 0, apart, 0, hip, left, 0, 0);
    }

    static void clear(PlayerModel<?> m) {
        Gait.swell(m.head, 1);
        Gait.swell(m.body, 1);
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

    /**
     * Stands, but is never still: the weight goes from one leg to the other and rests there, the head looks somewhere and the shoulders follow, the chest breathes.
     * A different seed for everybody. It also chooses between four characters: calm, hands on the hips now and then, bouncing with the music, arms swinging.
     */
    public static Consumer<PlayerModel<?>> idle(float t, float seed) {
        int who = Math.round(seed * 10), kind = (int) (4 * Ease.noise(who, 5));
        float slow = 1.05F + 0.3F * Ease.noise(who, 6), at = t * slow + seed * 2.3F;
        // Held on one side, then over to the other within half a second.
        float w = (float) Math.tanh(3 * Mth.sin(at)), late = (float) Math.tanh(3 * Mth.sin(at - 0.22F)), move = 1 - w * w, b = Mth.sin(t * 2.2F + seed * 2.3F);
        float beat = kind == 2 ? dip(t / BEAT) : 0, look = glance(t * 0.42F * slow + seed, who), follow = glance((t - 0.16F) * 0.42F * slow + seed, who), turning = Math.abs(look - follow) * 1.6F;
        float rest = kind == 1 ? Ease.smooth((Mth.sin(at * 0.5F) - 0.1F) * 3) : 0, swing = kind == 3 ? Mth.sin(at * 2.4F) * (0.4F + 0.6F * move) : 0;
        return m -> {
            clear(m);
            float hip = 11.7F - 0.9F * move - 0.8F * beat, left = 1.7F * w;
            var q = Gait.trunk(m, hip, left, 0, 0.02F + 0.015F * b + 0.05F * beat + 0.03F * move, 0.08F * late + 0.45F * follow, -0.11F * late, 1 + 0.018F * b - 0.035F * beat, 0.25F * b, 1 - 0.02F * beat - 0.02F * move);
            feet(m, hip, left, 0.1F + 0.5F * (kind & 1));
            Gait.arm(m, true, 0.05F * (w - late) + 0.03F * b + 0.42F * swing, 0.1F + 0.03F * b + 0.05F * move + 0.06F * beat, 0, q);
            Gait.arm(m, false, 0.05F * (late - w) - 0.03F * b - 0.42F * swing, 0.1F + 0.03F * b + 0.05F * move + 0.06F * beat, 0, q);
            if (rest > 0) mix(x -> { }, x -> { arm(x, true, -0.42F, 0.62F, -0.5F); arm(x, false, -0.42F, 0.62F, -0.5F); }, rest).accept(m);
            m.head.yRot += 0.55F * look;
            m.head.xRot += 0.14F * turning + 0.09F * beat;
            m.head.zRot += 0.05F * late;
        };
    }

    /** Looks at one place, then quickly at the next: -1 to 1. One place per 1 of x. */
    private static float glance(float x, int who) {
        int i = Mth.floor(x);
        return Mth.lerp(Ease.smooth((x - i) / 0.16F), place(i - 1, who), place(i, who));
    }

    /** Every other time straight ahead. */
    private static float place(int i, int who) { return (i & 1) == 0 ? 0 : 2 * Ease.noise(i, who + 77) - 1; }

    /** way: blocks walked so far, always as much as the actor really moves. pace: how lively, about 0.4 to 1.1. For somebody who walks into the picture and out of it; who starts or stops in it: steps(). */
    public static Consumer<PlayerModel<?>> walk(float way, float pace) { return Gait.walk(way, pace); }

    /** Walks from a stand to a stand, see Gait.steps. */
    public static Consumer<PlayerModel<?>> steps(float way, float all, float toward, Consumer<PlayerModel<?>> stand) { return Gait.steps(way, all, toward, stand); }

    /** One step at a time while the hands work: at every whole number of steps (blocks) both feet stand, one in front of the other. */
    public static Consumer<PlayerModel<?>> tread(float way, float step, float pace) { return Gait.tread(way, step, pace); }

    /** Turns on the spot without sliding, see Gait.turn. */
    public static Consumer<PlayerModel<?>> turn(float done, float all, Consumer<PlayerModel<?>> stand) { return Gait.turn(done, all, stand); }

    /** For steps(): the way to b, seen by somebody who stands at a and looks along yaw. */
    public static float toward(net.minecraft.world.phys.Vec3 a, net.minecraft.world.phys.Vec3 b, float yaw) { return Mth.wrapDegrees(yaw - Mark.towards(a, b)); }

    /** Draws itself up (lift 1) and comes down with its whole weight (thump, see wobble), over any other move. The feet stay. */
    public static Consumer<PlayerModel<?>> stamp(float lift, float thump) { return m -> { squeeze(m, 1 + 0.06F * lift - 0.11F * thump); sink(m, -0.4F * lift + 1.9F * Math.max(0, thump)); lean(m, 0.16F * thump - 0.07F * lift, 0, 0); m.head.xRot += 0.2F * thump - 0.08F * lift; }; }

    /** Bends over the work, over any other move. Radians: forward, turned to its right. */
    public static Consumer<PlayerModel<?>> stoop(float bend, float turn) { return m -> { lean(m, bend, turn, 0); m.head.xRot += 0.3F * bend; }; }

    /** The same, faster: leaning forward, in the air between two steps. The body bends by itself: no Actor.tilt, it would lift the feet off the ground. */
    public static Consumer<PlayerModel<?>> run(float way) { return Gait.run(way, 0.17F); }

    /**
     * A whole jump off both feet. dt: seconds since it left the ground, air: how long it is up there, at is how high (see hop). Down with the arms back before it,
     * legs and arms thrown apart in the air, deep down at the landing and up again. Together with Actor.put(at + hop). Before -0.35 and after air + 0.6 it stands.
     */
    public static Consumer<PlayerModel<?>> leap(float dt, float air) {
        float before = Ease.smooth(dt, -0.34F, -0.1F) * (1 - Ease.span(dt, -0.07F, 0)), up = Ease.smooth(dt, -0.05F, 0.1F) * (1 - Ease.smooth(dt, air - 0.13F, air)), k = Ease.clamp(dt / air);
        float hit = dt < air ? 0 : wobble(dt - air), low = 2.6F * before + 3.4F * Math.max(0, hit);
        return m -> {
            clear(m);
            float hip = 12 - low - 0.5F * Math.min(0, hit), kick = Mth.sin(k * 2 * PI) * 0.12F;
            var q = Gait.trunk(m, hip, 0, 0, 0.42F * before - 0.1F * up + 0.4F * hit, 0, 0, 1 - 0.09F * before + 0.07F * up * Math.abs(1 - 2 * k) - 0.13F * hit, -0.6F * hit, 1 - 0.05F * before - 0.07F * hit);
            feet(m, hip, 0, 0.6F);
            float arms = 0.75F * before + 0.3F * Math.max(0, hit);
            Gait.arm(m, true, arms - 0.25F * up, 0.2F + 2.0F * up + 0.5F * Math.abs(hit), 0, q);
            Gait.arm(m, false, arms - 0.25F * up, 0.2F + 2.0F * up + 0.5F * Math.abs(hit), 0, q);
            if (up > 0) mix(x -> { }, x -> {
                x.rightLeg.setPos(-1.9F, 11.2F, -1.2F);
                x.leftLeg.setPos(1.9F, 11.2F, 0.6F);
                x.rightLeg.setRotation(-0.85F + kick, 0, 0.1F);
                x.leftLeg.setRotation(0.95F + kick, 0, -0.1F);
            }, up).accept(m);
            m.head.xRot += 0.3F * before - 0.22F * up + 0.3F * hit;
        };
    }

    /** The height of a jump that is up for air seconds, in blocks. */
    public static float hop(float dt, float air, float high) { return dt <= 0 || dt >= air ? 0 : high * arc(dt / air); }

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

    /** In the air: the arms go round like the sails of a windmill, the legs run on nothing. */
    public static Consumer<PlayerModel<?>> fall(float t) {
        float a = t * 15, run = whip(t * 2.6F);
        return m -> {
            clear(m);
            var q = Gait.trunk(m, 12, 0, 0, 0.06F * Mth.sin(a), 0.12F * run, 0.08F * Mth.cos(a), 1.05F, 0.4F, 1.03F);
            Gait.arm(m, true, -a, 0.75F, 0, q);
            Gait.arm(m, false, -a + 2.2F, 0.75F, 0, q);
            legs(m, 0.1F + 0.75F * run, 0.1F - 0.75F * run, 0.1F);
            m.head.xRot -= 0.12F;
        };
    }

    /** As small as possible, for a somersault (Actor.turn): legs up in front, hands on them. k 0 to 1. */
    public static Consumer<PlayerModel<?>> tuck(float k) {
        return mix(rest(), m -> {
            clear(m);
            var q = Gait.trunk(m, 12, 0, 0, 0.75F, 0, 0, 0.9F, -0.5F, 0.96F);
            legs(m, 1.75F, 1.6F, 0.05F);
            // Drawn in: the upper ends are inside the body.
            m.rightLeg.setPos(-1.9F, 10.5F, 2.6F);
            m.leftLeg.setPos(1.9F, 10.5F, 2.6F);
            Gait.arm(m, true, -0.85F, -0.12F, 0, q);
            Gait.arm(m, false, -0.85F, -0.12F, 0, q);
            m.head.xRot += 0.6F;
        }, k);
    }

    /** Sits with the legs forward and looks about. The place given to put() is the seat itself. hang: how far the feet hang down, 0 on flat ground, about 0.5 on a slab. */
    public static Consumer<PlayerModel<?>> sit(float t, float hang) {
        float s = Mth.sin(t * 2), w = (float) Math.tanh(2.5 * Mth.sin(t * 0.9F)), foot = Math.max(0, whip(t / BEAT / 2)) * 0.13F;
        return m -> {
            clear(m);
            var q = Gait.trunk(m, 12, 0, 0, -0.12F + 0.03F * s, 0.1F * w, 0.05F * w, 1 + 0.02F * s, 0.2F * s, 1);
            legs(m, 1.5F - 0.75F * hang + foot, 1.44F - 0.75F * hang - 0.6F * foot, 0);
            m.rightLeg.yRot = 0.2F;
            m.leftLeg.yRot = -0.16F;
            Gait.arm(m, true, 0.5F, 0.3F, 0, q);
            Gait.arm(m, false, 0.5F, 0.3F, 0, q);
            m.head.yRot += 0.15F * w;
            shift(m, 10.2F, 1);
        };
    }

    /** In the saddle. bounce -1 to 1: up and down with the horse. */
    public static Consumer<PlayerModel<?>> ride(float bounce) { return ride(bounce, 0); }

    /** bounce as above, throw -1 to 1: 1 while the animal goes up and presses the rider down, -1 while it falls away from under him. */
    public static Consumer<PlayerModel<?>> ride(float bounce, float push) {
        return m -> {
            clear(m);
            // Out of the saddle at the top, deep into it at the bottom.
            var q = Gait.trunk(m, 12 + 1.3F * bounce, 0, 0, 0.2F + 0.17F * push - 0.06F * bounce, 0, 0, 1 - 0.075F * push, 0.5F * bounce, 1 - 0.05F * push);
            // One on each side of the animal. In the middle, where they usually hang, they would be inside it.
            legs(m, 0.5F - 0.12F * push, 0.5F - 0.12F * push, 0.26F + 0.1F * Math.max(0, bounce));
            m.rightLeg.x = -6.3F;
            m.leftLeg.x = 6.3F;
            // The reins: forward as the neck goes down, pulled in as it comes up.
            Gait.arm(m, true, -1.0F + 0.32F * push, 0, 0.3F, q);
            Gait.arm(m, false, -1.0F + 0.32F * push, 0, 0.3F, q);
            // The head stays level.
            m.head.xRot += 0.1F * push;
            shift(m, 10, 0);
        };
    }

    /** Lies on its back, together with Actor.tilt(-90, 0): hands behind the head, one foot tapping with the music. */
    public static Consumer<PlayerModel<?>> lie(float t, float seed) {
        float tap = Math.max(0, whip(t / BEAT / 2 + seed / 2 / PI)), b = Mth.sin(t * 1.9F + seed);
        return m -> {
            clear(m);
            squeeze(m, 1 + 0.015F * b);
            arm(m, true, 2.75F, -0.45F, -0.35F);
            arm(m, false, 2.75F, -0.45F, -0.35F);
            legs(m, 0.05F + 0.3F * tap, 0.02F, 0.08F + 0.05F * Mth.sin(seed));
            m.head.zRot += 0.1F * whip(t / BEAT / 4 + seed);
        };
    }

    /** Four ways to dance in time with the music (style 0 to 3). t counts from a beat. The poses are on the beat and are held, the feet stay or are lifted. */
    public static Consumer<PlayerModel<?>> dance(float t, int style) {
        float beat = t / BEAT, down = dip(beat), sway = whip(beat / 2), late = whip(beat / 2 - 0.05F), slow = whip(beat / 4);
        return switch (style & 3) {
            // Hips left, hips right, the arms in the air follow.
            case 0 -> m -> {
                clear(m);
                float hip = 10.6F + 1.2F * (1 - down), left = 2.1F * sway;
                var q = Gait.trunk(m, hip, left, 0, 0.05F, 0.2F * sway, -0.24F * late, 1.03F - 0.09F * down, 0.4F, 1 - 0.05F * down);
                feet(m, hip, left, 1);
                Gait.arm(m, true, -0.2F, 2.3F - 0.42F * late, 0, q);
                Gait.arm(m, false, -0.2F, 2.3F + 0.42F * late, 0, q);
                m.head.zRot += 0.2F * late;
                m.head.xRot += 0.12F * down;
            };
            // Kicks to the front, the arms swing across.
            case 1 -> m -> {
                clear(m);
                float r = Math.max(0, sway), l = Math.max(0, -sway), hip = 11.7F - 1.3F * (1 - Math.abs(sway));
                var q = Gait.trunk(m, hip, 0.8F * sway, 0, 0.12F - 0.24F * Math.abs(sway), 0.35F * late, -0.08F * late, 1 + 0.06F * (Math.abs(sway) - 0.5F), 0.3F, 1 + 0.04F * (Math.abs(sway) - 0.5F));
                Gait.sole(m, true, 9.5F * r, 0.2F, 5.5F * r, hip, 0.8F * sway, 0, 0);
                Gait.sole(m, false, 9.5F * l, 0.2F, 5.5F * l, hip, 0.8F * sway, 0, 0);
                Gait.arm(m, true, -0.35F + 0.95F * late, 0.35F, 0, q);
                Gait.arm(m, false, -0.35F - 0.95F * late, 0.35F, 0, q);
            };
            // Pumps one fist, nods.
            case 2 -> m -> {
                clear(m);
                float hip = 10.4F + 1.4F * (1 - down), left = 1.2F * slow;
                var q = Gait.trunk(m, hip, left, 0, 0.05F + 0.2F * down, 0.25F * slow, -0.09F * slow, 1.04F - 0.1F * down, 0.3F, 1 - 0.05F * down);
                feet(m, hip, left, 0.8F);
                boolean right = slow > 0;
                float to = Math.abs(slow);
                arm(m, right, 1.1F + to * (1.75F - 0.75F * down), -0.2F * to, 0.1F * (1 - to));
                arm(m, !right, 1.1F - to * 0.5F + 0.35F * down, 0.1F, 0.45F);
                m.head.xRot += 0.32F * down;
            };
            // Up and down on the spot as fast as the shift key goes.
            default -> m -> { float k = 0.5F - 0.5F * whip(beat * 2); duck(k).accept(m); m.head.xRot -= 0.15F * k; };
        };
    }

    // ---- the arms ----

    /** Waves with the right hand: from one side to the other with a short stop at each, the body leans away from it. */
    public static Consumer<PlayerModel<?>> wave(float t) { return waves(t, true); }

    /** Waves with the left hand. */
    public static Consumer<PlayerModel<?>> waveLeft(float t) { return waves(t, false); }

    private static Consumer<PlayerModel<?>> waves(float t, boolean right) {
        float s = whip(t * 1.7F), late = whip(t * 1.7F - 0.12F);
        int to = right ? 1 : -1;
        return m -> {
            arm(m, right, 0.12F, 2.3F + 0.42F * s, 0);
            (right ? m.rightArm : m.leftArm).y -= 0.9F;
            lean(m, -0.02F, 0, to * (0.1F + 0.035F * late));
            m.head.zRot -= to * (0.03F + 0.05F * late);
            m.head.xRot -= 0.05F;
        };
    }

    /** Both arms up, pumping: the chest stretches with them. The feet stay where they are, for jumps see leap(). */
    public static Consumer<PlayerModel<?>> cheer(float t) {
        float s = whip(t * 2.05F), late = whip(t * 2.05F - 0.07F);
        return m -> {
            arm(m, true, 0.2F - 0.12F * s, 2.34F + 0.36F * s, 0);
            arm(m, false, 0.2F - 0.12F * late, 2.34F + 0.36F * late, 0);
            m.rightArm.y -= 0.8F + 0.7F * s;
            m.leftArm.y -= 0.8F + 0.7F * late;
            squeeze(m, 1.01F + 0.045F * s);
            lean(m, -0.05F - 0.05F * s, 0, 0.03F * (s - late));
            m.head.xRot -= 0.16F + 0.08F * late;
        };
    }

    /** Claps on every beat and in between: wide apart, then together quickly, the chest goes with it. */
    public static Consumer<PlayerModel<?>> clap(float t) {
        float open = Math.abs(Mth.sin(t * 2 * PI / BEAT));
        return m -> {
            for (int i = 0; i < 2; i++) { var a = i == 0 ? m.rightArm : m.leftArm; a.setRotation(-1.5F + 0.1F * open, (i == 0 ? -1 : 1) * (0.6F - 0.8F * open), 0); a.z -= 0.8F * (1 - open); }
            squeeze(m, 0.98F + 0.04F * open);
            lean(m, 0.05F - 0.07F * open, 0, 0);
            m.head.xRot += 0.05F * (1 - open);
        };
    }

    /** Jumps (see leap and hop) at each of these times, over whatever they do before and after. */
    public static Consumer<PlayerModel<?>> leaps(Consumer<PlayerModel<?>> does, float t, float air, float... at) {
        for (float a : at) does = mix(does, leap(t - a, air), Ease.window(t - a, -0.34F, -0.2F, air + 0.3F, air + 0.55F));
        return does;
    }

    /** Shows the way with the right arm, a little to the side. The shoulder goes along. */
    public static Consumer<PlayerModel<?>> point(float high) { return m -> { arm(m, true, high, 0, -0.1F); lean(m, 0.05F, -0.2F, 0); }; }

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
    public static Consumer<PlayerModel<?>> raise() { return m -> { arm(m, true, 2.8F, -0.14F, 0); m.rightArm.y -= 0.8F; lean(m, -0.03F, 0, 0.07F); }; }

    /** Carries something big over the head with both hands. */
    public static Consumer<PlayerModel<?>> carry() { return m -> { arm(m, true, 3.0F, -0.06F, 0); arm(m, false, 3.0F, -0.06F, 0); }; }

    /** Throws what it carries over the head (see carry) at dt = 0: down with it, then everything goes up and after it. */
    public static Consumer<PlayerModel<?>> toss(float dt) {
        float wind = Ease.smooth(dt, -0.5F, -0.16F) * (1 - Ease.span(dt, -0.12F, 0)), away = Ease.in(Ease.span(dt, -0.12F, 0.02F)) * (1 - Ease.smooth(dt, 0.35F, 0.8F));
        return m -> {
            arm(m, true, 3.0F + 0.35F * wind - 1.35F * away, -0.06F, 0);
            arm(m, false, 3.0F + 0.35F * wind - 1.35F * away, -0.06F, 0);
            squeeze(m, 1 - 0.1F * wind + 0.09F * away);
            sink(m, 2.2F * wind - 0.6F * away);
            lean(m, -0.24F * wind + 0.3F * away, 0, 0);
        };
    }

    /** With both hands from above, like with a hammer or a hoe: the whole body rears up and comes down with it. raised: see blow(). */
    public static Consumer<PlayerModel<?>> hammer(float raised) {
        float up = Math.max(0, raised), hit = Math.max(0, -raised) * 4;
        return m -> {
            // Overhead the arms go up beside the head, not through it.
            arm(m, true, 0.9F + 1.95F * raised, -0.14F * up, 0.24F * (1 - up));
            arm(m, false, 0.82F + 1.95F * raised, -0.14F * up, 0.42F * (1 - up));
            squeeze(m, 1 + 0.07F * up - 0.09F * hit);
            sink(m, 1.7F * hit + 0.5F * up);
            lean(m, 0.14F - 0.32F * up + 0.34F * hit, 0.12F * up, 0);
            m.head.xRot += 0.14F * hit;
        };
    }

    /** With a sword in the right hand, from above and across: the shoulder winds up and is thrown after it. raised: see blow(). */
    public static Consumer<PlayerModel<?>> slash(float raised) {
        float up = Math.max(0, raised), hit = Math.max(0, -raised) * 4;
        return m -> {
            arm(m, true, 1.05F + 1.7F * raised, -0.28F * up, 0.35F - 0.45F * raised);
            squeeze(m, 1 + 0.05F * up - 0.06F * hit);
            sink(m, 1.1F * hit);
            lean(m, 0.05F - 0.14F * up + 0.2F * hit, 0.42F * up - 0.5F * hit, 0.05F * up);
        };
    }

    /** A straight thrust with the right hand, out of the shoulder. raised: see blow(). */
    public static Consumer<PlayerModel<?>> thrust(float raised) {
        float up = Math.max(0, raised), hit = Math.max(0, -raised) * 4;
        return m -> { arm(m, true, 1.25F - 1.05F * raised, 0.1F, 0.12F - 0.2F * raised); sink(m, 0.8F * hit); lean(m, 0.05F + 0.16F * hit - 0.06F * up, 0.4F * up - 0.5F * hit, 0); };
    }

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
    public static Consumer<PlayerModel<?>> staff(float forward) { return staff(forward, 0.27F); }
    public static Consumer<PlayerModel<?>> staff(float forward, float out) { return m -> arm(m, true, forward, out, 0); }

    /** The left hand carries a light in front, a little to the side. */
    public static Consumer<PlayerModel<?>> light(float high) { return m -> arm(m, false, high, 0.22F, 0); }

    /** Both hands on a pole in front of the chest. */
    public static Consumer<PlayerModel<?>> pole() { return m -> { arm(m, true, 1.3F, 0, 0.3F); arm(m, false, 0.85F, 0, 0.5F); }; }

    /** Looks through a spyglass in the right hand. */
    public static Consumer<PlayerModel<?>> spy() { return m -> arm(m, true, 1.92F - m.head.xRot, 0, 0.26F - m.head.yRot); }
}
