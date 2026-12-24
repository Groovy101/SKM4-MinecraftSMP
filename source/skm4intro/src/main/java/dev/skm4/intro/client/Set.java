package dev.skm4.intro.client;

import net.minecraft.client.multiplayer.ClientLevel;

/** What all scenes share. */
public final class Set {
    public final ClientLevel level;
    public final Stage stage;
    public final Cast cast;
    /** The name of the one who is watching. */
    public final String viewer;

    Set(ClientLevel level, Stage stage, Cast cast, String viewer) { this.level = level; this.stage = stage; this.cast = cast; this.viewer = viewer; }
}
