package dev.skm4.portal.client;

import dev.skm4.portal.Theme;
import net.minecraft.world.phys.Vec3;

/** Where the camera is. It looks back at the portal from outside, follows the figure a little, and swings into its eyes at the end. */
final class Shot {
    /** focus: what it looks at. yaw, pitch: where it looks. dist: how far away. k: 0 while the scene plays, 1 in the player's eyes. */
    record Look(Vec3 focus, float yaw, float pitch, float dist, float k) {}

    private Shot() {}

    static float smooth(float x) { x = Math.max(0, Math.min(1, x)); return x * x * x * (x * (x * 6 - 15) + 10); }

    /**
     * gate, exit, land, high: the place. side: 1 if the camera stands to the left of the way out. ownPitch: how the player looks up or down.
     * off, down, far: how far beside the way out, how steeply from above and from how far away, see Stage.
     */
    static Look at(Act act, float t, Vec3 gate, float exit, Vec3 land, float high, int side, float ownPitch, float off, float down, float far) {
        Pose p = act.at(t);
        // Never behind the portal: a door would be in the way.
        float x = Math.max(0.5F, p.get(Pose.Ch.F)) - (float) new Vec3(land.x - gate.x, 0, land.z - gate.z).length();
        Vec3 out = Vec3.directionFromRotation(0, exit), eye = land.add(0, 1.62, 0);
        Vec3 focus;
        float follow = act.theme.falls() ? 1 : smooth((t - 0.2F) / 1.6F);
        if (act.theme.falls()) {
            // Down with the figure, a little late.
            float u = (act.at(t - 0.05F).get(Pose.Ch.U) + act.at(t - 0.12F).get(Pose.Ch.U) + act.at(t - 0.2F).get(Pose.Ch.U)) / 3;
            focus = land.add(0, Math.max(0.95, 1.0 + 0.62 * Math.min(high - 1, u)), 0);
        } else {
            Vec3 door = gate.add(out.scale(0.7)).add(0, 1.15, 0);
            Vec3 who = land.add(out.scale(x)).add(0, 0.95, 0);
            focus = door.lerp(who, 0.15 + 0.6 * follow);
        }
        // A slow push in, so that no picture stands still.
        float dist = far * (1.04F - 0.1F * smooth(t / act.back));
        float yaw = exit - side * (off - 5 * smooth(t / act.back)) + 180, pitch = down;
        float k = smooth((t - act.back) / (act.end - act.back));
        if (k > 0) {
            // Around the figure on the shorter way, while it gets closer: past the shoulder and in.
            yaw += -side * (180 - off + 5) * k;
            pitch += (ownPitch - pitch) * k;
            dist *= (1 - k) * (1 - k * 0.35F);
            focus = focus.lerp(eye, Math.min(1, k * 1.25));
        }
        return new Look(focus, yaw, pitch, dist, k);
    }
}
