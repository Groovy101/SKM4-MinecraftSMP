package dev.skm4.intro;

/**
 * How long the server keeps one player from harm: from the login on until their own game says that they stand in the world and can act. It comes once per login.
 * Nothing of Minecraft in here, so that whole logins can be played against it (tools/timelines.sh). Times are milliseconds.
 */
public final class Shelter {
    /** JOINS: the world is still on its way to them. CARD: "Click to play" is up. LANDS: they are let in, and SKM4 Flow's entrance plays. LAST: a moment more. OVER: they are in the game. */
    public enum At { JOINS, CARD, LANDS, LAST, OVER }

    /** Longer than the longest login: after 180 seconds without an answer the server ends the connection by itself. */
    private static final long JOINING = 240_000;
    /** The entrance takes six seconds, and longer when the player's game has a hiccup. This is only for a game that never says it is over. */
    private static final long LANDING = 45_000;
    private static final long MOMENT = 3_000;
    /** How far the body may be from where it was, in blocks to the side: water can carry somebody who can't steer. Once they are let in it is their own feet. */
    private static final double DRIFT = 24, STEP = 3;

    private At at = At.OVER;
    private double x, z;
    private long until;

    public At at() { return at; }

    private void go(At next, long until, double x, double z) { at = next; this.until = until; this.x = x; this.z = z; }

    /** The player has joined, or still has to type a password: then nothing of the time has been used yet. */
    public void joins(long now, double x, double z) { go(At.JOINS, now + JOINING, x, z); }

    /** The card is up. Only somebody who has just joined can say that, so it is no way to be invulnerable at will. */
    public void card(double x, double z) { if (at == At.JOINS) go(At.CARD, Long.MAX_VALUE, x, z); }

    /** The card is gone, and the way in begins. */
    public void enters(long now, double x, double z) { if (at == At.CARD) go(At.LANDS, now + LANDING, x, z); }

    /** They stand there and can act. */
    public void landed(long now, double x, double z) { if (at != At.OVER && at != At.LAST) go(At.LAST, now + MOMENT, x, z); }

    /** Whoever does something is in the game. */
    public void acts() { at = At.OVER; }

    public void tick(long now, double x, double z) {
        if (at != At.OVER && (now > until || Math.hypot(x - this.x, z - this.z) > (at == At.JOINS || at == At.CARD ? DRIFT : STEP))) at = At.OVER;
    }

    public boolean safe() { return at != At.OVER; }
}
