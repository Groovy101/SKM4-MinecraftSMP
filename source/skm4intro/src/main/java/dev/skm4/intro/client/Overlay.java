package dev.skm4.intro.client;

import net.minecraft.client.gui.GuiGraphics;

/** What lies on the whole picture: the black card at the start, the black bars, fades. */
final class Overlay {
    /** Height of one bar, as a part of the picture. */
    static final float BARS = 0.1F;

    private Overlay() {}

    /** The land is still loading. t: seconds so far. */
    static void waiting(GuiGraphics g, float t, int width, int height) { g.fill(0, 0, width, height, 0xFF000000); }

    static void bars(GuiGraphics g, Look.Grade grade, float t, int width, int height) {
        if (grade.fade() > 0) g.fill(0, 0, width, height, Titles.argb(grade.fade(), grade.fadeColor()));
        int bar = Math.round(height * BARS);
        g.fill(0, 0, width, bar, 0xFF000000);
        g.fill(0, height - bar, width, height, 0xFF000000);
    }
}
