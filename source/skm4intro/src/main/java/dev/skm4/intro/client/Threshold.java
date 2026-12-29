package dev.skm4.intro.client;

/**
 * The step from the loading picture to the black card, on a server with passwords. Everybody is a spectator there until they have typed theirs, and the game lets a spectator into the world
 * at once, land or not. But the server's request for the password comes behind all the advancements, on a slow connection seconds later. In between one would see the bare world with the chat
 * and the map. So the loading picture stays until the request is there, and wherever that picture is gone too early, the flower is up already.
 * Nothing of Minecraft in here, so that whole logins can be played against it (tools/timelines.sh).
 */
public final class Threshold {
    /** So many seconds after joining the loading picture goes in any case, as with SKM4 Flow. Then it is the flower, and on that Escape works. */
    public static final double LOADING = 120;
    /** The server asks before it sends any land. Once the land under the player has been there for so many ticks, it isn't going to ask: then the password is typed in the chat. */
    public static final int SURE = 10;
    /** So many ticks the flower waits for the request at most. Ticks and not seconds, so that a game that hangs doesn't use them up. */
    public static final int PATIENT = 400;

    private boolean open;
    private double joined;
    private int landed, waited;

    /** A new login. asks: this server can ask for the password on the card, and the player wants it there. */
    public void begin(double now, boolean asks) {
        open = asks;
        joined = now;
        landed = waited = 0;
    }

    /** The request is there, or nobody waits for it any more. Only the next login begins anew. */
    public void clear() { open = false; }

    /** The request may still come, so nothing of the world is to be seen. */
    public boolean due(boolean spectator) { return open && spectator && landed < SURE; }

    /** The loading picture stays, although the game wants to take it away. */
    public boolean keeps(double now, boolean spectator) { return due(spectator) && now - joined < LOADING; }

    /** In every tick, after the game has decided about its loading picture. land: the land under the player is known. In another dimension it has to come anew. */
    public void tick(boolean loading, boolean spectator, boolean land) {
        if (!open) return;
        landed = land ? landed + 1 : 0;
        if (!loading && (!spectator || landed >= SURE || ++waited > PATIENT)) open = false;
    }
}
