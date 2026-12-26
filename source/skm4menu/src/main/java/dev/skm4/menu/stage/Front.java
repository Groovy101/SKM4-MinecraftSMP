package dev.skm4.menu.stage;

import java.util.List;

import static dev.skm4.menu.stage.Calc.*;

/** What is written over the school: loading screen, main menu, messages. Knows nothing of the game, only of places and texts. */
public final class Front {
    public record Item(String id, String label, String icon, Ui.Paint paint, int x, int y, int w, int h, int letter, String hint) {}

    /** The main menu, most important first. */
    public static final List<Item> MENU = List.of(
            new Item("join", "JOIN SKM4", "join", Ui.GOLD, 24, 110, 222, 37, 2, "PLAY ON THE SKM4 SERVER"),
            new Item("single", "SINGLEPLAYER", "single", Ui.RED, 24, 156, 108, 21, 1, "YOUR OWN WORLDS ON THIS COMPUTER"),
            new Item("multi", "MULTIPLAYER", "multi", Ui.BLUE, 138, 156, 108, 21, 1, "ALL SERVERS"),
            new Item("mods", "MODS", "mods", Ui.GREEN, 24, 185, 62, 21, 1, "WHAT IS IN THIS PACK"),
            new Item("options", "OPTIONS", "options", Ui.CREAM, 92, 185, 78, 21, 1, "SOUND, VIDEO, CONTROLS"),
            new Item("quit", "QUIT", "quit", Ui.CREAM, 176, 185, 70, 21, 1, "CLOSE THE GAME"),
            new Item("credits", "CREDITS", null, Ui.CREAM, 418, 249, 54, 14, 1, "WHO MADE THIS"));

    private static final double BAR_X = 129, BAR_Y = 243, BAR_W = 222, BAR_H = 14;

    private final Ui ui;
    private String hint = "";
    private double hinted;
    /** 0 while the game loads, 1 when the menu is there. */
    public double opened = 1;
    /** Real places of the buttons on the screen, if they differ from the grid by rounding. */
    public double[][] boxes;
    /** False: this button does not exist here. */
    public boolean[] there;

    public Front(Ui ui) { this.ui = ui; }

    /** Loading screen, and the change into the menu while opened goes from 0 to 1: the logo moves aside and the bar becomes the Join button. */
    public void loading(double done, boolean busy, String what) {
        double k = ss(0, .75, opened);
        logo(k, 1);
        if (k >= 1) return;
        Item j = MENU.get(0);
        double x = lerp(BAR_X, j.x, k), y = lerp(BAR_Y, j.y, k), h = lerp(BAR_H, j.h, k);
        ui.bar(done, busy, k > .02 ? "" : what, ui.x(x), ui.y(y), BAR_W * ui.scale, h * ui.scale, 1 - ss(.55, .75, opened));
    }

    /** For the animation of the very first window: everything but the bar, which that window draws itself. */
    public void first(String what) { logo(0, 1); ui.outlined(what, ui.x(240) - Letters.width(what) * ui.px / 2., ui.y(BAR_Y) - 14 * ui.px, ui.px, 0xfffff6dc); }

    private void logo(double k, double a) { ui.logo(lerp(20, 27, k), lerp(12, 20, k), lerp(196, 216, k), a); }

    /** Which places of the menu are on the screen, in screen pixels: x, y, w, h. */
    public double[] box(Item i) { return new double[] {ui.x(i.x), ui.y(i.y), i.w * ui.scale, i.h * ui.scale}; }

    public void menu(Ui.Key[] keys, double shown, double dt, String version) {
        if (shown <= 0) return;
        ui.alpha(shown);
        if (opened >= 1) logo(1, shown);
        String now = "";
        for (int i = 0; i < MENU.size(); i++) {
            Ui.Key k = keys[i];
            k.update(dt);
            if (k.enabled && (k.over || k.focus) && (there == null || there[i])) now = MENU.get(i).hint;
        }
        // the one with the keyboard frame comes last, so that no neighbour covers the frame
        for (int turn = 0; turn < 2; turn++) for (int i = 0; i < MENU.size(); i++) {
            if (keys[i].focus != (turn == 1) || there != null && !there[i]) continue;
            Item m = MENU.get(i);
            double[] b = boxes != null && boxes[i] != null ? boxes[i] : box(m);
            ui.button(keys[i], m.label, m.icon, m.paint, b[0] - (1 - shown) * 40 * ui.scale, b[1], b[2], b[3], letter(m, b));
        }
        hint(now, 215, shown, dt);
        ui.alpha(shown * clamp((opened - .8) * 5));
        int small = ui.px < 3 ? ui.px : ui.px - 1;
        ui.outlined(version, ui.x(8), ui.y(264) - 7 * small, small, 0xffe8dfc4);
        ui.alpha(1);
    }

    /** One line under the buttons: what the button under the mouse does. Empty: it goes away. */
    public void hint(String now, double gy, double shown, double dt) {
        if (!now.isEmpty()) hint = now;
        hinted = follow(hinted, now.isEmpty() ? 0 : 1, 26, dt);
        ui.alpha(shown * hinted);
        double hy = ui.y(gy) + (1 - hinted) * 3 * ui.px;
        ui.strip(ui.x(24), hy, ui.x(24) + (Letters.width(hint) + 10) * ui.px, hy + 13 * ui.px);
        ui.text(hint, Math.round(ui.x(24)) + 5 * ui.px, Math.round(hy) + 3 * ui.px, ui.px, 0xfffff3d0);
        ui.alpha(1);
    }

    private int letter(Item m, double[] b) { return letter(m.label, m.icon, m.letter, b); }

