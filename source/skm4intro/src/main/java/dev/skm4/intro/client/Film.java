package dev.skm4.intro.client;

import dev.skm4.intro.Films;
import dev.skm4.intro.client.scene.*;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The running order. The times are seconds of the film. The clock runs a little faster or slower in each scene (see pace), so that every
 * cut lands on a beat of the music. Four beats of the film (a BAR) are three beats of the song.
 */
public final class Film {
    public static final float BAR = 2.2222F;
    /** When it is over. Set anew for each film, see Life.more(). */
    static float end = 116;

    final List<Scene> scenes;

    /** How many beats of the song each scene lasts. */
    private final int[] beats;

    private final Set set;
    private Scene on;
    private final Life life;
    /** Cues up to here have been played. */
    private float played = -1;

    /** The running order of each film. beats: how many beats of its song each scene lasts. */
    static Film open(Films film, Set set) {
        return switch (film) {
            case INTRO -> intro(set);
            // Here goes the next one: new Film(set, null, scenes, beats), with Score.song = "recap" and Score.own = true for its own music.
            case RECAP -> throw new IllegalStateException("there is no recap yet");
        };
    }

    private static Film intro(Set set) {
        Life life = Life.from(29.32F);
        float more = life.more();
        Score.later = more;
        Score.own = life.dragon();
        Score.song = Score.own ? "film" : "plain";
        return new Film(set, life, List.of(
                new Dawn(0, 15.26F),
                new Land(15.26F, 29.32F),
                life,
                new Owners(51.55F + more, 64.88F + more),
                new Compiler(64.88F + more, 81.41F + more),
                new Vision(81.41F + more, 99.19F + more),
                new Title(99.19F + more, 110.3F + more),
                new You(110.3F + more, 116 + more)), new int[] {20, 20, 30 + Math.round(more / (BAR / 3)), 18, 24, 24, 15, 8});
    }

    /** life: a scene with places of its own that go to the graphics card while the one before it runs, or null. */
    private Film(Set set, Life life, List<Scene> scenes, int[] beats) {
        this.set = set;
        this.life = life;
        this.scenes = scenes;
        this.beats = beats;
        end = scenes.getLast().from + scenes.getLast().length;
        for (Scene s : scenes) { s.set = set; s.prepare(); }
    }

    Scene at(float t) {
        for (Scene s : scenes) if (t < s.from + s.length) return s;
        return scenes.getLast();
    }

    /** Seconds of the film in one real second. */
    float pace(float t) {
        Scene s = at(t);
        return s.length / (beats[scenes.indexOf(s)] * Score.BEAT);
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

    float[] haze(float t) { Scene s = at(t); return s.haze(t - s.from); }

    Look.Grade grade(float t) { Scene s = at(t); return s.grade(t - s.from); }

    void draw(WorldDraw w, float t) {
        Scene s = at(t);
        if (s != on) return;
        // The places of the next scene go to the graphics card bit by bit, not all at once when it begins.
        if (life != null && s instanceof Land && w.solid()) life.warm();
        s.draw(w, t - s.from);
    }

    void overlay(GuiGraphics g, float t, int width, int height) { Scene s = at(t); s.overlay(g, t - s.from, width, height); }
}
