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
    private static final int DOWN = 0, FORE = 1, BEND = 2, TURN = 3, SIDE = 4, RIGHT_FOOT = 5, LEFT_FOOT = 8, RIGHT_ARM = 11, LEFT_ARM = 16, ALL = 21;

    private final float[] v = new float[ALL];

    public static Stance of() { return new Stance(); }

    /** The hips: how far down and forward. */
    public Stance hip(float down, float fore) { v[DOWN] = down; v[FORE] = fore; return this; }
    /** The upper body over the hips: bent forward, turned to its left, leaning to its left. */
    public Stance torso(float bend, float turn, float side) { v[BEND] = bend; v[TURN] = turn; v[SIDE] = side; return this; }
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

    /** From a (0) to b (1). */
    public static Stance mix(Stance a, Stance b, float k) {
        Stance s = new Stance();
        for (int i = 0; i < ALL; i++) s.v[i] = Mth.lerp(k, a.v[i], b.v[i]);
        return s;
    }

    /** One after the other: at at[i] it is exactly in[i]. Close together it is a blow, far apart it is a held pose. */
    public static Stance track(float t, float[] at, Stance... in) {
        int i = 0;
        while (i < at.length && at[i] <= t) i++;
        if (i == 0) return in[0];
        if (i == at.length) return in[i - 1];
        float k = Ease.span(t, at[i - 1], at[i]);
        return mix(in[i - 1], in[i], k * k * (3 - 2 * k));
    }

    /** Runs as fast as it can. way: blocks so far. The arms are free for what they carry. */
    public static Stance sprint(float way) {
        float p = way * Mth.TWO_PI / 3.1F;
        Stance s = of().hip(2.2F - 1.4F * Mth.abs(Mth.sin(p)), 0).torso(0.52F, -0.22F * Mth.cos(p), 0.06F * Mth.sin(p));
        foot(s, RIGHT_FOOT, p);
        foot(s, LEFT_FOOT, p + Mth.PI);
        float c = Mth.cos(p);
        return s.rightArm(-0.95F * c, 0.12F, 0.1F, 1.55F, 0.25F).leftArm(0.95F * c, 0.12F, 0.1F, 1.55F, 0.25F);
    }

    /** On the ground it goes straight back, then the heel comes up behind and the knee swings through. */
    private static void foot(Stance s, int at, float p) {
        float c = Mth.cos(p), up = Math.max(0, -Mth.sin(p));
        s.put(at, 8.5F * c + 1.5F - 2.5F * up, 0, 7.5F * up * (1 - 0.35F * c));
    }

    @Override public void accept(PlayerModel<?> m) {
        Moves.clear(m);
        Moves.arm(m, true, v[RIGHT_ARM], v[RIGHT_ARM + 1], v[RIGHT_ARM + 2]);
        Moves.arm(m, false, v[LEFT_ARM], v[LEFT_ARM + 1], v[LEFT_ARM + 2]);
        Moves.torso(m, v[BEND], -v[TURN], v[SIDE]);
        Moves.shift(m, v[DOWN], -v[FORE]);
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
