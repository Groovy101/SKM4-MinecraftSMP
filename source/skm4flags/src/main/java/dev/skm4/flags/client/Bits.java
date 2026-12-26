package dev.skm4.flags.client;

import dev.skm4.flags.Design;
import dev.skm4.flags.Spec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** The small controls of the designer. */
final class Bits {
    private Bits() {}
    static final int CREAM = 0xFFF4EAD0, GOLD = 0xFFF2B01E, DARK = 0xFF2A1A16, LINE = 0xFF5C3B2E;

    /** Anything that is clicked and draws itself. */
    abstract static class Tap extends AbstractWidget {
        final Runnable does;
        boolean chosen;
        Tap(int x, int y, int w, int h, Component name, Runnable does) { super(x, y, w, h, name); this.does = does; if (!name.getString().isEmpty()) setTooltip(Tooltip.create(name)); }
        @Override public void onClick(double x, double y) { does.run(); }
        @Override protected void updateWidgetNarration(NarrationElementOutput n) { defaultButtonNarrationText(n); }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float t) {
            int c = chosen ? GOLD : isHoveredOrFocused() ? CREAM : LINE;
            g.fill(getX(), getY(), getX() + width, getY() + height, c);
            g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, DARK);
            inside(g, mx, my);
        }
        abstract void inside(GuiGraphics g, int mx, int my);
    }

    static final class Swatch extends Tap {
        int color;
        Swatch(int x, int y, int w, int h, int color, Component name, Runnable does) { super(x, y, w, h, name, does); this.color = color; }
        @Override void inside(GuiGraphics g, int mx, int my) {
            if (color < 0) {
                g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, 0xFF8A8078);
                for (int i = 0; i < Math.min(width, height) - 2; i++) g.fill(getX() + 1 + i, getY() + 1 + i, getX() + 2 + i, getY() + 2 + i, 0xFFC9372D);
            } else g.fill(getX() + 1, getY() + 1, getX() + width - 1, getY() + height - 1, 0xFF000000 | color);
        }
    }

    /** A small picture of a design. */
    static final class Chip extends Tap {
        final Design design;
        final int wide, high;
        final boolean flies;
        /** Shows something that is being changed right now. */
        boolean draft;
        Chip(int x, int y, int w, int h, Design d, int wide, int high, boolean flies, Component name, Runnable does) { super(x, y, w, h, name, does); design = d; this.wide = wide; this.high = high; this.flies = flies; }
        @Override void inside(GuiGraphics g, int mx, int my) {
            Atlas.draft = draft;
            try { cloth(g, design, wide, high, flies, getX() + 2, getY() + 2, width - 4, height - 4); } finally { Atlas.draft = false; }
        }
    }
    /** Draws the cloth flat, as large as fits. */
    static void cloth(GuiGraphics g, Design d, int wide, int high, boolean flies, int x, int y, int w, int h) {
        Atlas.Slot s = Atlas.get(d, wide, high, flies, false);
        if (s == null) return;
        float k = Math.min((float) w / wide, (float) h / high);
        int a = Math.max(1, Math.round(wide * k)), b = Math.max(1, Math.round(high * k));
        g.blit(s.page.id, x + (w - a) / 2, y + (h - b) / 2, a, b, s.u0 * 2048, s.v0 * 2048, Math.round((s.u1 - s.u0) * 2048), Math.round((s.v1 - s.v0) * 2048), 2048, 2048);
    }

    /** A small moving picture of a whole piece. */
    static final class Whole extends Tap {
        final Spec look;
        Whole(int x, int y, int w, int h, Spec s, Component name, Runnable does) { super(x, y, w, h, name, does); look = s; }
        @Override void inside(GuiGraphics g, int mx, int my) { piece(g, Toys.toy(look), getX() + 3, getY() + 3, width - 6, height - 6, 0, isHovered ? 0.35F : 0.12F); }
    }
    static void piece(GuiGraphics g, Toys.Toy t, int x, int y, int w, int h, float turn, float wind) {
        g.flush();
        var p = g.pose();
        p.pushPose();
        p.translate(x + w / 2F, y + h / 2F, 150);
        float k = Math.min(w / (t.wide() + 0.1F), h / (t.high() + 0.1F));
        p.scale(k, -k, Math.min(k, 40));
        p.mulPose(com.mojang.math.Axis.YP.rotationDegrees(turn));
        p.translate(-t.middle().x, -t.middle().y, -t.middle().z);
        double a = Math.toRadians(-turn);
        var eye = new org.joml.Vector3f((float) (Math.sin(a) * 40), 0, (float) (Math.cos(a) * 40)).add(t.middle());
        com.mojang.blaze3d.platform.Lighting.setupForFlatItems();
        Draw.piece(t.look().lit(net.minecraft.client.renderer.LightTexture.FULL_BRIGHT), p, g.bufferSource(), eye, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, Wind.now, wind, 0.5F, 0.86F, 0);
        g.flush();
        com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
        p.popPose();
    }

    static final class Thing extends Tap {
        final ItemStack item;
        Thing(int x, int y, ItemStack s, Runnable does) { super(x, y, 18, 18, s.getHoverName(), does); item = s; }
        @Override void inside(GuiGraphics g, int mx, int my) { g.renderFakeItem(item, getX() + 1, getY() + 1); }
    }

    /** A line of text that can be clicked. */
    static final class Word extends Tap {
        final Component text;
        Word(int x, int y, int w, int h, Component text, Component tip, Runnable does) { super(x, y, w, h, tip, does); this.text = text; }
        @Override void inside(GuiGraphics g, int mx, int my) {
            var f = Minecraft.getInstance().font;
            String s = f.plainSubstrByWidth(text.getString(), width - 4);
            g.drawString(f, s, f.width(text) + 4 > width || width > 40 ? getX() + 3 : getX() + (width - f.width(s) + 1) / 2, getY() + (height - 7) / 2, active ? 0xFFF4EAD0 : 0xFF7A6A60, false);
        }
    }

    static final class Slide extends AbstractSliderButton {
        private final int min, max;
        private final IntFunction<Component> says;
        private final IntConsumer does;
        Slide(int x, int y, int w, int min, int max, int now, IntFunction<Component> says, IntConsumer does) {
            super(x, y, w, 14, Component.empty(), (now - min) / (double) Math.max(1, max - min));
            this.min = min; this.max = max; this.says = says; this.does = does;
            updateMessage();
        }
        int now() { return min + (int) Math.round(value * (max - min)); }
        @Override protected void updateMessage() { setMessage(says.apply(now())); }
        @Override protected void applyValue() { does.accept(now()); }
        /** The wheel moves it by one, for fine work. */
        @Override public boolean mouseScrolled(double x, double y, double sx, double sy) {
            if (!isMouseOver(x, y) || !net.minecraft.client.gui.screens.Screen.hasShiftDown()) return false;
            value = Math.clamp((now() + Math.signum(sy) - min) / Math.max(1, max - min), 0, 1);
            applyValue();
            updateMessage();
            return true;
        }
    }
}
