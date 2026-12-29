package dev.skm4.menu;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.BufferUploader;
import dev.skm4.menu.mixin.LevelLoadingAccessor;
import dev.skm4.menu.stage.*;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.ModListScreen;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Puts the school on the screens of the game: which place is shown, what is written over it, and which buttons work there. */
public final class Menu {
    private record Picture(ByteBuffer data, int w, int h) {}
    private record Look(String label, String icon, Ui.Paint paint, int letter) {}

    private static CompletableFuture<Picture[]> pictures;
    private static Stage stage;
    private static Show show;
    static Ui ui;
    static Front front;
    /** Something went wrong: the normal menu of the game is used until the next start. */
    private static boolean broken;

    private static Looks looks;
    private static CompletableFuture<Stage.Baked> baking;
    private static boolean baked;

    private static long last;
    private static double shown, opened, lift;
    private static Screen screen;
    private static final Map<AbstractWidget, Ui.Key> KEYS = new WeakHashMap<>();
    private static final KeyButton[] TITLE = new KeyButton[Front.MENU.size()];
    private static final Ui.Key[] TITLE_KEYS = new Ui.Key[Front.MENU.size()];
    private static KeyButton again, leave;
    private static boolean loaded;
    private static Overlay seen;
    private static Progress work;
    private static boolean started;
    private static double progress;

    private Menu() {}

    /* ---------- set up ---------- */

    /** At the very start, away from the main thread: unpack the pictures. */
    static void prepare() {
        if (!Settings.on) { broken = true; return; }
        Early.look();
        pictures = CompletableFuture.supplyAsync(() -> new Picture[] {picture("skins.png", 4), picture("title.png", 4), picture("yard.jpg", 3)});
    }

