package dev.skm4.core.client;

import dev.skm4.core.SKM4Core;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.gui.ModListScreen;
import net.neoforged.neoforge.common.NeoForge;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fits the real menu widgets to the painted SKM4 school menu.
 *
 * <p>FancyMenu draws the backgrounds and button textures (layouts skm4_*.txt). It can only find widgets of other mods by their
 * screen position, which changes with the window size, so this class does the two things that need stable matching:
 * it removes the extra buttons other mods add to the title screen, and it places the lists and buttons of the world, server,
 * mod and options screens on the boards. Positions are on the 480 x 270 design grid and scale with the window.
 *
 * <p>Each screen is only touched while FancyMenu is installed and the matching layout file exists, so removing a layout file
 * brings the normal screen back.
 */
public final class SchoolMenu {
    private static final Set<String> TITLE_BUTTONS = Set.of("menu.singleplayer", "menu.multiplayer", "menu.online", "menu.options", "menu.quit",
            "menu.playdemo", "menu.resetdemo", "fml.menu.mods", "title.credits");

    private record Box(int x, int y, int w, int h) {}

    /** @param clip the camera move, and how long it takes; @param list where the scrolling list goes, or null; @param search where the search field goes, or null */
    private record Board(String layout, String clip, int moveMillis, Box list, Box search, Map<String, Box> buttons) {}

    private static final Board SINGLE = new Board("skm4_single", "single.apng", 1750, new Box(56, 66, 368, 95), new Box(294, 46, 130, 15), Map.of(
            "selectWorld.select", new Box(56, 165, 118, 19), "selectWorld.create", new Box(181, 165, 118, 19), "gui.back", new Box(306, 165, 118, 19),
            "selectWorld.edit", new Box(56, 187, 118, 19), "selectWorld.delete", new Box(181, 187, 118, 19), "selectWorld.recreate", new Box(306, 187, 118, 19)));
    private static final Board MULTI = new Board("skm4_multi", "multi.apng", 1400, new Box(76, 98, 328, 92), null, Map.of(
            "selectServer.select", new Box(77, 193, 105, 18), "selectServer.direct", new Box(188, 193, 105, 18), "selectServer.add", new Box(299, 193, 105, 18),
            "selectServer.edit", new Box(77, 214, 78, 18), "selectServer.delete", new Box(160, 214, 78, 18), "selectServer.refresh", new Box(243, 214, 78, 18), "gui.back", new Box(326, 214, 78, 18)));
    private static final Board MODS = new Board("skm4_mods", "mods.apng", 1400, new Box(82, 99, 177, 81), new Box(124, 83, 135, 13), Map.of(
            "fml.menu.mods.config", new Box(82, 184, 86, 16), "gui.done", new Box(173, 184, 86, 16), "fml.menu.mods.openmodsfolder", new Box(82, 202, 177, 16)));
    private static final Board OPTIONS = new Board("skm4_options", "options.apng", 1400, null, null, optionSlots());

    private static final Board KICKED = new Board("skm4_kicked", null, 0, null, null, Map.of(
            "gui.open_report_dir", new Box(50, 196, 98, 19), "gui.report_to_server", new Box(153, 196, 98, 19)));

    /** Message keys NeoForge and the game use when the mods of the player and the server differ. */
    private static final List<String> MISMATCH = List.of("neoforge.network.negotiation.", "neoforge.network.registries.sync.", "neoforge.network.data_maps.missing",
            "neoforge.network.extensible_enums.", "neoforge.network.feature_flags.", "fml.modmismatch", "fml.menu.multiplayer.missingdatapackregistries");

    /** Ink for button labels on the cream button faces. */
    private static final int INK = 0x4a1210;

    /** The board screen that is open, and when the camera gets there. Widgets stay hidden until then. */
    private static Screen current;
    private static long readyAt;
    private static boolean fromTitle;
    private static boolean titleStyled;
    private static List<GuiEventListener> titleKept = List.of();
    /** True from the moment a world or server is being opened until the player has been in it for a moment. Some servers show "loading terrain" twice. */
    private static boolean joining;
    private static long joinedAt;
    private static final int JOIN_GRACE_MILLIS = 5000;
    private static long joiningAt;