    /** Letter size for a button, so that the text fits. */
    public int letter(String label, String icon, int size, double[] b) {
        int want = Math.max(1, ui.px * size);
        double room = b[2] - 4 * ui.px - (icon == null ? 0 : 16. * want);
        int k = Ui.fit(label, room, want);
        while (k > 1 && 11 * k > b[3] - 4 * ui.px) k--;
        return k;
    }

    /** Message in front of the closed door. a: 0..1 how far it is up. The board is as high as its text; the buttons below it start at 196 on the grid. */
    public void notice(String head, List<String> lines, String said, double a) {
        if (a <= 0) return;
        double x1 = ui.x(24), x2 = ui.x(262), edge = 13 * ui.scale, room = x2 - x1 - 2 * edge, most = ui.y(180) - ui.y(24);
        int big = Ui.fit(head, room, ui.px * 2), k = ui.px, small = ui.px < 3 ? ui.px : (int) Math.round(ui.px * .7);
        for (String l : lines) k = Math.min(k, Ui.fit(l, room, ui.px));
        double tall = 2 * edge + 7 * big + 7 * ui.scale + lines.size() * (7 * k + 5 * ui.scale);
        List<String> words = List.of();
        if (said != null && !said.isBlank()) {
            // what the server says matters more when there is no text of our own for it
            if (lines.size() < 2) small = ui.px;
            words = Ui.lines(said, (int) (room / (6 * small)));
            while (small > 1 && tall + 9 * ui.scale + words.size() * 10. * small > most) { small--; words = Ui.lines(said, (int) (room / (6 * small))); }
            int fit = (int) ((most - tall - 9 * ui.scale) / (10 * small));
            if (words.size() > fit) words = words.subList(0, Math.max(0, fit));
            if (!words.isEmpty()) tall += 7 * ui.scale + words.size() * 10. * small;
        }
        tall = Math.max(tall, 84 * ui.scale);
        double y2 = ui.y(182) + (1 - a) * -190 * ui.scale, y1 = y2 - tall;
        ui.alpha(clamp(a * 2));
        for (double x : new double[] {x1 + ui.px, x2 - 3 * ui.px}) { ui.rect(x, -10, x + 2 * ui.px, y1, 0xff3a2a22); ui.rect(x, -10, x + ui.px, y1, 0xff6a5344); }
        ui.sign(x1, y1, x2, y2, 1);
        double x = x1 + edge, y = y1 + edge;
        ui.shadowed(head, x, y, big, 0xffffd84a, 0xff0a1512);
        y += 7 * big + 9 * ui.scale;
        for (String l : lines) { ui.shadowed(l, x, y, k, 0xffffffff, 0xff0a1512); y += 7 * k + 5 * ui.scale; }
        if (!words.isEmpty()) {
            y += 2 * ui.scale;
            if (lines.size() > 1) ui.rect(x, y, x + room, y + ui.px, 0x50ffffff);
            y += 5 * ui.scale;
            for (String l : words) { ui.shadowed(l, x, y, small, 0xffa9d5b9, 0xff0a1512); y += 10 * small; }
        }
        ui.alpha(1);
    }

    /** One or two lines at the bottom while a world opens. */
    public void waiting(String head, String more, double a) {
        if (a <= 0) return;
        ui.alpha(a);
        int k = ui.px * 2, dots = (int) (ui.time * 2.5) % 4;
        k = Ui.fit(head, 420 * ui.scale, k);
        double x = ui.x(24), y = ui.y(228);
        ui.outlined(head, x, y, k, 0xfffff6dc);
        for (int i = 0; i < 3; i++) ui.rect(x + (Letters.width(head) + 4 + i * 4) * k, y + (i < dots ? 4 : 5) * k, x + (Letters.width(head) + 6 + i * 4) * k, y + (i < dots ? 6 : 7) * k, i < dots ? 0xffffd84a : 0x90fff6dc);
        if (more != null && !more.isEmpty()) ui.outlined(more, x, y + 11 * k, ui.px, 0xffffe9a8);
        ui.alpha(1);
    }

    /** Dark ground behind a list, so that its small letters can be read. */
    public void pane(double gx, double gy, double gw, double gh, double a) {
        ui.alpha(a);
        int e = ui.px;
        double x1 = ui.x(gx), y1 = ui.y(gy), x2 = ui.x(gx + gw), y2 = ui.y(gy + gh);
        ui.rect(x1 - 2 * e, y1 - 2 * e, x2 + 2 * e, y2 + 2 * e, 0xff2a120c);
        ui.rect(x1 - e, y1 - e, x2 + e, y2 + e, 0xff8a5628);
        ui.rect(x1 - e, y1 - e, x2 + e, y1, 0xffc18848);
        ui.rect(x1, y1, x2, y2, 0xee14211d);
        ui.alpha(1);
    }

    /** The groove behind the search field of a board. */
    public void field(double gx, double gy, double gw, double gh, boolean active, double a) {
        ui.alpha(a);
        int e = ui.px;
        double x1 = ui.x(gx), y1 = ui.y(gy), x2 = ui.x(gx + gw), y2 = ui.y(gy + gh);
        ui.rect(x1 - 2 * e, y1 - 2 * e, x2 + 2 * e, y2 + 2 * e, 0xff2a120c);
        ui.rect(x1 - e, y1 - e, x2 + e, y2 + e, active ? 0xffffd84a : 0xff8a5628);
        ui.rect(x1, y1, x2, y2, 0xff14211d);
        ui.rect(x1, y1, x2, y1 + e, 0xff0a120f);
        ui.alpha(1);
    }

    /** Heading of a board. */
    public void heading(String s, double gx, double gy, double a) {
        ui.alpha(a);
        ui.outlined(s, ui.x(gx), ui.y(gy), ui.px * 2, 0xffffd84a);
        ui.alpha(1);
    }
}