    private static Picture picture(String name, int channels) {
        try (InputStream in = Menu.class.getResourceAsStream("/assets/skm4menu/textures/" + name)) {
            if (in == null) throw new IOException("no picture " + name);
            byte[] b = in.readAllBytes();
            ByteBuffer raw = MemoryUtil.memAlloc(b.length).put(b).flip();
            int[] w = new int[1], h = new int[1];
            ByteBuffer px = STBImage.stbi_load_from_memory(raw, w, h, new int[1], channels);
            MemoryUtil.memFree(raw);
            if (px == null) throw new IOException(name + ": " + STBImage.stbi_failure_reason());
            return new Picture(px, w[0], h[0]);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean ready() {
        if (broken) return false;
        if (stage != null) return true;
        try {
            Picture[] p = pictures.join();
            Stage s = new Stage();
            s.init(p[0].data);
            Ui u = new Ui();
            u.init(p[1].data, p[1].w, p[1].h);
            s.plate(p[2].data, p[2].w, p[2].h);
            for (Picture q : p) STBImage.stbi_image_free(q.data);
            pictures = null;
            String card = String.valueOf(org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER));
            if (card.contains("Intel") && !card.contains("Arc")) { s.antialias = 2; s.sharpness = .8; }
            show = new Show();
            show.cut(Show.Place.LOADING);
            // the animation of the first window starts where the clock of the show is at 32 seconds, and lasts 16
            double at = Early.seconds();
            show.clock = 32 + (at < 0 ? 0 : at % 16);
            SKM4Menu.LOG.info("[SKM4 Menu] Taking over from the first window at {} s {}", at, at < 0 ? Early.why : "");
            ui = u;
            front = new Front(u);
            for (int i = 0; i < TITLE_KEYS.length; i++) TITLE_KEYS[i] = new Ui.Key();
            front.there = new boolean[TITLE.length];
            Arrays.fill(front.there, true);
            front.boxes = new double[TITLE.length][];
            front.opened = 0;
            stage = s;
            return true;
        } catch (Throwable e) {
            fail(e);
            return false;
        }
    }

    private static void fail(Throwable e) {
        broken = true;
        SKM4Menu.LOG.error("[SKM4 Menu] The school cannot be drawn here. The normal menu is used until the next start", e);
        Minecraft mc = Minecraft.getInstance();
        mc.tell(() -> {
            Screen s = mc.screen;
            if (s == null) return;
            if (s instanceof TitleScreen) s.init(mc, s.width, s.height);
            else if (mc.level == null && (s.getClass() == DisconnectedScreen.class || Boards.of(s) != null)) mc.setScreen(new TitleScreen());
            else if (mc.level != null && (Pause.is(s) || Pause.page(s))) s.init(mc, s.width, s.height);
            else if (joining(s)) for (GuiEventListener l : s.children()) if (l instanceof AbstractWidget w) w.visible = true;
        });
    }

    /* ---------- which screens ---------- */

    private static boolean away() { return Minecraft.getInstance().level == null; }

    /** Screens that are drawn here from the ground up. */
    private static boolean whole(Screen s) {
        if (s.getClass() == TitleScreen.class) return true;
        if (s.getClass() == DisconnectedScreen.class) return away();
        return joining(s);
    }

    private static boolean joining(Screen s) {
        return Joining.active() && (s.getClass() == ConnectScreen.class || s instanceof LevelLoadingScreen || s.getClass() == ReceivingLevelScreen.class || s instanceof ProgressScreen && Joining.toServer());
    }

    private static Boards board(Screen s) { return away() || Pause.page(s) ? Boards.of(s) : null; }

    /** Buttons on this screen get the look of the school. */
    private static boolean styled(Screen s) { return s != null && !broken && stage != null && (whole(s) || board(s) != null || plain(s) || Pause.is(s)); }
    /** Small screens between the boards: the game places everything, only the buttons look like ours. */
    private static boolean plain(Screen s) { return away() ? !whole(s) && s.getClass().getName().startsWith("net.minecraft.client.gui.screens.") : Pause.page(s); }
    public static boolean styled() { return styled(Minecraft.getInstance().screen); }
    public static boolean listOnBoard() { Screen s = Minecraft.getInstance().screen; return s != null && !broken && stage != null && board(s) != null; }

    static String key(AbstractWidget w) { return w.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : ""; }

    static void opening(ScreenEvent.Opening e) {
        Joining.opening(e.getCurrentScreen(), e.getNewScreen());
    }

    static void afterInit(ScreenEvent.Init.Post e) {
        Screen s = e.getScreen();
        if (broken) return;
        if (s.getClass() == TitleScreen.class) {
            // everything that is there now or comes later from other mods goes, see tick()
            for (GuiEventListener w : new ArrayList<>(e.getListenersList())) e.removeListener(w);
            s.clearFocus();
            for (int i = 0; i < TITLE.length; i++) {
                Front.Item m = Front.MENU.get(i);
                if (TITLE[i] == null) TITLE[i] = new KeyButton(m.id(), m.label(), m.icon(), m.paint(), m.letter(), () -> title(m.id()));
                if (m.id().equals("credits") && credits() == null) { if (front != null) front.there[i] = false; continue; }
                e.addListener(TITLE[i]);
            }
        } else if (s.getClass() == DisconnectedScreen.class) {   // also when the world has not been closed yet
            for (GuiEventListener w : new ArrayList<>(e.getListenersList())) if (!(w instanceof Button b) || !(key(b).equals("gui.open_report_dir") || key(b).equals("gui.report_to_server"))) e.removeListener(w);
            s.clearFocus();
            again = new KeyButton("again", "TRY AGAIN", "again", Ui.GOLD, 1, Menu::again);
            leave = new KeyButton("back", "BACK TO MENU", "back", Ui.CREAM, 1, () -> Minecraft.getInstance().setScreen(new TitleScreen()));
            e.addListener(again);
            e.addListener(leave);
        } else if (board(s) == Boards.MODS) {
            // the board has room for the list: no sort buttons and no page about one mod
            for (GuiEventListener w : new ArrayList<>(e.getListenersList())) if (!(w instanceof AbstractWidget a) || Boards.MODS.box(a) == null) { if (s.getFocused() == w) s.clearFocus(); e.removeListener(w); }
        } else if (Pause.is(s) && ready()) {
            measure();
            Pause.init(e);
        }
        place(s);
    }

    private static void again() {
        Minecraft mc = Minecraft.getInstance();
        if (Joining.notice.equals("mods") && !Joining.reopened) mc.stop();
        else if (Joining.canRetry()) Joining.retry(new TitleScreen());
        else mc.setScreen(new TitleScreen());
    }

    private static java.lang.reflect.Constructor<?> credits;
    private static boolean lookedForCredits;
    /** The credits of the pack are a screen of SKM4 Core. */
    private static java.lang.reflect.Constructor<?> credits() {
        if (!lookedForCredits) {
            lookedForCredits = true;
            try {
                credits = Class.forName("dev.skm4.core.client.CreditsScreen").getDeclaredConstructor(Screen.class);
                credits.setAccessible(true);
            } catch (ReflectiveOperationException | LinkageError e) {
                SKM4Menu.LOG.info("[SKM4 Menu] No credits screen here");
            }
        }
        return credits;
    }

    private static void title(String id) {
        Minecraft mc = Minecraft.getInstance();
        Screen here = mc.screen;
        switch (id) {
            case "join" -> {
                ServerData d = Joining.skm4();
                if (d == null) { mc.setScreen(new JoinMultiplayerScreen(here)); return; }
                ConnectScreen.startConnecting(here, mc, ServerAddress.parseString(d.ip), d, false, null);
            }
            case "single" -> mc.setScreen(new SelectWorldScreen(here));
            case "multi" -> mc.setScreen(new JoinMultiplayerScreen(here));
            case "mods" -> mc.setScreen(new ModListScreen(here));
            case "options" -> mc.setScreen(new OptionsScreen(here, mc.options));
            case "quit" -> mc.stop();
            case "credits" -> { try { mc.setScreen((Screen) credits().newInstance(here)); } catch (ReflectiveOperationException e) { SKM4Menu.LOG.warn("[SKM4 Menu] The credits do not open", e); } }
            default -> {}
        }
    }

    /** Puts the widgets where the school has room for them. */
    private static void place(Screen s) {
        Window w = Minecraft.getInstance().getWindow();
        if (ui == null) return;
        ui.measure(w.getWidth(), w.getHeight());
        double gui = w.getGuiScale();
        if (s.getClass() == TitleScreen.class) {
            for (int i = 0; i < TITLE.length; i++) { Front.Item m = Front.MENU.get(i); if (TITLE[i] != null) set(TITLE[i], gui, m.x(), m.y(), m.w(), m.h()); }
            return;
        }
        if (s.getClass() == DisconnectedScreen.class) {
            if (again == null) return;
            set(again, gui, 24, 196, 116, 22);
            set(leave, gui, 146, 196, 116, 22);
            int x = 24;
            for (GuiEventListener l : s.children()) if (l instanceof Button b) { set(b, gui, x, 228, 116, 16); x += 122; }
            return;
        }
        if (joining(s)) {
            for (GuiEventListener l : s.children()) if (l instanceof Button b) set(b, gui, 372, 234, 84, 20);
            return;
        }
        Boards b = board(s);
        if (b == null) return;
        for (GuiEventListener l : s.children()) {
            if (!(l instanceof AbstractWidget a)) continue;
            int[] box = b.box(a);
            if (box != null) set(a, gui, box[0], box[1], box[2], box[3]);
            else if (a instanceof StringWidget) a.visible = false;
        }
    }

    private static void measure() { Window w = Minecraft.getInstance().getWindow(); ui.measure(w.getWidth(), w.getHeight()); }
    static Ui.Key keyOf(AbstractWidget w) { return KEYS.computeIfAbsent(w, q -> new Ui.Key()); }

    static void set(AbstractWidget w, double gui, double x, double y, double wide, double high) {
        int x1 = (int) Math.round(ui.x(x) / gui), y1 = (int) Math.round(ui.y(y) / gui);
        w.setRectangle((int) Math.round(ui.x(x + wide) / gui) - x1, (int) Math.round(ui.y(y + high) / gui) - y1, x1, y1);
    }

    /* ---------- every tick ---------- */

    /** Escape on the notice board goes back to the menu. The game itself ignores it there. */
    static void key(ScreenEvent.KeyPressed.Pre e) {
        if (broken || !away() || e.getScreen().getClass() != DisconnectedScreen.class || e.getKeyCode() != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) return;
        e.setCanceled(true);
        Sounds.up("back");
        Minecraft.getInstance().setScreen(new TitleScreen());
    }

    static void tick() {
        if (broken || stage == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !Joining.active() && !resting) {
            resting = true;
            stage.rest();
            show.cut(Show.Place.MENU);
            show.cues.clear();
            shown = 0;
            opened = 1;
            restart();
        }
        Screen s = mc.screen;
        if (s == null || mc.level != null) return;
        if (s.getClass() == DisconnectedScreen.class) Joining.ask();
        if (board(s) != null) choose(s);
        if (s.getClass() == TitleScreen.class) {
            // mods load side by side, so now and then one adds its button after everybody else
            for (GuiEventListener l : s.children()) if (!(l instanceof KeyButton) && l instanceof AbstractWidget w && w.visible) { w.visible = false; w.active = false; }
        }
    }

    private static boolean resting;
    private static GuiEventListener chosen;   // the list in which it was done: a screen makes a new one when it comes back

    /** The first world, or our own server, is chosen from the start, so that the big button works at once. */
    private static void choose(Screen s) {
        for (GuiEventListener l : s.children()) {
            if (l == chosen) return;
            if (l instanceof net.minecraft.client.gui.screens.worldselection.WorldSelectionList w) {
                if (w.getSelected() != null) chosen = w;
                else for (var e : w.children()) if (e instanceof net.minecraft.client.gui.screens.worldselection.WorldSelectionList.WorldListEntry) { w.setSelected(e); chosen = w; return; }
            } else if (l instanceof net.minecraft.client.gui.screens.multiplayer.ServerSelectionList w && s instanceof JoinMultiplayerScreen j) {
                chosen = w;
                net.minecraft.client.gui.screens.multiplayer.ServerSelectionList.OnlineServerEntry best = null;
                if (w.getSelected() == null) for (var e : w.children()) if (e instanceof net.minecraft.client.gui.screens.multiplayer.ServerSelectionList.OnlineServerEntry o && (best == null || !ours(best.getServerData()) && ours(o.getServerData()))) best = o;
                if (best != null) j.setSelected(best);
            }
        }
    }
    private static boolean ours(ServerData d) { return d.name.toUpperCase(Locale.ROOT).contains("SKM4"); }

    /* ---------- pictures ---------- */

    /** The loading overlay of the game or of a mod. The game's own code has already run, this only draws over it. */
    public static void overlay(Overlay o, GuiGraphics g) {
        boolean game = o instanceof LoadingOverlay, done = game && ((Reload) o).skm4menu$reload().isDone();
        if (game && !done && o != seen) {
            // the game loads its pictures (again): a live school from before is out of date, also when this happens inside a world
            seen = o;
            if (loaded && stage != null) { stage.blend(.3); forget(); show.cut(Show.Place.LOADING); progress = opened = 0; }
            loaded = false;
            work = new Progress(started);
            started = true;
        }
        if (Minecraft.getInstance().level != null && !(show != null && Joining.active()) || !ready()) return;
        try {
            double dt = step();
            if (!(done && loaded)) opened = 0;
            if (game && work != null) { if (done) { progress = 1; work.finish(); } else progress = work.at(((Reload) o).skm4menu$reload()); }
            if (done && Minecraft.getInstance().screen != null) { loaded = true; ((Reload) o).skm4menu$hurry(); }
            scene(g, dt, 0, 0);
            if (loaded && done && Minecraft.getInstance().screen instanceof TitleScreen) titleScreen(dt, -1, -1);
            else { front.opened = 0; front.loading(progress, !game, !game ? "BUILDING THE FURNITURE" : words()); }
            finish();
        } catch (Throwable e) {
            fail(e);
        }
    }

    /** True: the screen is drawn here, the game does not have to. */
    public static boolean render(Screen s, GuiGraphics g, int mx, int my) {
        if (broken || !whole(s) || !ready()) return false;
        try {
            loaded = true;
            double dt = step();
            Window w = Minecraft.getInstance().getWindow();
            boolean joining = joining(s), sent = s.getClass() == DisconnectedScreen.class;
            go(joining ? Show.Place.JOIN : sent ? Show.Place.SENT : Show.Place.MENU);
            place(s);
            scene(g, dt, joining || sent ? 0 : .42f, 0);
            if (joining || sent) fade(dt);
            double x = Minecraft.getInstance().mouseHandler.xpos() * w.getWidth() / w.getScreenWidth(), y = Minecraft.getInstance().mouseHandler.ypos() * w.getHeight() / w.getScreenHeight();
            if (joining) {
                double t = Joining.seconds();
                String more = t > 30 ? "STILL WORKING. THE FIRST JOIN IS THE SLOWEST." : t > 10 ? "BIG MODPACK. A LONG WAIT IS NORMAL." : "";
                String head = !Joining.toServer() ? "OPENING YOUR WORLD" : Joining.home() ? "JOINING SKM4" : "JOINING THE SERVER";
                if (s instanceof LevelLoadingScreen l) more = percent(((LevelLoadingAccessor) l).skm4menu$progress().getProgress()) + more;
                front.waiting(head, more, Calc.clamp((t - .35) / .4));
                keys(s, x, y, dt, t > .8);
            } else if (sent) {
                Joining.Notice n = Joining.text();
                again.name(Joining.canRetry() || Joining.notice.equals("mods") ? n.again() : "TITLE SCREEN");
                boolean ask = Joining.notice.equals("list");   // trying again does not help before an admin has acted
                again.paint = ask ? Ui.CREAM : Ui.GOLD;
                leave.paint = ask ? Ui.GOLD : Ui.CREAM;
                again.icon = n.again().equals("QUIT GAME") ? "quit" : Joining.reopened ? "join" : "again";
                front.notice(n.head(), n.lines(), n.said() ? Joining.said : null, back(Calc.clamp((show.sentFor() - .75) / .45)));
                keys(s, x, y, dt, show.sentFor() > 1.25);
            } else titleScreen(dt, x, y);
            finish();
            for (GuiEventListener l : new ArrayList<>(s.children())) if (l instanceof KeyButton b) b.run();
            return true;
        } catch (Throwable e) {
            fail(e);
            return false;
        }
    }

    private static String words() {
        int left = work == null ? -1 : work.left();
        String name = work != null && work.again() ? "LOADING THE GAME" : "LOADING THE GAME  2/2";
        String part = work != null && work.again() ? "" : "  2/2";
        return left < 0 ? name : left > 90 ? "ABOUT " + Math.round(left / 60.) + " MINUTES LEFT" + part : left > 7 ? "ABOUT " + (left + 4) / 5 * 5 + " SECONDS LEFT" + part : progress > .7 ? "ALMOST THERE" + part : name;
    }

    private static String percent(int p) { return p >= 100 ? "" : Math.max(0, p) + "%  "; }

    /** The buttons of the title screen leave to the left. */
    private static void fade(double dt) {
        if (shown <= 0) return;
        shown = Math.max(0, shown - dt / .2);
        for (Ui.Key k : TITLE_KEYS) k.over = k.down = k.focus = false;
        front.opened = 1;
        front.menu(TITLE_KEYS, shown, dt, "");
    }

    private static double back(double t) { return t >= 1 ? 1 : 1 + 2.2 * Math.pow(t - 1, 3) + 1.2 * Math.pow(t - 1, 2); }

    private static void titleScreen(double dt, double x, double y) {
        opened = Math.min(1, opened + dt / 1.1);
        shown = Math.min(1, shown + dt / .25);
        front.opened = opened;
        front.loading(1, true, "");
        boolean typing = typing();
        for (int i = 0; i < TITLE.length; i++) {
            KeyButton b = TITLE[i];
            Ui.Key k = TITLE_KEYS[i];
            if (b == null) continue;
            if (opened < .45) k.age = -.02 - .055 * i;
            touch(b, k, x, y, typing);
            double gui = Minecraft.getInstance().getWindow().getGuiScale();
            front.boxes[i] = new double[] {b.getX() * gui, b.getY() * gui, b.getWidth() * gui, b.getHeight() * gui};
        }
        show.hover(TITLE_KEYS[0].over || TITLE_KEYS[0].focus);
        front.menu(TITLE_KEYS, opened < .45 ? 0 : 1, dt, "MINECRAFT " + SharedConstants.getCurrentVersion().getName());
        // while the bar turns into the button the menu is not drawn yet, but the logo already moves
    }

    private static double restX, restY;
    private static GuiEventListener restOn;
    private static boolean moved = true;
    /** The keyboard has the say from a key press until the mouse moves again, so that never two buttons are lit. */
    private static boolean typing() {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.getLastInputType().isKeyboard() || mc.screen == null) { restOn = null; return false; }
        double x = mc.mouseHandler.xpos(), y = mc.mouseHandler.ypos();
        GuiEventListener f = mc.screen.getFocused();
        if (f != restOn) { restOn = f; restX = x; restY = y; moved = false; }
        if (Math.hypot(x - restX, y - restY) > 2) moved = true;
        return !moved;
    }

