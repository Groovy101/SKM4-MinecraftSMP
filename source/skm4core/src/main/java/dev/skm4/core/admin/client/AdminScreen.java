package dev.skm4.core.admin.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skm4.core.admin.AdminActions;
import dev.skm4.core.admin.AdminNet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.resources.PlayerSkin;
import org.lwjgl.glfw.GLFW;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The /admin window: four pages on the classroom board (players, deaths, block history, server tools). Every button sends an
 * {@link AdminNet.Act}; the server checks the rights and runs the same command an admin could type. Buttons are grey when the
 * operator level is too low or the mod is missing; that is only a hint, the server decides.
 *
 * <p>Drawn like the keyboard guide: a canvas of at least 640 x 360 units at a whole number of screen pixels per unit, and
 * clickable areas collected while drawing.
 */
public class AdminScreen extends Screen {
    private static final int BOARD = 0xFF2D5A45, BOARD_DARK = 0xFF234837, BOARD_LINE = 0xFF3F725A, WOOD = 0xFF8A5A36, WOOD_DARK = 0xFF5C3A20,
            CHALK = 0xFFF2F0E4, CHALK_DIM = 0xFFA9C0B3, CREAM = 0xFFF7EFD6, CREAM_DARK = 0xFFD9C9A0, INK = 0xFF4A1210, INK_DIM = 0xFF8A6A5A,
            RED = 0xFFD6372C, YELLOW = 0xFFF4C542, SURE = 0xFFF2B5A8, FADED = 0xFF8FA396, FADED_DARK = 0xFF6B8073, GREEN = 0xFF5BBF4A,
            PALE = 0xFFEDE1BF, BAD_TEXT = 0xFFFF9A8A;
    private static final String[] PAGES = {"Players", "Deaths", "Block history", "Server tools"};
    private static final int[] PAGE_COL = {0xFF3E8EDE, 0xFFD6372C, 0xFFE07B2A, 0xFF3FA34D};
    private static final String[][] NOTES = {
            {"Every button runs its command as you. The server checks your rights each time.",
                    "Grey: level too low, mod missing, or the player is offline.",
                    "Red buttons ask first.",
                    "Jail from here has no bail, so no bribing."},
            {"A death shows if its grave is still in the world.",
                    "Grave still there: break or empty it first, or the items exist twice.",
                    "Single slots, ender chest and item search: Full backup window."},
            {"Who broke, placed or took from a chest, from GriefLogger.",
                    "Roll back puts blocks back and refills chests. Blocks come back facing the default way (stairs, doors).",
                    "Undo cancels the last rollback."},
            {"Guard buttons act where you stand and the way you look.",
                    "Back up now saves the whole world. Restoring a backup is done on the host, with the server off.",
                    "Event times and rewards are in the events file."}};

    private enum Card { NONE, MUTE, KICK, BAN, GRAVE, ROLLBACK, CONFIRM, GIVE, JAIL }
    private enum Field { NONE, SEARCH, REASON, BLOCK_PLAYER }

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private final int level;
    private final JsonObject mods;
    private float scale = 1;
    private int vw = 640, vh = 360, mx, my, ticks;

    private int page;
    private final List<JsonObject> players = new ArrayList<>();
    private boolean showOffline = true;
    private String search = "", reason = "", blockPlayer = "";
    private Field focus = Field.NONE;
    private int listScroll, deathScroll, blockScroll;
    private String selected;
    private JsonObject detail;
    private JsonArray deaths;
    private String deathsOf;
    private JsonObject selDeath;
    private List<ItemStack> deathItems = List.of();
    private String where = "me", radius = "25", hours = "6", what = "all";
    private JsonObject blocks;
    private boolean lookingUp, inspect;
    private JsonObject tools;
    private String last = "Nothing done yet.";
    private boolean lastOk = true;
    private Card card = Card.NONE;
    private JsonObject cardData;
    private String choice = "";
    private Runnable confirm;
    private String confirmTitle = "", confirmText = "", confirmButton = "";
    private ItemStack hovered = ItemStack.EMPTY;
    private int playersReq, detailReq, deathsReq, deathReq, blocksReq, toolsReq;

    public AdminScreen(JsonObject info) {
        super(Component.literal("SKM4 Admin"));
        level = info.has("level") ? info.get("level").getAsInt() : 0;
        mods = info.has("mods") ? info.getAsJsonObject("mods") : new JsonObject();
        playersReq = AdminClient.query("players");
        toolsReq = AdminClient.query("tools");
    }

    // ---- packets -------------------------------------------------------------------------------------

    void onData(AdminNet.Data p) {
        JsonObject o = JsonParser.parseString(p.json()).getAsJsonObject();
        if (o.has("error")) {
            int id = p.id();
            if (id != playersReq && id != detailReq && id != deathsReq && id != deathReq && id != blocksReq && id != toolsReq) return; // old answer
            last = o.get("error").getAsString();
            lastOk = false;
            if (id == blocksReq) lookingUp = false;
            if (id == deathsReq) deaths = new JsonArray();
            return;
        }
        if (p.id() == playersReq) {
            players.clear();
            for (JsonElement e : o.getAsJsonArray("players")) players.add(e.getAsJsonObject());
        } else if (p.id() == detailReq) {
            detail = o;
        } else if (p.id() == deathsReq) {
            deaths = o.getAsJsonArray("deaths");
            deathsOf = str(o, "name");
            deathScroll = 0;
        } else if (p.id() == deathReq) {
            deathItems = p.items();
        } else if (p.id() == blocksReq) {
            blocks = o;
            blockScroll = 0;
            lookingUp = false;
        } else if (p.id() == toolsReq) {
            tools = o;
        }
    }

    void onResult(AdminNet.Result p) {
        last = p.text().isEmpty() ? (p.ok() ? "Done." : "Not done.") : p.text();
        lastOk = p.ok();
        if (!p.extra().isEmpty()) {
            JsonObject x = JsonParser.parseString(p.extra()).getAsJsonObject();
            if ("grave".equals(str(x, "card"))) {
                cardData = x;
                card = Card.GRAVE;
            }
        }
        // show the new state
        playersReq = AdminClient.query("players");
        if (selected != null) detailReq = AdminClient.query("player", selected);
        if (page == 1 && selected != null) deathsReq = AdminClient.query("deaths", selected);
        if (page == 3) toolsReq = AdminClient.query("tools");
    }

    // ---- actions -------------------------------------------------------------------------------------

