package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

/**
 * The player's figure in a {@link Scene}: where it is and how it is held. Blocks and degrees, seen from where it stands at the end: x to its left, y up, z forwards.
 * Everything at 0 is the figure standing there, arms down.
 */
final class Doll {
    /** Where the feet are. */
    float x, y, z;
    /** yaw: turns to its left. pitch: leans forwards. roll: leans to its right. All round the point `pivot` blocks over the feet, 0.9 are the hips. */
    float yaw, pitch, roll, pivot;
    /** Squash and stretch, from the feet. */
    float sx, sy, sz;
    /** Arms, legs and head. */
    Skin.Stance st;
    /** white: like milk or paper, 0 to 1. glow: white and shining by itself, 0 to 1. tint: a colour over the skin. */
    float white, glow;
    /** How brightly something next to it shines on it, 0 to 15, for the night: a fire, a beach. */
    float lit;
    int tint;
    /** Hides or moves the single cubes of the skin; see Skin.Motion. */
    Skin.Motion motion;
    /** Not to be seen at all. */
    boolean gone;

    Doll() { rest(); }

    /** Back to standing there. */
    Doll rest() {
        x = y = z = yaw = pitch = roll = pivot = white = glow = lit = 0;
        sx = sy = sz = 1;
        st = new Skin.Stance();
        tint = 0xFFFFFF;
        motion = Skin.STILL;
        gone = false;
        return this;
    }

    /** Bouncy: wider when it is lower. k above 0: flat, below 0: long. */
    void squash(float k) { sy = 1 - k; sx = sz = 1 + k * 0.6F; }

    /** From the pose of the scene to the one of the figure: still blocks and y up, the feet at the origin. */
    void place(PoseStack ps) {
        ps.translate(x, y, z);
        if (yaw != 0) ps.mulPose(Axis.YP.rotationDegrees(yaw));
        ps.translate(0, pivot, 0);
        if (pitch != 0) ps.mulPose(Axis.XP.rotationDegrees(pitch));
        if (roll != 0) ps.mulPose(Axis.ZP.rotationDegrees(roll));
        ps.translate(0, -pivot, 0);
        ps.scale(sx, sy, sz);
    }

    /**
     * To hold or wear something: from the pose of the scene to a limb, still in blocks, y up, z forwards, x to its left, turning with the limb. The origin is its joint:
     * HEAD: the neck, the head goes from y 0 to 0.47, half as wide. Arms: the shoulder, the hand is at y -0.59. BODY: the neck, down to -0.7. Legs: the hip, the foot is at y -0.7.
     */
    void limb(PoseStack ps, Skin.Limb limb) {
        place(ps);
        model(ps);
        Skin.joint(ps, limb, st);
        ps.scale(-16 / 0.9375F, -16 / 0.9375F, 16 / 0.9375F);
        ps.mulPose(Axis.YP.rotationDegrees(180));
    }

    /** Where the game puts a player model that looks along z, in skin pixels. */
    static void model(PoseStack ps) {
        ps.mulPose(Axis.YP.rotationDegrees(180));
        ps.scale(-0.9375F, -0.9375F, 0.9375F);
        ps.translate(0, -1.501F, 0);
        ps.scale(1 / 16F, 1 / 16F, 1 / 16F);
    }

    /** What the cubes do, with the colours of the figure. */
    Skin.Motion cubes() {
        return (c, p) -> {
            p.tint = tint;
            p.white = white;
            motion.place(c, p);
            p.glow = Math.max(p.glow, glow);
        };
    }
}
