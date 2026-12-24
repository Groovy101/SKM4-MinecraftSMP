package dev.skm4.core.client;

import com.google.gson.Gson;
import dev.skm4.core.SKM4Core;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/**
 * The credits: a classroom with the pack maker and his cat, and everyone whose work is in the pack on the blackboard.
 * The list is assets/skm4core/credits.json, written by tools/credits.js. Positions are on the 480 x 270 grid of the menu.
 */
public class CreditsScreen extends Screen {
    private static final ResourceLocation ROOM = SKM4Core.id("textures/gui/credits_room.png"), LIST = SKM4Core.id("credits.json");
    private static final int GOLD = 0xFFF7D774, CHALK = 0xFFF4F4EE, SOFT = 0xFFA9D5B9, LINE = 0x50F4F4EE, INK = 0xFF4A1210;
    private static final int ROW = 10, GAP = 4;
    /** GUI pixels per second, and how long the list waits after the player scrolled it. */
    private static final float SPEED = 16;
    private static final long WAIT = 3000;

    /** Filled in by Gson. */
    private static final class Credits {
        String compiler = "";
        List<Section> sections = List.of();
    }

    private static final class Section {
        String title;
        List<Entry> entries;
    }

    private static final class Entry {
        String name, by;
    }

    /** One line of the board at a fixed height. */
    private record Line(int y, FormattedCharSequence text, int x, int color) {}

    private final Screen parent;
    private final CreditsCast cast = new CreditsCast();
    private final long openedAt = Util.getMillis();
    private Credits credits = new Credits();
    private final List<Line> lines = new ArrayList<>();
    private final List<Integer> rules = new ArrayList<>();
    private int left, right, top, bottom, maxScroll;
    private float scroll;
    private long lastFrame, waitUntil = openedAt + WAIT;
    private boolean dragging;

    public CreditsScreen(Screen parent) {
        super(Component.literal("SKM4 Credits"));
        this.parent = parent;
    }

    private int gx(float x) {
        return Math.round(x * width / 480);
    }

    private int gy(float y) {
        return Math.round(y * height / 270);
    }

    @Override
    protected void init() {
        if (credits.sections.isEmpty()) {
            try (Reader reader = minecraft.getResourceManager().openAsReader(LIST)) {
                credits = new Gson().fromJson(reader, Credits.class);
            } catch (IOException | RuntimeException e) {
                SKM4Core.LOG.warn("[SKM4] Could not read the credits", e);
            }
        }
        float before = maxScroll > 0 ? scroll / maxScroll : 0;
        left = gx(172);
        right = gx(452);
        top = gy(37) + 48;
        bottom = gy(197);
        buildLines();
        scroll = before * maxScroll;
        addRenderableWidget(new FaceButton(gx(382), gy(219), gx(78), Math.max(16, gy(19)), CommonComponents.GUI_BACK, b -> onClose()));
    }

    private void buildLines() {
        lines.clear();
        rules.clear();
        int wide = right - left - 8, names = wide * 46 / 100, by = left + names + 8, y = 0;
        for (Section section : credits.sections) {
            String count = section.entries.size() > 5 ? "  " + section.entries.size() : "";
            lines.add(new Line(y, Component.literal(section.title + count).getVisualOrderText(), left, GOLD));
            rules.add(y + ROW);
            y += ROW + 6;
            for (Entry entry : section.entries) {
                int a = y, b = y;
                for (FormattedCharSequence s : font.split(Component.literal(entry.name), names)) {
                    lines.add(new Line(a, s, left, CHALK));
                    a += ROW;
                }
                for (FormattedCharSequence s : font.split(Component.literal(entry.by), wide - names - 8)) {
                    lines.add(new Line(b, s, by, SOFT));
                    b += ROW;
                }
                y = Math.max(a, b) + GAP;
            }
            y += 10;
        }
        String thanks = "Thank you to everyone on this board.";
        lines.add(new Line(y + 6, Component.literal(thanks).getVisualOrderText(), left + (wide - font.width(thanks)) / 2, GOLD));
        maxScroll = Math.max(0, y + 24 - (bottom - top));
    }

    // ---- input -------------------------------------------------------------------------------------

