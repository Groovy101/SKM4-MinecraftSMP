package dev.skm4.flow;

/**
 * The course of the entrance: from the sky, down, in front of the face, into the eyes. It is counted in steps, one for each tick, and a tick only counts when somebody could see it.
 * Nothing of Minecraft in here, so that whole logins can be played against it (skm4intro/tools/timelines.sh).
 */
public final class Flight {
    public enum Phase { SKY, GLIDE, FACE, ENTER }
    /** What has to happen now. LEAVE: from the sky to the player. BUILD: the figure begins to form. OPEN: into the eyes. OVER: that was all. */
    public enum Cue { NONE, LEAVE, BUILD, SETTLE, OPEN, OVER }

    static final int GLIDE = 34, FACE = 26, ENTER = 14;
    /** The figure starts this long before the camera has arrived. */
    static final int EARLY = 28, SOON = 14;
    int early = EARLY;
    /** So much longer in front of the figure, when something appears on it that wants to be seen. */
    int hold;
    /** The sky is shown at least this long. */
    private static final int SKY = 12;
    /** Without a way down the figure gets this long in front of the camera before the greeting. */
    static final int GATHER_WAIT = 28;

    /** null: there is no entrance. */
    Phase phase;
    /** Steps in this phase, and in all. */
    int age, all;

    public Phase phase() { return phase; }
    public int age() { return age; }
    public int all() { return all; }

    public void begin() { next(Phase.SKY); all = 0; early = EARLY; hold = 0; }

    public void stop() { phase = null; }

    private void next(Phase p) { phase = p; age = 0; }

    /** One tick that counts. ready: the game has caught up. Only the way down waits for that; what has begun is played to its end. */
    public Cue step(boolean ready) {
        if (phase == null) return Cue.NONE;
        age++;
        all++;
        switch (phase) {
            case SKY -> { if (ready && age >= SKY) return Cue.LEAVE; }
            case GLIDE -> {
                if (age >= GLIDE) { next(Phase.FACE); return Cue.SETTLE; }
                if (age == GLIDE - early) return Cue.BUILD;
            }
            case FACE -> { if (age >= FACE + hold) return Cue.OPEN; }
            case ENTER -> { if (age >= ENTER) return Cue.OVER; }
        }
        return Cue.NONE;
    }

    public void glide() { next(Phase.GLIDE); }

    /** Something is in the way of the glide: straight to the place in front of the player. */
    public void face() { next(Phase.FACE); age = -GATHER_WAIT; }

    public void enter() { next(Phase.ENTER); }

    /**
     * After a hiccup the game makes up for the lost ticks, up to ten of them before the next picture. Counted all, the camera would jump and the petals be over
     * before anybody has seen them. So only a few count between two pictures, and the entrance takes longer instead.
     */
    public static final class Stride {
        /** Pictures that take longer than this are a hiccup, or a very slow computer. */
        private static final double SLOW = 0.2;
        private static final int MOST = 4, FEW = 2;
        private int steps;
        private double last, before;

        /** A picture has been drawn. */
        public void picture(double now) { before = last; last = now; steps = 0; }

        /** Does this tick count? */
        public boolean step(double now) { return ++steps <= (now - last > SLOW || last - before > SLOW ? FEW : MOST); }
    }
}
