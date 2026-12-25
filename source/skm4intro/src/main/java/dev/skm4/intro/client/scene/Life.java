package dev.skm4.intro.client.scene;

import dev.skm4.intro.client.*;
import dev.skm4.intro.client.scene.life.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** What one could do here: build, fight, farm, ride, or none of that. Five pictures; the fight is a short one when there is no dragon for it. */
public final class Life extends Scene {
    private final Part build = new Keystone();
    private final Part fight;
    private final Fields farm = new Fields();
    private final Part ride = new Stampede();
    private final Part none = new Friends();
    /** So long would it be with five pictures of two bars each. */
    private static final float PLAIN = 22.23F;
    private final List<Part> parts;
    /** When each of them begins. */
    private final float[] starts = new float[5];
    private Part.Pupils pupils;
    private Air.Horizon horizon;

    private Life(float from, Part fight) {
        super("life", from, from + PLAIN + (Keystone.ALL + Fields.ALL + Stampede.ALL + Friends.ALL) * Film.BAR / 3 + fight.length() - 5 * Part.LENGTH);
        this.fight = fight;
        parts = List.of(build, fight, farm, ride, none);
        for (int i = 1; i < 5; i++) starts[i] = starts[i - 1] + parts.get(i - 1).length();
    }

    public static Life from(float from) { return new Life(from, BossFight.or(new Sparring())); }

    /** How many seconds it is longer than with five pictures of the same length. */
    public float more() { return length - PLAIN; }
    /** Whether there is a dragon in it. */
    public boolean dragon() { return fight instanceof BossFight; }

    @Override protected void prepare() {
        // Those who lie on the ground need the most even place, those who fight the widest of the others. The riders look for their own.
        List<Stage.Spot> free = new ArrayList<>();
        for (Stage.Spot s : set.stage.spots) free.add(Mark.free(set.stage, s));
        free.sort(Comparator.comparingDouble(this::uneven));
        none.prepare(set, free.removeFirst());
        free.sort(Comparator.comparingDouble((Stage.Spot s) -> (s.deck() ? 1 : 0) - s.radius() * 0.5 + uneven(s) * 0.5));
        fight.prepare(set, free.removeFirst());
        free.sort(Comparator.comparingDouble(s -> s.deck() ? 6 : rough(s)));
        build.prepare(set, floor(free.removeFirst()));
        farm.prepare(set, floor(free.removeFirst()));
        ride.prepare(set, set.stage.plaza);
        horizon = new Air.Horizon(set.stage);
        for (Part p : parts) {
            View v = p.camera(p.length() / 2);
            float view = 0;
            for (int i = -1; i <= 1; i++) view += set.stage.far(v.pos(), v.yaw() + i * 18, Math.min(v.pitch(), 0) - 3, 45) / 3;
            p.wood = 1 - Ease.smooth(view, 14, 42);
        }
        for (int i = 0; i < parts.size(); i++) { int n = i; parts.get(i).sounds((beat, what) -> cue(starts[n] + beat * Moves.BEAT, what)); }
    }

    /** How many blocks around the middle are higher or lower than it. */
    private double uneven(Stage.Spot s) {
        if (s.deck()) return 7;
        // Not down in a gorge or under a roof of rock, where it is dark.
        double n = 2 * Math.max(0, Math.abs(s.at().y - set.stage.heart.y) - 6) + (set.level.getBrightness(LightLayer.SKY, BlockPos.containing(s.at()).above()) < 14 ? 40 : 0);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) { Vec3 p = set.stage.stand(s, s.at().x + x, s.at().z + z); if (Math.abs(p.y - s.at().y) > 0.1) n++; }
        return n;
    }

    /** The same with trees: how unfit a place is for a house. */
    private double rough(Stage.Spot s) {
        double n = uneven(s);
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (set.stage.top(s.at().x + x, s.at().z + z) > s.at().y + 2.5) n += 1.5;
        return n;
    }

    /** Where a house or a garden would stand crooked or in a tree, it gets a wooden floor above all that. */
    private Stage.Spot floor(Stage.Spot s) {
        return s.deck() || rough(s) < 6 ? s : Mark.free(set.stage, new Stage.Spot(s.at(), 5, true, s.floor()));
    }

    private int index(float t) { int i = 4; while (i > 0 && t < starts[i]) i--; return i; }
    private float local(float t) { return t - starts[index(t)]; }

    @Override protected void enter() {
        pupils = new Part.Pupils(set.cast);
        for (Part p : parts) p.enter();
        horizon = horizon.now(set.stage);
    }

    /** A little of what this scene needs is made ready. Called for every picture of the scene before. */
    public void warm() { int most = 1; for (Part p : parts) most = p.warm(most); }

    @Override protected void leave() { for (Part p : parts) p.close(); }

    @Override protected void pose(float t) {
        for (Actor a : pupils.all()) a.away();
        for (Part p : parts) p.away();
        parts.get(index(t)).pose(pupils, local(t), local(t) / Moves.BEAT);
    }

    @Override protected View camera(float t) { return parts.get(index(t)).camera(local(t)); }
    @Override protected float sun(float t) { return parts.get(index(t)).sun(local(t)); }
    @Override protected Look.Grade grade(float t) {
        Part p = parts.get(index(t));
        Look.Grade g = p.grade(local(t));
        // The farm comes out of the glow of the fire.
        if (p == farm && dragon()) g = g.fade(1 - Ease.smooth(local(t), 0, 0.42F), BossFight.GLOW);
        return new Look.Grade(g.warmth(), g.light() * p.lift * (1.06F + 0.16F * p.wood), g.bloom(), g.vignette(), g.fade(), g.fadeColor(), g.focus(), g.blur());
    }

    @Override protected float[] haze(float t) { return parts.get(index(t)).haze(local(t)); }

    @Override protected void draw(WorldDraw w, float t) {
        Part p = parts.get(index(t));
        Vec3 sun = Look.sun(set.level);
        // A blue sky and far hills on every map, also where there is only snow and haze.
        if (w.solid()) {
            int[] sky = p.sky(local(t));
            Bits.sky(w, sky[0], sky[1], sky[2], p.aloft() ? 0.95F : 0.75F);
            if (p.aloft()) Heaven.depths(w, 0); else horizon.draw(w);
            // What comes next goes first.
            int most = 2;
            for (int i = 1; i < 5; i++) most = parts.get((index(t) + i) % 5).warm(most);
        } else {
            if (!p.aloft()) horizon.edge(w, 0.8F);
            // Sunlight between the trees, where there is no sky behind the actors.
            Vec3 look = new Vec3(w.camera().getLookVector());
            Fx.glow(w, w.cam().add(look.scale(15)).add(0, 1, 0), 10, 0xFFE9A8, 0.30F * p.wood);
            Air.rays(w, t, sun, w.cam().add(look.scale(16)), 14, 0xFFE2A8, p.shafts());
        }
        p.draw(w, local(t), local(t) / Moves.BEAT);
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Titles.word(g, Component.translatable("skm4intro.life." + (index(t) + 1)), local(t), parts.get(index(t)).wordIn(), parts.get(index(t)).wordOut(), parts.get(index(t)).side(), width, height);
    }
}
