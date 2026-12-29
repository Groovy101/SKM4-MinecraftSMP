package dev.skm4.menu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import dev.skm4.menu.stage.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.ModListScreen;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

import static dev.skm4.menu.stage.Calc.*;

/**
 * The menu behind Escape, in the look of the main menu: keys on the left, on the right the player's own figure in front of the world.
 * The buttons stay the ones of the game and of other mods. Each gets a key of the school in front of it that presses it.
 */
public final class Pause {
    /** How a button of the game is shown. row 1 to 4: the column on the left, 5: the wardrobe under the figure, 0: the small ones in the corner. wide: its share of the row. */
    private record Item(String label, String icon, Ui.Paint paint, int row, int wide, String hint) {}
    private record Pair(KeyButton key, Button real, Item item) {}

    private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
    static {
        ITEMS.put("menu.returnToGame", new Item("BACK TO GAME", "play", Ui.GOLD, 1, 1, "ESC DOES THE SAME"));
        ITEMS.put("gui.advancements", new Item("ADVANCEMENTS", "credits", Ui.BLUE, 2, 1, "WHAT YOU HAVE DONE, AND WHAT IS NEXT"));
        ITEMS.put("gui.stats", new Item("STATISTICS", "stats", Ui.GREEN, 2, 1, "BLOCKS, MILES, MOBS: YOUR NUMBERS"));
        ITEMS.put("menu.options", new Item("OPTIONS", "options", Ui.CREAM, 3, 76, "SOUND, VIDEO, CONTROLS"));
        ITEMS.put("screen.skm4core.keys.open", new Item("KEYS", "keys", Ui.CREAM, 3, 66, "WHICH KEY DOES WHAT"));
        ITEMS.put("fml.menu.mods", new Item("MODS", "mods", Ui.CREAM, 3, 66, "WHAT IS IN THIS PACK"));
        ITEMS.put("menu.disconnect", new Item("LEAVE SERVER", "quit", Ui.RED, 4, 1, "BACK TO THE MAIN MENU"));
        ITEMS.put("menu.returnToMenu", new Item("SAVE AND LEAVE", "quit", Ui.RED, 4, 1, "SAVES THE WORLD, THEN THE MAIN MENU"));
        ITEMS.put("screen.skm4core.skin.open", new Item("WARDROBE", "skin", Ui.HIBISCUS, 5, 1, "CHANGE YOUR SKIN, YOUR CAPE AND HOW YOU ENTER"));
        ITEMS.put("menu.shareToLan", new Item("OPEN TO LAN", null, Ui.CREAM, 0, 1, "LET OTHERS IN THIS HOUSE JOIN"));
        ITEMS.put("menu.playerReporting", new Item("PLAYERS", null, Ui.CREAM, 0, 1, "WHO IS HERE, MUTE OR REPORT SOMEBODY"));
        ITEMS.put("menu.server_links", new Item("LINKS", null, Ui.CREAM, 0, 1, "PAGES OF THIS SERVER"));
        ITEMS.put("menu.feedback", new Item("FEEDBACK", null, Ui.CREAM, 0, 1, "GOES TO MOJANG, NOT TO SKM4"));
        ITEMS.put("menu.sendFeedback", new Item("FEEDBACK", null, Ui.CREAM, 0, 1, "GOES TO MOJANG, NOT TO SKM4"));
        ITEMS.put("menu.reportBugs", new Item("REPORT BUGS", null, Ui.CREAM, 0, 1, "GOES TO MOJANG, NOT TO SKM4"));
        ITEMS.put("screen.skm4core.minimap.school", new Item("MAP: SCHOOL", null, Ui.CREAM, 0, 1, "THE FRAME AROUND THE SMALL MAP"));
        ITEMS.put("screen.skm4core.minimap.plain", new Item("MAP: PLAIN", null, Ui.CREAM, 0, 1, "THE FRAME AROUND THE SMALL MAP"));
    }

