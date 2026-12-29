package dev.skm4.flow;

import java.util.Locale;

/** What somebody arrives in: the wind that brings them, what appears on them, and what stays on the ground. */
record Outfit(Style wind, Reveal reveal, Mark mark) {
    static final Outfit PLAIN = new Outfit(Style.PETALS, Reveal.NONE, Mark.NONE);

    /** "wind,reveal,mark". What is missing or not known is the plain one. */
    static Outfit of(String s) {
        String[] p = s == null ? new String[0] : s.split(",", -1);
        return new Outfit(p.length > 0 ? Style.find(p[0].trim()) : Style.PETALS, p.length > 1 ? Reveal.find(p[1].trim()) : Reveal.NONE, p.length > 2 ? Mark.find(p[2].trim()) : Mark.NONE);
    }

    @Override public String toString() { return wind.name().toLowerCase(Locale.ROOT) + "," + reveal.id() + "," + mark.id(); }
}