    private boolean can(String action) {
        AdminActions.Spec s = AdminActions.ALL.get(action);
        if (s == null || s.level() > level) return false;
        return s.mod().isEmpty() || (mods.has(s.mod()) && mods.get(s.mod()).getAsBoolean());
    }

    private void act(String action, String... args) {
        last = "Working...";
        lastOk = true;
        AdminClient.act(action, args);
    }

    private void select(String name) {
        selected = name;
        detail = null;
        detailReq = AdminClient.query("player", name);
        if (page == 1) loadDeaths();
    }

    private void loadDeaths() {
        deaths = null;
        selDeath = null;
        deathItems = List.of();
        if (selected != null) deathsReq = AdminClient.query("deaths", selected);
    }

    private void setPage(int p) {
        page = p;
        focus = Field.NONE;
        playersReq = AdminClient.query("players");
        if (p == 1 && selected != null && !selected.equals(deathsOf)) loadDeaths();
        if (p == 3) toolsReq = AdminClient.query("tools");
    }

    private void lookUp() {
        lookingUp = true;
        blocks = null;
        blocksReq = AdminClient.query("blocks", where, radius, hours, what, blockPlayer);
    }

    private void ask(String title, String text, String button, Runnable then) {
        confirmTitle = title;
        confirmText = text;
        confirmButton = button;
        confirm = then;
        card = Card.CONFIRM;
    }

    private void openCard(Card c) {
        card = c;
        choice = "";
        reason = "";
        focus = c == Card.MUTE || c == Card.KICK || c == Card.BAN ? Field.REASON : Field.NONE;
    }

    private void closeCard() {
        card = Card.NONE;
        focus = Field.NONE;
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
    public void tick() {
        ticks++;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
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
        hovered = ItemStack.EMPTY;
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1);
        draw(g);
        g.pose().popPose();
    }

    private void draw(GuiGraphics g) {
        boolean modal = card != Card.NONE;
        int realX = mx, realY = my;
        if (modal) mx = my = -9999;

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
        g.drawString(font, "operator level " + level, x + font.width(bold(title.getString())) + 8, y + 4, CHALK_DIM, false);
        int bx = x + w - (font.width("Done") + 12);
        button(g, bx, y, "Done", CREAM, true, this::onClose);
        int fx = bx - 4 - (font.width("Full backup window") + 12);
        button(g, fx, y, "Full backup window", CREAM, can("ib_open"), () -> act("ib_open"));
        field(g, fx - 134, y, 130, search, "Find a player...", Field.SEARCH);
        g.fill(x, y + 20, x + w, y + 21, BOARD_LINE);
        y += 27;
        h -= 27;

        int left = 112;
        drawLeft(g, x, y, left, h);
        int px = x + left + 8, pw = w - left - 8;
        int resultY = y + h - 16;
        switch (page) {
            case 0 -> drawPlayers(g, px, y, pw, resultY - y - 4);
            case 1 -> drawDeaths(g, px, y, pw, resultY - y - 4);
            case 2 -> drawBlocks(g, px, y, pw, resultY - y - 4);
            default -> drawTools(g, px, y, pw, resultY - y - 4);
        }
        g.fill(px, resultY, px + pw, resultY + 16, BOARD_DARK);
        g.fill(px, resultY, px + pw, resultY + 1, BOARD_LINE);
        g.drawString(font, "Last result:", px + 4, resultY + 4, YELLOW, false);
        g.drawString(font, clip(last, pw - font.width("Last result: ") - 8), px + 4 + font.width("Last result: "), resultY + 4, lastOk ? CHALK_DIM : BAD_TEXT, false);
        hit(px, resultY, pw, 16, () -> {});

        if (modal) {
            mx = realX;
            my = realY;
            hits.clear();
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            g.fill(0, 0, vw, vh, 0x80000000);
            hit(0, 0, vw, vh, () -> {});
            drawCard(g);
            g.pose().popPose();
        }
        if (!hovered.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.renderTooltip(font, hovered, mx, my);
            g.pose().popPose();
        }
    }

    // ---- left column ---------------------------------------------------------------------------------

    private void drawLeft(GuiGraphics g, int x, int y, int w, int h) {
        g.drawString(font, "Pages", x + 2, y, YELLOW, false);
        for (int i = 0; i < PAGES.length; i++) {
            int py = y + 12 + i * 13;
            boolean on = i == page, over = in(x, py, w, 12);
            if (on || over) g.fill(x, py, x + w, py + 12, on ? BOARD_LINE : BOARD_DARK);
            g.fill(x + 2, py + 2, x + 10, py + 10, INK);
            g.fill(x + 3, py + 3, x + 9, py + 9, PAGE_COL[i]);
            g.drawString(font, PAGES[i], x + 14, py + 2, on ? YELLOW : CHALK, false);
            int p = i;
            hit(x, py, w, 12, () -> setPage(p));
        }
        int cy = y + 74, bottom = y + h;
        g.fill(x, cy, x + w, bottom, CREAM);
        g.fill(x, bottom - 2, x + w, bottom, CREAM_DARK);
        g.fill(x + w / 2 - 3, cy - 2, x + w / 2 + 3, cy + 3, RED);
        g.drawString(font, "Good to know", x + 6, cy + 8, RED, false);
        int ty = cy + 22;
        for (String para : NOTES[page]) {
            for (var line : font.split(Component.literal(para), w - 12)) {
                if (ty > bottom - 12) break;
                g.drawString(font, line, x + 6, ty, INK, false);
                ty += 10;
            }
            ty += 6;
        }
    }

    // ---- player list (pages 0 and 1) -----------------------------------------------------------------

