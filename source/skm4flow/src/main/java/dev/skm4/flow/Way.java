package dev.skm4.flow;

import java.util.List;

/**
 * The way of the camera from the sky to the player's face. The straight one ends in the roof over almost everybody who logs out at home, so there are others
 * that come down beside the house and then go in under the roof. Nothing of Minecraft in here, so that it can be tried on the real map (tools/ways.sh).
 */
public final class Way {
    /** Is there nothing between these two places? Blocks, from the player's eyes on. */
    public interface Air { boolean free(double x0, double y0, double z0, double x1, double y1, double z1); }

    /** yaw and pitch: where the camera looks. dist: how far behind the look it sits. */
    public record Spot(float yaw, float pitch, float dist) {}

    /** When the camera stops looking down (from, to) and until when it stays far away (wait), as parts of the way. The first is the straight one. */
    private static final float[][] BENDS = {{0.25F, 1, 0}, {0.1F, 0.85F, 0.08F}, {0, 0.7F, 0.18F}, {0, 0.58F, 0.3F}, {0, 0.46F, 0.4F}};
    private static final int STEPS = 30;
    /** So much room the lens needs above and below. */
    private static final double ROOM = 0.3;

    private final Spot from, to;
    private final int bend;

    private Way(Spot from, Spot to, int bend) {
        this.from = from;
        this.to = new Spot(from.yaw + wrap(to.yaw - from.yaw), to.pitch, to.dist);
        this.bend = bend;
    }

    public Spot end() { return to; }

    /** 0: straight down. */
    public int bend() { return bend; }

    public Spot at(float k) {
        float[] b = BENDS[bend];
        float turn = smooth(k), tilt = smooth((k - b[0]) / (b[1] - b[0])), travel = smooth((k - b[2]) / (1 - b[2]));
        // Distance in equal ratios, so 100 -> 4 blocks feels like one even move and not a brake at the end.
        double d = Math.exp(Math.log(from.dist + 0.4) * (1 - travel) + Math.log(to.dist + 0.4) * travel) - 0.4;
        return new Spot(from.yaw + (to.yaw - from.yaw) * turn, from.pitch + (to.pitch - from.pitch) * tilt, (float) Math.max(0, d));
    }

    /**
     * The first way on which the camera meets nothing, or null: then the player is indoors. ends: good places for the last picture, the best one first.
     * tall: the height of the player, 1 for the normal one.
     */
    public static Way find(Spot from, List<Spot> ends, float tall, Air air) {
        // A bent way costs half as much as a worse last picture: the face from the front is what this is all for.
        for (int cost = 0; cost < 2 * ends.size() + BENDS.length - 2; cost++) for (int bend = cost % 2; bend < BENDS.length && bend <= cost; bend += 2) {
            int end = (cost - bend) / 2;
            if (end >= ends.size()) continue;
            Way w = new Way(from, ends.get(end), bend);
            if (w.open(tall, air)) return w;
        }
        return null;
    }

    private boolean open(float tall, Air air) {
        // From the end on: under a roof most ways fail there.
        double[] last = null;
        for (int i = STEPS; i >= 0; i--) {
            float k = i / (float) STEPS;
            Spot s = at(k);
            double[] p = place(s, tall);
            // Near the player the camera must also see them.
            if (k >= 0.8F && !air.free(0, 0, 0, p[0], p[1], p[2])) return false;
            if (last != null) for (double up = -ROOM; up <= ROOM; up += ROOM) if (!air.free(last[0], last[1] + up, last[2], p[0], p[1] + up, p[2])) return false;
            last = p;
        }
        return true;
    }

    /** Where the camera is then, from the eyes on. The same as in Rig.view. */
    static double[] place(Spot s, float tall) {
        double yaw = Math.toRadians(s.yaw), pitch = Math.toRadians(s.pitch), flat = Math.cos(pitch);
        double down = 0.35 * Math.min(1, s.dist / 3) * tall;
        return new double[]{Math.sin(yaw) * flat * s.dist, Math.sin(pitch) * s.dist - down, -Math.cos(yaw) * flat * s.dist};
    }

    private static float wrap(float a) { a %= 360; return a >= 180 ? a - 360 : a < -180 ? a + 360 : a; }

    private static float smooth(float x) { x = Math.max(0, Math.min(1, x)); return x * x * x * (x * (x * 6 - 15) + 10); }
}
