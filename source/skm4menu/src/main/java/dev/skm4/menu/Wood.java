package dev.skm4.menu;

import com.mojang.blaze3d.platform.NativeImage;
import dev.skm4.menu.stage.Ui;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

/**
 * Inventories, chests and machines in the colours of the school. Nearly all mods paint their pages in the greys of the game. Those pictures get
 * cream and wood instead while they are loaded, so every slot stays where it was and no picture of another mod is copied.
 * Hotbar, buttons and text fields of the game are painted anew.
 */
public final class Wood {
    /** Share of the greys of the game (ground and slot) from which on a picture counts as a page in its style. */
    private static final double ENOUGH = .12;
    private static final int GREY = 0xc6c6c6, SLOT = 0x8b8b8b;
    /** From a grey to its colour at the school. Between two of them it is mixed. */
    private static final int[][] TONES = {{0x00, 0x2a120c}, {0x37, 0x6b5228}, {0x55, 0x93763f}, {0x8b, 0xc3a86f}, {0xc6, 0xeadcb2}, {0xff, 0xfffbe6}};
    private static final int[] TONE = new int[256];
    static {
        for (int i = 0, k = 0; i < 256; i++) {
            if (i > TONES[k + 1][0]) k++;
            TONE[i] = Ui.mix(TONES[k][1], TONES[k + 1][1], (i - TONES[k][0]) / (double) (TONES[k + 1][0] - TONES[k][0])) & 0xffffff;
        }
    }
    private static final int EDGE = 0x2a120c, FACE = 0x8a5628, LIGHT = 0xc18848, SIDE = 0x5b3417, DEEP = 0x3b2415, GOLD = 0xf2b01e, GOLD_LIGHT = 0xffe27a, BOARD = 0x14211d;

    private Wood() {}

    /** A whole page, like the picture of a chest. */
    public static void page(ResourceLocation where, NativeImage p) {
        if (Settings.inventory && p != null && where.getPath().contains("gui/")) recolour(p);
    }

    /** A piece of a page: tab, button, hotbar. */
    public static void piece(ResourceLocation name, NativeImage p) {
        if (!Settings.inventory) return;
        if (!name.getNamespace().equals("minecraft") || !paint(name.getPath(), p)) recolour(p);
    }

