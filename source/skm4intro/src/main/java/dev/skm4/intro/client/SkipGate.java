package dev.skm4.intro.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

/** Hold the left button for three seconds: a small ring in the lower right corner fills up. Then a question in the middle: really skip? Film and music stand still until it is answered. */
final class SkipGate {
    static final float HOLD = 3;
    /** The picture is thought to be this high, so everything has the same size at every gui scale. */
    static final float UNIT = 270;
    /** The ring in the lower black bar, which is 27 units high, and its distance to the edge of the picture. */
    private static final float RING = 8, EDGE = 12;
    private static final int PANEL_W = 214, PANEL_H = 92, BUTTON_W = 88, BUTTON_H = 20;

    private final FilmScreen screen;
    private boolean down, focused, asking;
    /** 0 to 1. Empties quickly when the button is let go. */
    private float filled;
    /** The ring and the question fade in and out. */
    private float ring, panel;
    /** Seconds the hint still stays. It is also there at the very start of the film. */
    private float hint = 7;
    private double last = GLFW.glfwGetTime();
    private int ticked;
    /** Which answer the keyboard has chosen. "Keep watching" first, so that nobody skips by accident. */
    private boolean yes;
    private int width = 1, height = 1;

    SkipGate(FilmScreen screen) { this.screen = screen; }

    boolean asking() { return asking; }

