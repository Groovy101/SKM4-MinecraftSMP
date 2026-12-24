package dev.skm4.peek.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

/**
 * Arms and head of busy players. The pose is blended over whatever the game and other mods made of the model, never added to it, so it stays right
 * while walking, riding or holding something. Only angles are changed.
 */
public final class Poser {
    /** A screen is being drawn: player figures in it keep their own pose. */
    static boolean inScreen;
    private static final Vector3f AIM = new Vector3f();
    /** The pose of the player being drawn right now, for mods that move the model once more afterwards. */
    private static PlayerModel<?> model;
    private static final float[] RIGHT = new float[4], LEFT = new float[4], HEAD = new float[4]; // x, y, z, weight

    private Poser() {}

    public static void pose(PlayerModel<?> m, LivingEntity entity) {
        model = null;
        if (inScreen || PanelPainter.drawingDoll || !(entity instanceof AbstractClientPlayer p)) return;
        Figure f = Peers.of(p);
        if (f == null || (f.arms == 0 && f.typingArms == 0 && f.sleep == 0) || !PeekSettings.POSES.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) return;
        if (Compat.arrested(p)) return;
        RIGHT[3] = LEFT[3] = HEAD[3] = 0;
        float time = p.tickCount + WorldView.partial();
        if (f.arms > 0) panel(m, f, p, Figure.ease(f.arms), time);
        if (f.typingArms > 0) typing(f, Figure.ease(f.typingArms), time);
        if (f.sleep > 0) {
            float w = Figure.ease(f.sleep) * (p.isSleeping() ? 0 : 1);
            // From wherever the head was, for example looking at a chest left open
            float k = HEAD[3] > 0 ? w : 1;
            set(HEAD, Mth.lerp(k, HEAD[0], 0.72F + Mth.sin(time * 0.07F) * 0.06F), Mth.lerp(k, HEAD[1], 0), Mth.lerp(k, HEAD[2], Mth.sin(time * 0.035F) * 0.10F), Math.max(HEAD[3], w));
        }
        model = m;
        put(m);
    }

    /** While both hands are at the panel, what they held is put away; a sword would stick through it. */
    public static boolean handsTaken(LivingEntity entity) {
        if (inScreen || PanelPainter.drawingDoll || !(entity instanceof AbstractClientPlayer p)) return false;
        Figure f = Peers.of(p);
        return f != null && f.arms > 0.4F && PeekSettings.POSES.get() && !Compat.arrested(p);
    }

    /** EMF animates the model after everybody else; put our angles back for as far as they count. */
    static void again(java.util.function.Predicate<ModelPart> same) {
        if (model != null && same.test(model.rightArm)) put(model);
    }

    private static void put(PlayerModel<?> m) {
        if (RIGHT[3] > 0) {
            blend(m.rightArm, RIGHT);
            m.rightSleeve.copyFrom(m.rightArm);
        }
        if (LEFT[3] > 0) {
            blend(m.leftArm, LEFT);
            m.leftSleeve.copyFrom(m.leftArm);
        }
        if (HEAD[3] > 0) {
            blend(m.head, HEAD);
            m.hat.copyFrom(m.head);
        }
    }

    private static void panel(PlayerModel<?> m, Figure f, AbstractClientPlayer p, float w, float time) {
        float pw = f.pw, ph = f.ph, unit = f.unit;
        float dx = Math.clamp(f.x - pw / 2, -pw / 2 - 12, pw / 2 + 12), dy = Math.clamp(f.y - ph / 2, -ph / 2 - 12, ph / 2 + 12);
        boolean right = p.getMainArm() == HumanoidArm.RIGHT; // both hands are free: see handsTaken
        aim(f, dx, dy, unit, 0.02F + 0.05F * f.tap);
        point(right ? m.rightArm : m.leftArm, right ? RIGHT : LEFT, w);
        // A tap: the hand comes up a little and falls
        (right ? RIGHT : LEFT)[0] -= Mth.sin(f.tap * Mth.PI) * 0.16F;
        // The other hand holds the panel at its lower corner
        aim(f, (right ? -1 : 1) * pw * 0.36F, ph * 0.46F, unit, -0.02F);
        point(right ? m.leftArm : m.rightArm, right ? LEFT : RIGHT, w);
        aim(f, dx * 0.7F, dy * 0.7F, unit, 0);
        float ty = AIM.y + 4; // eyes
        float yaw = (float) Mth.atan2(-AIM.x, -AIM.z), pitch = (float) Mth.atan2(ty, Mth.sqrt(AIM.x * AIM.x + AIM.z * AIM.z));
        set(HEAD, Math.clamp(pitch * 0.85F, -0.6F, 0.95F), Math.clamp(yaw * 0.8F, -0.8F, 0.8F), 0, w);
    }

    /** Into the model's own space: pixels, y down from the neck, z towards the back. */
    private static void aim(Figure f, float dx, float dy, float unit, float lift) {
        Place.point(f, dx, dy, unit, lift, AIM);
        AIM.set(AIM.x / Place.PIXEL, 24 - (AIM.y + 0.125F * f.crouch) / Place.PIXEL, -AIM.z / Place.PIXEL);
    }

    /** Turns an arm so that it points from its shoulder at AIM. */
    private static void point(ModelPart arm, float[] out, float w) {
        float x = AIM.x - arm.x, y = AIM.y - arm.y, z = AIM.z - arm.z, l = Mth.sqrt(x * x + y * y + z * z);
        set(out, -(float) Math.acos(Math.clamp(y / l, -1F, 1F)), (float) Mth.atan2(-x, -z), 0, w);
    }

    private static void typing(Figure f, float w, float time) {
        float idle = Mth.sin(time * 0.09F) * 0.02F;
        boolean rightMain = f.player.getMainArm() == HumanoidArm.RIGHT;
        boolean mainFull = !f.player.getMainHandItem().isEmpty(), offFull = !f.player.getOffhandItem().isEmpty();
        // A hand that holds something stays lower, so that the thing does not hide the face
        mix(RIGHT, ((rightMain ? mainFull : offFull) ? -0.62F : -1.02F) + idle + press(f.keyRight), -0.36F, 0, w);
        mix(LEFT, ((rightMain ? offFull : mainFull) ? -0.62F : -1.02F) - idle + press(f.keyLeft), 0.36F, 0, w);
        mix(HEAD, 0.42F, Mth.sin(time * 0.045F) * 0.10F, 0, w * 0.8F);
    }

    private static float press(float key) {
        return Mth.sin(key * Mth.PI) * 0.30F;
    }

    private static void set(float[] to, float x, float y, float z, float w) {
        to[0] = x;
        to[1] = y;
        to[2] = z;
        to[3] = w;
    }

    /** Adds a second pose to one that may already be there. */
    private static void mix(float[] to, float x, float y, float z, float w) {
        if (to[3] == 0) {
            set(to, x, y, z, w);
            return;
        }
        float k = w / (w + to[3]);
        set(to, Mth.lerp(k, to[0], x), Mth.lerp(k, to[1], y), Mth.lerp(k, to[2], z), Math.max(w, to[3]));
    }

    private static void blend(ModelPart part, float[] to) {
        part.xRot = turn(part.xRot, to[0], to[3]);
        part.yRot = turn(part.yRot, to[1], to[3]);
        part.zRot = turn(part.zRot, to[2], to[3]);
    }

    private static float turn(float from, float to, float w) {
        float d = (to - from) % Mth.TWO_PI;
        if (d > Mth.PI) d -= Mth.TWO_PI;
        if (d < -Mth.PI) d += Mth.TWO_PI;
        return from + d * w;
    }
}
