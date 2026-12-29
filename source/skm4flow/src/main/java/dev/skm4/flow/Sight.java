package dev.skm4.flow;

/**
 * What can be seen of the land from above, where the entrance begins and where SKM4 Intro's card already lets the game look. All heights are blocks above the player.
 * Nothing of Minecraft in here, so that whole logins can be played against it (skm4intro/tools/timelines.sh).
 */
public final class Sight {
    /** The camera has to be so far above the land, or one sees nothing but the ground in front of the lens. */
    private static final float LEAST = 12;
    /** Half of the picture from above, for each block of height. */
    private static final float WIDE = 0.55F;
    private static final int MOST = 36;

    private Sight() {}

    /** How far away the camera begins. chunks: the render distance. */
    public static float sky(int chunks) { return Math.max(40, Math.min(90, chunks * 8F)); }

    /** The lower one of the two cameras: that of the entrance, which comes a little nearer while it waits and looks down at a slant, and that behind the card. */
    public static float camera(int chunks) { return Math.min(sky(chunks) * 0.82F, chunks * 10F); }

    /** The player is inside: so much land or roof lies above them that there is no sky to come from. top: the highest block over the player. */
    public static boolean inside(int chunks, double top) { return camera(chunks) - top < LEAST; }

    /** How far around the player one sees the land. */
    public static int reach(int chunks, double top) { return (int) Math.min(MOST, (camera(chunks) - Math.max(0, top)) * WIDE); }

    /** This place, a mountain perhaps, is higher than the camera. */
    public static boolean above(int chunks, double top) { return top > camera(chunks) - 4; }
}