    private static void touch(AbstractWidget b, Ui.Key k, double x, double y, boolean typing) {
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        boolean was = k.over || k.focus;
        k.enabled = b.active;
        k.over = !typing && k.age >= 0 && (x >= b.getX() * gui && y >= b.getY() * gui && x < b.getRight() * gui && y < b.getBottom() * gui || Pause.lights(b));
        Screen s = Minecraft.getInstance().screen;
        k.focus = typing && b.isFocused() && s != null && s.getFocused() == b;
        if (b instanceof KeyButton q) {
            q.hovered(k.over);
            k.down = q.held() || q.due();
        } else k.down = k.over && org.lwjgl.glfw.GLFW.glfwGetMouseButton(Minecraft.getInstance().getWindow().getWindow(), 0) == 1;
        if (b.active && !was && (k.over || k.focus)) Sounds.over();
    }

    /** Draws all buttons of a screen in the look of the school. */
    private static void keys(Screen s, double x, double y, double dt, boolean there) {
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        boolean typing = typing();
        int i = 0;
        for (GuiEventListener l : new ArrayList<>(s.children())) {
            if (l instanceof AbstractSliderButton q) { if (there) slider(q, gui, x, y, dt, typing); i++; continue; }
            if (!(l instanceof AbstractButton b) || !ours(s, b)) continue;
            double wait = there ? -.015 * Math.min(i, 9) : -1;
            Ui.Key k = KEYS.computeIfAbsent(b, q -> { Ui.Key n = new Ui.Key(); n.age = wait; return n; });
            if (!there) { k.age = -.05 * i++; b.visible = false; continue; }
            b.visible = true;
            i++;
            touch(b, k, x, y, typing);
            k.update(dt);
            // the game puts its rows close together, and our buttons have a side below the face
            double[] box = {b.getX() * gui, b.getY() * gui, b.getWidth() * gui, (b.getHeight() - (plain(s) && board(s) == null ? 2 : 0)) * gui};
            Look o = b instanceof KeyButton q ? new Look(q.label, q.icon, q.paint, q.letter) : look(b);
            if (b instanceof KeyButton q && q.id.equals("wardrobe")) Pause.draw(k, box);
            else ui.button(k, o.label, o.icon, o.paint, box[0], box[1], box[2], box[3], front.letter(o.label, o.icon, o.letter, box));
        }
    }

