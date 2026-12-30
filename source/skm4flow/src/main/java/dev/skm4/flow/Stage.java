package dev.skm4.flow;

/**
 * How a scene and the camera of the one who comes in get along. A scene is made to be seen from the front, but under a roof the camera often finds only a place beside the
 * player, and there a rider or a photographer stands before the lens. Nothing of Minecraft in here, so that it can be tried without the game (lab: check).
 */
final class Stage {
    private Stage() {}

    /** As far beside the front, to both sides, as the camera may begin so that a scene looks as it was made. It swings on by about 15 degrees while the scene runs, see Arrival.drift. */
    static final float LEFT = -25, RIGHT = 5;
    /** Around the player and on the line to the camera nobody may stand while the figure comes, in blocks. At its beginning, when the camera is still far away, that reaches further. NEAR: without a scene. */
    private static final double AROUND = 3, LINE = 1.1, FIRST = 5.5, NEAR = 0.9;

    /** Which way the scene looks: to the camera, if the camera is not in front of it anyway. The figure turns to where the player looks when it lands. own, camera: yaw. */
    static float turned(float own, float camera) {
        float off = wrap(camera - own - 180);
        return own + off - Math.max(LEFT, Math.min(RIGHT, off));
    }

    /** Whether somebody at x, z from the player is in the picture. yaw, far: of the camera. t: how long the scene runs already, below 0 without one. wide: half their width. */
    static boolean inWay(double x, double z, float yaw, double far, float t, double wide) {
        double a = Math.toRadians(yaw), round = (t < 0 ? NEAR : t < 12 ? FIRST : AROUND) + wide;
        // The camera sits behind its look. along: how far they are on the way to it, next: how far beside that way.
        double along = x * Math.sin(a) - z * Math.cos(a), next = Math.abs(x * Math.cos(a) + z * Math.sin(a));
        return x * x + z * z <= round * round || along > 0 && along < far + 0.8 + wide && next < LINE + wide;
    }

    static float wrap(float a) { a %= 360; return a >= 180 ? a - 360 : a < -180 ? a + 360 : a; }
}