    private List<JsonObject> visiblePlayers() {
        List<JsonObject> out = new ArrayList<>();
        String q = search.toLowerCase(Locale.ROOT);
        for (JsonObject p : players) {
            if (!showOffline && !p.get("online").getAsBoolean()) continue;
            if (!q.isEmpty() && !str(p, "name").toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(p);
        }
        return out;
    }

    private void drawPlayerList(GuiGraphics g, int x, int y, int w, int h) {
        long online = players.stream().filter(p -> p.get("online").getAsBoolean()).count();
        g.drawString(font, "Players", x + 2, y, YELLOW, false);
        String n = online + " online";
        g.drawString(font, n, x + w - font.width(n) - 2, y, CHALK_DIM, false);
        List<JsonObject> list = visiblePlayers();
        int rows = Math.max(1, (h - 32) / 14);
        listScroll = Mth.clamp(listScroll, 0, Math.max(0, list.size() - rows));
        for (int i = 0; i < rows && listScroll + i < list.size(); i++) {
            JsonObject p = list.get(listScroll + i);
            int ry = y + 12 + i * 14;
            String name = str(p, "name");
            boolean sel = name.equals(selected), on = p.get("online").getAsBoolean(), over = in(x, ry - 1, w, 13);
            if (sel || over) g.fill(x, ry - 1, x + w, ry + 12, sel ? BOARD_LINE : BOARD_DARK);
            PlayerFaceRenderer.draw(g, skin(str(p, "uuid")), x + 3, ry + 1, 10);
            g.drawString(font, clip(name, w - 30), x + 17, ry + 2, sel ? YELLOW : on ? CHALK : CHALK_DIM, false);
            g.fill(x + w - 8, ry + 3, x + w - 3, ry + 8, on ? GREEN : FADED_DARK);
            hit(x, ry - 1, w, 13, () -> select(name));
        }
        if (list.isEmpty()) g.drawString(font, players.isEmpty() ? "Loading..." : "Nobody found.", x + 4, y + 14, CHALK_DIM, false);
        if (list.size() > rows) scrollbar(g, x + w + 1, y + 12, rows * 14, listScroll, rows, list.size());
        chip(g, x, y + h - 14, "Show offline", showOffline, () -> showOffline = !showOffline);
    }

    private PlayerSkin skin(String uuid) {
        UUID id;
        try {
            id = UUID.fromString(uuid);
        } catch (IllegalArgumentException e) {
            return DefaultPlayerSkin.get(new UUID(0, 0));
        }
        PlayerInfo info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(id);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(id);
    }

    // ---- page 0: players -----------------------------------------------------------------------------

    private void drawPlayers(GuiGraphics g, int x, int y, int w, int h) {
        int lw = 124;
        drawPlayerList(g, x, y, lw, h);
        int dx = x + lw + 10, dw = w - lw - 10;
        g.fill(dx - 5, y - 2, dx - 4, y + h, BOARD_LINE);
        if (selected == null) {
            g.drawString(font, "Pick a player on the left.", dx, y + 4, CHALK_DIM, false);
            return;
        }
        boolean online = detail != null && detail.get("online").getAsBoolean();
        String uuid = detail != null ? str(detail, "uuid") : players.stream().filter(p -> str(p, "name").equals(selected)).map(p -> str(p, "uuid")).findFirst().orElse("");
        PlayerFaceRenderer.draw(g, skin(uuid), dx, y, 24);
        g.drawString(font, bold(selected), dx + 30, y + 1, CHALK, false);
        if (detail != null) {
            String l1 = (online ? "Online" : "Offline") + (detail.has("where") ? "   " + str(detail, "where") : "");
            String l2 = (detail.get("op").getAsInt() > 0 ? "Operator level " + detail.get("op").getAsInt() + "   " : "")
                    + (detail.has("health") ? "Health " + str(detail, "health") : "");
            g.drawString(font, clip(l1, dw - 30), dx + 30, y + 13, CHALK_DIM, false);
            g.drawString(font, clip(l2, dw - 30), dx + 30, y + 23, CHALK_DIM, false);
            if (detail.has("ban")) g.drawString(font, clip(str(detail, "ban"), dw), dx, y + 30, BAD_TEXT, false);
        }
        int gy = y + 42;
        String n = selected;
        boolean jailed = detail != null && detail.has("jailed") && detail.get("jailed").getAsBoolean();
        if (jailed) g.drawString(font, "In jail", dx + dw - font.width("In jail"), y + 1, BAD_TEXT, false);
        gy = group(g, dx, gy, dw, "Look and go", new Btn("Inventory", "invsee", true, () -> act("invsee", n)),
                new Btn("Ender chest", "ender", true, () -> act("ender", n)),
                new Btn(online ? "Teleport there" : "Go to last spot", "goto", true, () -> act("goto", n)),
                new Btn("Who is near", "near", online, () -> act("near", n)));
        gy = group(g, dx, gy, dw, "Discipline", new Btn("!Mute...", "mute", online, () -> openCard(Card.MUTE)),
                new Btn("Unmute", "unmute", online, () -> act("unmute", n)),
                new Btn("!Kick...", "kick", online, () -> openCard(Card.KICK)),
                new Btn("!Ban...", "ban", true, () -> openCard(Card.BAN)),
                new Btn("Unban", "unban", detail != null && detail.has("ban"), () -> act("unban", n)),
                new Btn("!Jail...", "jail", online && !jailed, () -> openCard(Card.JAIL)),
                new Btn("Release", "release", jailed || !online, () -> act("release", n)));
        boolean fly = detail != null && detail.has("fly") && detail.get("fly").getAsBoolean();
        gy = group(g, dx, gy, dw, "Help", new Btn("Heal", "heal", online, () -> act("heal", n)),
                new Btn("Feed", "feed", online, () -> act("feed", n)),
                new Btn("Put out fire", "extinguish", online, () -> act("extinguish", n)),
                new Btn("Send to spawn", "spawn", online, () -> act("spawn", n)),
                new Btn(fly ? "Fly: on" : "Fly: off", "fly", online, () -> act("fly", n)));
        group(g, dx, gy, dw, "Ranks and join", new Btn("VIP: give", "rank_add", true, () -> act("rank_add", n, "vip")),
                new Btn("VIP: take", "rank_remove", true, () -> act("rank_remove", n, "vip")),
                new Btn("Admin: give", "rank_add", true, () -> act("rank_add", n, "admin")),
                new Btn("Admin: take", "rank_remove", true, () -> act("rank_remove", n, "admin")),
                new Btn("Whitelist: cracked", "whitelist", true, () -> act("whitelist", n, "OFFLINE")),
                new Btn("Whitelist: premium", "whitelist", true, () -> act("whitelist", n, "ONLINE")));
    }

    private record Btn(String label, String action, boolean ok, Runnable run) {}

    /** A heading with a row of buttons; wraps to more rows. Returns the y below it. */
    private int group(GuiGraphics g, int x, int y, int w, String heading, Btn... buttons) {
        g.drawString(font, heading, x, y, YELLOW, false);
        int bx = x, by = y + 11;
        for (Btn b : buttons) {
            String label = b.label.startsWith("!") ? b.label.substring(1) : b.label;
            int bw = font.width(label) + 12;
            if (bx + bw > x + w && bx > x) {
                bx = x;
                by += 21;
            }
            bx = button(g, bx, by, label, b.label.startsWith("!") ? SURE : CREAM, b.ok && can(b.action), b.run);
        }
        return by + 25;
    }

    // ---- page 1: deaths ------------------------------------------------------------------------------

    private void drawDeaths(GuiGraphics g, int x, int y, int w, int h) {
        int lw = 104;
        drawPlayerList(g, x, y, lw, h);
        int dx = x + lw + 10;
        int pvx = x + w - 186, dw = pvx - dx - 10;
        g.fill(dx - 5, y - 2, dx - 4, y + h, BOARD_LINE);
        if (selected == null) {
            g.drawString(font, "Pick a player on the left.", dx, y + 4, CHALK_DIM, false);
            return;
        }
        if (!can("death_restore")) {
            g.drawString(font, "Needs the Gravestone mod and operator level 2.", dx, y + 4, CHALK_DIM, false);
            return;
        }
        g.drawString(font, clip("Deaths of " + selected, dw), dx, y, YELLOW, false);
        if (deaths == null) {
            g.drawString(font, "Loading...", dx, y + 14, CHALK_DIM, false);
            return;
        }
        if (deaths.isEmpty()) g.drawString(font, "No deaths in the last 30 days.", dx, y + 14, CHALK_DIM, false);
        int rows = Math.max(1, (h - 24) / 34);
        deathScroll = Mth.clamp(deathScroll, 0, Math.max(0, deaths.size() - rows));
        for (int i = 0; i < rows && deathScroll + i < deaths.size(); i++) {
            JsonObject d = deaths.get(deathScroll + i).getAsJsonObject();
            int ry = y + 12 + i * 34;
            boolean sel = selDeath != null && str(selDeath, "id").equals(str(d, "id")), over = in(dx, ry, dw, 31);
            g.fill(dx, ry, dx + dw, ry + 31, sel ? BOARD_LINE : over ? 0xFF2A5341 : BOARD_DARK);
            g.drawString(font, when(d.get("time").getAsLong()) + "   " + d.get("stacks").getAsInt() + " stacks", dx + 4, ry + 3, sel ? YELLOW : CHALK, false);
            g.drawString(font, clip(str(d, "where"), dw - 8), dx + 4, ry + 12, CHALK_DIM, false);
            boolean grave = d.has("grave"), unknown = d.has("unknown");
            g.fill(dx + 4, ry + 22, dx + 10, ry + 28, grave ? RED : unknown ? YELLOW : FADED);
            g.drawString(font, clip(grave ? "Grave still there" : unknown ? "Grave: area not loaded" : "No grave: items probably collected", dw - 16),
                    dx + 13, ry + 21, grave ? BAD_TEXT : CHALK_DIM, false);
            hit(dx, ry, dw, 31, () -> {
                selDeath = d;
                deathItems = List.of();
                deathReq = AdminClient.query("death", str(d, "id"));
            });
        }
        if (deaths.size() > rows) scrollbar(g, dx + dw + 1, y + 12, rows * 34, deathScroll, rows, deaths.size());

        // preview
        g.drawString(font, "Items just before death", pvx, y, YELLOW, false);
        if (selDeath == null) {
            g.drawString(font, "Pick a death.", pvx, y + 14, CHALK_DIM, false);
            return;
        }
        int gy = y + 12;
        for (int i = 0; i < 36; i++) {
            int sx = pvx + (i % 9) * 18, sy = i < 9 ? gy + 3 * 18 + 4 : gy + ((i - 9) / 9) * 18;
            slot(g, sx, sy, i < deathItems.size() ? deathItems.get(i) : ItemStack.EMPTY);
        }
        for (int i = 0; i < 4; i++) slot(g, pvx + 166, gy + i * 18, 39 - i < deathItems.size() ? deathItems.get(39 - i) : ItemStack.EMPTY);
        slot(g, pvx + 166, gy + 4 * 18 + 4, 40 < deathItems.size() ? deathItems.get(40) : ItemStack.EMPTY);
        int extra = Math.max(0, deathItems.size() - 41);
        String info = selDeath.get("stacks").getAsInt() + " stacks, " + selDeath.get("xp").getAsInt() + " xp" + (extra > 0 ? ", " + extra + " in mod slots" : "");
        g.drawString(font, clip(info, 160), pvx, gy + 4 * 18 + 10, CHALK_DIM, false);
        int by = gy + 4 * 18 + 24;
        String id = str(selDeath, "id"), n = selected;
        boolean online = players.stream().anyMatch(p -> str(p, "name").equals(n) && p.get("online").getAsBoolean());
        button(g, pvx, by, online ? "Restore this death..." : "Restore (must be online)", SURE, online && can("death_restore"), () -> ask("Restore this death?",
                n + "'s inventory is replaced by the items of this death. Anything " + n + " carries now is lost.", "Restore", () -> act("death_restore", id, n)));
        int b2 = button(g, pvx, by + 21, "Copy items to me", CREAM, can("death_copy"), () -> act("death_copy", id));
        button(g, b2, by + 21, selDeath.has("grave") ? "Go to grave" : "Go to spot", CREAM, can("death_goto"), () -> act("death_goto", id));
    }

    private void slot(GuiGraphics g, int x, int y, ItemStack stack) {
        g.fill(x, y, x + 18, y + 18, 0xFF373737);
        g.fill(x + 1, y + 1, x + 18, y + 18, 0xFFFFFFFF);
        g.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
        if (stack.isEmpty()) return;
        g.renderItem(stack, x + 1, y + 1);
        g.renderItemDecorations(font, stack, x + 1, y + 1);
        if (in(x, y, 18, 18)) hovered = stack;
    }

    // ---- page 2: block history -----------------------------------------------------------------------

    private void drawBlocks(GuiGraphics g, int x, int y, int w, int h) {
        int cx, endY = y + h;
        g.drawString(font, "Where", x, y + 3, CHALK_DIM, false);
        cx = chip(g, x + 46, y, "Around me", where.equals("me"), () -> where = "me");
        chip(g, cx, y, "Block I look at", where.equals("look"), () -> where = "look");
        y += 16;
        g.drawString(font, "Radius", x, y + 3, CHALK_DIM, false);
        cx = x + 46;
        for (String r : new String[]{"5", "10", "25", "50", "100"}) cx = chip(g, cx, y, r, radius.equals(r), () -> radius = r);
        y += 16;
        g.drawString(font, "Time", x, y + 3, CHALK_DIM, false);
        cx = x + 46;
        String[][] times = {{"1", "1 h"}, {"6", "6 h"}, {"24", "1 day"}, {"168", "7 days"}, {"720", "30 days"}};
        for (String[] t : times) cx = chip(g, cx, y, t[1], hours.equals(t[0]), () -> hours = t[0]);
        y += 16;
        g.drawString(font, "What", x, y + 3, CHALK_DIM, false);
        cx = x + 46;
        String[][] whats = {{"all", "All"}, {"broke", "Broke"}, {"placed", "Placed"}, {"chests", "Chests"}, {"items", "Dropped / picked up"}};
        for (String[] t : whats) cx = chip(g, cx, y, t[1], what.equals(t[0]), () -> what = t[0]);
        y += 16;
        g.drawString(font, "Player", x, y + 3, CHALK_DIM, false);
        field(g, x + 46, y - 2, 110, blockPlayer, "Anyone", Field.BLOCK_PLAYER);
        int bx = button(g, x + 162, y - 2, lookingUp ? "Looking..." : "Look up", CREAM, !lookingUp && can("gl_inspect"), this::lookUp);
        button(g, bx, y - 2, inspect ? "Inspect mode: on" : "Inspect mode: off", inspect ? YELLOW : CREAM, can("gl_inspect"), () -> {
            inspect = !inspect;
            act("gl_inspect");
        });
        y += 22;
        int top = y, bottom = Math.max(top + 40, endY - 22);
        g.fill(x - 4, top, x + w, bottom, BOARD_DARK);
        g.fill(x - 4, top, x + w, top + 1, BOARD_LINE);
        if (blocks == null) {
            g.drawString(font, lookingUp ? "Looking up..." : "Pick the filters, then Look up.", x, top + 4, CHALK_DIM, false);
        } else {
            JsonArray rows = blocks.getAsJsonArray("rows");
            int count = blocks.get("count").getAsInt();
            g.drawString(font, count + (count == 1 ? " change" : " changes") + " in " + radius + " blocks of " + str(blocks, "center") + ", last " + label(times, hours),
                    x, top + 4, YELLOW, false);
            int lines = Math.max(1, (bottom - top - 18) / 11);
            blockScroll = Mth.clamp(blockScroll, 0, Math.max(0, rows.size() - lines));
            for (int i = 0; i < lines && blockScroll + i < rows.size(); i++) {
                JsonObject r = rows.get(blockScroll + i).getAsJsonObject();
                int ry = top + 16 + i * 11;
                String kind = str(r, "kind");
                g.fill(x, ry + 1, x + 6, ry + 7, kind.equals("remove") ? RED : kind.equals("add") ? GREEN : YELLOW);
                String pos = str(r, "pos");
                g.drawString(font, clip(str(r, "text"), w - font.width(pos) - 24), x + 10, ry, CHALK, false);
                g.drawString(font, pos, x + w - 6 - font.width(pos), ry, CHALK_DIM, false);
            }
            if (rows.size() > lines) scrollbar(g, x + w - 3, top + 16, lines * 11, blockScroll, lines, rows.size());
            if (count > rows.size()) g.drawString(font, "Showing the newest " + rows.size() + ".", x + w - 120, top + 4, CHALK_DIM, false);
        }
        int by = bottom + 5;
        boolean haveResult = blocks != null && blocks.get("count").getAsInt() > 0;
        int b = button(g, x - 4, by, haveResult ? "Roll back these " + blocks.get("count").getAsInt() + "..." : "Roll back...", SURE,
                haveResult && !str(blocks, "what").equals("items") && can("gl_rollback"), () -> card = Card.ROLLBACK);
        button(g, b, by, "Undo last rollback", CREAM, can("gl_undo"), () -> ask("Undo the last rollback?",
                "Everything the last rollback changed goes back the way it was before the rollback.", "Undo", () -> act("gl_undo")));
    }

    private static String label(String[][] options, String key) {
        for (String[] o : options) if (o[0].equals(key)) return o[1];
        return key;
    }

    // ---- page 3: server tools ------------------------------------------------------------------------

    private void drawTools(GuiGraphics g, int x, int y, int w, int h) {
        if (tools == null) {
            g.drawString(font, "Loading...", x, y + 4, CHALK_DIM, false);
            return;
        }
        int half = (w - 6) / 2, rx = x + half + 6;
        String sel = selected;
        // backups
        List<String> b = new ArrayList<>();
        b.add(tools.has("lastBackup") ? "Last backup: " + when(tools.get("lastBackup").getAsLong()) : "No backup yet");
        String cron = str(tools, "backupCron");
        b.add((cron.startsWith("0 */30") ? "Every 30 minutes" : cron.isEmpty() ? "" : "Schedule: " + cron) + (tools.has("backupKeep") ? ", " + str(tools, "backupKeep") + " kept" : ""));
        card(g, x, y, half, 100, "Backups", b, new Btn("Back up now", "backup_now", true, () -> act("backup_now")));
        // guard
        JsonArray guards = tools.getAsJsonArray("guards");
        List<String> gl = new ArrayList<>();
        if (guards.isEmpty()) gl.add("No guard in loaded areas");
        for (int i = 0; i < Math.min(1, guards.size()); i++) {
            JsonObject gd = guards.get(i).getAsJsonObject();
            int d = gd.get("distance").getAsInt();
            gl.add(str(gd, "where") + (d >= 0 ? ", " + d + " blocks away" : ""));
        }
        card(g, rx, y, half, 100, "Pak Suharto, gate guard", gl, new Btn("Place here", "guard_place", true, () -> act("guard_place")),
                new Btn("Remove nearest", "guard_remove", !guards.isEmpty(), () -> ask("Remove the nearest guard?",
                        "Takes away the guard closest to you (up to 64 blocks).", "Remove", () -> act("guard_remove"))),
                new Btn("Reload settings", "guard_reload", true, () -> act("guard_reload")),
                new Btn("Set cell here", "jail_set", true, () -> ask("Make this the jail cell?",
                        "Prisoners are kept near the spot where you stand now.", "Set cell", () -> act("jail_set"))),
                new Btn("Who is in jail", "jail_list", true, () -> act("jail_list")));
        // newsletter
        List<String> nl = new ArrayList<>();
        nl.add("Issue " + str(tools, "issue"));
        JsonArray uns = tools.getAsJsonArray("unsigned");
        List<String> names = new ArrayList<>();
        uns.forEach(e -> names.add(e.getAsString()));
        nl.add(tools.get("signed").getAsInt() + " signed. Online, not signed: " + (names.isEmpty() ? "nobody" : String.join(", ", names)));
        int ny = y + 106;
        card(g, x, ny, half, 108, "Newsletter (rules letter)", nl,
                new Btn("Edit letter", "news_edit", true, () -> minecraft.setScreen(new NewsletterEditorScreen(this))),
                new Btn("Send now", "news_send", sel != null, () -> act("news_send", sel)),
                new Btn("Ask again", "news_reset", sel != null, () -> act("news_reset", sel)),
                new Btn("!Ask everyone again", "news_resetall", true, () -> ask("Ask everyone to sign again?",
                        "Clears every signature of this issue. Pak Suharto visits every player again.", "Ask everyone", () -> act("news_resetall"))),
                new Btn("Status", "news_status", true, () -> act("news_status")),
                new Btn("Reload file", "news_reload", true, () -> act("news_reload")));
        // online
        JsonArray on = tools.getAsJsonArray("online");
        List<String> ol = new ArrayList<>();
        ol.add(on.size() + " of " + tools.get("max").getAsInt() + " online   TPS " + String.format(Locale.ROOT, "%.1f", tools.get("tps").getAsDouble()));
        List<String> onNames = new ArrayList<>();
        on.forEach(e -> onNames.add(e.getAsString()));
        for (var line : font.split(Component.literal(String.join(", ", onNames)), half - 12)) {
            if (ol.size() >= 2) break;
            StringBuilder sb = new StringBuilder();
            line.accept((i, style, cp) -> {
                sb.appendCodePoint(cp);
                return true;
            });
            ol.add(sb.toString());
        }
        int oy = ny + 114;
        card(g, x, oy, half, Math.max(60, y + h - oy), "Who is online", ol, new Btn("Open Players page", "goto", true, () -> setPage(0)));
        // events
        int ey = y + 106, eh = y + h - ey;
        g.fill(rx, ey, rx + half, ey + eh, BOARD_DARK);
        g.fill(rx, ey, rx + half, ey + 1, BOARD_LINE);
        g.drawString(font, "Legendary events", rx + 6, ey + 5, YELLOW, false);
        int ry = ey + 18;
        for (JsonElement e : tools.getAsJsonArray("events")) {
            if (ry > ey + eh - 44) break;
            JsonObject ev = e.getAsJsonObject();
            boolean run = ev.has("left");
            String id = str(ev, "id");
            String label = run ? "Stop" : "Start";
            int bw = font.width(label) + 12;
            g.drawString(font, clip(str(ev, "name"), half - bw - 20), rx + 6, ry + 4, run ? 0xFF8EE07E : CHALK, false);
            if (run) {
                String left = "on, " + duration(ev.get("left").getAsLong()) + " left";
                int lx = rx + 6 + font.width(str(ev, "name")) + 8;
                if (lx + font.width(left) < rx + half - bw - 10) g.drawString(font, left, lx, ry + 4, CHALK_DIM, false);
            }
            button(g, rx + half - 6 - bw, ry, label, run ? SURE : CREAM, can(run ? "event_stop" : "event_start"),
                    () -> act(run ? "event_stop" : "event_start", id));
            ry += 20;
        }
        int gb = button(g, rx + 6, ey + eh - 22, "Give a legendary...", CREAM, can("legend_give") && sel != null, () -> openCard(Card.GIVE));
        button(g, gb, ey + eh - 22, "Winners", CREAM, can("winners"), () -> act("winners"));
        if (sel == null) g.drawString(font, "Pick a player first", rx + 6, ey + eh - 32, CHALK_DIM, false);
    }

    private void card(GuiGraphics g, int x, int y, int w, int h, String title, List<String> lines, Btn... buttons) {
        g.fill(x, y, x + w, y + h, BOARD_DARK);
        g.fill(x, y, x + w, y + 1, BOARD_LINE);
        g.drawString(font, title, x + 6, y + 5, YELLOW, false);
        int ty = y + 18;
        for (String l : lines) {
            g.drawString(font, clip(l, w - 12), x + 6, ty, CHALK_DIM, false);
            ty += 10;
        }
        List<List<Btn>> rows = new ArrayList<>();
        int used = w;
        for (Btn b : buttons) {
            int bw = font.width(b.label.replace("!", "")) + 16;
            if (used + bw > w - 6) {
                rows.add(new ArrayList<>());
                used = 6;
            }
            rows.get(rows.size() - 1).add(b);
            used += bw;
        }
        int by = y + h - 22 - (rows.size() - 1) * 21;
        for (List<Btn> row : rows) {
            int bx = x + 6;
            for (Btn b : row) {
                String label = b.label.startsWith("!") ? b.label.substring(1) : b.label;
                bx = button(g, bx, by, label, b.label.startsWith("!") ? SURE : CREAM, b.ok && (b.action.equals("goto") || can(b.action)), b.run);
            }
            by += 21;
        }
    }

    // ---- cards ---------------------------------------------------------------------------------------

    private void drawCard(GuiGraphics g) {
        String n = selected == null ? "" : selected;
        switch (card) {
            case MUTE -> {
                int[] c = cardBox(g, 220, 104, "Mute " + n);
                g.drawString(font, "For how long?", c[0] + 8, c[1] + 22, INK_DIM, false);
                int qx = c[0] + 8;
                String[][] opts = {{"10m", "10 min"}, {"1h", "1 h"}, {"1d", "1 day"}, {"*", "Until unmuted"}};
                for (String[] o : opts) qx = inkChip(g, qx, c[1] + 33, o[1], choice.equals(o[0]), () -> choice = o[0]);
                reasonField(g, c[0] + 8, c[1] + 50, c[2] - 16);
                int b = button(g, c[0] + 8, c[1] + c[3] - 24, "Mute", SURE, !choice.isEmpty(), () -> {
                    act("mute", n, choice, reason);
                    closeCard();
                });
                button(g, b, c[1] + c[3] - 24, "Cancel", CREAM, true, this::closeCard);
            }
            case KICK -> {
                int[] c = cardBox(g, 220, 84, "Kick " + n);
                reasonField(g, c[0] + 8, c[1] + 26, c[2] - 16);
                int b = button(g, c[0] + 8, c[1] + c[3] - 24, "Kick", SURE, true, () -> {
                    act("kick", n, reason);
                    closeCard();
                });
                button(g, b, c[1] + c[3] - 24, "Cancel", CREAM, true, this::closeCard);
            }
            case BAN -> {
                int[] c = cardBox(g, 220, 104, "Ban " + n);
                g.drawString(font, "For how long?", c[0] + 8, c[1] + 22, INK_DIM, false);
                int qx = c[0] + 8;
                String[][] opts = {{"1", "1 day"}, {"7", "7 days"}, {"30", "30 days"}, {"0", "For good"}};
                for (String[] o : opts) qx = inkChip(g, qx, c[1] + 33, o[1], choice.equals(o[0]), () -> choice = o[0]);
                reasonField(g, c[0] + 8, c[1] + 50, c[2] - 16);
                int b = button(g, c[0] + 8, c[1] + c[3] - 24, "Ban", SURE, !choice.isEmpty(), () -> {
                    act("ban", n, choice, reason);
                    closeCard();
                });
                button(g, b, c[1] + c[3] - 24, "Cancel", CREAM, true, this::closeCard);
            }
            case GRAVE -> {
                int[] c = cardBox(g, 290, 118, "The grave is still there");
                String who = str(cardData, "name");
                int ty = text(g, who + "'s grave at " + str(cardData, "grave") + " (" + str(cardData, "dim") + ") still holds " + str(cardData, "stacks")
                        + " stacks. If you restore now, the player gets them back AND the grave keeps them: the items exist twice.", c[0] + 8, c[1] + 24, c[2] - 16, INK);
                text(g, "Go there and break or empty the grave first.", c[0] + 8, ty + 4, c[2] - 16, INK_DIM);
                String death = str(cardData, "death");
                int b = button(g, c[0] + 8, c[1] + c[3] - 24, "Go to grave", CREAM, can("death_goto"), () -> {
                    act("death_goto", death);
                    closeCard();
                });
                b = button(g, b, c[1] + c[3] - 24, "Restore anyway", SURE, true, () -> {
                    act("death_restore", death, who, "force");
                    closeCard();
                });
                button(g, b, c[1] + c[3] - 24, "Cancel", CREAM, true, this::closeCard);
            }
            case ROLLBACK -> {
                int[] c = cardBox(g, 290, 112, "Roll back?");
                String whatText = switch (str(blocks, "what")) {
                    case "broke", "placed" -> "blocks (breaks and placements)";
                    case "chests" -> "chest contents";
                    default -> "blocks and chest contents";
                };
                String who = str(blocks, "player").isEmpty() ? "anyone" : str(blocks, "player");
                int ty = text(g, "Puts back " + whatText + " changed by " + who + " within " + str(blocks, "radius") + " blocks of " + str(blocks, "center")
                        + " in the last " + label(new String[][]{{"1", "hour"}, {"6", "6 hours"}, {"24", "day"}, {"168", "7 days"}, {"720", "30 days"}}, str(blocks, "hours")) + ".",
                        c[0] + 8, c[1] + 24, c[2] - 16, INK);
                text(g, "Blocks come back facing the default way. Undo last rollback takes it back.", c[0] + 8, ty + 4, c[2] - 16, INK_DIM);
                int b = button(g, c[0] + 8, c[1] + c[3] - 24, "Roll back", SURE, true, () -> {
                    // exactly what was looked up, not what the chips say now
                    act("gl_rollback", str(blocks, "center"), str(blocks, "radius"), str(blocks, "hours"), str(blocks, "what"), str(blocks, "player"), str(blocks, "dim"));
                    closeCard();
                });
                button(g, b, c[1] + c[3] - 24, "Cancel", CREAM, true, this::closeCard);
            }
            case CONFIRM -> {
                int[] c = cardBox(g, 260, 84, confirmTitle);
                text(g, confirmText, c[0] + 8, c[1] + 24, c[2] - 16, INK);
                int b = button(g, c[0] + 8, c[1] + c[3] - 24, confirmButton, SURE, true, () -> {
                    closeCard();
                    confirm.run();
                });
                button(g, b, c[1] + c[3] - 24, "Cancel", CREAM, true, this::closeCard);
            }
            case JAIL -> {
                int[] c = cardBox(g, 240, 104, "Jail " + n);
                g.drawString(font, "For how long?", c[0] + 8, c[1] + 22, INK_DIM, false);
                int qx = c[0] + 8;
                String[][] opts = {{"5", "5 min"}, {"15", "15 min"}, {"60", "1 h"}, {"1440", "1 day"}};
                for (String[] o : opts) qx = inkChip(g, qx, c[1] + 33, o[1], choice.equals(o[0]), () -> choice = o[0]);
                text(g, "No bail: an admin arrest can't be bribed away.", c[0] + 8, c[1] + 52, c[2] - 16, INK_DIM);
                int b = button(g, c[0] + 8, c[1] + c[3] - 24, "Jail", SURE, !choice.isEmpty(), () -> {
                    act("jail", n, choice);
                    closeCard();
                });
                button(g, b, c[1] + c[3] - 24, "Cancel", CREAM, true, this::closeCard);
            }
            case GIVE -> {
                int[] c = cardBox(g, 260, 90, "Give a legendary to " + n);
                int qx = c[0] + 8, qy = c[1] + 26;
                if (tools != null) for (JsonElement e : tools.getAsJsonArray("weapons")) {
                    String k = e.getAsString();
                    if (qx + font.width(k) + 8 > c[0] + c[2] - 8) {
                        qx = c[0] + 8;
                        qy += 16;
                    }
                    qx = inkChip(g, qx, qy, k, choice.equals(k), () -> choice = k);
                }
                int b = button(g, c[0] + 8, c[1] + c[3] - 24, "Give", CREAM, !choice.isEmpty(), () -> {
                    act("legend_give", n, choice);
                    closeCard();
                });
                button(g, b, c[1] + c[3] - 24, "Cancel", CREAM, true, this::closeCard);
            }
            default -> {
            }
        }
    }

    /** Cream card in the middle; returns x, y, w, h. */
    private int[] cardBox(GuiGraphics g, int w, int h, String title) {
        int x = (vw - w) / 2, y = (vh - h) / 2;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, INK);
        g.fill(x, y, x + w, y + h, CREAM);
        g.fill(x, y + h - 2, x + w, y + h, CREAM_DARK);
        g.fill(x, y, x + w, y + 3, RED);
        g.drawString(font, bold(clip(title, w - 16)), x + 8, y + 9, INK, false);
        hit(x, y, w, h, () -> focus = card == Card.MUTE || card == Card.KICK || card == Card.BAN ? Field.REASON : Field.NONE);
        return new int[]{x, y, w, h};
    }

