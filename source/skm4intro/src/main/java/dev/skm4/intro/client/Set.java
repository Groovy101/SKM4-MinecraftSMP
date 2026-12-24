package dev.skm4.intro.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

/** What all scenes share. */
public final class Set {
    public final ClientLevel level;
    public final Stage stage;
    public final Cast cast;
    /** The name of the one who is watching. */
    public final String viewer;
    /** Where the one who is watching really stands. */
    public final Vec3 body;

    Set(ClientLevel level, Stage stage, Cast cast, String viewer, Vec3 body) { this.body = body; this.level = level; this.stage = stage; this.cast = cast; this.viewer = viewer; }
}