    /** Buttons without writing are little pictures of other mods. They keep their own look. */
    public static boolean ours(AbstractWidget b) { Screen s = Minecraft.getInstance().screen; return s != null && ours(s, b); }
    private static boolean ours(Screen s, AbstractWidget b) {
        // between the boards only plain buttons that stand on the screen itself; what is in a list scrolls and stays with the game
        if (plain(s) && board(s) == null && (b.getClass() != Button.class && b.getClass() != CycleButton.class || !s.children().contains(b))) return false;
        if (Pause.is(s)) return Pause.ours(b);
        // the lock beside the difficulty is a picture although it has a name
        if (b instanceof LockIconButton) return false;
        if (!b.getMessage().getString().isBlank()) return true;
        if (TEST && KEYS.putIfAbsent(b, new Ui.Key()) == null) SKM4Menu.LOG.info("[SKM4 Menu] A button without writing: {}", b.getClass().getName());
        return false;
    }

    private static Look look(AbstractButton b) {
        String label = b.getMessage().getString().toUpperCase(Locale.ROOT).replace("…", "...");
        return switch (key(b)) {
            case "selectWorld.select" -> new Look(label.equals("PLAY SELECTED WORLD") ? "PLAY WORLD" : label, "single", Ui.GOLD, 1);
            case "selectServer.select" -> new Look(label, "join", Ui.GOLD, 1);
            case "selectWorld.create", "selectServer.add" -> new Look(label, null, Ui.GREEN, 1);
            case "selectServer.direct", "fml.menu.mods.config", "fml.menu.mods.openmodsfolder" -> new Look(label, null, Ui.BLUE, 1);
            case "selectWorld.delete", "selectServer.delete" -> new Look(label, null, Ui.RED, 1);
            case "gui.back", "gui.done", "gui.cancel" -> new Look(label, "back", Ui.CREAM, 1);
            default -> new Look(label, null, Ui.CREAM, 1);
        };
    }