    private void reasonField(GuiGraphics g, int x, int y, int w) {
        g.drawString(font, "Reason (the player sees it):", x, y, INK_DIM, false);
        boolean f = focus == Field.REASON;
        g.fill(x, y + 9, x + w, y + 21, f ? INK : CREAM_DARK);
        g.fill(x + 1, y + 10, x + w - 1, y + 20, PALE);
        String shown = reason + (f && (ticks / 10) % 2 == 0 ? "_" : "");
        while (font.width(shown) > w - 8 && shown.length() > 1) shown = shown.substring(1);
        g.drawString(font, shown, x + 4, y + 11, INK, false);
        hit(x, y + 9, w, 12, () -> focus = Field.REASON);
    }

    private int text(GuiGraphics g, String s, int x, int y, int w, int color) {
        for (var line : font.split(Component.literal(s), w)) {
            g.drawString(font, line, x, y, color, false);
            y += 10;
        }
        return y;
    }

    // ---- widgets -------------------------------------------------------------------------------------

    private int button(GuiGraphics g, int x, int y, String label, int face, boolean enabled, Runnable run) {
        int w = font.width(label) + 12;
        boolean over = enabled && in(x, y, w, 17);
        g.fill(x, y, x + w, y + 17, enabled ? INK : FADED_DARK);
        g.fill(x + 1, y + 1, x + w - 1, y + 16, enabled ? 0xFFBFAE82 : FADED_DARK);
        g.fill(x + 1, y + 1, x + w - 1, y + 14, !enabled ? FADED : over ? 0xFFFFFFFF : face);
        g.drawString(font, label, x + (w - font.width(label) + 1) / 2, y + 4, enabled ? INK : FADED_DARK, false);
        if (enabled) hit(x, y, w, 17, () -> {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
            run.run();
        });
        return x + w + 4;
    }