    private static void recolour(NativeImage p) {
        if (p.format() != NativeImage.Format.RGBA) return;
        int w = p.getWidth(), h = p.getHeight(), seen = 0, grey = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = p.getPixelRGBA(x, y);
            if (c >>> 24 == 0) continue;
            seen++;
            if ((c & 0xffffff) == GREY || (c & 0xffffff) == SLOT) grey++;
        }
        if (grey == 0 || grey < seen * ENOUGH) return;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = p.getPixelRGBA(x, y), r = c & 255;
            if (c >>> 24 == 0 || (c >> 8 & 255) != r || (c >> 16 & 255) != r) continue;
            set(p, x, y, c >>> 24, r == 0xc6 ? grain(TONE[r], x, y) : TONE[r]);
        }
    }

    /** The light and dark specks of the keys in the menu. */
    private static int grain(int rgb, int x, int y) {
        int r = ((x / 2) * 31 + y * 1013) * 0x9E3779B1;
        r ^= r >>> 15; r *= 0x85EBCA77; r ^= r >>> 13;
        return (r & 15) == 0 ? Ui.mix(rgb, 0xffffff, .22) : (r & 15) == 1 ? Ui.mix(rgb, 0x9a8453, .16) : rgb;
    }

    private static void set(NativeImage p, int x, int y, int alpha, int rgb) { p.setPixelRGBA(x, y, alpha << 24 | (rgb & 255) << 16 | rgb & 0xff00 | rgb >> 16 & 255); }
    private static void fill(NativeImage p, int x1, int y1, int x2, int y2, int rgb) { for (int y = Math.max(0, y1); y < Math.min(p.getHeight(), y2); y++) for (int x = Math.max(0, x1); x < Math.min(p.getWidth(), x2); x++) set(p, x, y, 255, rgb); }
    private static void clear(NativeImage p) { for (int y = 0; y < p.getHeight(); y++) for (int x = 0; x < p.getWidth(); x++) p.setPixelRGBA(x, y, 0); }

    /** Only pictures in the size of the game: a pack with finer ones was chosen by the player on purpose. */
    private static boolean paint(String n, NativeImage p) {
        int w = p.getWidth(), h = p.getHeight();
        switch (n) {
            case "hud/hotbar" -> { if (w != 182 || h != 22) return false; tray(p, 0, 9); }
            case "hud/hotbar_offhand_left" -> { if (w != 29 || h != 24) return false; clear(p); small(p, 0); }
            case "hud/hotbar_offhand_right" -> { if (w != 29 || h != 24) return false; clear(p); small(p, 7); }
            case "hud/hotbar_selection" -> {
                if (w != 24 || h != 23) return false;
                clear(p);
                frame(p, 0, 0, 24, 24, EDGE); frame(p, 1, 1, 23, 23, GOLD_LIGHT); frame(p, 2, 2, 22, 22, GOLD); frame(p, 3, 3, 21, 21, 0xa85a0c);
                fill(p, 2, 21, 22, 22, 0xa85a0c); fill(p, 1, 22, 23, 23, EDGE);
                for (int[] c : new int[][] {{0, 0}, {23, 0}, {0, 22}, {23, 22}}) p.setPixelRGBA(c[0], c[1], 0);
            }
            case "hud/experience_bar_background" -> { if (w != 182 || h != 5) return false; groove(p); }
            case "hud/experience_bar_progress" -> { if (w != 182 || h != 5) return false; groove(p); fill(p, 1, 1, 181, 2, 0xb6ee86); fill(p, 1, 2, 181, 3, 0x7fc957); fill(p, 1, 3, 181, 4, 0x418a38); marks(p, 0x2f6a29); }
            case "widget/button" -> { if (w != 200 || h != 20) return false; key(p, FACE, LIGHT, SIDE, EDGE); }
            case "widget/button_highlighted" -> { if (w != 200 || h != 20) return false; key(p, 0xa66a34, 0xe0ac6a, SIDE, 0xfff6d8); }
            case "widget/button_disabled" -> { if (w != 200 || h != 20) return false; key(p, 0x5c5148, 0x6e6359, 0x4a4139, 0x211510); }
            case "widget/slider" -> { if (w != 200 || h != 20) return false; trough(p, EDGE); }
            case "widget/slider_highlighted" -> { if (w != 200 || h != 20) return false; trough(p, 0xfff6d8); }
            case "widget/slider_handle" -> { if (w != 8 || h != 20) return false; knob(p, GOLD, GOLD_LIGHT, EDGE); }
            case "widget/slider_handle_highlighted" -> { if (w != 8 || h != 20) return false; knob(p, 0xf9c94c, 0xfff0b0, 0xfff6d8); }
            case "widget/text_field" -> { if (w != 200 || h != 20) return false; fill(p, 0, 0, w, h, LIGHT); fill(p, 1, 1, w - 1, h - 1, BOARD); }
            case "widget/text_field_highlighted" -> { if (w != 200 || h != 20) return false; fill(p, 0, 0, w, h, 0xffd84a); fill(p, 1, 1, w - 1, h - 1, BOARD); }
            case "container/inventory/effect_background_large", "container/inventory/effect_background_small" -> { fill(p, 0, 0, w, h, EDGE); fill(p, 1, 1, w - 1, h - 1, FACE); fill(p, 1, 1, w - 1, 2, LIGHT); fill(p, 1, h - 2, w - 1, h - 1, SIDE); fill(p, 3, 3, w - 3, h - 3, EDGE); fill(p, 4, 4, w - 4, h - 4, BOARD); }
            default -> { return false; }
        }
        return true;
    }

    private static void frame(NativeImage p, int x1, int y1, int x2, int y2, int rgb) { fill(p, x1, y1, x2, y1 + 1, rgb); fill(p, x1, y2 - 1, x2, y2, rgb); fill(p, x1, y1, x1 + 1, y2, rgb); fill(p, x2 - 1, y1, x2, y2, rgb); }

    /** A plank with holes for the things. A little see-through inside, so the world is not cut off. */
    private static void tray(NativeImage p, int left, int slots) {
        int w = slots * 20 + 2;
        fill(p, left, 0, left + w, 22, EDGE);
        fill(p, left + 1, 1, left + w - 1, 21, FACE);
        fill(p, left + 1, 1, left + w - 1, 2, LIGHT);
        fill(p, left + 1, 20, left + w - 1, 21, SIDE);
        for (int y = 2; y < 20; y++) for (int x = left + 1; x < left + w - 1; x++) set(p, x, y, 255, plank(x, y));
        for (int s = 0; s < slots; s++) {
            int x0 = left + 2 + s * 20;
            for (int y = 2; y < 20; y++) for (int x = x0; x < x0 + 18; x++) {
                boolean rim = y == 2 || x == x0, low = y == 19 || x == x0 + 17;
                set(p, x, y, rim || low ? 255 : 205, rim ? 0x2f1a0f : low ? 0xa8713a : DEEP);
            }
        }
    }
    private static int plank(int x, int y) { int r = ((x / 3) * 57 + y * 911) * 0x9E3779B1; r ^= r >>> 14; return (r & 7) == 0 ? 0x9a6230 : (r & 7) == 1 ? 0x7a4a22 : FACE; }

    /** The single place for the other hand. The game draws the thing 3 pixels in and down. */
    private static void small(NativeImage p, int left) {
        NativeImage one = new NativeImage(22, 22, true);
        tray(one, 0, 1);
        for (int y = 0; y < 22; y++) for (int x = 0; x < 22; x++) p.setPixelRGBA(left + x, y + 1, one.getPixelRGBA(x, y));
        one.close();
    }

    private static void groove(NativeImage p) { fill(p, 0, 0, 182, 5, EDGE); fill(p, 1, 1, 181, 4, DEEP); fill(p, 1, 1, 181, 2, 0x1b0d0a); marks(p, 0x24130b); }
    private static void marks(NativeImage p, int rgb) { for (int x = 18; x < 181; x += 18) fill(p, x, 1, x + 1, 4, rgb); }

    /** A key like in the menu, as deep as 20 pixels allow. Its middle is repeated by the game when the button is wider, so it has no pattern. */
    private static void key(NativeImage p, int face, int light, int side, int edge) {
        fill(p, 0, 0, 200, 20, edge);
        fill(p, 1, 1, 199, 19, face);
        fill(p, 1, 1, 199, 2, light);
        fill(p, 1, 2, 2, 17, Ui.mix(face, light, .5));
        fill(p, 198, 2, 199, 17, Ui.mix(face, side, .5));
        fill(p, 1, 17, 199, 19, side);
    }
    private static void trough(NativeImage p, int edge) { fill(p, 0, 0, 200, 20, edge); fill(p, 1, 1, 199, 19, DEEP); fill(p, 1, 1, 199, 3, 0x1b0d0a); fill(p, 1, 18, 199, 19, 0x6a4527); }
    private static void knob(NativeImage p, int face, int light, int edge) { fill(p, 0, 0, 8, 20, edge); fill(p, 1, 1, 7, 19, face); fill(p, 1, 1, 7, 2, light); fill(p, 1, 17, 7, 19, 0xa85a0c); }

    /** The box beside the mouse: a small blackboard in a wooden frame. Things whose mod has colours of its own keep them. */
    static void tooltip(RenderTooltipEvent.Color e) {
        if (!Settings.inventory || e.getBackgroundStart() != e.getOriginalBackgroundStart() || e.getBorderStart() != e.getOriginalBorderStart()) return;
        e.setBackgroundStart(0xf5172c26);
        e.setBackgroundEnd(0xf5101f1b);
        e.setBorderStart(0xffc18848);
        e.setBorderEnd(0xff7a4a22);
    }
}
