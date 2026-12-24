package dev.skm4.core.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The whole keyboard on the classroom board. Groups and tips are on the left, the key under the mouse is explained at the
 * bottom, and a click on a key opens a card that lists what is on it and lets the player change, clear or add actions.
 *
 * <p>Everything is drawn at a whole number of screen pixels per unit, on a canvas of at least 640 x 360 units, so the text stays
 * sharp and the keyboard fits whatever GUI scale the player uses. Clickable areas are collected while drawing ({@link #hit}).
 */
public class KeyGuideScreen extends Screen {
    private static final int BOARD = 0xFF2D5A45, BOARD_DARK = 0xFF234837, BOARD_LINE = 0xFF3F725A, WOOD = 0xFF8A5A36, WOOD_DARK = 0xFF5C3A20,
            CHALK = 0xFFF2F0E4, CHALK_DIM = 0xFFA9C0B3, CREAM = 0xFFF7EFD6, CREAM_DARK = 0xFFD9C9A0, INK = 0xFF4A1210, INK_DIM = 0xFF8A6A5A,
            RED = 0xFFD6372C, YELLOW = 0xFFF4C542, SURE = 0xFFF2B5A8, FADED = 0xFF8FA396, FADED_DARK = 0xFF6B8073;

    /** One string per row. name*width, or name*width*2 for a key two rows tall. A bare number is a gap; K1 is the 1 key. 22.5 units wide. */
    private static final String[] ROWS = {
            "escape 1 f1 f2 f3 f4 .5 f5 f6 f7 f8 .5 f9 f10 f11 f12 .25 print.screen scroll.lock pause",
            "grave.accent K1 K2 K3 K4 K5 K6 K7 K8 K9 K0 minus equal backspace*2 .25 insert home page.up .25 num.lock keypad.divide keypad.multiply keypad.subtract",
            "tab*1.5 q w e r t y u i o p left.bracket right.bracket backslash*1.5 .25 delete end page.down .25 keypad.7 keypad.8 keypad.9 keypad.add*1*2",
            "caps.lock*1.75 a s d f g h j k l semicolon apostrophe enter*2.25 3.5 keypad.4 keypad.5 keypad.6",
            "left.shift*2.25 z x c v b n m comma period slash right.shift*2.75 1.25 up 1.25 keypad.1 keypad.2 keypad.3 keypad.enter*1*2",
            "left.control*1.25 left.win*1.25 left.alt*1.25 space*6.25 right.alt*1.25 right.win*1.25 menu*1.25 right.control*1.25 .25 left down right .25 keypad.0*2 keypad.decimal"};
    /** Cap labels. Keys that are not listed use the letter of the player's own keyboard layout. */
    private static final Map<String, String> LABELS = Map.ofEntries(Map.entry("escape", "Esc"), Map.entry("print.screen", "Prt"), Map.entry("scroll.lock", "Scr"),
            Map.entry("pause", "Ps"), Map.entry("backspace", "Bksp"), Map.entry("insert", "Ins"), Map.entry("home", "Hom"), Map.entry("page.up", "PU"),
            Map.entry("page.down", "PD"), Map.entry("delete", "Del"), Map.entry("end", "End"), Map.entry("num.lock", "Num"), Map.entry("tab", "Tab"),
            Map.entry("caps.lock", "Caps"), Map.entry("enter", "Enter"), Map.entry("left.shift", "Shift"), Map.entry("right.shift", "Shift"),
            Map.entry("left.control", "Ctrl"), Map.entry("right.control", "Ctrl"), Map.entry("left.alt", "Alt"), Map.entry("right.alt", "Alt"),
            Map.entry("left.win", "Win"), Map.entry("right.win", "Win"), Map.entry("menu", "Mnu"), Map.entry("space", "Space"), Map.entry("up", "↑"),
            Map.entry("down", "↓"), Map.entry("left", "←"), Map.entry("right", "→"), Map.entry("keypad.enter", "Ent"), Map.entry("keypad.divide", "/"),
            Map.entry("keypad.multiply", "*"), Map.entry("keypad.subtract", "-"), Map.entry("keypad.add", "+"), Map.entry("keypad.decimal", "."),
            Map.entry("keypad.0", "0"), Map.entry("keypad.1", "1"), Map.entry("keypad.2", "2"), Map.entry("keypad.3", "3"), Map.entry("keypad.4", "4"),
            Map.entry("keypad.5", "5"), Map.entry("keypad.6", "6"), Map.entry("keypad.7", "7"), Map.entry("keypad.8", "8"), Map.entry("keypad.9", "9"));
    private static final String[][] MOUSE = {{"left", "Left", "Left mouse"}, {"right", "Right", "Right mouse"}, {"middle", "Wheel", "Mouse wheel"},
            {"4", "Back", "Mouse back"}, {"5", "Fwd", "Mouse forward"}};
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^}]+)}");
    private static final KeyModifier[] LAYERS = {KeyModifier.NONE, KeyModifier.CONTROL, KeyModifier.SHIFT, KeyModifier.ALT};

    private record Cap(InputConstants.Key key, String label, float x, float y, float w, float h) {}
    private record Hit(int x, int y, int w, int h, Runnable run) {}
    private enum Card { NONE, KEY, PICK, CAPTURE, CLASH }

    private static final List<Cap> CAPS = caps();

    private final Screen parent;
    private final List<Hit> hits = new ArrayList<>();
    private float scale = 1;
    private int vw, vh, mx, my;
    private int ticks;

    private String group;                       // highlighted group, or null
    private KeyModifier layer = KeyModifier.NONE;
    private String search = "", pickSearch = "";
    private boolean searching, confirmReset;
    private int listScroll, cardScroll;
    private InputConstants.Key hovered;
    private String wide;                        // a tip that did not fit, shown in full next to the mouse

    private Card card = Card.NONE;
    private InputConstants.Key selected;        // the key whose card is open
    private boolean unsetOnly;                  // the picker lists only actions without a key
    private KeyMapping capturing;               // waiting for a key press for this action
    private KeyMapping changed;                 // last change, for the clash card and its Undo
    private InputConstants.Key oldKey;
    private KeyModifier oldModifier;

    public KeyGuideScreen(Screen parent) {
        super(Component.translatable("screen.skm4core.keys.title"));
        this.parent = parent;
    }

    private static List<Cap> caps() {
        List<Cap> out = new ArrayList<>();
        for (int r = 0; r < ROWS.length; r++) {
            float x = 0, y = r == 0 ? 0 : r + 0.25F;
            for (String part : ROWS[r].split(" ")) {
                if (Character.isDigit(part.charAt(0)) || part.charAt(0) == '.') {
                    x += Float.parseFloat(part);
                    continue;
                }
                String[] p = part.split("\\*");
                String id = p[0].startsWith("K") ? p[0].substring(1) : p[0];
                float w = p.length > 1 ? Float.parseFloat(p[1]) : 1;
                out.add(new Cap(InputConstants.getKey("key.keyboard." + id), LABELS.get(id), x, y, w, p.length > 2 ? 2 : 1));
                x += w;
            }
        }
        return out;
    }

    // ---- canvas --------------------------------------------------------------------------------------

    @Override
    protected void init() {
        int fw = minecraft.getWindow().getWidth(), fh = minecraft.getWindow().getHeight();
        float fit = Math.min(fw / 640F, fh / 360F), px = fit >= 1 ? Mth.floor(fit) : Math.max(0.5F, fit);
        scale = (float) (px / minecraft.getWindow().getGuiScale());
        vw = Mth.floor(fw / px);
        vh = Mth.floor(fh / px);
    }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float pt) {
        g.fill(0, 0, width, height, minecraft.level == null ? 0xFF1B2A22 : 0xA0000000);
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float pt) {
        renderBackground(g, x, y, pt);
        mx = (int) (x / scale);
        my = (int) (y / scale);
        hits.clear();
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1);
        draw(g);
        g.pose().popPose();
    }

    private void draw(GuiGraphics g) {
        boolean modal = card != Card.NONE;
        int realX = mx, realY = my;
        if (modal) mx = my = -9999; // nothing under the card reacts to the mouse

        int w = Math.min(vw - 8, 760), h = Math.min(vh - 8, 430), x = (vw - w) / 2, y = (vh - h) / 2;
        g.fill(x, y, x + w, y + h, WOOD_DARK);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, WOOD);
        g.fill(x + 5, y + 5, x + w - 5, y + h - 5, BOARD_DARK);
        g.fill(x + 6, y + 6, x + w - 6, y + h - 6, BOARD);
        x += 12;
        y += 11;
        w -= 24;
        h -= 22;

        g.drawString(font, bold(title.getString()), x, y + 4, CHALK, false);
        int bx = x + w - 46;
        button(g, bx, y, 46, t("done"), CREAM, this::onClose);
        button(g, bx -= 66, y, 62, t("list"), CREAM, () -> minecraft.setScreen(new KeyBindsScreen(this, minecraft.options)));
        button(g, bx -= 96, y, 92, t(confirmReset ? "reset_sure" : "reset_all"), confirmReset ? SURE : CREAM, this::resetAll);
        field(g, bx - 134, y, 130, search, searching && !modal, () -> searching = true);
        g.fill(x, y + 20, x + w, y + 21, BOARD_LINE);
        y += 27;
        h -= 27;

        int left = 110, kx = x + left + 8, kw = w - left - 8;
        drawLeft(g, x, y, left, h);
        float u = Math.min(26, kw / 22.5F);
        for (Cap c : CAPS) {
            int cx = kx + Math.round(c.x * u), cy = y + Math.round(c.y * u);
            cap(g, c.key, c.label != null ? c.label : keyName(c.key), cx, cy,
                    kx + Math.round((c.x + c.w) * u) - cx - 1, y + Math.round((c.y + c.h) * u) - cy - 1);
        }
        int ky = y + (int) (6.25F * u) + 6;
        drawStrip(g, kx, ky, kw);
        drawBottom(g, kx, ky + 22, kw, y + h - ky - 22);

        if (modal) {
            mx = realX;
            my = realY;
            hits.clear();
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            g.fill(0, 0, vw, vh, 0x80000000);
            if (card != Card.CAPTURE) hit(0, 0, vw, vh, this::closeCard);
            switch (card) {
                case KEY -> drawKeyCard(g);
                case PICK -> drawPickCard(g);
                case CAPTURE -> drawCaptureCard(g);
                default -> drawClashCard(g);
            }
            g.pose().popPose();
        }
    }

    // ---- left: groups and tips ------------------------------------------------------------------------

    private void drawLeft(GuiGraphics g, int x, int y, int w, int h) {
        int bottom = y + h;
        g.drawString(font, t("groups"), x, y, YELLOW, false);
        y += 12;
        for (Map.Entry<String, KeyGuide.Group> e : KeyGuide.data.groups.entrySet()) {
            String id = e.getKey();
            boolean on = id.equals(group);
            if (on || in(x, y, w, 12)) g.fill(x, y, x + w, y + 12, on ? BOARD_LINE : BOARD_DARK);
            g.fill(x + 2, y + 2, x + 10, y + 10, INK);
            g.fill(x + 3, y + 3, x + 9, y + 9, e.getValue().rgb());
            g.drawString(font, e.getValue().name, x + 14, y + 2, on ? YELLOW : CHALK, false);
            hit(x, y, w, 12, () -> {
                group = on ? null : id;
                search = "";
                listScroll = 0;
            });
            y += 13;
        }
        y += 4;
        // a paper note, pinned to the board
        g.fill(x, y, x + w, bottom, CREAM);
        g.fill(x, bottom - 2, x + w, bottom, CREAM_DARK);
        g.fill(x + w / 2 - 3, y - 2, x + w / 2 + 3, y + 3, RED);
        int ty = y + 7;
        g.drawString(font, t("tips"), x + 6, ty, RED, false);
        ty += 12;
        List<String> tips = KeyGuide.data.tips;
        for (int i = 0; i < tips.size(); i++) {
            List<FormattedCharSequence> lines = font.split(Component.literal(withKeys(tips.get((ticks / 200 + i) % tips.size()))), w - 12);
            if (ty + lines.size() * 9 > bottom - 4) break;
            for (FormattedCharSequence line : lines) {
                g.drawString(font, line, x + 6, ty, INK, false);
                ty += 9;
            }
            ty += 5;
        }
    }

    // ---- keyboard -------------------------------------------------------------------------------------

    private void cap(GuiGraphics g, InputConstants.Key key, String label, int x, int y, int w, int h) {
        List<KeyMapping> here = on(key).stream().filter(k -> k.getKeyModifier() == layer).toList();
        List<String> fixed = layer == KeyModifier.NONE ? fixed(key) : List.of();
        boolean used = !here.isEmpty() || !fixed.isEmpty(), over = in(x, y, w + 1, h + 1);
        if (used) {
            KeyMapping match = here.stream().filter(k -> search.isEmpty() ? group == null || KeyGuide.groupId(k).equals(group) : found(k, search)).findFirst().orElse(null);
            boolean lit = match != null || (search.isEmpty() ? group == null : fixed.stream().anyMatch(s -> has(s, search)));
            int edge = match == null ? CREAM_DARK : KeyGuide.group(match).rgb();
            g.fill(x, y, x + w, y + h, INK);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, lit ? edge : FADED_DARK);
            g.fill(x + 1, y + 1, x + w - 1, y + h - (over ? 2 : 5), over ? 0xFFFFFFFF : lit ? CREAM : FADED);
        } else {
            g.fill(x, y, x + w, y + h, over ? CHALK_DIM : BOARD_LINE);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BOARD);
        }
        String text = font.plainSubstrByWidth(label, w - 1);
        g.drawString(font, text, x + (w - font.width(text) + 1) / 2, y + (h - 9) / 2 + (used ? -1 : 1), used ? INK : CHALK_DIM, false);
        if (here.stream().anyMatch(k -> !KeyGuide.clashes(k).isEmpty())) {
            g.fill(x + w - 6, y, x + w, y + 6, INK);
            g.fill(x + w - 5, y + 1, x + w - 1, y + 5, RED);
        }
        hit(x, y, w + 1, h + 1, () -> openKey(key)); // no dead gap between two keys
        if (over) hovered = key;
    }

    /** Mouse buttons, the Ctrl, Shift and Alt views, and the actions that have no key. */
    private void drawStrip(GuiGraphics g, int x, int y, int w) {
        int cx = x + label(g, t("mouse"), x, y);
        for (String[] m : MOUSE) {
            int cw = font.width(m[1]) + 8;
            cap(g, InputConstants.getKey("key.mouse." + m[0]), m[1], cx, y, cw, 17);
            cx += cw + 2;
        }
        cx += 8;
        cx += label(g, t("hold"), cx, y);
        for (KeyModifier m : LAYERS) {
            String label = m == KeyModifier.NONE ? t("hold_none") : modifier(m);
            int cw = font.width(label) + 10;
            button(g, cx, y, cw, label, m == layer ? YELLOW : CREAM, () -> layer = m);
            cx += cw + 2;
        }
        String label = I18n.get("screen.skm4core.keys.unset", actions().stream().filter(KeyMapping::isUnbound).count());
        int cw = font.width(label) + 10;
        button(g, x + w - cw, y, cw, label, CREAM, () -> openPicker(null, true));
    }

    private int label(GuiGraphics g, String s, int x, int y) {
        g.drawString(font, s, x, y + 5, CHALK_DIM, false);
        return font.width(s) + 5;
    }

    // ---- bottom: what this key does ---------------------------------------------------------------------

    private void drawBottom(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, BOARD_DARK);
        g.fill(x, y, x + w, y + 1, BOARD_LINE);
        InputConstants.Key key = hovered;
        hovered = null;
        int end = y + h - 3;
        y += 6;
        if (key != null) {
            g.drawString(font, heading(key), x + 6, y, YELLOW, false);
            y += 12;
            List<KeyMapping> all = on(key);
            List<String> fixed = fixed(key);
            if (all.isEmpty() && fixed.isEmpty()) g.drawString(font, t("free"), x + 6, y, CHALK_DIM, false);
            int rows = Math.max(1, (end - y) / 11), total = all.size() + fixed.size();
            for (int i = 0; i < Math.min(rows, total); i++, y += 11) {
                if (i == rows - 1 && total > rows) g.drawString(font, I18n.get("screen.skm4core.keys.more", total - i), x + 6, y, CHALK_DIM, false);
                else if (i < all.size()) line(g, x + 6, y, w - 12, all.get(i), all.get(i).getKeyModifier() == KeyModifier.NONE ? "" : badge(all.get(i)));
                else text(g, fixed.get(i - all.size()), x + 6, y, x + w - 6, CHALK);
            }
        } else if (group == null && search.isEmpty()) {
            drawStart(g, x, y, w, end);
        } else {
            List<KeyMapping> list = actions().stream().filter(k -> search.isEmpty() ? KeyGuide.groupId(k).equals(group) : found(k, search))
                    .sorted(Comparator.comparing(KeyMapping::isUnbound).thenComparing(KeyGuide::menuOnly)).toList();
            g.drawString(font, search.isEmpty() ? KeyGuide.data.groups.get(group).name : I18n.get("screen.skm4core.keys.found", list.size()), x + 6, y, YELLOW, false);
            y += 12;
            int rows = Math.max(1, (end - y) / 11);
            listScroll = Mth.clamp(listScroll, 0, Math.max(0, list.size() - rows));
            scrollbar(g, x + w - 4, y, rows * 11, list.size(), rows, listScroll);
            for (int i = listScroll; i < Math.min(list.size(), listScroll + rows); i++, y += 11) {
                KeyMapping k = list.get(i);
                if (in(x + 2, y - 1, w - 8, 11)) g.fill(x + 2, y - 1, x + w - 6, y + 10, BOARD_LINE);
                line(g, x + 6, y, w - 16, k, badge(k));
                hit(x + 2, y - 1, w - 8, 11, () -> {
                    if (k.isUnbound()) capture(k);
                    else openKey(k.getKey());
                });
            }
        }
    }

    /** Nothing chosen: how the screen works on the left, the keys to learn first on the right. */
    private void drawStart(GuiGraphics g, int x, int y, int w, int end) {
        int half = w / 2, top = y;
        g.drawString(font, t("hint_title"), x + 6, y, YELLOW, false);
        y += 12;
        long bad = actions().stream().filter(k -> !KeyGuide.clashes(k).isEmpty()).count();
        for (int i = 1; i <= 5; i++) {
            String hint = i < 5 ? t("hint" + i) : bad == 0 ? t("no_clash") : I18n.get("screen.skm4core.keys.clashes", bad);
            for (FormattedCharSequence s : font.split(Component.literal(hint), half - 18)) {
                if (y + 9 > end) break;
                g.drawString(font, s, x + 6, y, i < 5 ? CHALK : bad == 0 ? CHALK_DIM : 0xFFFF9A8A, false);
                y += 10;
            }
            y += 3;
        }
        y = top;
        g.drawString(font, t("first_keys"), x + half + 6, y, YELLOW, false);
        y += 12;
        for (String name : KeyGuide.data.first) {
            KeyMapping k = KeyGuide.byName(name);
            if (k == null || y + 9 > end) continue;
            int ry = y;
            if (in(x + half + 2, ry - 1, half - 4, 11)) g.fill(x + half + 2, ry - 1, x + w - 2, ry + 10, BOARD_LINE);
            line(g, x + half + 6, ry, half - 10, k, badge(k));
            hit(x + half + 2, ry - 1, half - 4, 11, () -> {
                if (k.isUnbound()) capture(k);
                else openKey(k.getKey());
            });
            y += 11;
        }
    }

    private void line(GuiGraphics g, int x, int y, int w, KeyMapping k, String before) {
        int end = x + w;
        g.fill(x, y + 1, x + 6, y + 7, KeyGuide.group(k).rgb());
        x = text(g, before, x + 10, y, end, YELLOW);
        x = text(g, KeyGuide.name(k), x, y, end, CHALK);
        text(g, "  " + tipOrMod(k), x, y, end, CHALK_DIM);
    }

    // ---- cards ------------------------------------------------------------------------------------------

    private void drawKeyCard(GuiGraphics g) {
        List<KeyMapping> all = on(selected);
        List<String> fixed = fixed(selected);
        int rows = Math.min(6, Math.max(1, all.size())), w = 400;
        int[] b = paper(g, w, 52 + rows * 28 + fixed.size() * 11);
        int x = b[0] + 10, y = b[1] + 9, right = x + w - 20;
        g.drawString(font, bold(heading(selected)), x, y, INK, false);
        y += 14;
        if (all.isEmpty()) g.drawString(font, t("free"), x, y + 8, INK_DIM, false);
        cardScroll = Mth.clamp(cardScroll, 0, Math.max(0, all.size() - rows));
        for (int i = cardScroll; i < Math.min(all.size(), cardScroll + rows); i++) {
            KeyMapping k = all.get(i);
            int ry = y + (i - cardScroll) * 28, end = right - 138;
            List<KeyMapping> clash = KeyGuide.clashes(k);
            g.fill(x, ry, right, ry + 26, 0xFFEDE1BF);
            g.fill(x, ry, x + 4, ry + 26, KeyGuide.group(k).rgb());
            int tx = text(g, k.getKeyModifier() == KeyModifier.NONE ? "" : badge(k), x + 9, ry + 4, end, RED);
            text(g, KeyGuide.name(k), tx, ry + 4, end, INK);
            String tip = clash.isEmpty() ? tipOrMod(k) : I18n.get("screen.skm4core.keys.clash_with", KeyGuide.name(clash.get(0)));
            text(g, tip, x + 9, ry + 15, end, clash.isEmpty() ? INK_DIM : RED);
            if (in(x, ry, end - x, 26) && x + 9 + font.width(tip) > end) wide = tip;
            button(g, end + 4, ry + 4, 48, t("change"), CREAM, () -> capture(k));
            button(g, end + 54, ry + 4, 38, t("clear"), CREAM, () -> set(k, KeyModifier.NONE, InputConstants.UNKNOWN));
            boolean isDefault = k.getKey().equals(k.getDefaultKey()) && k.getKeyModifier() == k.getDefaultKeyModifier();
            if (!isDefault) button(g, end + 94, ry + 4, 40, t("reset"), CREAM, () -> assign(k, k.getDefaultKeyModifier(), k.getDefaultKey()));
        }
        scrollbar(g, right + 3, y, rows * 28 - 2, all.size(), rows, cardScroll);
        y += rows * 28 + 2;
        for (String s : fixed) {
            text(g, s, x, y, right, INK_DIM);
            y += 11;
        }
        button(g, x, y + 2, 150, t("add"), CREAM_DARK, () -> openPicker(selected, false));
        button(g, right - 50, y + 2, 50, t("close"), CREAM_DARK, this::closeCard);
        if (wide != null) drawWide(g);
    }

    private void drawWide(GuiGraphics g) {
        List<FormattedCharSequence> lines = font.split(Component.literal(wide), 260);
        wide = null;
        int w = 0;
        for (FormattedCharSequence s : lines) w = Math.max(w, font.width(s));
        int x = Math.min(mx + 10, vw - w - 8), y = Math.min(my + 14, vh - lines.size() * 10 - 6);
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        g.fill(x - 4, y - 4, x + w + 4, y + lines.size() * 10 + 2, INK);
        for (FormattedCharSequence s : lines) {
            g.drawString(font, s, x, y, CREAM, false);
            y += 10;
        }
        g.pose().popPose();
    }

    /** All actions (or all without a key). With a key open, a click puts the action on that key; without one, it asks for a key. */
    private void drawPickCard(GuiGraphics g) {
        int w = 400, rows = 14;
        int[] b = paper(g, w, 66 + rows * 13);
        int x = b[0] + 10, y = b[1] + 9, right = x + w - 20;
        String hold = layer == KeyModifier.NONE ? "" : modifier(layer) + " + ";
        g.drawString(font, bold(selected == null ? t("pick_unset") : I18n.get("screen.skm4core.keys.pick", hold + keyName(selected))), x, y, INK, false);
        field(g, x, y + 13, w - 20, pickSearch, true, () -> { });
        y += 34;
        List<KeyMapping> list = actions().stream().filter(k -> (!unsetOnly || k.isUnbound()) && found(k, pickSearch)).toList();
        cardScroll = Mth.clamp(cardScroll, 0, Math.max(0, list.size() - rows));
        for (int i = cardScroll; i < Math.min(list.size(), cardScroll + rows); i++) {
            KeyMapping k = list.get(i);
            int ry = y + (i - cardScroll) * 13;
            if (in(x, ry, w - 26, 13)) g.fill(x, ry, right - 6, ry + 13, CREAM_DARK);
            g.fill(x + 2, ry + 3, x + 9, ry + 10, KeyGuide.group(k).rgb());
            String now = k.isUnbound() ? "" : combo(k);
            int end = right - 10 - font.width(now);
            int tx = text(g, KeyGuide.name(k), x + 13, ry + 3, end - 4, INK);
            text(g, "  " + KeyGuide.mod(k), tx, ry + 3, end - 4, INK_DIM);
            g.drawString(font, now, end, ry + 3, RED, false);
            hit(x, ry, w - 26, 13, () -> {
                if (selected == null) capture(k);
                else assign(k, layer, selected);
            });
        }
        scrollbar(g, right - 2, y, rows * 13, list.size(), rows, cardScroll);
        button(g, right - 50, y + rows * 13 + 1, 50, t("close"), CREAM_DARK, this::closeCard);
    }

    private void drawCaptureCard(GuiGraphics g) {
        int w = 300;
        int[] b = paper(g, w, 74);
        center(g, I18n.get("screen.skm4core.keys.press", KeyGuide.name(capturing)), b[0], b[1] + 12, w, INK);
        center(g, t("press_hint"), b[0], b[1] + 28, w, INK_DIM);
        button(g, b[0] + (w - 90) / 2, b[1] + 46, 90, t("cancel"), CREAM_DARK, this::cancelCapture);
    }

    private void drawClashCard(GuiGraphics g) {
        List<KeyMapping> clash = KeyGuide.clashes(changed);
        int shown = Math.min(9, clash.size());
        int[] b = paper(g, 330, 56 + shown * 12);
        int x = b[0] + 10, y = b[1] + 11;
        text(g, I18n.get("screen.skm4core.keys.clash_title", combo(changed)), x, y, x + 310, INK);
        y += 14;
        for (int i = 0; i < shown; i++, y += 12) text(g, "- " + KeyGuide.name(clash.get(i)) + " (" + KeyGuide.mod(clash.get(i)) + ")", x, y, x + 310, RED);
        y += 6;
        InputConstants.Key key = changed.getKey();
        button(g, x, y, 116, t("take_off"), CREAM_DARK, () -> {
            for (KeyMapping k : clash) set(k, KeyModifier.NONE, InputConstants.UNKNOWN);
            openKey(key);
        });
        button(g, x + 120, y, 90, t("keep_both"), CREAM_DARK, () -> openKey(key));
        button(g, x + 214, y, 96, t("undo"), CREAM_DARK, () -> {
            set(changed, oldModifier, oldKey);
            openKey(key);
        });
    }

    // ---- changes ------------------------------------------------------------------------------------------

    private void openKey(InputConstants.Key key) {
        selected = key;
        card = Card.KEY;
        cardScroll = 0;
    }

    private void openPicker(InputConstants.Key key, boolean unset) {
        selected = key;
        unsetOnly = unset;
        card = Card.PICK;
        pickSearch = "";
        cardScroll = 0;
    }

    private void closeCard() {
        if (card == Card.PICK && selected != null) {
            openKey(selected);
        } else {
            card = Card.NONE;
            selected = null;
        }
    }

    private void capture(KeyMapping k) {
        capturing = k;
        card = Card.CAPTURE;
    }

    private void cancelCapture() {
        capturing = null;
        card = selected == null ? Card.NONE : Card.KEY;
    }

    private void assign(KeyMapping k, KeyModifier modifier, InputConstants.Key key) {
        oldKey = k.getKey();
        oldModifier = k.getKeyModifier();
        changed = k;
        capturing = null;
        set(k, modifier, key);
        if (k.isUnbound()) card = selected == null ? Card.NONE : Card.KEY;
        else if (KeyGuide.clashes(k).isEmpty()) openKey(key);
        else card = Card.CLASH;
    }

    private void set(KeyMapping k, KeyModifier modifier, InputConstants.Key key) {
        k.setKeyModifierAndCode(modifier, key);
        KeyMapping.resetMapping();
        minecraft.options.save();
    }

    private void resetAll() {
        if (!confirmReset) {
            confirmReset = true;
            return;
        }
        for (KeyMapping k : minecraft.options.keyMappings) k.setToDefault();
        KeyMapping.resetMapping();
        minecraft.options.save();
        confirmReset = false;
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public void tick() {
        ticks++;
    }

    // ---- input ---------------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        Hit h = hitAt(x, y);
        if (card == Card.CAPTURE && (button != 0 || h == null)) {
            assign(capturing, activeModifier(), InputConstants.Type.MOUSE.getOrCreate(button));
            return true;
        }
        boolean asked = confirmReset;
        searching = false;
        if (h != null && button == 0) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F));
            h.run.run();
        }
        if (asked) confirmReset = false; // any other click takes the question away
        return true;
    }

    private Hit hitAt(double x, double y) {
        double hx = x / scale, hy = y / scale;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (hx >= h.x && hx < h.x + h.w && hy >= h.y && hy < h.y + h.h) return h;
        }
        return null;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (card == Card.NONE) listScroll -= (int) Math.signum(sy) * 2;
        else cardScroll -= (int) Math.signum(sy) * (card == Card.PICK ? 3 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        InputConstants.Key pressed = InputConstants.getKey(key, scan);
        if (card == Card.CAPTURE) {
            if (key == GLFW.GLFW_KEY_ESCAPE) cancelCapture();
            else if (!KeyModifier.isKeyCodeModifier(pressed)) assign(capturing, activeModifier(), pressed);
            return true; // Ctrl, Shift and Alt wait for the next key, or for their own release
        }
        boolean picking = card == Card.PICK, typing = picking || card == Card.NONE && searching;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (card != Card.NONE) closeCard();
            else if (!search.isEmpty()) search = "";
            else onClose();
            return true;
        }
        if (typing && key == GLFW.GLFW_KEY_BACKSPACE) {
            if (picking) pickSearch = cut(pickSearch);
            else search = cut(search);
            return true;
        }
        if (!typing && card == Card.NONE && pressed.equals(KeyGuide.OPEN.getKey())) {
            onClose();
            return true;
        }
        return typing || super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        InputConstants.Key released = InputConstants.getKey(key, scan);
        if (card != Card.CAPTURE || !KeyModifier.isKeyCodeModifier(released)) return super.keyReleased(key, scan, mods);
        assign(capturing, KeyModifier.NONE, released);
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (c < ' ') return false;
        if (card == Card.PICK) {
            if (pickSearch.length() < 30) pickSearch += c;
            cardScroll = 0;
        } else if (card == Card.NONE && searching) {
            if (search.length() < 18) search += c;
            listScroll = 0;
        } else return false;
        return true;
    }

    private static KeyModifier activeModifier() {
        List<KeyModifier> active = KeyModifier.getActiveModifiers();
        return active.isEmpty() ? KeyModifier.NONE : active.get(0);
    }

    private static String cut(String s) {
        return s.isEmpty() || hasControlDown() ? "" : s.substring(0, s.length() - 1);
    }

    // ---- words ---------------------------------------------------------------------------------------------

    private List<KeyMapping> actions() {
        return Arrays.asList(minecraft.options.keyMappings);
    }

    /** Everything on this key: play first, then Ctrl, Shift and Alt combinations, then what only works in menus. */
    private List<KeyMapping> on(InputConstants.Key key) {
        return actions().stream().filter(k -> !k.isUnbound() && k.getKey().equals(key))
                .sorted(Comparator.comparing(KeyGuide::menuOnly).thenComparing(k -> k.getKeyModifier() != KeyModifier.NONE)).toList();
    }

    private static List<String> fixed(InputConstants.Key key) {
        return KeyGuide.data.fixed.getOrDefault(key.getName(), List.of());
    }

    private static boolean has(String s, String part) {
        return s.toLowerCase(Locale.ROOT).contains(part.toLowerCase(Locale.ROOT));
    }

    private static boolean found(KeyMapping k, String s) {
        return has(KeyGuide.name(k), s) || has(KeyGuide.tip(k), s) || has(KeyGuide.mod(k), s) || has(I18n.get(k.getName()), s);
    }

    private static String tipOrMod(KeyMapping k) {
        return KeyGuide.tip(k).isEmpty() ? KeyGuide.mod(k) : KeyGuide.tip(k);
    }

    private static String modifier(KeyModifier m) {
        return m == KeyModifier.CONTROL ? "Ctrl" : m == KeyModifier.SHIFT ? "Shift" : "Alt";
    }

    private static String combo(KeyMapping k) {
        return (k.getKeyModifier() == KeyModifier.NONE ? "" : modifier(k.getKeyModifier()) + " + ") + keyName(k.getKey());
    }

    /** Puts the player's own keys into a text: {key.jump} becomes Space. */
    private static String withKeys(String s) {
        return PLACEHOLDER.matcher(s).replaceAll(m -> {
            KeyMapping k = KeyGuide.byName(m.group(1));
            return Matcher.quoteReplacement(k == null || k.isUnbound() ? t("no_key") : combo(k));
        });
    }

    private static String badge(KeyMapping k) {
        return "[" + (k.isUnbound() ? t("no_key") : combo(k)) + "] ";
    }

    private static String heading(InputConstants.Key key) {
        return key.getType() == InputConstants.Type.MOUSE ? keyName(key) : I18n.get("screen.skm4core.keys.on", keyName(key));
    }

    private static String keyName(InputConstants.Key key) {
        for (String[] m : MOUSE) if (key.getName().equals("key.mouse." + m[0])) return m[2];
        String s = key.getDisplayName().getString();
        return s.length() == 1 ? s.toUpperCase(Locale.ROOT) : s;
    }

    private static Component bold(String s) {
        return Component.literal(s).withStyle(style -> style.withBold(true));
    }

    private static String t(String id) {
        return I18n.get("screen.skm4core.keys." + id);
    }

    // ---- small drawing helpers --------------------------------------------------------------------------------

    private boolean in(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void hit(int x, int y, int w, int h, Runnable run) {
        hits.add(new Hit(x, y, w, h, run));
    }

    /** Draws the text, cut off at end, and returns where it stopped. */
    private int text(GuiGraphics g, String s, int x, int y, int end, int color) {
        if (x >= end) return end;
        if (x + font.width(s) > end) s = font.plainSubstrByWidth(s, Math.max(0, end - x - 6)) + "...";
        g.drawString(font, s, x, y, color, false);
        return x + font.width(s);
    }

    private void center(GuiGraphics g, String s, int x, int y, int w, int color) {
        s = font.plainSubstrByWidth(s, w - 10);
        g.drawString(font, s, x + (w - font.width(s)) / 2, y, color, false);
    }

    private void button(GuiGraphics g, int x, int y, int w, String label, int face, Runnable run) {
        g.fill(x, y, x + w, y + 17, INK);
        g.fill(x + 1, y + 1, x + w - 1, y + 16, 0xFFBFAE82);
        g.fill(x + 1, y + 1, x + w - 1, y + 14, in(x, y, w, 17) ? 0xFFFFFFFF : face);
        String s = font.plainSubstrByWidth(label, w - 2);
        g.drawString(font, s, x + (w - font.width(s) + 1) / 2, y + 4, INK, false);
        hit(x, y, w, 17, run);
    }

    private void field(GuiGraphics g, int x, int y, int w, String value, boolean focus, Runnable run) {
        g.fill(x, y, x + w, y + 17, focus ? YELLOW : CHALK_DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + 16, BOARD_DARK);
        boolean hint = value.isEmpty() && !focus;
        g.drawString(font, hint ? t("search") : value + (focus && (ticks / 10) % 2 == 0 ? "_" : ""), x + 5, y + 5, hint ? CHALK_DIM : CHALK, false);
        hit(x, y, w, 17, run);
    }

    /** A sheet of paper in the middle of the board. Clicks on it do not close the card. */
    private int[] paper(GuiGraphics g, int w, int h) {
        int x = (vw - w) / 2, y = (vh - h) / 2;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, INK);
        g.fill(x, y, x + w, y + h, CREAM);
        g.fill(x, y + h - 2, x + w, y + h, CREAM_DARK);
        g.fill(x, y, x + w, y + 3, RED);
        if (card != Card.CAPTURE) hit(x, y, w, h, () -> { });
        return new int[]{x, y};
    }

    private void scrollbar(GuiGraphics g, int x, int y, int h, int total, int shown, int at) {
        if (total <= shown) return;
        int bar = Math.max(8, h * shown / total), by = y + (h - bar) * at / (total - shown);
        g.fill(x, y, x + 2, y + h, 0x40000000);
        g.fill(x, by, x + 2, by + bar, YELLOW);
    }
}
