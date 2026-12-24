package dev.skm4.intro.client;

import dev.skm4.intro.client.scene.*;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** The running order. The times are bar lines of the music ("Creator", 108 beats a minute, a bar is 2.222 seconds), so every cut lands on the beat. */
public final class Film {
    public static final float BAR = 2.2222F;
    public static final float END = 116.0F;

    final List<Scene> scenes = List.of(
            new Dawn(0, 15.26F),
            new Land(15.26F, 29.32F),
            new Life(29.32F, 51.55F),
            new Owners(51.55F, 64.88F),
            new Compiler(64.88F, 81.41F),
            new Vision(81.41F, 99.19F),
            new Title(99.19F, 110.3F),
            new You(110.3F, END));

    private final Set set;
    private Scene on;
    /** Cues up to here have been played. */
    private float played = -1;

    Film(Set set) {
        this.set = set;
        for (Scene s : scenes) { s.set = set; s.prepare(); }
    }

    Scene at(float t) {
        for (Scene s : scenes) if (t < s.from + s.length) return s;
        return scenes.getLast();
    }

    /** Before every picture. live: the film is running and not being jumped about in, so sounds may play. */
    View frame(float t, boolean live) {
        Scene s = at(t);
        if (s != on) {
            strike();
            on = s;
            s.enter();
        }
        if (live) for (Scene c : scenes) for (Scene.Cue q : c.cues) {
            float at = c.from + q.at();
            if (at > played && at <= t) q.what().run();
        }
        played = t;
        s.pose(t - s.from);
        return s.camera(t - s.from);
    }

    /** Nobody of the cast stays in the world. */
    void strike() {
        Scene s = on;
        on = null;
        try {
            if (s != null) s.leave();
        } catch (RuntimeException | LinkageError e) {
            // The film may end because of an error already. Clearing up must not add one that nobody catches.
            dev.skm4.intro.SKM4Intro.LOG.error("[SKM4 Intro] Clearing up after a scene failed", e);
        } finally {
            set.cast.dismiss();
        }
    }

    float sun(float t) { Scene s = at(t); return s.sun(t - s.from); }

    Look.Grade grade(float t) { Scene s = at(t); return s.grade(t - s.from); }

    void draw(WorldDraw w, float t) { Scene s = at(t); if (s == on) s.draw(w, t - s.from); }

    void overlay(GuiGraphics g, float t, int width, int height) { Scene s = at(t); s.overlay(g, t - s.from, width, height); }
}
