package dev.skm4.intro.client.scene;

import net.minecraft.sounds.SoundEvents;
import dev.skm4.intro.client.Score;
import dev.skm4.intro.client.Actor;
import dev.skm4.intro.client.Cast;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Fx;
import dev.skm4.intro.client.Look;
import dev.skm4.intro.client.Moves;
import dev.skm4.intro.client.Rail;
import dev.skm4.intro.client.Scene;
import dev.skm4.intro.client.Stage;
import dev.skm4.intro.client.Titles;
import dev.skm4.intro.client.View;
import dev.skm4.intro.client.WorldDraw;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.Vec3;

/** One shot: from the stars down to somebody who waits on a hill (or a treetop, or in a boat) for the sun. */
public final class Dawn extends Scene {
    /** The camera ends this far behind the one who waits, and the sun is this many degrees beside them. */
    private static final float BACK = 10.5F, BESIDE = 31;
    private static final float FOV = 50;

    /** Where the one who waits is. in: 0 on the ground, 1 on leaves, 2 on water. side: 1 when the sun is to the left of them. */
    private record Seat(Vec3 at, int in, int side, Vec3 eye, float skyline, float score) {}

    private Seat seat;
    private Rail rail;
    /** The height of the sun at the last moment, just breaking over the land. */
    private float rise;
    private Air.Night night;
    private Air.Horizon horizon;
    private Air.Mist mist;
    private Actor pupil;
    private Boat boat;

