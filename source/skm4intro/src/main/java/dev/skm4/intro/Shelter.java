package dev.skm4.intro;

/**
 * How long the server keeps one player from harm: from the login on until their own game says that they stand in the world and can act. It comes once per login.
 * Nothing of Minecraft in here, so that whole logins can be played against it (tools/timelines.sh). Times are milliseconds.
 */
public final class Shelter {
    /**
     * JOINS: the world is still on its way to them. CARD: "Click to play" is up, or the entrance waits. LANDS: they are on the way in. LAST: a moment more. OVER: they are in the game.
     * NEWS: like JOINS, but their game is an older one that never says when it is ready, so nothing protects them until the card.
     */
    public enum At { JOINS, NEWS, CARD, LANDS, LAST, OVER }

    /** Longer than the longest login: after 180 seconds without an answer the server ends the connection by itself. */
    private static final long JOINING = 240_000;
    /** The entrance takes five seconds, and longer when the player's game has a hiccup. This is only for a game that never says it is over; older ones never do. */
    private static final long LANDING = 45_000, OLD = 12_000;
    private static final long MOMENT = 3_000;
    /** How far the body may be from where it was, in blocks to the side: water can carry somebody who can't steer. Once they are let in it is their own feet. */
    private static final double DRIFT = 24, STEP = 3;
    /**
     * Nobody walks so far in one tick: the server has put them somewhere else, into jail for example, and they are kept from harm there too.
     * A changed game could jump like that by itself, so it only counts PUTS times in a login. Otherwise it would be a way across the whole map.
     */
    private static final double PUT = 10;
    private static final int PUTS = 2;

    /** Their game says when the player can act. */
    private final boolean says;
    private At at = At.OVER;
    private double x, z, lastX, lastZ;
    private long until;
    /** The card may come after the film as well, once. */
    private boolean watched;
    private int puts;

    public Shelter(boolean says) { this.says = says; }

    public At at() { return at; }

    /** Joined, and nothing has come yet. */
    public boolean fresh() { return at == At.JOINS || at == At.NEWS; }

    private void go(At next, long until, double x, double z) { at = next; this.until = until; this.x = lastX = x; this.z = lastZ = z; }

    /** The player has joined, or still has to type a password: then nothing of the time has been used yet. */
    public void joins(long now, double x, double z) { puts = PUTS; go(says ? At.JOINS : At.NEWS, now + JOINING, x, z); }

    /** The card is up. Only somebody who has just joined, or has just seen the first film, can say that, so it is no way to be invulnerable at will. */
    public void card(double x, double z) {
        if (!fresh() && !(watched && at == At.LANDS)) return;
        watched = false;
        go(At.CARD, Long.MAX_VALUE, x, z);
    }

    /** The first film is over. The server knows by itself that there was one. */
    public void watched(long now, double x, double z) {
        watched = says;
        go(At.LANDS, now + (says ? LANDING : OLD), x, z);
    }

    /** The way in begins. */
    public void enters(long now, double x, double z) { if (at == At.CARD) go(At.LANDS, now + (says ? LANDING : OLD), x, z); }

    /** They stand there and can act. */
    public void landed(long now, double x, double z) {
        if (at == At.OVER || at == At.LAST) return;
        if (at == At.NEWS) at = At.OVER; else go(At.LAST, now + MOMENT, x, z);
    }

    /** Whoever does something is in the game. */
    public void acts() { at = At.OVER; }

    public void tick(long now, double x, double z) {
        if (at == At.OVER) return;
        if (at != At.LAST && puts > 0 && Math.hypot(x - lastX, z - lastZ) > PUT) { puts--; this.x = x; this.z = z; }
        lastX = x;
        lastZ = z;
        if (now > until || Math.hypot(x - this.x, z - this.z) > (fresh() || at == At.CARD ? DRIFT : STEP)) at = At.OVER;
    }

    public boolean safe() { return at != At.OVER && at != At.NEWS; }
}
