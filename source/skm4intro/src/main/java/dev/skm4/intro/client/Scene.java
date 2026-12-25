package dev.skm4.intro.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/**
 * One part of the film. Everything it shows must follow from t alone (seconds since this scene began): the same t always gives the
 * same picture. That is what makes the skip question able to freeze it, and the camera crew able to jump to any moment.
 */
public abstract class Scene {
    record Cue(float at, Runnable what) {}

    public final String name;
    public final float from, length;
    protected Set set;
    final List<Cue> cues = new ArrayList<>();

    protected Scene(String name, float from, float to) { this.name = name; this.from = from; this.length = to - from; }

    /** Called once for all scenes behind the black card before the film starts. Look for places and work out paths here, this may take a moment. */
    protected void prepare() {}

    /** The scene comes on: hire actors. Always followed by leave(). */
    protected void enter() {}

    /** Actors hired through set.cast are sent home by the film itself. */
    protected void leave() {}

    /** Before every picture: put the actors where they are at t. */
    protected void pose(float t) {}

    protected abstract View camera(float t);

    /** Drawing in the world. Called twice per picture: first for solid things, then for light and petals. */
    protected void draw(WorldDraw w, float t) {}

    /** Drawing on the screen, over the picture and the black bars. */
    protected void overlay(GuiGraphics g, float t, int width, int height) {}

    /** Time of day in ticks (0 sunrise, 6000 noon, 12000 sunset, 18000 midnight). May run on past 24000. */
    protected abstract float sun(float t);

    /** Colour and light of the picture at t. */
    protected Look.Grade grade(float t) { return Look.PLAIN; }

    /** See Part.haze. */
    protected float[] haze(float t) { return null; }

    /** Plays something at the given moment of this scene. Only while the film really runs, never when jumping. */
    protected final void cue(float at, Runnable what) { cues.add(new Cue(at, what)); }
}
