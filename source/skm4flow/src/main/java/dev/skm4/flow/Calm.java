package dev.skm4.flow;

/**
 * Has the game caught up after joining? Told about every picture and every word of the server's clock, asked by whoever wants to begin something worth seeing.
 * Nothing of Minecraft in here, so that whole logins can be played against it (skm4intro/tools/timelines.sh). All times are seconds.
 */
public final class Calm {
    /** After so long it begins anyway, whatever is still missing. Only the time in which somebody really waits for it counts. */
    public static final double MOST = 30;
    /** A picture that took longer than this was a hiccup. After USUAL seconds only the bad ones count: some computers never do better. */
    private static final double HICCUP = 0.25, BAD = 0.6, USUAL = 6;
    /** So long without a hiccup, and so long without being put somewhere else. */
    private static final double QUIET = 0.8, STOOD = 0.6;
    /** So long the clock may be silent at first. It comes once a second. */
    private static final double UNHEARD = 3;

    private double last, hiccup, bad, moved, waited, asked;
    /** For the log: time that did not count, because nobody was looking or a reload was on, and because the game hung or something else was in front. */
    private double away, lost;
    private double heard;
    private long ticks;
    /** The clock's last word came neither in a bunch with others (then the game is still working through old ones) nor much too late. */
    private boolean even;
    private double late;

    public Calm() { reset(0); }

    /** A new login. */
    public void reset(double now) {
        last = hiccup = bad = moved = now;
        waited = away = lost = 0;
        asked = heard = -1;
        ticks = 0;
        even = false;
        late = 0;
    }

    /** Somebody will have to wait anew, for example for the entrance after a password. */
    public void again() { waited = away = lost = 0; asked = -1; }

    /** A picture has been drawn. */
    public void picture(double now) {
        double took = now - last;
        if (took > HICCUP) hiccup = now;
        if (took > BAD) bad = now;
        last = now;
    }

    /** The server said what time it is. It does that every twenty of its own ticks. */
    public void clock(double now, long time) {
        double took = now - heard, meant = (time - ticks) * 0.05;
        even = heard >= 0 && meant > 0 && meant < 60 && took > meant * 0.5;
        late = Math.max(0, took - meant);
        heard = now;
        ticks = time;
    }

    /** The player was put somewhere else, or falls. */
    public void moved(double now) { moved = now; }

    /**
     * May it begin? land: how much of the land around the player can be drawn, 0 to 1.
     * free: somebody is looking, and nothing else is in front. Without that it never begins, and the time doesn't count.
     */
    public boolean there(double now, float land, boolean free) {
        double since = asked < 0 ? 0 : now - asked;
        asked = now;
        if (!free) { away += since; return false; }
        // One long hiccup is not half of the patience.
        waited += Math.min(since, 2);
        lost += Math.max(0, since - 2);
        return waited >= MOST || land >= enough() && flows(now) && server(now) && (waited > 4 || now - moved > STOOD);
    }

    /**
     * Is one place of the land there to be seen? known: it has come from the server at all. empty: there is no block, only sky or void. drawn: the game can draw it.
     * hidden: out of sight, as nearly everything is in a cave or a hall below the ground. Only what is in sight gets drawn, so there it is enough that the land is known. middle: the player's own place.
     */
    public static boolean seen(boolean known, boolean empty, boolean drawn, boolean hidden, boolean middle) { return known && (empty || drawn || hidden && !middle); }

    /**
     * Is somebody looking at the game? told: what the window system told the game last. focused: what it says when asked now. touched: seconds since a key was pressed or the mouse moved
     * over the window while neither of the two said yes.
     */
    public static boolean looks(boolean told, boolean focused, double touched) { return told || focused || touched < LOOKED; }

    private static final double LOOKED = 5;

    /** The last corner of the land may never be drawn, if a hill hides it from the camera. */
    private float enough() { return waited < 4 ? 0.99F : waited < 12 ? 0.85F : 0.6F; }

    private boolean flows(double now) {
        boolean strict = waited < USUAL;
        // The picture that is being worked on right now counts too.
        return now - last < (strict ? HICCUP : BAD) && now - (strict ? hiccup : bad) > QUIET;
    }

    private boolean server(double now) {
        if (heard < 0) return waited > UNHEARD;
        // A slow server is not the player's hurry: the longer it goes on, the more is taken for normal.
        double slack = 1.5 + 0.15 * waited;
        return even && late < slack && now - heard < 1 + slack;
    }

    /** For the log. */
    public String toString() {
        String s = String.format(java.util.Locale.ROOT, "waited %.1f s, server %s", waited, heard < 0 ? "not heard" : even ? String.format(java.util.Locale.ROOT, "%.1f s late", late) : "uneven");
        if (away > 1) s += String.format(java.util.Locale.ROOT, ", and %.0f s in which nobody looked at this window or a reload was on", away);
        return lost > 1 ? s + String.format(java.util.Locale.ROOT, ", and %.0f s in which the game hung or something else was in front", lost) : s;
    }
}