    private static void slider(AbstractSliderButton q, double gui, double x, double y, double dt, boolean typing) {
        Ui.Key k = KEYS.computeIfAbsent(q, n -> new Ui.Key());
        touch(q, k, x, y, typing);
        k.update(dt);
        double[] box = {q.getX() * gui, q.getY() * gui, q.getWidth() * gui, q.getHeight() * gui};
        String label = q.getMessage().getString().toUpperCase(Locale.ROOT);
        ui.slider(k, label, ((dev.skm4.menu.mixin.SliderAccessor) q).skm4menu$value(), box[0], box[1], box[2], box[3], front.letter(label, null, 1, box));
    }

    /* ---------- boards and other screens ---------- */

    /** The ground of a screen that the game draws itself. True: done, the game does not have to. */
    public static boolean background(Screen s, GuiGraphics g) {
        if (!away()) return inWorld(s, g);
        if (broken || whole(s) || !ready()) return false;
        if (Minecraft.getInstance().getOverlay() != null) return true;   // the loading picture lies over it anyway
        try {
            loaded = true;
            double dt = step();
            Boards b = board(s);
            if (b != null) { go(b.place); place(s); }
            else if (show.place() == Show.Place.JOIN || show.place() == Show.Place.SENT || show.place() == Show.Place.LOADING) go(Show.Place.MENU);
            boolean news = s.getClass() == GenericMessageScreen.class;
            scene(g, dt, 0, b != null ? 0 : news ? .3f : .55f);
            opened = 1;
            fade(dt);
            if (news) {
                for (GuiEventListener l : s.children()) if (l instanceof AbstractWidget w) w.visible = false;
                String key = s.getTitle().getContents() instanceof TranslatableContents t ? t.getKey() : "";
                if (key.equals("selectWorld.data_read") || key.equals("selectWorld.resource_load")) front.waiting("OPENING YOUR WORLD", "BIG MODPACK. THIS CAN TAKE A MINUTE.", 1);
                else front.waiting(s.getTitle().getString().toUpperCase(Locale.ROOT).replace("…", "").replaceAll("[. ]+$", ""), "", 1);
            }
            if (b != null) furnish(s, b, there(), show.arrived() >= 1, dt);
            ui.end();
            BufferUploader.invalidate();
            return true;
        } catch (Throwable e) {
            fail(e);
            return false;
        }
    }