    private int chip(GuiGraphics g, int x, int y, String label, boolean on, Runnable run) {
        int w = font.width(label) + 8;
        boolean over = in(x, y, w, 13);
        if (on) {
            g.fill(x, y, x + w, y + 13, INK);
            g.fill(x + 1, y + 1, x + w - 1, y + 12, YELLOW);
            g.drawString(font, label, x + 4, y + 3, INK, false);
        } else {
            g.fill(x, y, x + w, y + 13, over ? CHALK_DIM : BOARD_LINE);
            g.fill(x + 1, y + 1, x + w - 1, y + 12, BOARD);
            g.drawString(font, label, x + 4, y + 3, CHALK, false);
        }
        hit(x, y, w, 13, run);
        return x + w + 3;
    }

    private int inkChip(GuiGraphics g, int x, int y, String label, boolean on, Runnable run) {
        int w = font.width(label) + 8;
        g.fill(x, y, x + w, y + 13, INK);
        g.fill(x + 1, y + 1, x + w - 1, y + 12, on ? YELLOW : in(x, y, w, 13) ? 0xFFFFFFFF : PALE);
        g.drawString(font, label, x + 4, y + 3, INK, false);
        hit(x, y, w, 13, run);
        return x + w + 3;
    }

    private void field(GuiGraphics g, int x, int y, int w, String value, String hint, Field which) {
        boolean f = focus == which && card == Card.NONE;
        g.fill(x, y, x + w, y + 17, f ? YELLOW : CHALK_DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + 16, BOARD_DARK);
        boolean empty = value.isEmpty() && !f;
        g.drawString(font, empty ? hint : value + (f && (ticks / 10) % 2 == 0 ? "_" : ""), x + 5, y + 5, empty ? CHALK_DIM : CHALK, false);
        hit(x, y, w, 17, () -> focus = which);
    }