    public Dawn(float from, float to) {
        super("dawn", from, to);
        cue(3.2F, () -> Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.6F, 0.35F));
        cue(length - 0.7F, () -> Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 0.8F));
    }

    @Override protected void prepare() {
        seat = look();
        horizon = new Air.Horizon(set.stage);
        rise = Math.max(seat.skyline, horizon.east(seat.eye)) + 0.6F;
        Vec3 end = seat.eye;
        rail = Rail.through(end.add(-13, 27, -seat.side * 5), end.add(-7, 11, -seat.side * 3), end.add(-2.4, 2.2, -seat.side), end).over(set.stage, 1.1F);
        night = new Air.Night(Air.sun(48).add(0, 0, 0.25).normalize(), height(2.5F));
        mist = new Air.Mist(set.stage);
    }

    // ---- where ----

    private Seat look() {
        Stage s = set.stage;
        List<Seat> first = new ArrayList<>(), best = new ArrayList<>();
        int far = (int) Math.min(s.reach * 0.7F, 66);
        for (int dx = -far; dx <= far; dx += 3) for (int dz = -far; dz <= far; dz += 3) {
            double x = Math.floor(s.heart.x) + dx + 0.5, z = Math.floor(s.heart.z) + dz + 0.5;
            float g = s.ground(x, z), top = s.top(x, z);
            boolean open = top - g < 0.6F, wet = s.water(x, z);
            int in = !open ? 1 : wet ? 2 : 0;
            // Leaves are only a seat when they are the top of something, not a gap in between.
            float y = open ? g : top, below = 0, around = 0;
            for (int i = 1; i <= 6; i++) below += Mth.clamp(y - s.top(x + i * 10, z), -12, 14) / 6;
            for (int i = 0; i < 8; i++) around += Mth.clamp(y - s.top(x + 6 * Mth.cos(i * 0.785F), z + 6 * Mth.sin(i * 0.785F)), -8, 6) / 8;
            float score = below * 0.6F + around * 0.8F - (in == 1 ? 6 : in == 2 ? 5 : 0) - dx * 0.02F - Math.abs(dz) * 0.02F;
            // From something that hangs in the air one would only look down on mist.
            if (s.hangs(x, z)) score -= 60;
            first.add(new Seat(new Vec3(x, y, z), in, 1, null, 0, score));
        }
        first.sort(Comparator.comparingDouble(Seat::score).reversed());
        for (int i = 0; i < Math.min(140, first.size()); i++) for (int side = -1; side <= 1; side += 2) best.add(judge(first.get(i), side));
        return best.stream().max(Comparator.comparingDouble(Seat::score)).orElseThrow();
    }

    private Seat judge(Seat f, int side) {
        Stage s = set.stage;
        double a = BESIDE * Mth.DEG_TO_RAD, x = f.at.x - Math.cos(a) * BACK, z = f.at.z - Math.sin(a) * BACK * side;
        double floor = -1000;
        for (int i = -2; i <= 2; i += 2) for (int j = -2; j <= 2; j += 2) floor = Math.max(floor, s.top(x + i, z + j));
        // A little below their eyes, so that they stand against the sky.
        double y = Math.max(f.at.y + (f.in == 2 ? 1.3 : 1.0), floor + 1.1);
        Vec3 eye = new Vec3(x, y, z);
        float sky = Math.max(Air.skyline(s, eye, 0), Math.max(Air.skyline(s, eye, -3), Air.skyline(s, eye, 3))), score = f.score - (float) (y - f.at.y - 1) * 2.2F, wide = 0;
        for (int b = -32; b <= 32; b += 8) wide += Math.max(0, Air.skyline(s, eye, b) - 2) / 9;
        score -= wide * 0.7F + Math.max(0, sky - 3) * 0.5F;
        for (float up = 0.3F; up < 2; up += 0.7F) if (!s.sees(eye, f.at.add(0, up, 0)) || !s.sees(f.at.add(0, up, 0), eye)) score -= 7;
        // No block in front of the camera hides the lower half of the sunrise.
        for (int d = 2; d <= 12; d++) for (int b = -1; b <= 1; b++) if (s.top(x + d, z + b * (1 + d * 0.12)) > y - 0.35 - d * 0.05) score -= 0.35F;
        // Nothing may stand right behind them either.
        for (int d = 3; d <= 24; d += 3) if (s.top(f.at.x + d * 0.91, f.at.z + d * 0.41 * side) > f.at.y + 1 + d * 0.06) score -= 1.5F;
        return new Seat(f.at, f.in, side, eye, sky, score);
    }

    // ---- light ----

    /** The height of the sun: it comes up faster than in the game, but evenly, and the stars wheel with it. */
    private float height(float t) { return rise - (length - t) * 2.9F; }

    @Override protected float sun(float t) { return Air.when(height(t)); }

    /** 0 in the night, 1 at sunrise. */
    private float light(float t) { return Ease.smooth(t, 7, 15.2F); }

    @Override protected Look.Grade grade(float t) {
        float k = light(t);
        return new Look.Grade(Mth.lerp(k, -0.3F, 0.75F), Mth.lerp(k, 1.2F, 1.12F), Mth.lerp(k, 0.5F, 0.75F), Mth.lerp(k, 0.55F, 0.5F), 1 - Ease.smooth(t, 0, 1.9F), 0, 0, 0);
    }

    // ---- camera ----

    @Override protected View camera(float t) {
        float k = Ease.clamp(t / length), down = 0.9F * Ease.smooth(t, 0.4F, 11.8F) + 0.1F * k;
        // The sun a third from one edge, the one who waits a third from the other.
        float yaw = -90 + seat.side * (12 + 7 * (1 - down)), pitch = Mth.lerp(down, -58, seat.in == 2 ? 1 : -2.5F);
        return new View(rail.at(down), yaw, pitch, 0, FOV + 6 * (1 - down)).breathe(t, 0.6F);
    }

    // ---- who ----

    @Override protected void enter() {
        pupil = set.cast.actor("pupil_a", false);
        boat = seat.in == 2 ? set.cast.extra(EntityType.BOAT) : null;
    }

    @Override protected void leave() { pupil = null; boat = null; }

    @Override protected void pose(float t) {
        Vec3 at = seat.at;
        float yaw = -90 - seat.side * 6;
        boolean sits = boat != null;
        if (sits) {
            double wave = 0.05 * Math.sin(t * 1.3);
            Cast.put(boat, at.add(0, wave - 0.3, 0), yaw, 0, 0, 0);
            at = at.add(0, wave - 0.68, 0);
        }
        // Waits with the head up to the stars, sees the light, gathers, and throws the arms up for the sun.
        float off = t - 13.52F, up = Ease.pop(Ease.span(t, 13.5F, 14.2F)), crouch = sits ? Ease.window(t, 12.9F, 13.4F, 13.45F, 13.7F) : 0, head = Mth.lerp(Ease.pop(Ease.span(t, 9.6F, 10.5F)), -34, 2), sees = Ease.window(t, 9.6F, 10.1F, 10.3F, 11), sway = 0.09F * Moves.whip(t * 1.4F) * Ease.span(t, 14.1F, 14.5F);
        pupil.put(at.add(0, sits ? 0 : Moves.hop(off, 0.46F, 0.42F), 0), yaw).look(yaw + 9 * Mth.sin(t * 0.5F), head - 8 * up + 14 * crouch);
        java.util.function.Consumer<net.minecraft.client.model.PlayerModel<?>> glad = m -> {
            m.rightArm.xRot = m.leftArm.xRot = 0.55F * crouch;
            m.rightArm.yRot = m.leftArm.yRot = 0;
            m.rightArm.zRot = 0.07F + 0.25F * crouch + 2.05F * up + sway;
            m.leftArm.zRot = -m.rightArm.zRot + 2 * sway;
        };
        var waits = Moves.both(sits ? Moves.sit(t, 0) : Moves.idle(t, 0.4F), Moves.stamp(0.7F * sees + 0.6F * up, 0));
        // The arms go up in the jump and stay there, whatever the landing does to the rest.
        var jumps = sits ? waits : Moves.leaps(waits, off, 0.46F, 0);
        pupil.gesture(Moves.mix(jumps, Moves.both(jumps, Moves.both(glad, Moves.stoop(-0.1F * up, 0))), Math.max(up, crouch)));
    }

    // ---- drawing ----

    @Override protected void draw(WorldDraw w, float t) {
        float h = Air.height((long) sun(t)), k = light(t);
        if (w.solid()) {
            // Sky first, so that water still lies over it.
            night.draw(w, t, h, 1 - Ease.smooth(h, -20, -6));
            fallingStar(w, t, 2.1F, 0.10F, 0.30F, 1);
            fallingStar(w, t, 4.3F, -0.05F, 0.33F, -1);
            fallingStar(w, t, 6.0F, -0.42F, 0.26F, -1);
            // The night is blue, not black.
            for (int i = 0; i < 5; i++) Air.glow(w, new Vec3(i == 4 ? -0.4 : 1, i > 2 ? 1.3 : 0.15 + 0.35 * (i % 2), i > 2 ? 0 : (i - 1) * 0.9).normalize(), 44, 0x263C8C, 0.5F * (1 - 0.6F * k));
            // The first light: wide and low, long before the sun itself.
            Vec3 east = Air.sun(Math.max(h, 0));
            Air.glow(w, east, 42, Air.mix(0x3A4C9E, 0xFF7A3C, Ease.smooth(t, 7, 12)), 0.34F * Ease.smooth(t, 5, 14));
            Air.glow(w, east, 17, 0xFFC070, 0.5F * Ease.smooth(t, 12.2F, 15.2F));
            Air.glow(w, Air.sun(h), 8, 0xFFF0C8, 0.8F * Ease.smooth(t, 13.6F, 15.2F));
            horizon.draw(w);
            return;
        }
        horizon.edge(w, 0.62F);
        // It flies through the light once, far away.
        Vec3 lead = seat.eye.add(52, 11 + 0.5 * (t - 11), seat.side * (28 - 5.2 * (t - 9)));
        Air.birds(w, t, lead, new Vec3(0.25, 0.08, -seat.side), 9, 0.95F, 0x151225, 0.92F * Ease.window(t, 8.2F, 9.8F, 17, 18));
        mist.draw(w, t, Air.mix(0x6E80C0, 0xF3B58E, k), Mth.lerp(k, 0.32F, 0.5F) * Ease.smooth(t, 2, 7));
        Air.rays(w, t, Air.sun(Math.max(h, 1)), set.stage.heart.add(30, 6, 0), 60, 0xFFB060, 0.07F * Ease.smooth(t, 13.8F, 15.2F));
        Air.glitter(w, set.stage, t, 0xFFC890, 0.55F * Ease.smooth(t, 11, 15));
        // What hangs in the air shows that the camera sinks, also while there are only stars.
        Fx.drift(w, t, 44, Air.mix(0xB9CCFF, 0xF7B7C8, k));
    }

    /** right, up: where in the picture it starts, as a part of the width. */
    private void fallingStar(WorldDraw w, float t, float at, float right, float up, int to) {
        float k = Ease.span(t, at, at + 0.75F);
        if (k <= 0 || k >= 1) return;
        View v = camera(at);
        Vec3 f = v.look(), r = f.cross(new Vec3(0, 1, 0)).normalize(), u = r.cross(f), a = f.add(r.scale(right)).add(u.scale(up)), way = r.scale(0.5 * to).add(u.scale(-0.2));
        double far = 150;
        Vec3 head = a.add(way.scale(Ease.out(k))), tail = a.add(way.scale(Math.max(0, Ease.out(k) - 0.3 - 0.4 * k)));
        float bright = Ease.window(k, 0, 0.15F, 0.55F, 1);
        Air.streak(w, w.cam().add(head.scale(far)), w.cam().add(tail.scale(far)), 0.45, 0xDDE8FF, bright, 0);
        Air.glow(w, head.normalize(), 0.7F, 0xFFFFFF, bright);
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Titles.line(g, Component.translatable("skm4intro.dawn.1"), t, 3.5F, 7.5F, width, height);
        Titles.line(g, Component.translatable("skm4intro.dawn.2"), t, 9, 13.5F, width, height);
    }
}
