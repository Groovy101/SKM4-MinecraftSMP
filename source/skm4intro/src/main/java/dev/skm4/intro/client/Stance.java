package dev.skm4.intro.client;

import java.util.function.Consumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * A pose for a fight. It says where the feet are, and the legs reach them: nobody slides or hangs in the air. Knees and elbows are only how the pose is thought: every limb is shown as one block, see Joints.
 * Lengths in sixteenths of a block, angles in radians. Two of them can be mixed, and track() goes through a row of them.
 */
public final class Stance implements Consumer<PlayerModel<?>> {
    /** How far the joints of the actor are bent that is being posed: right arm, left arm, right leg, left leg; then how much the two elbows are twisted around the arm. */
    static final float[] JOINTS = new float[6];
    private static final int DOWN = 0, FORE = 1, BEND = 2, TURN = 3, SIDE = 4, RIGHT_FOOT = 5, LEFT_FOOT = 8, RIGHT_ARM = 11, LEFT_ARM = 16, CHEST = 21, ALL = 22;

    private final float[] v = new float[ALL];

    private static final int[] SWINGS = {BEND, TURN, SIDE, CHEST, RIGHT_ARM, RIGHT_ARM + 1, RIGHT_ARM + 2, LEFT_ARM, LEFT_ARM + 1, LEFT_ARM + 2};

    public static Stance of() { return new Stance(); }

    /** The hips: how far down and forward. */
    public Stance hip(float down, float fore) { v[DOWN] = down; v[FORE] = fore; return this; }
    /** The upper body over the hips: bent forward, turned to its left, leaning to its left. */
    public Stance torso(float bend, float turn, float side) { v[BEND] = bend; v[TURN] = turn; v[SIDE] = side; return this; }
    /** The chest, and half as much the head: above 0 stretched, below 0 squashed. About -0.12 for a hard landing or a heavy blow. */
    public Stance chest(float k) { v[CHEST] = k; return this; }
    /** The right foot: forward (or back, below 0), out to the side, off the ground. */
    public Stance right(float forward, float out, float lift) { return put(RIGHT_FOOT, forward, out, lift); }
    public Stance left(float forward, float out, float lift) { return put(LEFT_FOOT, forward, out, lift); }
    /** The right arm: 0 hangs down, PI/2 points ahead, PI straight up; out: away from the body, in: a raised arm turned to the middle; elbow: how far it is bent, twist: to which side it bends (0 up and forward, 1.5 to the middle). */
    public Stance rightArm(float forward, float out, float in, float elbow, float twist) { return put(RIGHT_ARM, forward, out, in, elbow, twist); }
    public Stance leftArm(float forward, float out, float in, float elbow, float twist) { return put(LEFT_ARM, forward, out, in, elbow, twist); }

    private Stance put(int at, float... what) { System.arraycopy(what, 0, v, at, what.length); return this; }

    public Stance copy() { Stance s = new Stance(); System.arraycopy(v, 0, s.v, 0, ALL); return s; }

    /** The same with the hips a little lower, the feet a little off the ground and the upper body bent a little more. */
    public Stance nudge(float down, float right, float left, float bend) { Stance s = copy(); s.v[DOWN] += down; s.v[RIGHT_FOOT + 2] += right; s.v[LEFT_FOOT + 2] += left; s.v[BEND] += bend; return s; }

    /** For somebody in the air: the legs keep moving. Sixteenths of a block forward. */
    public Stance kick(float right, float left) { Stance s = copy(); s.v[RIGHT_FOOT] += right; s.v[LEFT_FOOT] += left; return s; }

    /** For a pose that is held: out of breath, the weight goes from one foot to the other, the arms come a moment later. The feet stay. k: 1 after a fight, more when it takes all their strength. */
    public Stance live(float t, float k) {
        Stance s = copy();
        float breath = Mth.sin(t * 4.6F), after = Mth.sin(t * 4.6F - 0.9F), sway = Mth.sin(t * 2.1F) + 0.4F * Mth.sin(t * 3.7F + 1);
        s.v[DOWN] -= 0.35F * k * breath;
        s.v[FORE] += 0.9F * k * sway;
        s.v[CHEST] += 0.03F * k * breath;
        s.v[BEND] += k * (0.06F * sway - 0.045F * breath);
        s.v[TURN] += 0.07F * k * Mth.sin(t * 2.1F - 0.7F);
        s.v[RIGHT_ARM] += 0.08F * k * after;
        s.v[LEFT_ARM] += 0.06F * k * after;
        s.v[RIGHT_ARM + 1] += 0.05F * k * breath;
        return s;
    }

