package dev.skm4.flow;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One camera for both ways: it circles the player at a distance, and at distance 0 it is the player's own view. */
public final class Rig {
    public record View(Vec3 pos, float yaw, float pitch, boolean showSelf) {}

    /** yaw and pitch: where the camera looks. dist: how far behind the look the camera sits. */
    record Orbit(float yaw, float pitch, float dist, boolean clip) {
        static Orbit mix(Orbit a, Orbit b, float turn, float tilt, float travel) {
            // Distance in equal ratios, so 100 -> 4 blocks feels like one even move and not a brake at the end.
            float d = (float) Math.exp(Mth.lerp(travel, Math.log(a.dist + 0.4F), Math.log(b.dist + 0.4F))) - 0.4F;
            return new Orbit(Mth.lerp(turn, a.yaw, b.yaw), Mth.lerp(tilt, a.pitch, b.pitch), Math.max(0, d), b.clip);
        }
    }

    private Rig() {}

    public static View view(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        Orbit o = Departure.orbit(partial);
        if (o == null) o = Arrival.orbit(partial);
        if (o == null) return null;
        Vec3 eye = mc.player.getEyePosition(partial);
        Vec3 look = Vec3.directionFromRotation(o.pitch, o.yaw);
        float dist = o.dist;
        if (o.clip && dist > 0.05F) dist = free(eye, look, dist);
        // From further away the eyes are too high a middle: aim at the chest.
        Vec3 at = eye.subtract(0, 0.35 * Mth.clamp(dist / 3F, 0F, 1F) * mc.player.getBbHeight() / 1.8, 0);
        return new View(at.subtract(look.scale(dist)), o.yaw, o.pitch, dist > 0.9F && !Arrival.unseen());
    }

    /** How far the camera can go back from the eyes before it meets a block. */
    static float free(Vec3 eye, Vec3 look, float dist) {
        Minecraft mc = Minecraft.getInstance();
        HitResult hit = mc.level.clip(new ClipContext(eye, eye.subtract(look.scale(dist + 0.3)),
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS ? dist : Math.max(0, (float) hit.getLocation().distanceTo(eye) - 0.3F);
    }

    static float ownYaw(float partial) { return Minecraft.getInstance().player.getViewYRot(partial); }

    static float ownPitch(float partial) { return Minecraft.getInstance().player.getViewXRot(partial); }

    /** The best place to see the whole player: from the front if there is room, else from the side or from higher up. */
    static Orbit faceShot(float dist) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.player.getEyePosition(), knee = mc.player.position().add(0, 0.35, 0);
        float own = mc.player.getYRot(), top = -1;
        Orbit best = null;
        for (float pitch : new float[]{9, 24, 38}) for (float off : new float[]{205, 155, 230, 130, 180, 255, 105, 280, 80}) {
            Vec3 look = Vec3.directionFromRotation(pitch, own + off);
            float d = free(eye, look, dist);
            boolean legs = mc.level.clip(new ClipContext(knee, eye.subtract(look.scale(d)), ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
            float score = 2 * d / dist + (legs ? 1 : 0) - pitch / 90;
            if (score > top + 0.01F) { top = score; best = new Orbit(own + off, pitch, d, true); }
            if (legs && d >= dist && pitch < 10) return best;
        }
        return best;
    }
}