    /** Top and height of the four rows on the grid. */
    private static final int[][] ROWS = {{110, 34}, {152, 20}, {180, 20}, {208, 20}};

    private static final List<Pair> pairs = new ArrayList<>();
    private static Screen on;
    private static double shown, hop, hopSpeed, turn, nod;
    private static boolean ready;
    private static long last;
    /** Seconds since the menu was opened, 0..1 how much the mouse is on the figure, where the figure stands. */
    private static double open, lit, feet = 150;
    private static boolean onFigure;
    private static long hand;
    private static boolean handShown;

    private Pause() {}

    /** For SKM4 Core, by reflection: there is something new in the wardrobe, a new entrance for example. Opening the wardrobe clears it. */
    public static void fresh(boolean on) { Settings.fresh(on); }

    /* ---------- which screens ---------- */

    static boolean is(Screen s) { return s != null && Settings.pause && s.getClass() == PauseScreen.class && ((PauseScreen) s).showsPauseMenu() && Minecraft.getInstance().level != null; }

    /** Pages one gets to from the pause menu. In a world everything else keeps its own look: chests, books, chat, screens of mods. */
    static boolean page(Screen s) {
        if (!Settings.pause || s == null || Minecraft.getInstance().level == null) return false;
        String n = s.getClass().getName();
        return n.startsWith("net.minecraft.client.gui.screens.options.") || n.startsWith("net.minecraft.client.gui.screens.packs.") || n.startsWith("net.minecraft.client.gui.screens.PauseScreen$")
                || s.getClass() == ModListScreen.class || s.getClass() == StatsScreen.class || s.getClass() == ShareToLanScreen.class || s.getClass() == ConfirmLinkScreen.class || s.getClass() == net.minecraft.client.gui.screens.multiplayer.ServerLinksScreen.class;
    }

    /** Hearts, hotbar, map and the own hand are not needed behind the menu and only make it hard to read. */
    static boolean hidesHud() { Screen s = Minecraft.getInstance().screen; return Menu.styled() && (is(s) || page(s)); }

    /* ---------- buttons ---------- */

    static void init(ScreenEvent.Init.Post e) {
        Screen s = e.getScreen();
        pairs.clear();
        for (GuiEventListener l : new ArrayList<>(e.getListenersList())) {
            if (l instanceof StringWidget t) t.visible = false;
            if (!(l instanceof Button b) || b.getClass() != Button.class || b.getMessage().getString().isBlank()) continue;
            Item i = item(b);
            KeyButton k = new KeyButton(i.row == 1 ? "resume" : i.row == 5 ? "wardrobe" : "pause", i.label, i.icon, i.paint, i.row == 1 ? 2 : 1, () -> press(b));
            if (i.hint == null) k.setTooltip(b.getTooltip());
            pairs.add(new Pair(k, b, i));
            e.removeListener(b);
        }
        // in the order in which one reads them, for the Tab key
        pairs.sort(Comparator.comparingInt(p -> p.item.row == 0 ? 9 : p.item.row));
        for (Pair p : pairs) e.addListener(p.key);
        for (GuiEventListener l : new ArrayList<>(e.getListenersList())) if (l instanceof AbstractWidget w && !(l instanceof KeyButton) && !(l instanceof StringWidget)) { e.removeListener(w); e.addListener(w); }
        s.clearFocus();
        if (on != s) { on = s; shown = 0; hop = -.35; hopSpeed = 0; open = lit = 0; }
        onFigure = false;
        boolean back = shown > 0;
        for (Pair p : pairs) Menu.keyOf(p.key).age = back ? 9 : -.02 - .035 * (p.item.row == 0 ? 4 : p.item.row - 1);
    }

    private static void press(Button b) {
        // the player may have been sent out of the world, or have died, while the key went down
        if (is(Minecraft.getInstance().screen) && b.active) {
            if (Menu.key(b).equals("screen.skm4core.skin.open")) Settings.wardrobeOpened();
            b.onPress();
        }
    }

