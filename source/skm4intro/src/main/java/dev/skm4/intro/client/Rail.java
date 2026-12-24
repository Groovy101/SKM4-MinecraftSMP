package dev.skm4.intro.client;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The path of a camera: a smooth curve through a few points, travelled at an even pace. */
public final class Rail {
    private static final int N = 256;
    /** Points at equal distances along the curve. */
    private final Vec3[] at;
    public final float length;

    private Rail(Vec3[] raw) {
        double[] far = new double[raw.length];
        for (int i = 1; i < raw.length; i++) far[i] = far[i - 1] + raw[i].distanceTo(raw[i - 1]);
        length = (float) far[raw.length - 1];
        at = new Vec3[N + 1];
        for (int i = 0, j = 0; i <= N; i++) {
            double want = length * i / N;
            while (j < raw.length - 2 && far[j + 1] < want) j++;
            double gap = far[j + 1] - far[j];
            at[i] = raw[j].lerp(raw[j + 1], gap < 1.0e-6 ? 0 : Mth.clamp((want - far[j]) / gap, 0, 1));
        }
    }

    public static Rail through(Vec3... p) {
        Vec3[] raw = new Vec3[N * 4 + 1];
        int legs = p.length - 1;
        for (int i = 0; i < raw.length; i++) {
            float f = (float) i / (raw.length - 1) * legs;
            int a = Math.min((int) f, legs - 1);
            float k = f - a;
            // Past the ends the curve is thought to go straight on.
            Vec3 b = p[a], c = p[a + 1], before = a > 0 ? p[a - 1] : b.scale(2).subtract(c), next = a + 2 < p.length ? p[a + 2] : c.scale(2).subtract(b);
            raw[i] = new Vec3(Mth.catmullrom(k, (float) before.x, (float) b.x, (float) c.x, (float) next.x),
                    Mth.catmullrom(k, (float) before.y, (float) b.y, (float) c.y, (float) next.y),
                    Mth.catmullrom(k, (float) before.z, (float) b.z, (float) c.z, (float) next.z));
        }
        return new Rail(raw);
    }

    /** A part of a circle around the middle, seen from above. Angles in degrees, like yaw: 0 is south (+z), 90 is west (-x). */
    public static Rail arc(Vec3 middle, float radius, float height, float fromYaw, float toYaw) {
        Vec3[] p = new Vec3[9];
        for (int i = 0; i < p.length; i++) p[i] = around(middle, Mth.lerp(i / 8F, fromYaw, toYaw), radius, height);
        return through(p);
    }

    /** The place this far from the middle in the direction of the yaw. */
    public static Vec3 around(Vec3 middle, float yaw, double distance, double height) {
        float a = yaw * Mth.DEG_TO_RAD;
        return middle.add(-Math.sin(a) * distance, height, Math.cos(a) * distance);
    }

    /** The same path, but nowhere closer than this to the highest thing under it (trees too). It rises and sinks gently, long before and after the obstacle. */
    public Rail over(Stage stage, float clearance) { return over(stage, clearance, 0.35); }

    /** steep: at most this many blocks up or down per block forward. */
    public Rail over(Stage stage, float clearance, double steep) {
        double[] lift = new double[N + 1];
        for (int i = 0; i <= N; i++) {
            double top = -1.0e9;
            for (int x = -3; x <= 3; x += 3) for (int z = -3; z <= 3; z += 3) top = Math.max(top, stage.top(at[i].x + x, at[i].z + z));
            lift[i] = Math.max(0, top + clearance - at[i].y);
        }
        int reach = 18;
        // Only what the land adds is smoothed, the path's own rise and fall stay as they were drawn. Taking the highest of the neighbourhood first
        // makes sure that the average below can't cut into a peak again.
        double[] y = new double[N + 1];
        for (int i = 0; i <= N; i++) for (int d = -reach; d <= reach; d++) y[i] = Math.max(y[i], lift[Mth.clamp(i + d, 0, N)]);
        // Every lift is carried on to its neighbours, losing a little each step.
        double step = length / N * steep;
        for (int i = 1; i <= N; i++) y[i] = Math.max(y[i], y[i - 1] - step);
        for (int i = N - 1; i >= 0; i--) y[i] = Math.max(y[i], y[i + 1] - step);
        Vec3[] out = new Vec3[N + 1];
        for (int i = 0; i <= N; i++) {
            double sum = 0, weight = 0;
            for (int d = -reach; d <= reach; d++) {
                double w = 1 + Math.cos(Math.PI * d / (reach + 1));
                sum += y[Mth.clamp(i + d, 0, N)] * w;
                weight += w;
            }
            out[i] = new Vec3(at[i].x, at[i].y + sum / weight, at[i].z);
        }
        return new Rail(out);
    }

    /** k: 0 at the start, 1 at the end. Beyond both ends it goes straight on, so a camera never has to stop there. */
    public Vec3 at(float k) {
        float f = k * N;
        int i = Mth.clamp((int) Math.floor(f), 0, N - 1);
        return at[i].lerp(at[i + 1], f - i);
    }
}
