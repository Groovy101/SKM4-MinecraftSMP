package dev.skm4.intro.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/**
 * Comes down at the top of the black card when the music of the film would hardly be heard. The mouse wheel turns it up right there: the film's
 * screen keeps the options out of reach, and music that begins at volume zero is never started by the game, so afterwards would be too late.
 */
final class VolumeNote {
    /** The music slider times the master slider. Below this the music counts as low. */
    private static final float LOW = 0.25F;
    private static final double STEP = 0.05;
    /** Seconds it still shows the new volume when that is loud enough. */
    private static final float STAY = 2.5F;
    private static final int WIDTH = 236, HEIGHT = 34, TOP = 10;

    private boolean needed = low(), changed;
    /** What the wheel has moved last. */
    private SoundSource moved = SoundSource.MUSIC;
    private float shown, stay = STAY;
    private double last = GLFW.glfwGetTime();

    private static float volume(SoundSource s) { return Minecraft.getInstance().options.getSoundSourceVolume(s); }

    private static boolean low() { return volume(SoundSource.MUSIC) * volume(SoundSource.MASTER) < LOW; }

    /** What to turn up: the music, and when that is at its end already, everything. */
    private static SoundSource next() { return volume(SoundSource.MUSIC) < 1 ? SoundSource.MUSIC : SoundSource.MASTER; }

    void scroll(double by) {
        if (!needed || by == 0) return;
        moved = by > 0 ? next() : SoundSource.MUSIC;
        double v = Mth.clamp(Math.round((volume(moved) + Math.signum(by) * STEP) * 100) / 100.0, 0, 1);
        Minecraft.getInstance().options.getSoundSourceOptionInstance(moved).set(v);
        changed = true;
        stay = STAY;
        // As loud as the music is now, so that one can hear it.
        Score.sample(SoundEvents.AMETHYST_BLOCK_CHIME);
    }

    void draw(GuiGraphics g, int width, int height) {
        double now = GLFW.glfwGetTime();
        float step = (float) Mth.clamp(now - last, 0, 0.25);
        last = now;
        boolean low = low();
        if (low) stay = STAY; else if ((stay -= step) <= 0) needed = false;
        shown = needed && Intro.card() ? Math.min(1, shown + step * 2.5F) : Math.max(0, shown - step * 4);
        if (shown <= 0) return;
        float unit = height / SkipGate.UNIT, a = Ease.smooth(shown), w = Math.min(WIDTH, width / unit - 16);
        int l = Math.round(-w / 2), r = -l;
        g.pose().pushPose();
        g.pose().translate(width / 2F, 0, 400);
        g.pose().scale(unit, unit, 1);
        g.pose().translate(0, Mth.lerp(Ease.out(shown), -HEIGHT, TOP), 0);
        g.fill(l - 1, -1, r + 1, HEIGHT + 1, Titles.argb(0.9F * a, Look.GOLD));
        g.fill(l, 0, r, HEIGHT, Titles.argb(0.97F * a, Look.MAROON));
        SoundSource s = low ? next() : moved;
        int percent = Math.round(volume(s) * 100);
        if (low) {
            SkipGate.fit(g, Component.translatable(s == SoundSource.MUSIC ? "skm4intro.volume.music" : "skm4intro.volume.master", percent), 0, 7, 1, w - 16, Titles.argb(a, Look.CREAM));
            SkipGate.fit(g, Component.translatable("skm4intro.volume.note"), 0, 19, 0.8F, w - 16, Titles.argb(0.7F * a, Look.CREAM));
        } else {
            // The game's own words, "Music: 60%".
            SkipGate.fit(g, Component.translatable("options.percent_value", Component.translatable("soundCategory." + s.getName()), percent), 0, 13, 1, w - 16, Titles.argb(a, Look.CREAM));
        }
        g.pose().popPose();
    }

    /** The new volume is the player's setting from now on. */
    void close() { if (changed) Minecraft.getInstance().options.save(); changed = false; }
}
