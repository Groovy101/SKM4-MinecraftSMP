package dev.skm4.flow;

import java.util.Locale;

/** What somebody arrives in: the wind that brings them, what appears on them, and what stays on the ground. With a scene only that is played, and the other three wait until it is taken off. */
record Outfit(Style wind, Reveal reveal, Mark mark, Scene scene) {
    static final Outfit PLAIN = new Outfit(Style.PETALS, Reveal.NONE, Mark.NONE, Scene.NONE);

    /** "wind,reveal,mark,scene". What is missing or not known is the plain one. */
    static Outfit of(String s) {
        String[] p = s == null ? new String[0] : s.split(",", -1);
        return new Outfit(p.length > 0 ? Style.find(p[0].trim()) : Style.PETALS, p.length > 1 ? Reveal.find(p[1].trim()) : Reveal.NONE, p.length > 2 ? Mark.find(p[2].trim()) : Mark.NONE,
                p.length > 3 ? Scene.find(p[3].trim()) : Scene.NONE);
    }

    @Override public String toString() { return wind.name().toLowerCase(Locale.ROOT) + "," + reveal.id() + "," + mark.id() + "," + scene.id; }
}
