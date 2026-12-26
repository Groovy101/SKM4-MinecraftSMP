package dev.skm4.portal.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * One moment of the figure. Angles of head, body, arms and legs are in radians like the game's model, those of the whole figure in degrees.
 * Every arm and leg is one block that turns where it hangs. There are no elbows and no knees.
 */
final class Pose {
    /** F: how far out of the portal. S: to its own left. U: how high the lowest point of the figure is above the floor. PITCH, ROLL, SPIN, YAW: the whole figure. TALL: squash and stretch. LONG: the trunk alone. */
    enum Ch { F, S, U, PITCH, ROLL, SPIN, YAW, TALL, LONG, BX, BY, BZ, HX, HY, HZ, RX, RY, RZ, LX, LY, LZ, RLX, RLZ, LLX, LLZ, BULGE }

    static final int N = Ch.values().length;
    /** How high above the feet the figure turns when it tips over, in blocks. */
    static final float MIDDLE = 0.85F, SIZE = 0.9375F / 16;

    final float[] v = new float[N];

    float get(Ch c) { return v[c.ordinal()]; }

    // ---- the parts, in sixteenths, y down as in the game's model ----

    static final float[][] BOXES = {{-4, -8, -4, 4, 0, 4}, {-4, 0, -2, 4, 12, 2}, {-3, -2, -2, 1, 10, 2}, {-1, -2, -2, 3, 10, 2}, {-2, 0, -2, 2, 12, 2}, {-2, 0, -2, 2, 12, 2}};

    private Quaternionf trunk() { return new Quaternionf().rotationZYX(get(Ch.BZ), get(Ch.BY), get(Ch.BX)); }

    /** Where each part hangs: head, trunk, right arm, left arm, right leg, left leg. The hips stay in place and the trunk bends above them. */
    Vector3f[] joints() {
        Quaternionf q = trunk();
        Vector3f neck = q.transform(new Vector3f(0, -12 * get(Ch.LONG), 0)).add(0, 12, 0);
        return new Vector3f[] {neck, neck, q.transform(new Vector3f(-5, 2, 0)).add(neck), q.transform(new Vector3f(5, 2, 0)).add(neck), new Vector3f(-1.9F, 12, 0), new Vector3f(1.9F, 12, 0)};
    }

    float[][] angles() {
        return new float[][] {{get(Ch.HX), get(Ch.HY), get(Ch.HZ)}, {get(Ch.BX), get(Ch.BY), get(Ch.BZ)}, {get(Ch.RX), get(Ch.RY), get(Ch.RZ)}, {get(Ch.LX), get(Ch.LY), get(Ch.LZ)},
                {get(Ch.RLX), 0, get(Ch.RLZ)}, {get(Ch.LLX), 0, get(Ch.LLZ)}};
    }

    /** The whole figure without its place: turned, tipped over and squashed. Forward is +z. */
    Matrix4f body() {
        float tall = Math.max(0.12F, get(Ch.TALL)), wide = 1 / (float) Math.sqrt(tall);
        return new Matrix4f().rotateY(-rad(get(Ch.YAW))).translate(0, MIDDLE, 0).rotateY(-rad(get(Ch.SPIN))).rotateZ(rad(get(Ch.ROLL))).rotateX(rad(get(Ch.PITCH)))
                .translate(0, -MIDDLE, 0).scale(wide, tall, wide);
    }

    static float rad(float d) { return (float) Math.toRadians(d); }

    /** From the game's model to blocks above the feet. */
    static Matrix4f stand() { return new Matrix4f().scale(SIZE, -SIZE, -SIZE).translate(0, -24.016F, 0); }

    Matrix4f part(int i, Matrix4f body) {
        Vector3f at = joints()[i];
        float[] a = angles()[i];
        Matrix4f m = new Matrix4f(body).mul(stand()).translate(at).rotateZYX(a[2], a[1], a[0]);
        return i == 1 ? m.scale(1, get(Ch.LONG), 1) : m;
    }

    /** The lowest corner of all, so that the figure can lie, sit and roll on the floor without anybody working out how high it is then. */
    float lowest() {
        Matrix4f b = body();
        float low = Float.MAX_VALUE;
        Vector3f c = new Vector3f();
        for (int i = 0; i < 6; i++) {
            Matrix4f m = part(i, b);
            float[] x = BOXES[i];
            for (int k = 0; k < 8; k++) low = Math.min(low, m.transformPosition(c.set(x[(k & 1) * 3], x[1 + (k >> 1 & 1) * 3], x[2 + (k >> 2 & 1) * 3])).y);
        }
        return low;
    }

    /** k 0: as the game had it, 1: this pose. */
    void put(PlayerModel<?> m, float k) {
        ModelPart[] p = {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg};
        Vector3f[] at = joints();
        float[][] a = angles();
        for (int i = 0; i < 6; i++) {
            p[i].x += (at[i].x - p[i].x) * k; p[i].y += (at[i].y - p[i].y) * k; p[i].z += (at[i].z - p[i].z) * k;
            p[i].xRot += (a[i][0] - p[i].xRot) * k; p[i].yRot += (a[i][1] - p[i].yRot) * k; p[i].zRot += (a[i][2] - p[i].zRot) * k;
        }
        m.body.yScale = 1 + (get(Ch.LONG) - 1) * k;
        m.hat.copyFrom(m.head); m.jacket.copyFrom(m.body); m.rightSleeve.copyFrom(m.rightArm); m.leftSleeve.copyFrom(m.leftArm); m.rightPants.copyFrom(m.rightLeg); m.leftPants.copyFrom(m.leftLeg);
    }

    /** All players share one model, and the game does not put every number back by itself. */
    static void straighten(PlayerModel<?> m) {
        for (ModelPart p : new ModelPart[] {m.head, m.hat, m.body, m.jacket, m.rightArm, m.rightSleeve, m.leftArm, m.leftSleeve, m.rightLeg, m.rightPants, m.leftLeg, m.leftPants}) p.resetPose();
    }
}
