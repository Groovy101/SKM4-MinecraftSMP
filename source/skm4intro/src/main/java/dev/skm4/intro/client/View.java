package dev.skm4.intro.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Where the camera is and what it sees. fov is the vertical angle in degrees. */
public record View(Vec3 pos, float yaw, float pitch, float roll, float fov) {
    public static View at(Vec3 from, Vec3 to, float fov) { return at(from, to, 0, fov); }

    public static View at(Vec3 from, Vec3 to, float roll, float fov) {
        Vec3 d = to.subtract(from);
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        return new View(from, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) -(Mth.atan2(d.y, flat) * Mth.RAD_TO_DEG), roll, fov);
    }

    public Vec3 look() { return Vec3.directionFromRotation(pitch, yaw); }

    public View mix(View o, float k) {
        return new View(pos.lerp(o.pos, k), Mth.rotLerp(k, yaw, o.yaw), Mth.lerp(k, pitch, o.pitch), Mth.lerp(k, roll, o.roll), Mth.lerp(k, fov, o.fov));
    }

    /** The slow breathing of a camera on somebody's shoulder. amount 1 is about a third of a degree. */
    public View breathe(float t, float amount) {
        float a = (float) (Math.sin(t * 0.71) + 0.6 * Math.sin(t * 1.37 + 1)), b = (float) (Math.sin(t * 0.53 + 2) + 0.6 * Math.sin(t * 1.13));
        return new View(pos, yaw + a * 0.2F * amount, pitch + b * 0.16F * amount, roll + a * b * 0.08F * amount, fov);
    }
}
