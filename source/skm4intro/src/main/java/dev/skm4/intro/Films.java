package dev.skm4.intro;

import java.util.List;

/**
 * Every film there is, for both sides. The name is also the command that plays it: /intro, and /recap as soon as there is one.
 * A film that is not ready has no command and is offered to nobody. SKM4 Core's Tab screen shows a film when its command exists.
 *
 * How to add one: the README, "Another film, for example a monthly recap".
 */
public enum Films {
    INTRO("intro", "Server introduction", true),
    /** A place for the monthly recap. There is no film for it yet: set this to true together with its running order in client/Film.java. */
    RECAP("recap", "Server recap", false);

    public final String id, title;
    public final boolean ready;

    Films(String id, String title, boolean ready) { this.id = id; this.title = title; this.ready = ready; }

    public static List<Films> shown() { return java.util.Arrays.stream(values()).filter(f -> f.ready).toList(); }

    /** null: no film of that name, or not ready. */
    public static Films of(String id) { for (Films f : shown()) if (f.id.equals(id)) return f; return null; }
}
