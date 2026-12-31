package dev.skm4.flow;

import java.util.ArrayList;
import java.util.List;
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

    /** For the game's camera, where an error would end the game. Null: the game's own view, also after an error. */
    public static View safe(float partial) {
        View[] v = {null};
        Flow.guard("The camera", () -> v[0] = view(partial));
        return v[0];
    }

    private static View view(float partial) {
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
        Scene.Cam c = Departure.cam(partial);
        if (c == null) c = Arrival.cam(partial);
        if (c != null) {
            at = beside(at, Bodies.sceneYaw(mc.player.getUUID()), c);
            dist *= c.near;
            if (o.clip && dist > 0.05F) dist = free(at, look, dist);
        }
        return new View(at.subtract(look.scale(dist)), o.yaw, o.pitch, dist > 0.9F && !Arrival.unseen());
    }

    /** The camera looks at something next to the figure, as far as nothing is in between, and trembles. */
    private static Vec3 beside(Vec3 at, float yaw, Scene.Cam c) {
        Vec3 ahead = Vec3.directionFromRotation(0, yaw), left = Vec3.directionFromRotation(0, yaw - 90), go = left.scale(c.x).add(0, c.y, 0).add(ahead.scale(c.z));
        double far = go.length();
        if (far > 0.01) at = at.add(go.scale(Math.min(1, free(at, go.scale(-1 / far), (float) far) / far)));
        if (c.shake <= 0) return at;
        double t = Flow.now() / 50;
        return at.add(left.scale(c.shake * Math.sin(t * 2.9))).add(0, c.shake * Math.sin(t * 3.7 + 1), 0);
    }

    /** How far the camera can go back from the eyes before it meets a block. */
    static float free(Vec3 eye, Vec3 look, float dist) {
        Minecraft mc = Minecraft.getInstance();
        HitResult hit = mc.level.clip(new ClipContext(eye, eye.subtract(look.scale(dist + 0.3)),
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.MISS ? dist : Math.max(0, (float) hit.getLocation().distanceTo(eye) - 0.3F);
    }

    /** For {@link Way}: the blocks around the player, seen from their eyes. */
    static boolean clear(double x0, double y0, double z0, double x1, double y1, double z1) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.player.getEyePosition();
        return mc.level.clip(new ClipContext(eye.add(x0, y0, z0), eye.add(x1, y1, z1), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
    }

    static float ownYaw(float partial) { return Minecraft.getInstance().player.getViewYRot(partial); }

    static float ownPitch(float partial) { return Minecraft.getInstance().player.getViewXRot(partial); }

    /** The best place to see the whole player: from the front if there is room, else from the side or from higher up. */
    static Orbit faceShot(float dist) { return shots(dist, Minecraft.getInstance().player.getYRot()).getFirst().from; }

    /** The same and the next best ones, for the camera to choose from by the way there. yaw: where the figure looks. */
    static List<Way.Spot> faceShots(float dist, float yaw) {
        return shots(dist, yaw).stream().map(Shot::from).filter(o -> o.dist > dist * 0.55F).limit(10).map(o -> new Way.Spot(o.yaw, o.pitch, o.dist)).toList();
    }

    private record Shot(Orbit from, float score) {}

    /** Best first. */
    private static List<Shot> shots(float dist, float own) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = mc.player.getEyePosition(), knee = mc.player.position().add(0, 0.35, 0);
        List<Shot> all = new ArrayList<>();
        for (float pitch : new float[]{9, 24, 38}) for (float off : new float[]{205, 155, 230, 130, 180, 255, 105, 280, 80}) {
            Vec3 look = Vec3.directionFromRotation(pitch, own + off);
            float d = free(eye, look, dist);
            boolean legs = mc.level.clip(new ClipContext(knee, eye.subtract(look.scale(d)), ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
            float hidden = plants(mc, eye.subtract(look.scale(d)), own + off);
            float score = 2 * d / dist + (legs ? 1 : 0) - pitch / 90 - 2 * hidden;
            // Nothing in the way at all: then the order above decides, which begins in front.
            boolean perfect = legs && d >= dist && pitch < 10 && hidden < 0.12F;
            all.add(new Shot(new Orbit(own + off, pitch, d, true), perfect ? 10 : score));
        }
        all.sort((a, b) -> Float.compare(b.score, a.score));
        return all;
    }

    /** How much of the player is behind tall grass, ferns and the like, seen from here: 0 to 1. They are no obstacle for the camera, but they can fill the picture. */
    private static float plants(Minecraft mc, Vec3 from, float yaw) {
        Vec3 feet = mc.player.position(), side = Vec3.directionFromRotation(0, yaw + 90).scale(0.4);
        int hit = 0;
        for (double up : new double[]{0.4, 1, 1.6}) for (int i = -1; i <= 1; i++) {
            Vec3 to = feet.add(side.scale(i)).add(0, up, 0);
            var what = mc.level.clip(new ClipContext(from.add(side.scale(i * 0.75)), to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
            // What the player stands in is in the way from everywhere.
            if (what.getType() != HitResult.Type.MISS && what.getLocation().distanceTo(to) > 0.7) hit++;
        }
        return hit / 9F;
    }
}