    private void scrollbar(GuiGraphics g, int x, int y, int h, int pos, int shown, int total) {
        g.fill(x, y, x + 2, y + h, 0x40000000);
        int bar = Math.max(8, h * shown / total), by = y + (h - bar) * pos / Math.max(1, total - shown);
        g.fill(x, by, x + 2, by + bar, YELLOW);
    }

    private void hit(int x, int y, int w, int h, Runnable run) {
        hits.add(new Hit(x, y, w, h, run));
    }

    private boolean in(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private String clip(String s, int w) {
        if (font.width(s) <= w) return s;
        while (s.length() > 1 && font.width(s + "...") > w) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private static Component bold(String s) {
        return Component.literal(s).withStyle(ChatFormatting.BOLD);
    }

    private static String str(JsonObject o, String key) {
        return o != null && o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
    }

    private static String when(long time) {
        Calendar now = Calendar.getInstance(), then = Calendar.getInstance();
        then.setTimeInMillis(time);
        boolean today = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR);
        return today ? "Today " + new SimpleDateFormat("HH:mm").format(new Date(time)) : new SimpleDateFormat("d MMM HH:mm", Locale.ENGLISH).format(new Date(time));
    }

    private static String duration(long ms) {
        long m = ms / 60000;
        return m >= 60 ? (m / 60) + " h " + (m % 60) + " m" : m + " m";
    }

    // ---- input ---------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return super.mouseClicked(x, y, button);
        double hx = x / scale, hy = y / scale;
        Field before = focus;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (hx >= h.x && hx < h.x + h.w && hy >= h.y && hy < h.y + h.h) {
                if (focus == before && before != Field.NONE && card == Card.NONE) focus = Field.NONE;
                h.run.run();
                return true;
            }
        }
        focus = Field.NONE;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        int d = sy > 0 ? -1 : 1;
        if (page == 2) blockScroll = Math.max(0, blockScroll + d * 3);
        else if (page == 1 && x / scale > vw / 2.0 - 120) deathScroll = Math.max(0, deathScroll + d);
        else listScroll = Math.max(0, listScroll + d);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (card != Card.NONE) closeCard();
            else if (focus != Field.NONE) focus = Field.NONE;
            else onClose();
            return true;
        }
        if (focus != Field.NONE) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                switch (focus) {
                    case SEARCH -> search = cut(search);
                    case REASON -> reason = cut(reason);
                    case BLOCK_PLAYER -> blockPlayer = cut(blockPlayer);
                    default -> {
                    }
                }
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (focus == Field.BLOCK_PLAYER && !lookingUp && can("gl_inspect")) lookUp();
                if (focus == Field.SEARCH) {
                    List<JsonObject> v = visiblePlayers();
                    if (v.size() >= 1) select(str(v.get(0), "name"));
                }
                focus = Field.NONE;
            }
            return true; // typing never triggers game keys
        }
        return super.keyPressed(key, scan, mods);
    }

    private static String cut(String s) {
        return s.isEmpty() ? s : s.substring(0, s.length() - 1);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        switch (focus) {
            case SEARCH -> {
                if (search.length() < 16 && (Character.isLetterOrDigit(c) || c == '_')) {
                    search += c;
                    listScroll = 0;
                }
            }
            case BLOCK_PLAYER -> {
                if (blockPlayer.length() < 16 && (Character.isLetterOrDigit(c) || c == '_')) blockPlayer += c;
            }
            case REASON -> {
                if (reason.length() < 100 && c >= ' ' && c != '§') reason += c;
            }
            default -> {
                return false;
            }
        }
        return true;
    }
}
