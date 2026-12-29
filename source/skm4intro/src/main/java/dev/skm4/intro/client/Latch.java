package dev.skm4.intro.client;

import java.util.function.BooleanSupplier;

/**
 * The order of things on the black card with the flower: the server's word, the click or the password, the wait until the game has caught up, and only then the way in.
 * Nothing of Minecraft in here, so that whole logins can be played against it (tools/timelines.sh). All times are seconds.
 */
public final class Latch {
    /**
     * NONE: no card. WORD: the server hasn't said yet whether this player is new. ASKS: for the click, or for the password.
     * WAITS: that is done, now the game has to catch up. OPENS: the flower bursts.
     */
    public enum At { NONE, WORD, ASKS, WAITS, OPENS }

    /** From the burst until the card breaks into the world. */
    public static final double OPENING = 0.45;
    /** After a password the petals of it fly into the flower first. */
    public static final double HOME = 0.24;
    /**
     * The word is sent before any land. Once the land under the player has been there for so long, it is not coming any more.
     * SILENT is for a connection on which nothing comes at all; Escape works all that time.
     */
    public static final double LOST = 5, SILENT = 150;

    private At at = At.NONE;
    private boolean typed, film, quick;
    private double ticked, silent, landed, out, burst;

    public At at() { return at; }

    /** The player has done their part. */
    public boolean clicked() { return at == At.WAITS || at == At.OPENS; }

    /** The password was right just now. */
    public boolean typed() { return typed; }

    /** Seconds since the click that somebody has seen, below 0 before it. */
    public float out() { return clicked() ? (float) out : -1; }

    /** The same since the flower began to burst. */
    public float burst() { return at == At.OPENS ? (float) burst : -1; }

    /** There was nothing to wait for. */
    public boolean quick() { return quick; }

    /** word: this server will say whether the player is new. */
    public void begin(double now, boolean word) {
        clear();
        ticked = now;
        if (word) at = At.WORD;
    }

    public void clear() {
        at = At.NONE;
        typed = film = quick = false;
        silent = landed = out = burst = 0;
    }

    /** The word has come. card: the player has to click. Without that the card, if it can be seen already, opens by itself. False: too late, nobody waits for it any more. */
    public boolean word(boolean card, boolean seen) {
        if (at != At.WORD) return false;
        if (card) at = At.ASKS; else if (seen) go(); else clear();
        return true;
    }

    public boolean click() {
        if (at != At.ASKS) return false;
        go();
        return true;
    }

    /** film: the film's own card comes next, and that one waits for the land by itself. */
    public void password(boolean film) {
        go();
        typed = true;
        this.film = film;
    }

    /** The password is asked for after all. */
    public void back() {
        clear();
        at = At.ASKS;
    }

    private void go() {
        clear();
        at = At.WAITS;
    }

    /** A picture was drawn. step: seconds since the one before, and never more than a slow picture may take, so that a hiccup swallows nothing. */
    public void picture(double step) {
        if (clicked()) out += step;
        if (at == At.OPENS) burst += step;
    }

    /**
     * In every tick. front: nothing lies over the card. land: the land under the player is known. settled: the game has caught up; only asked while it matters.
     * True: the card is through, let the player in.
     */
    public boolean tick(double now, boolean front, boolean land, BooleanSupplier settled) {
        double passed = Math.max(0, Math.min(1, now - ticked));
        ticked = now;
        switch (at) {
            case WORD -> {
                silent += passed;
                if (land) landed += passed;
                if (landed > LOST || silent > SILENT) go();
            }
            case WAITS -> {
                if (!front || typed && out < HOME && !film) return false;
                if (!film && !settled.getAsBoolean()) return false;
                quick = out < 0.1 || typed && out < HOME + 0.1;
                at = At.OPENS;
                burst = 0;
            }
            case OPENS -> { return front && burst >= OPENING; }
            default -> {}
        }
        return false;
    }
}
