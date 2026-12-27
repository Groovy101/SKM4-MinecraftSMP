package dev.skm4.tv;

/** The time by which the pictures run, in milliseconds. */
public final class Clock {
    private Clock() {}
    /** How long a single player world has been paused in all. Only changed by the client, once per frame. */
    public static volatile long paused;
    /** What has to be added to {@link #now} to get the clock of the server's computer. */
    private static volatile long ahead;
    private static boolean known;

    /** Of this computer. It stands still while a single player world is paused. */
    public static long now() { return System.nanoTime() / 1_000_000 - paused; }
    /** On the server: its own clock. In a single player world it stands still as well while that is paused. */
    static long wall() { return System.currentTimeMillis() - paused; }
    /** In the game of a player: the clock of the server, so the same moment for everybody. */
    public static long server() { return now() + ahead; }

    /**
     * The server has told its time. The message was on its way for a while, and while the world loads that can be seconds, so the one that says the latest time is the best one.
     * Between good ones it gives way slowly, because no two clocks run at the same speed.
     */
    static synchronized void told(long server) {
        long s = server - now();
        ahead = known ? Math.max(s, ahead - 5) : s;
        known = true;
    }
    public static synchronized void forget() { known = false; }
}
