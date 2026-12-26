package dev.skm4.intro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Bent arms and legs the way "Actions & Stuff" shows them: the game's blocks stay whole. A bent leg is still one block, from near the hip to the foot.
 * What is too long slides a little into the body, and the rest makes the block slant towards where the knee would be. The foot stays where it is.
 */
final class Joints {
    /** The elbow is this far below the shoulder's joint, the knee below the hip's. */
    private static final float ELBOW = 4, KNEE = 6;

    private Joints() {}

    private static Quaternionf elbow(float bend, float twist) { return new Quaternionf().rotateY(twist).rotateX(-bend).rotateY(-twist); }

    /** j: how far each limb is bent, see Stance. grips: for the right and the left hand, how what it holds is turned against the arm. */
    static void block(PlayerModel<?> m, float[] j, Matrix4f[] grips) {
        grips[0] = limb(m.rightArm, elbow(j[0], -j[4]), j[0], ELBOW, 10, 2.4F, 0.3F);
        grips[1] = limb(m.leftArm, elbow(j[1], j[5]), j[1], ELBOW, 10, 2.4F, 0.3F);
        limb(m.rightLeg, new Quaternionf().rotateX(j[2]), j[2], KNEE, 12, 2.2F, 1.2F);
        limb(m.leftLeg, new Quaternionf().rotateX(j[3]), j[3], KNEE, 12, 2.2F, 1.2F);
    }

    /** joint, length: along the limb, from where it hangs. hide: how much of it may slide into the body. slant: how far it may lean out, in radians; what is still too long then reaches further. */
    private static Matrix4f limb(ModelPart part, Quaternionf turn, float bend, float joint, float length, float hide, float slant) {
        if (Math.abs(bend) < 0.02F) return null;
        Quaternionf q = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
        Vector3f top = new Vector3f(part.x, part.y, part.z);
        Matrix4f bent = new Matrix4f().translation(top).rotate(q).translate(0, joint, 0).rotate(turn).translate(0, -joint, 0);
        Vector3f end = bent.transformPosition(new Vector3f(0, length, 0)), way = new Vector3f(end).sub(top);
        float far = Math.max(0.5F, way.length()), need = Math.max(0, length - far), slide = hide * (1 - (float) Math.exp(-need / hide));
        way.div(far);
        Vector3f out = q.transform(new Vector3f(0, joint, 0));
        out.sub(new Vector3f(way).mul(way.dot(out)));
        float lean = out.lengthSquared() < 1.0e-6F ? 0 : Math.min(slant, (float) Math.acos(Mth.clamp((far + slide) / length, 0, 1)));
        if (lean > 0) out.normalize();
        Vector3f down = new Vector3f(way).mul(Mth.cos(lean)).sub(new Vector3f(out).mul(Mth.sin(lean)));
        Vector3f reached = new Vector3f(way).mul(Math.max(far, length * Mth.cos(lean) - slide)).add(top);
        Vector3f at = new Vector3f(down).mul(-length).add(reached), angles = new Vector3f();
        new Quaternionf().rotationTo(q.transform(new Vector3f(0, 1, 0)), down).mul(q).getEulerAnglesZYX(angles);
        part.setPos(at.x, at.y, at.z);
        part.setRotation(angles.x, angles.y, angles.z);
        // What the hand holds is turned as the lower arm would be.
        Matrix4f grip = new Matrix4f().translation(at).rotateZYX(part.zRot, part.yRot, part.xRot).invert().translate(reached.sub(end)).mul(bent);
        return grip.setTranslation(grip.m30() / 16, grip.m31() / 16, grip.m32() / 16);
    }

    /** How far the top of a leg may be in front of or behind the middle of the body before it is drawn in, in sixteenths. */
    private static final float LOOSE = 1.3F;

    /**
     * The last word on every pose: a body that bends over takes the tops of the legs along, so that no corner of the hips looks out of its back.
     * The soles stay where they are, only the slant of the legs changes.
     */
    static void sockets(PlayerModel<?> m) {
        Quaternionf q = new Quaternionf().rotationZYX(m.body.zRot, m.body.yRot, m.body.xRot);
        Vector3f neck = new Vector3f(m.body.x, m.body.y, m.body.z), front = q.transform(new Vector3f(0, 0, 1));
        for (int i = 0; i < 2; i++) {
            ModelPart leg = i == 0 ? m.rightLeg : m.leftLeg;
            Quaternionf l = new Quaternionf().rotationZYX(leg.zRot, leg.yRot, leg.xRot);
            Vector3f top = new Vector3f(leg.x, leg.y, leg.z), down = l.transform(new Vector3f(0, 1, 0)), sole = new Vector3f(down).mul(12).add(top), way = new Vector3f(down);
            float off = new Vector3f(top).sub(neck).dot(front), kept = LOOSE * (float) Math.tanh(off / LOOSE);
            if (Math.abs(off - kept) < 0.02F) continue;
            // Drawn in, the top comes to lie elsewhere along the body, so once is not enough.
            for (int n = 0; n < 3; n++) {
                top.sub(new Vector3f(front).mul(new Vector3f(top).sub(neck).dot(front) - kept));
                way = new Vector3f(sole).sub(top).normalize();
                top = new Vector3f(way).mul(-12).add(sole);
            }
            // A block that slants more stands on its edge.
            float edge = 2 * (Mth.sqrt(Math.max(0, 1 - way.y * way.y)) - Mth.sqrt(Math.max(0, 1 - down.y * down.y)));
            Vector3f e = new Quaternionf().rotationTo(down, way).mul(l).getEulerAnglesZYX(new Vector3f());
            leg.setPos(top.x, top.y - edge, top.z);
            leg.setRotation(e.x, e.y, e.z);
        }
    }

    static void hand(HumanoidArm arm, Matrix4f[] grips, PoseStack p) {
        Matrix4f grip = grips[arm == HumanoidArm.RIGHT ? 0 : 1];
        if (grip != null) p.mulPose(grip);
    }
}
