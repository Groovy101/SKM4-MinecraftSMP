package dev.skm4.intro.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Words on the picture. All of them come from the language files (skm4intro.*). */
public final class Titles {
    private Titles() {}

    static int argb(float alpha, int rgb) { return (int) (Ease.clamp(alpha) * 255) << 24 | rgb & 0xFFFFFF; }

    /** The storyteller: one calm line in the lower part of the picture, from in to out (seconds of the scene). */
    public static void line(GuiGraphics g, Component text, float t, float in, float out, int width, int height) {
        float a = Ease.window(t, in, in + 0.8F, out - 0.6F, out);
        if (a < 0.02F) return;
        var font = Minecraft.getInstance().font;
        g.drawString(font, text, (width - font.width(text)) / 2, height * 3 / 4, argb(a, Look.CREAM), true);
    }

    /** Somebody in the film speaks: name and words, written letter by letter. */
    public static void speech(GuiGraphics g, Component name, Component text, float t, float in, float out, int width, int height) { line(g, text, t, in, out, width, height); }

    /** The big name card when one of the three appears. right: on the right side of the picture. */
    public static void card(GuiGraphics g, Component name, Component role, float t, float in, float out, boolean right, int width, int height) { line(g, name, t, in, out, width, height); }

    /** One big word for a quick picture ("Build."). */
    public static void word(GuiGraphics g, Component text, float t, float in, float out, int width, int height) { line(g, text, t, in, out, width, height); }
}