    private void scrollTo(float to) {
        scroll = Mth.clamp(to, 0, maxScroll);
        waitUntil = Util.getMillis() + WAIT;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scrollTo(scroll - (float) sy * 30);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int page = bottom - top - ROW;
        float by = switch (key) {
            case GLFW.GLFW_KEY_DOWN -> 30;
            case GLFW.GLFW_KEY_UP -> -30;
            case GLFW.GLFW_KEY_PAGE_DOWN -> page;
            case GLFW.GLFW_KEY_PAGE_UP -> -page;
            case GLFW.GLFW_KEY_HOME -> -maxScroll;
            case GLFW.GLFW_KEY_END -> maxScroll;
            default -> 0;
        };
        if (by == 0) return super.keyPressed(key, scan, mods);
        scrollTo(scroll + by);
        return true;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        dragging = button == 0 && mx >= right - 5 && mx <= right + 5 && my >= top && my <= bottom;
        if (!dragging) return super.mouseClicked(mx, my, button);
        drag(my);
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!dragging) return super.mouseDragged(mx, my, button, dx, dy);
        drag(my);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    private void drag(double my) {
        scrollTo((float) (my - top - thumb() / 2.0) / (bottom - top - thumb()) * maxScroll);
    }

    private int thumb() {
        int track = bottom - top;
        return Math.max(12, track * track / (track + maxScroll));
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    // ---- drawing -----------------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        long now = Util.getMillis();
        if (lastFrame != 0 && now >= waitUntil && !dragging) scroll = Math.min(maxScroll, scroll + SPEED * Math.min(now - lastFrame, 100) / 1000F);
        lastFrame = now;
        g.blit(ROOM, 0, 0, width, height, 0, 0, 480, 270, 480, 270);
        drawBoard(g);

        float t = (now - openedAt) / 1000F, block = height / 270F * 64, x = width * 62 / 480F, feet = height * 246 / 270F, eyes = feet - block * 1.65F;
        cast.drawPlayer(g, x, feet, block, t, (float) Math.atan((mx - x) / 120), (float) Math.atan((my - eyes) / 120));
        cast.drawCat(g, width * 125 / 480F, height * 250 / 270F, block, t);
        int tag = font.width(credits.compiler), tx = Math.round(x) - tag / 2, ty = Math.round(feet - block * 2.13F) - 12;
        g.fill(tx - 3, ty - 2, tx + tag + 3, ty + 9, 0x90000000);
        g.drawString(font, credits.compiler, tx, ty, 0xFFFFFFFF, false);
    }

    private void drawBoard(GuiGraphics g) {
        int y = gy(37);
        g.pose().pushPose();
        g.pose().translate(left, y, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, "CREDITS", 0, 0, GOLD, false);
        g.pose().popPose();
        g.drawString(font, "Modpack faithfully compiled by " + credits.compiler, left, y + 20, CHALK, false);
        g.drawString(font, "Every mod belongs to its creators:", left, y + 31, SOFT, false);
        g.fill(left, top - 5, right, top - 4, LINE);

        g.enableScissor(left - 2, top, right + 6, bottom);
        int from = top - Math.round(scroll);
        for (Line line : lines) {
            int ly = from + line.y();
            if (ly > top - ROW && ly < bottom) g.drawString(font, line.text(), line.x(), ly, line.color(), false);
        }
        for (int rule : rules) g.fill(left, from + rule, right - 8, from + rule + 1, LINE);
        g.disableScissor();
        if (maxScroll > 0) {
            int ty = top + Math.round((bottom - top - thumb()) * scroll / maxScroll);
            g.fill(right - 2, top, right + 1, bottom, 0x30F4F4EE);
            g.fill(right - 2, ty, right + 1, ty + thumb(), GOLD);
        }
    }

    /** The cream button of the school menu. */
    private static final class FaceButton extends Button {
        FaceButton(int x, int y, int w, int h, Component label, OnPress press) {
            super(x, y, w, h, label, press, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            int x = getX(), y = getY(), r = x + width, b = y + height;
            g.fill(x, y, r, b, isHoveredOrFocused() ? 0xFFFFF6DC : 0xFF143F47);
            g.fill(x + 1, y + 1, r - 1, b - 1, 0xFFEFE0B4);
            g.fill(x + 1, y + 1, r - 1, y + 2, 0xFFFFFBE6);
            g.fill(x + 1, b - 3, r - 1, b - 1, 0xFFB49D66);
            var font = net.minecraft.client.Minecraft.getInstance().font;
            g.drawString(font, getMessage(), x + (width - font.width(getMessage())) / 2, y + (height - 9) / 2, INK, false);
        }
    }
}