    private static Item item(Button b) {
        String key = Menu.key(b);
        // the game has one word for it in many places, here it can only be this one
        if (key.equals("menu.disconnect") || key.equals("disconnect.disconnect") || b.getMessage().equals(net.minecraft.network.chat.CommonComponents.GUI_DISCONNECT)) key = "menu.disconnect";
        Item i = ITEMS.get(key);
        return i != null ? i : new Item(b.getMessage().getString().toUpperCase(Locale.ROOT).replace("…", ""), null, Ui.CREAM, 0, 1, null);
    }

    /** True for the buttons that are drawn as keys. Pictures of other mods draw themselves. */
    static boolean ours(AbstractWidget b) { return b instanceof KeyButton; }

    static void place(Screen s) {
        Ui ui = Menu.ui;
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        for (Pair p : pairs) {
            Item now = item(p.real);   // a switch changes its writing
            p.key.name(now.label);
            p.key.active = p.real.active;
        }
        for (int row = 1; row <= ROWS.length; row++) {
            double all = 0, n = 0, x = PauseLook.X;
            for (Pair p : pairs) if (p.item.row == row) { all += p.item.wide; n++; }
            for (Pair p : pairs) if (p.item.row == row) {
                double w = (PauseLook.WIDE - PauseLook.GAP * (n - 1)) * p.item.wide / all;
                Menu.set(p.key, gui, x, ROWS[row - 1][0], w, ROWS[row - 1][1]);
                x += w + PauseLook.GAP;
            }
        }
        List<Pair> corner = pairs.stream().filter(p -> p.item.row == 0).toList();
        double hintEnd = 0, pictures = PauseLook.X - 1;
        for (Pair p : pairs) if (item(p.real).hint != null) hintEnd = Math.max(hintEnd, PauseLook.hintEnd(ui, item(p.real).hint));
        for (GuiEventListener l : s.children()) if (l instanceof AbstractWidget w && !(l instanceof KeyButton) && !(l instanceof StringWidget) && w.visible) pictures += (w.getWidth() + 3) * gui / ui.scale;
        double[][] spots = PauseLook.small(corner.stream().mapToDouble(p -> Math.min(120, Letters.width(p.key.label) + 13)).toArray(), pictures + PauseLook.GAP, Math.max(PauseLook.X + PauseLook.WIDE + 14, hintEnd + PauseLook.GAP));
        for (int i = 0; i < spots.length; i++) Menu.set(corner.get(i).key, gui, spots[i][0], spots[i][1], spots[i][2], spots[i][3]);
        double[] key = PauseLook.key(spots);
        feet = PauseLook.feet(ui, wardrobe() == null ? null : key);
        for (Pair p : pairs) if (p.item.row == 5) Menu.set(p.key, gui, key[0], key[1], key[2], key[3]);
        // little pictures of other mods, in their own size, in the other corner. The one of Quark goes last: it has a speech bubble to its right.
        double px = ui.x(PauseLook.X - 1) / gui, py = ui.y(268) / gui;
        List<AbstractWidget> small = new ArrayList<>();
        for (GuiEventListener l : s.children()) if (l instanceof AbstractWidget w && !(l instanceof KeyButton) && !(l instanceof StringWidget) && w.visible) small.add(w);
        small.sort(Comparator.comparing(w -> w.getClass().getName().contains("quark")));
        for (AbstractWidget w : small) {
            w.setPosition((int) Math.round(px), (int) Math.round(py - w.getHeight()));
            px += w.getWidth() + 3;
        }
    }

    /* ---------- the figure is a way into the wardrobe ---------- */

    private static Pair wardrobe() {
        for (Pair p : pairs) if (p.item.row == 5) return p;
        return null;
    }

    /** True for the wardrobe key while the mouse is on the figure: the key lights up with it. */
    static boolean lights(AbstractWidget w) { Pair p = wardrobe(); return onFigure && p != null && p.key == w; }