    /** Heading, list ground and search field of a board. */
    private static void furnish(Screen s, Boards b, boolean there, boolean still, double dt) {
                double a = there ? Math.min(1, lift += dt / .22) : (lift = 0);
                if (screen != s) { screen = s; if (still) a = lift = 1; }
                if (b.list != null) front.pane(b.list[0], b.list[1], b.list[2], b.list[3], a);
                for (GuiEventListener l : s.children()) if (l instanceof EditBox q && b.search != null) {
                    front.field(b.search[0], b.search[1], b.search[2], b.search[3], q.isFocused(), a);
                    if (q.getValue().isEmpty()) q.setHint(net.minecraft.network.chat.Component.literal(b == Boards.MODS ? "Search mods" : "Search worlds").withColor(0x8fa79a));
                }
                front.heading(b.title, 28, 44, a);
                for (GuiEventListener l : s.children()) if (l instanceof AbstractWidget w && b.box(w) != null) w.visible = there;
    }

    /** The pause menu and the pages behind it: the ground is the world itself. */
    private static boolean inWorld(Screen s, GuiGraphics g) {
        boolean pause = Pause.is(s);
        if (broken || !pause && !Pause.page(s) || !ready()) return false;
        try {
            now = Pause.step();
            Boards b = board(s);
            if (!pause) ((Blur) s).skm4menu$blur(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
            g.flush();
            Window w = Minecraft.getInstance().getWindow();
            ui.begin(w.getWidth(), w.getHeight(), net.minecraft.Util.getMillis() / 1000.);
            if (pause) Pause.background(s, g, now);
            else {
                place(s);
                Pause.pageGround(b == null ? 1 : 0);
                if (b == Boards.OPTIONS) {   // in the school the buttons hang on a blackboard
                    double top = ui.y(37), gui = w.getGuiScale();
                    for (GuiEventListener l : s.children()) if (l instanceof AbstractWidget k && k.visible && k.getWidth() > 40) top = Math.min(top, (k.getY() - 6) * gui);   // mods hang buttons higher
                    ui.sign(ui.x(18), top, ui.x(462), ui.y(223), 1);
                }
                if (b != null) furnish(s, b, true, false, now);
            }
            finish();
            return true;
        } catch (Throwable e) {
            fail(e);
            return false;
        }
    }

    private static boolean there() { return show.arrived() > .82; }

    /** After the game has drawn a board screen: the buttons. */
    public static void after(Screen s, GuiGraphics g) {
        if (broken || stage == null || board(s) == null && !plain(s) && !Pause.is(s)) return;
        try {
            g.flush();
            Window w = Minecraft.getInstance().getWindow();
            ui.begin(w.getWidth(), w.getHeight(), away() ? show.clock : net.minecraft.Util.getMillis() / 1000.);
            double x = Minecraft.getInstance().mouseHandler.xpos() * w.getWidth() / w.getScreenWidth(), y = Minecraft.getInstance().mouseHandler.ypos() * w.getHeight() / w.getScreenHeight();
            keys(s, x, y, now, !away() || plain(s) || there());
            if (Pause.is(s)) Pause.hint(now);
            finish();
        } catch (Throwable e) {
            fail(e);
        }
    }

    /* ---------- the school itself ---------- */

    static double now;

    /** Seconds since the last picture. After a hitch the pair runs on from where it was, without a jump. */
    private static double step() {
        long t = System.nanoTime();
        now = last == 0 ? 0 : Math.min(.05, (t - last) / 1e9);
        pace(last == 0 ? 0 : (t - last) / 1e9);
        if (TEST && last != 0) count((t - last) / 1e6);
        last = t;
        resting = false;
        if (loaded) live();
        return now;
    }

    private static int pictureCount, late;
    private static double worst, sum;
    private static void count(double ms) {
        pictureCount++; sum += ms; worst = Math.max(worst, ms); if (ms > 25) late++;
        if (sum < 5000) return;
        SKM4Menu.LOG.info("[SKM4 Menu] {} pictures/s, longest {} ms, {} over 25 ms, {}", Math.round(pictureCount * 1000 / sum), Math.round(worst), late, show.place());
        pictureCount = late = 0; worst = sum = 0;
    }

    private static void go(Show.Place p) {
        Show.Place from = show.place();
        if (from == p) return;
        boolean school = stage.ready() && stage.live >= 1;
        if (from == Show.Place.LOADING) {
            if (!school) return;   // the camera can only leave when the live school is there
            if (p != Show.Place.MENU) { stage.blend(.35); show.cut(p == Show.Place.JOIN ? Show.Place.MENU : p); }
        } else if (p == Show.Place.JOIN && from != Show.Place.MENU || p == Show.Place.SENT || from == Show.Place.JOIN || from == Show.Place.SENT) {
            stage.blend(.35);
            if (p == Show.Place.JOIN) show.cut(Show.Place.MENU);
            if (p != Show.Place.JOIN && p != Show.Place.SENT) { show.cut(Show.Place.MENU); shown = 0; restart(); }
        }
        if (p != show.place()) show.go(p);
    }

    private static void restart() { for (int i = 0; i < TITLE_KEYS.length; i++) TITLE_KEYS[i].age = -.15 - .05 * i; }

    /** Draws the school into the picture of the game and starts the writing over it. */
    private static void scene(GuiGraphics g, double dt, float left, float all) {
        g.flush();
        Window w = Minecraft.getInstance().getWindow();
        var mouse = Minecraft.getInstance().mouseHandler;
        show.pointerX = Calc.clamp(mouse.xpos() / Math.max(1, w.getScreenWidth())) * 2 - 1;
        show.pointerY = Calc.clamp(mouse.ypos() / Math.max(1, w.getScreenHeight())) * 2 - 1;
        show.update(dt);
        for (Show.Cue c; (c = show.cues.poll()) != null; ) if (loaded) Sounds.scene(c);
        stage.shadeLeft += (float) ((left * Calc.ss(.2, .9, opened) - stage.shadeLeft) * Math.min(1, dt * 7));
        stage.shadeAll += (float) ((all - stage.shadeAll) * Math.min(1, dt * 9));
        int atlas = loaded && baked ? Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId() : 0;
        stage.draw(show, w.getWidth(), w.getHeight(), atlas, 0, dt);
        ui.begin(w.getWidth(), w.getHeight(), show.clock);
    }

    private static void finish() { ui.end(); BufferUploader.invalidate(); }

    private static void forget() {
        stage.forget();
        if (baking != null) baking.thenAccept(b -> { b.yard.free(); b.hall.free(); });
        looks = null; baking = null; baked = false; }

    /** Builds the live school step by step: a few blocks per picture, then the light on another thread. */
    private static void live() {
        if (baked) return;
        try {
            if (baking == null) {
                if (looks == null) { looks = new Looks(); looksAt = System.nanoTime(); }
                if (!looks.read(4_000_000)) return;
                Looks l = looks;
                SKM4Menu.LOG.info("[SKM4 Menu] Read the blocks of the school in {} ms{}", (System.nanoTime() - looksAt) / 1_000_000, l.missing.isEmpty() ? "" : ". Not drawn: " + l.missing);
                CompletableFuture<Stage.Baked> f = baking = new CompletableFuture<>();
                Thread t = new Thread(() -> { try { f.complete(School.bake(l::of, Looks::open)); } catch (Throwable e) { f.completeExceptionally(e); } }, "SKM4 Menu light");
                t.setDaemon(true);
                t.setPriority(Thread.NORM_PRIORITY - 1);
                t.start();
            } else if (baking.isDone()) {
                stage.take(baking.join());
                baked = true;
                looks = null;
                baking = null;
                SKM4Menu.LOG.info("[SKM4 Menu] The school is built after {} ms", (System.nanoTime() - looksAt) / 1_000_000);
            }
        } catch (IOException | RuntimeException e) {
            fail(e);
        }
    }
    private static long looksAt;

    /* ---------- weak computers ---------- */

    /** Tests drive the window from outside, without bringing it to the front. */
    private static final boolean TEST = Boolean.getBoolean("skm4menu.test");
    private static double slow, watched;

    /** If the pictures come late for a while, they get a little coarser. Better that than a menu that stutters. */
    private static void pace(double real) {
        Minecraft mc = Minecraft.getInstance();
        if (!baked || !(mc.isWindowActive() || TEST) || mc.getOverlay() != null || real > .25) return;
        watched += real;
        slow += real > .0235 ? real : 0;
        if (watched < 3) return;
        if (slow > 1.8 && (stage.antialias > 1 || stage.sharpness > .5)) {
            if (stage.antialias > 2) stage.antialias = 2; else { stage.antialias = Math.max(1, stage.antialias - 1); stage.sharpness = Math.max(.5, stage.sharpness - .2); }
            SKM4Menu.LOG.info("[SKM4 Menu] The menu runs slowly here, drawing coarser: {} x antialias, {} sharpness", stage.antialias, stage.sharpness);
        }
        watched = slow = 0;
    }

    /** Pictures per second while nobody looks at the menu. */
    public static int limit(int wanted) {
        Minecraft mc = Minecraft.getInstance();
        // FPS Reducer holds the pause menu at 10 pictures per second, which makes every key stutter
        if (wanted < 60 && !broken && (mc.isWindowActive() || TEST) && (Pause.is(mc.screen) || Pause.page(mc.screen))) return Math.max(wanted, Math.min(60, mc.options.framerateLimit().get()));
        return broken || stage == null || mc.level != null || mc.getOverlay() != null || Joining.active() || mc.isWindowActive() || TEST ? wanted : Math.min(wanted, 15);
    }

    public static void connecting(ServerAddress a, ServerData d) { Joining.remember(a, d); }
}
