package dev.skm4.flags;

import net.minecraft.world.phys.Vec3;

import java.util.List;

/** How a cord hangs between two points. */
public final class Curve {
    private Curve() {}

    /** How far the middle hangs under the straight line. */
    public static double sag(Vec3 a, Vec3 b, int slack) { return a.distanceTo(b) * slack * 0.006; }

    public static Vec3 at(Vec3 a, Vec3 b, double sag, double u) {
        return new Vec3(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u - 4 * u * (1 - u) * sag, a.z + (b.z - a.z) * u);
    }

    /** The straight distance from point to point. */
    public static double length(List<Vec3> points) {
        double d = 0;
        for (int i = 1; i < points.size(); i++) d += points.get(i - 1).distanceTo(points.get(i));
        return d;
    }

    /** The square of the shortest distance from a place to the whole line. */
    public static double near(List<Vec3> points, int slack, double drop, Vec3 from) {
        double best = Double.MAX_VALUE;
        for (int i = 1; i < points.size(); i++) {
            Vec3 a = points.get(i - 1), b = points.get(i);
            double sag = sag(a, b, slack);
            int n = Math.max(4, (int) (a.distanceTo(b) * 2));
            for (int k = 0; k <= n; k++) {
                Vec3 p = at(a, b, sag, k / (double) n);
                double y = Math.max(p.y - drop, Math.min(p.y, from.y));
                best = Math.min(best, from.distanceToSqr(p.x, y, p.z));
            }
        }
        return best;
    }
}