    /** mx, my: the mouse in pixels of the window. Only if there is a wardrobe, and never where a key lies. */
    private static boolean figureAt(double mx, double my) {
        Pair w = wardrobe();
        if (w == null || !w.real.active || shown < 1) return false;
        Ui ui = Menu.ui;
        double[] b = PauseLook.hit(ui, feet);
        if (mx < ui.x(b[0]) || mx >= ui.x(b[2]) || my < ui.y(b[1]) || my >= ui.y(b[3])) return false;
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        for (GuiEventListener l : Minecraft.getInstance().screen.children()) if (l instanceof AbstractWidget q && q.visible && mx >= q.getX() * gui && my >= q.getY() * gui && mx < q.getRight() * gui && my < q.getBottom() * gui) return false;
        return true;
    }

    /** A click of the left button on the figure presses the wardrobe key. */
    static void click(ScreenEvent.MouseButtonPressed.Pre e) {
        if (e.getButton() != 0 || !Menu.styled() || !is(e.getScreen()) || on != e.getScreen()) return;
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        if (!figureAt(e.getMouseX() * gui, e.getMouseY() * gui)) return;
        e.setCanceled(true);
        Sounds.down();
        wardrobe().key.onPress();
    }

    /** The pointing hand over the figure and its key. */
    static void hand(boolean on) {
        if (on == handShown) return;
        handShown = on;
        if (on && hand == 0) hand = org.lwjgl.glfw.GLFW.glfwCreateStandardCursor(org.lwjgl.glfw.GLFW.GLFW_HAND_CURSOR);
        org.lwjgl.glfw.GLFW.glfwSetCursor(Minecraft.getInstance().getWindow().getWindow(), on ? hand : 0);
    }

    /* ---------- pictures ---------- */

    static double step() {
        long t = System.nanoTime();
        double dt = last == 0 ? 0 : Math.min(.05, (t - last) / 1e9);
        last = t;
        return dt;
    }

    /** Behind the buttons: a shade on the left, the logo, the figure. */
    static void background(Screen s, GuiGraphics g, double dt) {
        Ui ui = Menu.ui;
        shown = Math.min(1, shown + dt / .28);
        place(s);
        open += dt;
        double a = ss(0, 1, shown), slide = Math.pow(1 - shown, 3);
        PauseLook.ground(ui, a, slide);
        ui.end();
        BufferUploader.invalidate();
        figure(g, dt, a);
        ui.begin(ui.width, ui.height, Util.getMillis() / 1000.);
        plate(a);
    }

