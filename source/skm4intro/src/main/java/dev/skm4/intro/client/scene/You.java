package dev.skm4.intro.client.scene;

import dev.skm4.intro.client.Actor;
import dev.skm4.intro.client.Deck;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Fx;
import dev.skm4.intro.client.Look;
import dev.skm4.intro.client.Moves;
import dev.skm4.intro.client.Rail;
import dev.skm4.intro.client.Scene;
import dev.skm4.intro.client.Score;
import dev.skm4.intro.client.Stage;
import dev.skm4.intro.client.Titles;
import dev.skm4.intro.client.View;
import dev.skm4.intro.client.WorldDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The last one to appear is the one who is watching. Then up into the light, from where SKM4 Flow's entrance brings them down into their own body. */
public final class You extends Scene {
    /** The camera leaves the ground here. */
    private static final float RISE = 1.7F;

    private Actor me;
    private Stage.Spot spot;
    private Vec3 at;
    /** The direction the watcher looks in, away from the camera. */
    private float ahead;
    private View end;
    private Air.Horizon horizon;
    private Air.Mist mist;

    public You(float from, float to) {
        super("you", from, to);
        cue(0.05F, () -> Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 0.7F));
        cue(RISE, () -> Score.sound(SoundEvents.ELYTRA_FLYING, 1.5F, 0.16F));
        cue(length - 1.3F, () -> Score.sound(SoundEvents.PLAYER_LEVELUP, 0.7F, 0.25F));
    }

    @Override protected void prepare() {
        Stage s = set.stage;
        Vec3 b = set.body;
        horizon = new Air.Horizon(s);
        mist = new Air.Mist(s);
        // The first picture of Flow's entrance: straight above the player, as high as it likes to be.
        float high = Mth.clamp(Minecraft.getInstance().options.getEffectiveRenderDistance() * 8, 40, 90), yaw = Minecraft.getInstance().player.getYRot() + 60;
        end = new View(b.add(0, 1.62, 0).subtract(Vec3.directionFromRotation(76, yaw).scale(high)), yaw, 76, 0, 60);
        // Best where the player really stands. But the camera has to be able to rise there, and there should be something to look at.
        at = b;
        float most = -1.0e9F;
        if (s.top(b.x, b.z) <= b.y + 1.5 && !s.water(b.x, b.z)) most = best(null, b, 1.5F, most);
        most = best(s.plaza, s.plaza.at(), 0, most);
        for (Stage.Spot o : s.spots) most = best(o, o.at(), -0.02F * (float) o.at().distanceTo(b), most);
    }

    /** Tries all directions at this place and keeps it if it beats everything so far. */
    private float best(Stage.Spot o, Vec3 p, float bonus, float most) {
        Vec3 face = p.add(0, 1.55, 0);
        // Best where the sun shines on them.
        float shade = Math.max(0, Air.skyline(set.stage, face, 0) - 7) * 0.12F;
        for (int i = 0; i < 24; i++) {
            float dir = i * 15, score = bonus - shade;
            for (int sway = 0; sway <= 12; sway += 6) {
                Vec3 low = Rail.around(p, dir + 180 + sway, 4.2, 1.75);
                if (!set.stage.sees(face, low)) score -= 3;
                else if (low.y < set.stage.ground(low.x, low.z) + 0.6) score -= 3;
            }
            // How far the eye goes, straight ahead and a little to both sides.
            for (int side = -20; side <= 20; side += 20) score += set.stage.far(face, dir + side, -3, 64) / 32;
            Vec3 low = Rail.around(p, dir + 192, 4, 1.8), was = low;
            for (int k = 1; k <= 12; k++) {
                Vec3 now = climb(low, k / 12F);
                if (!set.stage.sees(was, now)) score -= 1.5F;
                was = now;
            }
            // The morning sun in front of them, a little to the side.
            score += 2.5F * Mth.cos((Math.abs(Mth.wrapDegrees(dir + 90)) - 24) * Mth.DEG_TO_RAD);
            if (score > most) { most = score; ahead = dir; at = p; spot = o; }
        }
        return most;
    }

    /** Straight up first, then over the player. */
    private Vec3 climb(Vec3 low, float k) {
        float up = k * k * (3 - 2 * k), over = Ease.smooth(k);
        return new Vec3(Mth.lerp(over, low.x, end.pos().x), Mth.lerp(up, low.y, end.pos().y), Mth.lerp(over, low.z, end.pos().z));
    }

    @Override protected void enter() {
        me = set.cast.self();
        horizon = horizon.now(set.stage);
    }

    @Override protected void pose(float t) {
        // Wakes up in the new world: a look over the shoulder, one to the other side, a deep breath, then up after the camera.
        float up = Ease.smooth(t, 1.75F, 2.9F), turn = (58 * Ease.window(t, 0, 0.55F, 0.7F, 1.25F) - 34 * Ease.window(t, 0.95F, 1.5F, 1.6F, 2.2F)) * (1 - up), breath = Ease.window(t, 1.1F, 1.9F, 2.1F, 3.2F);
        me.put(at, ahead).look(ahead + turn, 3 - 9 * breath - 48 * up);
        // The shoulders follow the head, late. The chest opens, the arms go out and a little back, and at last they are nearly on their toes.
        float late = t - 0.14F, follow = (58 * Ease.window(late, 0, 0.55F, 0.7F, 1.25F) - 34 * Ease.window(late, 0.95F, 1.5F, 1.6F, 2.2F)) * (1 - up);
        me.gesture(Moves.both(Moves.both(Moves.idle(t * 1.15F, 1.3F), m -> {
            float out = 0.16F * breath + 0.45F * up, back = 0.14F * breath + 0.1F * up;
            m.rightArm.zRot += out;
            m.leftArm.zRot -= out;
            m.rightArm.xRot += back;
            m.leftArm.xRot += back;
        }), Moves.both(Moves.stamp(1.1F * breath + 0.5F * up, 0), Moves.stoop(-0.07F * up, 0.3F * follow * Mth.DEG_TO_RAD))));
    }

    @Override protected View camera(float t) {
        Vec3 face = at.add(0, 1.55, 0);
        Vec3 low = Rail.around(at, ahead + 180 + 12 * Ease.glide(t / 3.2F), 4.2 - 0.25 * t, 1.75 + 0.05 * t);
        View near = View.at(low, face.add(Vec3.directionFromRotation(0, ahead + 11 * Math.signum(Mth.wrapDegrees(-90 - ahead))).scale(6)).add(0, 0.2, 0), 58);
        float k = Ease.span(t, RISE, length + 0.8F);
        if (k <= 0) return near;
        // The look only sinks when there is some height.
        float look = Ease.smooth(k * 1.25F - 0.02F);
        Vec3 pos = climb(low, k);
        View v = near.mix(end, look);
        return new View(pos, v.yaw(), v.pitch(), 0, v.fov());
    }

    @Override protected void draw(WorldDraw w, float t) {
        if (spot != null) Deck.draw(w, spot);
        Vec3 sun = Air.sun(Air.height(sun(t)));
        if (w.solid()) {
            Air.glow(w, sun, 30, 0xFFA85C, 0.13F);
            Air.glow(w, sun, 11, 0xFFE6B0, 0.2F);
            horizon.draw(w);
            return;
        }
        horizon.edge(w, 0.8F);
        mist.draw(w, from + t, 0xF6D2B0, 0.3F * (1 - Ease.smooth(t, 2.5F, 4.5F)));
        Air.rays(w, t, sun, at.add(sun.scale(25)).add(0, 3, 0), 40, 0xFFD39A, 0.06F * (1 - Ease.smooth(t, 2.5F, 4)));
        Air.glitter(w, set.stage, t, 0xFFE0AC, 0.6F * (1 - Ease.smooth(t, 2.5F, 4)));
        Fx.ring(w, at.add(0, 0.05, 0), 5, Ease.span(t, 0, 1.4F), Look.GOLD);
        Fx.burst(w, at.add(0, 1, 0), 7, Ease.span(t, RISE - 0.2F, RISE + 2.6F), 260, Look.CREAM);
        Fx.drift(w, from + t, 160, Look.CREAM);
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Titles.line(g, Component.translatable("skm4intro.you.1", set.viewer), t, 0.7F, length - 0.9F, width, height);
    }

    /** The golden morning turns clear while the camera rises, for whatever comes next. */
    @Override protected float sun(float t) { return Air.when(10 + 12 * Ease.smooth(t, RISE, 5)); }

    @Override protected Look.Grade grade(float t) { return Look.PLAIN.warmth(0.6F).bloom(0.35F).fade(Ease.smooth(t, length - 1.5F, length - 0.1F), Look.CREAM); }
}