    /** Why the player was sent out: offline, full, timeout, lost, mods or other. */
    private static String notice = "other";
    /** After "offline": the server has been seen silent on this screen, so an answer from now on is news and not an old ping. */
    private static boolean seenSilent, reopened;

    private SchoolMenu() {}

    private static Map<String, Box> optionSlots() {
        String[] order = {"slider", "options.online", "options.skinCustomisation", "options.sounds", "options.video", "options.controls", "options.language",
                "options.chat", "options.resourcepack", "options.accessibility", "options.telemetry", "options.credits_and_attribution"};
        Map<String, Box> slots = new java.util.HashMap<>();
        for (int i = 0; i < order.length; i++) slots.put(order[i], new Box(139 + (i % 2) * 138, 66 + (i / 2) * 22, 134, 19));
        slots.put("gui.done", new Box(208, 203, 134, 19));
        return slots;
    }

    static void register() {
        if (!ModList.get().isLoaded("fancymenu")) return;
        FancyMenuBridge.addRequirement("skm4_board_ready", "The camera has reached the board of this screen.", () -> System.currentTimeMillis() >= readyAt);
        FancyMenuBridge.addRequirement("skm4_joining", "A world or server is being joined (not a portal or a teleport).", SchoolMenu::isJoining);
        // FancyMenu's own "disappearance delay" does not hide anything: it only postpones a hide that has another cause
        FancyMenuBridge.addRequirement("skm4_clip_done", "This animation of assets/skm4 has played to its end.", "bell.apng", FancyMenuBridge::finished);
        FancyMenuBridge.addRequirement("skm4_joining_for", "Joining has taken this many seconds, counted over all screens.", "10", value -> passed(joiningAt, value));
        FancyMenuBridge.addRequirement("skm4_notice", "Why the player was sent out: offline, full, timeout, lost, mods or other.", "offline", value -> value.equals(notice));
        FancyMenuBridge.addRequirement("skm4_reopened", "The server (address) did not answer, and now it does.", "localhost:25565", SchoolMenu::hasReopened);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SchoolMenu::opening);
        NeoForge.EVENT_BUS.addListener(SchoolMenu::closing);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SchoolMenu::afterInit);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, SchoolMenu::beforeRender);
    }

    private static void opening(ScreenEvent.Opening event) {
        Screen next = event.getNewScreen();
        if (next instanceof DisconnectedScreen sentOut) {
            notice = noticeOf(sentOut.getTitle(), sentOut.details.reason());
            seenSilent = reopened = false;
        }
        fromTitle = event.getCurrentScreen() instanceof TitleScreen;
        if (next instanceof ConnectScreen || next instanceof LevelLoadingScreen) {
            joining = true;
            joinedAt = 0;
            joiningAt = System.currentTimeMillis();
        }
        if (next instanceof ReceivingLevelScreen) {
            joining = isJoining();
            joinedAt = 0;
        }
        if (next instanceof TitleScreen) joining = false;
    }

    private static void closing(ScreenEvent.Closing event) {
        if (event.getScreen() instanceof ReceivingLevelScreen) joinedAt = System.currentTimeMillis();
    }

    private static boolean passed(long since, String seconds) {
        try {
            return System.currentTimeMillis() - since >= Double.parseDouble(seconds) * 1000;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isJoining() {
        return joining && (joinedAt == 0 || System.currentTimeMillis() - joinedAt < JOIN_GRACE_MILLIS);
    }

    private static String noticeOf(Component title, Component reason) {
        String why = reason.getContents() instanceof TranslatableContents t ? t.getKey() : "";
        if (why.equals("multiplayer.disconnect.server_full")) return "full";
        if (MISMATCH.stream().anyMatch(why::startsWith) || why.startsWith("multiplayer.disconnect.outdated")
                || why.equals("multiplayer.disconnect.incompatible")) return "mods";
        if (why.equals("multiplayer.disconnect.slow_login") || why.equals("disconnect.timeout") && isJoining()) return "timeout";
        // messages the game writes itself when the line drops, not something the server said
        boolean gameSays = why.equals("disconnect.genericReason") || why.equals("disconnect.endOfStream") || why.equals("disconnect.timeout") || why.equals("disconnect.unknownHost");
        if (gameSays && title.getContents() instanceof TranslatableContents t && t.getKey().equals("connect.failed")) return "offline";
        if (gameSays || why.equals("multiplayer.disconnect.server_shutdown") || why.equals("multiplayer.disconnect.generic")
                || why.equals("disconnect.closed")) return "lost";   // a normal server stop arrives as "generic"
        return "other";
    }

    private static boolean hasReopened(String address) {
        if (reopened || !notice.equals("offline")) return reopened;
        boolean online = FancyMenuBridge.online(address);
        if (!online) seenSilent = true;
        reopened = online && seenSilent;
        if (reopened) Minecraft.getInstance().execute(() -> FancyMenuBridge.restart("open.apng"));
        return reopened;
    }

    /** Used by the world and server list mixin. */
    public static boolean listOnBoard() {
        Screen screen = Minecraft.getInstance().screen;
        return screen != null && boardOf(screen) != null && onBoard();
    }

    /** Used by the mod list mixin. */
    public static boolean modsOnBoard() {
        Screen screen = Minecraft.getInstance().screen;
        return screen != null && boardOf(screen) == MODS && hasLayout(MODS.layout());
    }

    private static boolean hasLayout(String name) {
        return Files.exists(FMLPaths.CONFIGDIR.get().resolve("fancymenu/customization/" + name + ".txt"));
    }

    private static Board boardOf(Screen screen) {
        if (Minecraft.getInstance().level != null) return null;   // options opened from the pause menu keep the normal look
        // exact classes: other mods' subclasses keep their own layout
        Class<?> type = screen.getClass();
        if (type == SelectWorldScreen.class) return SINGLE;
        if (type == JoinMultiplayerScreen.class) return MULTI;
        if (type == ModListScreen.class) return MODS;
        if (type == OptionsScreen.class) return OPTIONS;
        return null;
    }

    private static void afterInit(ScreenEvent.Init.Post event) {
        try {
            if (event.getScreen().getClass() == TitleScreen.class) {
                titleStyled = hasLayout("skm4_title");
                if (!titleStyled) return;
                for (GuiEventListener widget : new ArrayList<>(event.getListenersList())) {
                    // small icon buttons can borrow a vanilla label, so size counts too
                    if (widget instanceof AbstractWidget w && (!TITLE_BUTTONS.contains(key(w)) || w.getWidth() <= 20)) event.removeListener(widget);
                }
                Button credits = Button.builder(Component.literal("Credits"), b -> Minecraft.getInstance().setScreen(new CreditsScreen(event.getScreen()))).build();
                FancyMenuBridge.name(credits, "skm4_credits");
                event.addListener(credits);   // the title layout gives it its place and face
                titleKept = List.copyOf(event.getListenersList());
                return;
            }
            if (event.getScreen().getClass() == ConnectScreen.class) {
                event.getListenersList().forEach(w -> { if (w instanceof Button b && key(b).equals("gui.cancel")) FancyMenuBridge.name(b, "skm4_cancel"); });
                return;
            }
            if (event.getScreen().getClass() == DisconnectedScreen.class && hasLayout("skm4_kicked")) {
                int width = event.getScreen().width * 200 / 480, rows = Math.max(3, event.getScreen().height * 44 / 270 / 9);
                event.getListenersList().forEach(w -> { if (w instanceof MultiLineTextWidget text) text.setMaxWidth(width).setMaxRows(rows).setCentered(false); });
                // rare extra buttons go under the board
                place(event.getScreen(), KICKED, event.getListenersList());
                return;
            }
            Board board = boardOf(event.getScreen());
            if (board == null || !hasLayout(board.layout())) return;
            if (board == MODS) {
                // the board has room for the list only: no sort buttons and no description panel
                for (GuiEventListener widget : new ArrayList<>(event.getListenersList())) {
                    boolean keep = widget instanceof EditBox || widget instanceof AbstractSelectionList<?> || widget instanceof AbstractWidget w && board.buttons().containsKey(key(w));
                    if (!keep) event.removeListener(widget);
                }
            }
            if (current != event.getScreen()) {
                // the camera only travels when coming from the main menu, not when closing a sub-page
                current = event.getScreen();
                readyAt = 0;
                if (fromTitle && board.clip() != null) {
                    FancyMenuBridge.restart(board.clip());
                    readyAt = System.currentTimeMillis() + board.moveMillis();
                }
            }
            place(event.getScreen(), board, event.getListenersList());
            if (board != OPTIONS) event.getListenersList().forEach(SchoolMenu::ink);
        } catch (RuntimeException e) {
            SKM4Core.LOG.warn("[SKM4] Could not fit a menu screen to the school menu", e);
        }
    }

    /** Hides the widgets while the camera moves. The options screen also moves its widgets on resize without a new init, so it is placed again each frame. */
    private static void beforeRender(ScreenEvent.Render.Pre event) {
        if (event.getScreen().getClass() == TitleScreen.class) {
            if (titleStyled) hideLateExtras(event.getScreen());
            return;
        }
        Board board = boardOf(event.getScreen());
        if (board == null || !onBoard()) return;
        if (board == OPTIONS) place(event.getScreen(), board, event.getScreen().children());
        if (readyAt == 0) return;
        boolean ready = System.currentTimeMillis() >= readyAt;
        for (GuiEventListener listener : event.getScreen().children()) {
            if (listener instanceof AbstractWidget w && boxOf(board, w) != null) w.visible = ready;
        }
        if (ready) readyAt = 0;
    }

    /** Mods load in parallel, so now and then one adds its button after ours ran (seen with Supplementaries). Those are hidden here. */
    private static void hideLateExtras(Screen screen) {
        for (GuiEventListener widget : screen.children()) {
            if (!(widget instanceof AbstractWidget late) || titleKept.contains(widget) || late.getClass().getName().startsWith("de.keksuccino.")) continue;
            if (late.visible) SKM4Core.LOG.info("[SKM4] Hid a late title screen button: {}", late.getClass().getName());
            late.visible = false;
            late.active = false;
        }
    }

    private static Box boxOf(Board board, AbstractWidget w) {
        return w instanceof AbstractSelectionList<?> ? board.list() : w instanceof EditBox ? board.search()
                : w instanceof AbstractSliderButton ? board.buttons().get("slider") : board.buttons().get(key(w));
    }

    /** True if the layout existed when the open screen was set up, so files are not checked every frame. */
    private static boolean onBoard() {
        return current == Minecraft.getInstance().screen;
    }

    private static void ink(GuiEventListener listener) {
        if (listener instanceof Button b && b.getMessage().getStyle().getColor() == null) b.setMessage(b.getMessage().copy().withColor(INK));
    }

    private static void place(Screen screen, Board board, List<? extends GuiEventListener> widgets) {
        for (GuiEventListener listener : widgets) {
            if (!(listener instanceof AbstractWidget w)) continue;
            Box box = boxOf(board, w);
            if (box != null) {
                int x = Math.round(box.x() * screen.width / 480f), y = Math.round(box.y() * screen.height / 270f);
                w.setRectangle(Math.round((box.x() + box.w()) * screen.width / 480f) - x, Math.round((box.y() + box.h()) * screen.height / 270f) - y, x, y);
            } else if (board == OPTIONS && w instanceof StringWidget) {
                w.visible = false;
            }
        }
    }

    private static String key(AbstractWidget widget) {
        return widget.getMessage().getContents() instanceof TranslatableContents t ? t.getKey() : "";
    }
}
