package dev.skm4.menu.stage;

import static dev.skm4.menu.stage.Calc.*;

/**
 * The parts of the pause menu that know nothing of the game: where the wardrobe key, the figure and the small keys are, the shade behind them,
 * the light round the figure and the name board. Places are on the grid of Ui. The bench draws the pause menu with the same code.
 */
public final class PauseLook {
    public static final int X = 24, WIDE = 222, GAP = 6, RIGHT = 472, FIGURE = 372;
    public static final int KEY_W = 172, KEY_H = 34;
    public static final String[] WORDS = {"SKIN", "CAPE", "ENTRANCE"};

    private PauseLook() {}

    /**
     * The small keys: from the corner to the left, and up when a line is full. Each place is x, y, w, h, in the order of the widths.
     * low: where the lowest line has to stop on the left (the little pictures of other mods); high: the same for the lines above, which end beside the line of the hint.
     */
    public static double[][] small(double[] widths, double low, double high) {
        double[][] o = new double[widths.length][];
        double x = RIGHT, y = 251;
        for (int i = widths.length - 1; i >= 0; i--) {
            double w = widths[i];
            if (x - w < (y == 251 ? low : high) && x < RIGHT) { x = RIGHT; y -= 18; }
            o[i] = new double[] {x - w, y, w, 15};
            x -= w + GAP;
        }
        return o;
    }

    /** Where the line of the hint ends. */
    public static double hintEnd(Ui ui, String hint) { return X + (Letters.width(hint) + 10) * ui.px / ui.scale; }

    /** The wardrobe key: x, y, w, h. It moves up if the small keys need a third line. */
    public static double[] key(double[][] small) {
        double top = 251;
        for (double[] b : small) top = Math.min(top, b[1]);
        return new double[] {FIGURE - KEY_W / 2., Math.min(190, top - KEY_H - 9), KEY_W, KEY_H};
    }

    /** Where the figure stands: above its name board, and that above the wardrobe key. */
    public static double feet(Ui ui, double[] key) { return (key == null ? 190 : key[1]) - 8 - 30. * ui.px / ui.scale + 3; }

    /** Grid units for one block of the figure: smaller if there is not much room above the feet. */
    public static double size(double feet) { return Math.min(74, (feet - 8) / 1.95); }

    /** The room the figure and its name board take, for the mouse: x1, y1, x2, y2. */
    public static double[] hit(Ui ui, double feet) {
        double s = size(feet);
        return new double[] {FIGURE - .5 * s, feet - 1.82 * s, FIGURE + .5 * s, feet - 3 + 30. * ui.px / ui.scale};
    }

    /** The shade on the left, at the foot, and the logo. */
    public static void ground(Ui ui, double a, double slide) {
        ui.rect(0, 0, ui.width, ui.height, Ui.see(0x1a0c06, .16 * a));
        double edge = ui.x(330);
        ui.across(0, 0, edge * .45, ui.height, Ui.see(0x1a0c06, .74 * a), Ui.see(0x1a0c06, .62 * a));
        ui.across(edge * .45, 0, edge, ui.height, Ui.see(0x1a0c06, .62 * a), Ui.see(0x1a0c06, 0));
        ui.shade(0, ui.height * .72, ui.width, ui.height, Ui.see(0x1a0c06, 0), Ui.see(0x1a0c06, .5 * a));
        ui.logo(27 - 14 * slide, 20, 216, a);
    }

    /** Drawn before the figure: its shadow, and with the mouse on it a soft light behind it and on the ground. lit: 0..1, air: 1 on the ground, less in a hop. */
    public static void under(Ui ui, double feet, double lit, double air, double a) {
        double x = ui.x(FIGURE), y = ui.y(feet), s = size(feet) * ui.scale;
        if (lit > .01) {
            for (int i = 0; i < 7; i++) oval(ui, x, y - .9 * s, s * (.95 - i * .11), s * (1.12 - i * .12), Ui.see(0xffd0e6, .11 * lit * a));
            for (int i = 0; i < 4; i++) oval(ui, x, y, s * (.72 - i * .12), s * (.15 - i * .026), Ui.see(0xffe6a0, .28 * lit * a));
        }
        for (int i = 0; i < 4; i++) { double r = (30 - i * 6) * s / 74 * air, v = (7 - i * 1.5) * s / 74; ui.rect(x - r, y - v, x + r, y + v * .6, Ui.see(0x0a0503, .17 * a)); }
    }

    /** A round patch of whole pixels. */
    private static void oval(Ui ui, double x, double y, double rx, double ry, int argb) {
        int e = ui.px;
        for (double j = -ry; j < ry; j += e) {
            double v = (j + e / 2.) / ry, half = rx * Math.sqrt(Math.max(0, 1 - v * v));
            half = Math.round(half / e) * e;
            ui.rect(x - half, y + j, x + half, y + j + e, argb);
        }
    }

    /** Name and what is going on, on a small board under the feet. */
    public static void plate(Ui ui, String name, String more, double feet, double a) {
        int k = ui.px;
        double w = Math.max(Letters.width(name), Letters.width(more)) * k + 22 * k, x = ui.x(FIGURE), top = ui.y(feet - 3), high = 30 * k;
        ui.sign(Math.round(x - w / 2), Math.round(top), Math.round(x + w / 2), Math.round(top + high), a);
        ui.alpha(a);
        ui.shadowed(name, Math.round(x - Letters.width(name) * k / 2.), Math.round(top + 7 * k), k, 0xffffd84a, 0xff0a1512);
        ui.shadowed(more, Math.round(x - Letters.width(more) * k / 2.), Math.round(top + 17 * k), k, 0xfffff3d0, 0xff0a1512);
        ui.alpha(1);
    }

    /**
     * The wardrobe key. b: its place in screen pixels. open: seconds since the menu was opened. calls: something new is waiting in there.
     * calm: the player has asked for no flashes, so nothing runs or moves by itself.
     */
    public static void wardrobe(Ui ui, Ui.Key k, double[] b, double open, boolean calls, boolean calm) {
        double shine = -1, strength = 0, bob = 0;
        if (!calm && calls) {
            // a slow band of light every few seconds
            shine = mod(open - .7, 4.5) / 1.3;
            if (open < .7) shine = -1;
            strength = .2;
            bob = mod(open, 4.5) > .9 && mod(open, 4.5) < 1.3 ? -1 : 0;
        } else if (!calm) {
            shine = (open - .5) / 1.4;
            strength = .09;
        }
        ui.wide(k, "WARDROBE", "skin", WORDS, Ui.HIBISCUS, b[0], b[1], b[2], b[3], shine, strength, calls ? "NEW" : null, bob);
    }
}
