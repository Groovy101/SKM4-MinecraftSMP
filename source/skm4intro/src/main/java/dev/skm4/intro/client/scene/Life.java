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

/** What one could do here: build, fight, farm, ride, or none of that. Five little pictures of two bars each. */
public final class Life extends Scene {
    private final Builders build = new Builders();
    private final Sparring fight = new Sparring();
    private final Homestead farm = new Homestead();
    private final Riders ride = new Riders();
    private final Friends none = new Friends();
    private final List<Part> parts = List.of(build, fight, farm, ride, none);
    private Part.Pupils pupils;

    public Life(float from, float to) { super("life", from, to); }

    @Override protected void prepare() {
        // Those who lie on the ground need the most even place, the two with swords the widest of the others. The riders look for their own.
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
        for (int i = 0; i < parts.size(); i++) { int n = i; parts.get(i).sounds((beat, what) -> cue(n * Part.LENGTH + beat * Moves.BEAT, what)); }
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

    private static int index(float t) { return Math.clamp((int) (t / Part.LENGTH), 0, 4); }
    private static float local(float t) { return t - index(t) * Part.LENGTH; }

    @Override protected void enter() {
        pupils = new Part.Pupils(set.cast);
        for (Part p : parts) p.enter();
    }

    @Override protected void pose(float t) {
        for (Actor a : pupils.all()) a.away();
        for (Part p : parts) p.away();
        parts.get(index(t)).pose(pupils, local(t), local(t) / Moves.BEAT);
    }

    @Override protected View camera(float t) { return parts.get(index(t)).camera(local(t)); }
    @Override protected float sun(float t) { return parts.get(index(t)).sun(local(t)); }
    @Override protected Look.Grade grade(float t) { return parts.get(index(t)).grade(local(t)); }
    @Override protected void draw(WorldDraw w, float t) { parts.get(index(t)).draw(w, local(t), local(t) / Moves.BEAT); }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Titles.word(g, Component.translatable("skm4intro.life." + (index(t) + 1)), local(t), 0.25F, 2.6F, width, height);
    }
}