    /** From a (0) to b (1). */
    public static Stance mix(Stance a, Stance b, float k) {
        Stance s = new Stance();
        for (int i = 0; i < ALL; i++) s.v[i] = Mth.lerp(k, a.v[i], b.v[i]);
        return s;
    }

    /** One after the other: at at[i] it is in[i]. Close together it is a blow, and arms, chest and back swing on a little behind it; far apart it is a held pose. */
    public static Stance track(float t, float[] at, Stance... in) {
        int i = 0;
        while (i < at.length && at[i] <= t) i++;
        if (i == 0) return in[0];
        if (i == at.length) return ring(in[i - 1], t, at, i, in);
        float k = Ease.span(t, at[i - 1], at[i]);
        k = k * k * (3 - 2 * k);
        Stance from = in[i - 1];
        return mix(at[i] - at[i - 1] > 0.2F ? ring(from, t, at, i, in) : from, in[i], k);
    }

    /** What is left of the swing with which it came to in[i - 1]. The feet stand where they are. */
    private static Stance ring(Stance s, float t, float[] at, int i, Stance[] in) {
        if (i < 2) return s;
        float quick = 1 - Ease.span(at[i - 1] - at[i - 2], 0.15F, 0.45F), dt = t - at[i - 1], k = 0.3F * quick * (float) Math.exp(-6 * dt) * Mth.sin(dt * 15);
        if (Math.abs(k) < 0.002F) return s;
        Stance r = s.copy();
        for (int n : SWINGS) r.v[n] += k * (in[i - 1].v[n] - in[i - 2].v[n]);
        return r;
    }

    /** Runs as fast as it can: the run of Gait as a stance, so that it can be mixed with the others. way: blocks so far. The arms are free for what they carry. */
    public static Stance sprint(float way) {
        float cycle = way / Gait.RUN, step = 2 * cycle - 0.16F, up = Gait.rise(step), hip = Gait.hips(cycle), v = Gait.whip(cycle - 0.805F), late = Gait.whip(cycle - 0.82F);
        Stance s = of().hip(12 - hip, 0).torso(0.24F + 0.15F * (1 - up), -0.2F * late, 0.1F * late).chest(0.085F * (up - 0.5F));
        foot(s, RIGHT_FOOT, cycle, hip);
        foot(s, LEFT_FOOT, cycle + 0.5F, hip);
        return pump(pump(s, RIGHT_ARM, v), LEFT_ARM, -v);
    }

    /** v 1: all the way back, -1: in front of the body. */
    private static Stance pump(Stance s, int at, float v) { return v > 0 ? s.put(at, -0.78F * v, 0.12F + 0.38F * v, 0, 0, 0) : s.put(at, -0.9F * v, 0.12F * (1 + v), -0.32F * v, 0, 0); }

    private static void foot(Stance s, int at, float cycle, float hip) {
        float[] l = Gait.leg(cycle);
        s.put(at, l[1] - 12 * Mth.sin(l[0]), 0, Math.max(0, hip + l[2] - 12 * Mth.cos(l[0])));
    }

    @Override public void accept(PlayerModel<?> m) {
        Moves.clear(m);
        Moves.arm(m, true, v[RIGHT_ARM], v[RIGHT_ARM + 1], v[RIGHT_ARM + 2]);
        Moves.arm(m, false, v[LEFT_ARM], v[LEFT_ARM + 1], v[LEFT_ARM + 2]);
        Moves.torso(m, v[BEND], -v[TURN], v[SIDE]);
        Moves.shift(m, v[DOWN], -v[FORE]);
        if (v[CHEST] != 0) Moves.squeeze(m, 1 + v[CHEST]);
        JOINTS[0] = v[RIGHT_ARM + 3];
        JOINTS[1] = v[LEFT_ARM + 3];
        JOINTS[4] = v[RIGHT_ARM + 4];
        JOINTS[5] = v[LEFT_ARM + 4];
        JOINTS[2] = leg(m.rightLeg, -1, RIGHT_FOOT);
        JOINTS[3] = leg(m.leftLeg, 1, LEFT_FOOT);
    }

    /** Turns the thigh so that the foot gets where it should be, and returns how far the knee has to bend. */
    private float leg(ModelPart leg, int side, int foot) {
        float x = side * v[foot + 1], y = 12 - v[DOWN] - v[foot + 2], z = v[FORE] - v[foot], far = Math.max(2.5F, Mth.sqrt(x * x + y * y + z * z));
        float knee = far >= 12 ? 0 : 2 * (float) Math.acos(far / 12);
        leg.xRot = (float) Math.atan2(z, Mth.sqrt(x * x + y * y) * (y < 0 ? -1 : 1)) - knee / 2;
        leg.yRot = 0;
        leg.zRot = (float) Math.atan2(-x, Math.max(0.5F, y));
        return knee;
    }
}