    /** The player as they are now, with what they wear and hold. The head follows the mouse. */
    private static void figure(GuiGraphics g, double dt, double a) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || a <= 0) return;
        Ui ui = Menu.ui;
        boolean glad = false;
        for (Pair q : pairs) if (q.item.row == 1) { Ui.Key k = Menu.keyOf(q.key); glad = k.over || k.focus; }
        // one hop when the way back into the game is in sight
        if (glad && !ready && Math.abs(hop) < .02) hopSpeed = 1.7;
        ready = glad;
        for (int i = 0; i < 4; i++) {
            double h = dt / 4;
            hopSpeed += (hop > 0 ? -9.5 : -hop * 260 - hopSpeed * 22) * h;
            hop += hopSpeed * h;
            if (hop < 0 && hopSpeed < -.6 && shown >= 1) { hopSpeed *= -.12; hop = 0; }
        }
        double gui = mc.getWindow().getGuiScale(), x = ui.x(PauseLook.FIGURE), ground = ui.y(feet), size = PauseLook.size(feet) * ui.scale;
        double mx = mc.mouseHandler.xpos() * ui.width / Math.max(1, mc.getWindow().getScreenWidth()), my = mc.mouseHandler.ypos() * ui.height / Math.max(1, mc.getWindow().getScreenHeight());
        boolean was = onFigure;
        onFigure = !mc.getLastInputType().isKeyboard() && figureAt(mx, my);
        if (onFigure && !was && Math.abs(hop) < .02) hopSpeed = .9;
        lit = follow(lit, onFigure ? 1 : 0, 10, dt);
        turn = follow(turn, clamp((x - mx) / ui.width * 1.6, -1, 1), 12, dt);
        nod = follow(nod, clamp((ground - 1.6 * size - my) / ui.height * 1.5, -1, 1), 12, dt);
        // shadow on the ground under the feet, smaller in the air
        ui.begin(ui.width, ui.height, 0);
        PauseLook.under(ui, feet, lit, 1 - .4 * clamp(hop * 2), a);
        ui.end();
        BufferUploader.invalidate();

        float body = p.yBodyRot, bodyO = p.yBodyRotO, yaw = p.getYRot(), pitch = p.getXRot(), head = p.yHeadRot, headO = p.yHeadRotO;
        float base = 180 + 14 - (float) lit * 30;   // turned a little towards the buttons, and with the mouse on it to the one who looks
        p.yBodyRot = p.yBodyRotO = base + (float) turn * 12;
        p.setYRot(base + (float) turn * 42);
        p.setXRot((float) -nod * 26);
        p.yHeadRot = p.yHeadRotO = p.getYRot();
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI), tilt = new Quaternionf().rotateX((float) Math.toRadians(-4));
        pose.mul(tilt);
        float s = (float) (size / gui / p.getScale());
        try {
            InventoryScreen.renderEntityInInventory(g, (float) (x / gui), (float) ((ground - hop * size) / gui), s, new Vector3f(), pose, tilt, p);
        } finally {
            p.yBodyRot = body; p.yBodyRotO = bodyO; p.setYRot(yaw); p.setXRot(pitch); p.yHeadRot = head; p.yHeadRotO = headO;
        }
        g.flush();
        // the figure has depth, and nothing may disappear behind it
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
    }

    /** Name and what is going on, on a small board under the feet. */
    private static void plate(double a) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Ui ui = Menu.ui;
        String name = mc.player.getGameProfile().getName().toUpperCase(Locale.ROOT), more;
        var server = mc.getSingleplayerServer();
        int here = mc.getConnection() == null ? 1 : mc.getConnection().getOnlinePlayers().size();
        String people = here == 1 ? "ONLY YOU ONLINE" : here + " PLAYERS ONLINE";
        if (server != null) more = server.isPublished() ? people : "THE WORLD WAITS FOR YOU";
        else {
            PlayerInfo i = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
            more = people + (i == null || i.getLatency() <= 0 ? "" : "  " + i.getLatency() + " MS");
        }
        PauseLook.plate(ui, name, more, feet, a);
    }

    /** After the buttons: the line that says what the one under the mouse does. */
    static void hint(double dt) {
        String now = "";
        for (Pair p : pairs) { Ui.Key k = Menu.keyOf(p.key); if (k.enabled && (k.over || k.focus) && item(p.real).hint != null) now = item(p.real).hint; }
        Menu.front.hint(now, 233, 1, dt);
        Pair w = wardrobe();
        Ui.Key k = w == null ? null : Menu.keyOf(w.key);
        hand(onFigure || k != null && k.over);
        for (Pair p : new ArrayList<>(pairs)) p.key.run();
    }

    /** The wardrobe key is its own picture. */
    static void draw(Ui.Key k, double[] box) {
        PauseLook.wardrobe(Menu.ui, k, box, open, Settings.calls(), Minecraft.getInstance().options.hideLightningFlash().get());
    }

    /** The ground of the pages behind the pause menu: the same shade over everything, with the world blurred by the game. */
    static void pageGround(double a) {
        Ui ui = Menu.ui;
        ui.rect(0, 0, ui.width, ui.height, Ui.see(0x1a0c06, .5 + .08 * a));
    }
}