    void press(double x, double y, int button) {
        if (asking) {
            // The button that filled the ring is still down when the question appears, so only a new press counts.
            if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT || panel < 0.6F) return;
            if (over(x, y, true)) answer(true); else if (over(x, y, false)) answer(false);
            return;
        }
        hint = Math.max(hint, 3);
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return;
        down = true;
        focused = Minecraft.getInstance().isWindowActive();
    }

    void release(int button) { if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) down = false; }

    void key(int key) {
        if (!asking) { hint = Math.max(hint, 3); return; }
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> answer(false);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_D -> { yes = !yes; click(1.4F, 0.15F); }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> { if (panel >= 0.6F) answer(yes); }
            default -> { }
        }
    }

    private void ask() {
        asking = true;
        yes = down = false;
        Minecraft.getInstance().getSoundManager().pause();
        screen.cursor(true);
    }

    private void answer(boolean skip) {
        Minecraft.getInstance().getSoundManager().resume();
        click(1, 0.25F);
        asking = false;
        filled = 0;
        hint = 0;
        if (skip) Intro.skip(); else screen.cursor(false);
    }

    private static void click(float pitch, float volume) { Score.sound(SoundEvents.UI_BUTTON_CLICK.value(), pitch, volume); }

    void draw(GuiGraphics g, int mx, int my, int width, int height) {
        this.width = width;
        this.height = height;
        double now = GLFW.glfwGetTime();
        float step = (float) Mth.clamp(now - last, 0, 0.25);
        last = now;
        if (down && focused && !Minecraft.getInstance().isWindowActive()) down = false;
        if (!asking) {
            filled = down ? filled + step / HOLD : Math.max(0, filled - step / 0.7F);
            // A quiet tick for every second, a little higher each time.
            int s = (int) (filled * HOLD);
            if (down && s > ticked && s < HOLD) click(0.8F + s * 0.08F, 0.08F);
            ticked = s;
            if (filled >= 1) { filled = 1; ask(); }
        }
        ring = toward(ring, !asking && filled > 0.012F, step * 6);
        panel = toward(panel, asking, step * 5);
        hint = Math.max(0, hint - step);

        float unit = height / UNIT;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        if (panel > 0) g.fill(0, 0, width, height, Titles.argb(0.55F * panel, 0x0C0403));
        g.pose().translate(width / 2F, height / 2F, 0);
        g.pose().scale(unit, unit, 1);
        float h = Math.max(Math.min(1, Math.max(hint, down ? 1 : 0)), ring) * (1 - panel);
        if (h > 0.03F) {
            Component c = Component.translatable("skm4intro.skip.hold");
            var font = Minecraft.getInstance().font;
            // In the lower black bar, out of the way of the picture.
            g.pose().pushPose();
            g.pose().translate(width / unit / 2 - EDGE - RING, UNIT / 2 - UNIT * Overlay.BARS / 2, 0);
            ring(g, h);
            g.pose().translate(-RING - 6, 0, 0);
            g.pose().scale(0.75F, 0.75F, 1);
            g.drawString(font, c, -font.width(c), -4, Titles.argb(0.62F * h, Look.CREAM), false);
            g.pose().popPose();
        }
        if (panel > 0.01F) question(g, (mx - width / 2F) / unit, (my - height / 2F) / unit);
        g.pose().popPose();
    }

    private static float toward(float v, boolean on, float step) { return on ? Math.min(1, v + step) : Math.max(0, v - step); }

    /** shown: its empty track is there as long as the words beside it, the rest only while the button is held. */
    private void ring(GuiGraphics g, float shown) {
        float a = Ease.smooth(ring) * shown;
        arc(g, 0, RING + 2, 0, 1, Titles.argb(0.34F * shown, 0x0C0403), 2);
        arc(g, RING - 0.7F, RING + 0.7F, 0, 1, Titles.argb(0.3F * shown, Look.CREAM), 0.4F);
        if (a < 0.01F) return;
        arc(g, RING - 1, RING + 1, 0, filled, Titles.argb(a, Look.GOLD), 0.4F);
        float at = filled * Mth.TWO_PI;
        g.pose().pushPose();
        g.pose().translate(Mth.sin(at) * RING, -Mth.cos(at) * RING, 0);
        arc(g, 0, 1.4F, 0, 1, Titles.argb(a, Look.CREAM), 0.4F);
        g.pose().popPose();
        String left = Integer.toString(Mth.ceil((1 - filled) * HOLD));
        var font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().scale(0.9F, 0.9F, 1);
        // A digit is five wide and seven high, so half a dot brings it to the middle.
        g.pose().translate(0.5F, 0.5F, 0);
        g.drawString(font, left, -font.width(left) / 2, -4, Titles.argb(a, Look.CREAM), false);
        g.pose().popPose();
    }

    /** A part of a ring, clockwise from the top. Its rim is soft for this many units, because the game doesn't smooth edges. */
    private static void arc(GuiGraphics g, float inner, float outer, float from, float to, int argb, float soft) {
        if (to <= from) return;
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Matrix4f m = g.pose().last().pose();
        int n = Math.max(2, Mth.ceil(72 * (to - from))), clear = argb & 0xFFFFFF;
        float[] r = {Math.max(0, inner - soft), inner, outer, outer + soft};
        int[] c = {inner <= 0 ? argb : clear, argb, argb, clear};
        for (int band = 0; band < 3; band++) {
            var b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i <= n; i++) {
                float a = Mth.TWO_PI * Mth.lerp((float) i / n, from, to), x = Mth.sin(a), y = -Mth.cos(a);
                b.addVertex(m, x * r[band], y * r[band], 0).setColor(c[band]);
                b.addVertex(m, x * r[band + 1], y * r[band + 1], 0).setColor(c[band + 1]);
            }
            BufferUploader.drawWithShader(b.buildOrThrow());
        }
        RenderSystem.enableCull();
    }

    private static float buttonX(boolean yes) { return yes ? -BUTTON_W - 6 : 6; }

    private static final float BUTTON_Y = PANEL_H / 2F - BUTTON_H - 12;

    private boolean over(double x, double y, boolean yes) {
        double unit = height / UNIT, px = (x - width / 2.0) / unit, py = (y - height / 2.0) / unit;
        return px >= buttonX(yes) && px < buttonX(yes) + BUTTON_W && py >= BUTTON_Y && py < BUTTON_Y + BUTTON_H;
    }

    private void question(GuiGraphics g, float mx, float my) {
        var font = Minecraft.getInstance().font;
        float a = Ease.smooth(panel), size = 0.9F + 0.1F * Ease.pop(panel);
        g.pose().pushPose();
        g.pose().scale(size, size, 1);
        int l = -PANEL_W / 2, t = -PANEL_H / 2;
        g.fill(l - 1, t - 1, -l + 1, -t + 1, Titles.argb(0.9F * a, Look.GOLD));
        g.fill(l, t, -l, -t, Titles.argb(0.97F * a, Look.MAROON));
        g.fill(l, t, -l, t + 3, Titles.argb(a, Look.GOLD));
        fit(g, Component.translatable("skm4intro.skip.title"), 0, t + 16, 1.15F, PANEL_W - 20, Titles.argb(a, Look.CREAM));
        fit(g, Component.translatable("skm4intro.skip.note"), 0, t + 33, 0.8F, PANEL_W - 20, Titles.argb(0.7F * a, Look.CREAM));
        for (int i = 0; i < 2; i++) {
            boolean me = i == 0, hot = over(mx * height / UNIT + width / 2F, my * height / UNIT + height / 2F, me) || yes == me && !overAny(mx, my);
            int x = Math.round(buttonX(me)), y = Math.round(BUTTON_Y);
            g.fill(x, y, x + BUTTON_W, y + BUTTON_H, Titles.argb(a, hot ? Look.GOLD : 0x6B2320));
            fit(g, Component.translatable(me ? "skm4intro.skip.yes" : "skm4intro.skip.no"), x + BUTTON_W / 2F, y + BUTTON_H / 2F - 4, 1, BUTTON_W - 8, Titles.argb(a, hot ? Look.MAROON : Look.CREAM));
        }
        g.pose().popPose();
    }

    private boolean overAny(float mx, float my) {
        double x = mx * height / UNIT + width / 2F, y = my * height / UNIT + height / 2F;
        return over(x, y, true) || over(x, y, false);
    }

    static void fit(GuiGraphics g, Component text, float x, float y, float size, float most, int argb) {
        var font = Minecraft.getInstance().font;
        int w = font.width(text);
        size = Math.min(size, most / Math.max(1, w));
        g.pose().pushPose();
        g.pose().translate(x, y + 4, 0);
        g.pose().scale(size, size, 1);
        g.drawString(font, text, Math.round(-w / 2F), -4, argb, false);
        g.pose().popPose();
    }
}
