package dev.skm4.fair.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skm4.fair.FairNet;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/** The "Fair play" page inside the core's /admin panel, drawn in that panel's own colours. */
public final class FairPage {
    public static final String TITLE = "Fair play";
    public static final int TAB = 0xFF7E57C2;
    public static final String[] NOTES = {
        "Red: x-ray was really seen in the player's game, or a known x-ray file is there.",
        "Yellow: something that isn't in the SKM4 pack, or odd mining. Often harmless, so ask first.",
        "Nothing found is not proof: a tampered game can lie. The mining check can't be fooled that way.",
    };

    private static final int BOARD_LINE = -12619174;
    private static final int BOARD_DARK = -14464969;
    private static final int OVER = -14003391;
    private static final int CHALK = -855836;
    private static final int CHALK_DIM = -5652301;
    private static final int CREAM = -528426;
    private static final int RED = -2738388;
    private static final int RED_TEXT = -25974;
    private static final int YELLOW = -735934;
    private static final int SURE = -871000;
    private static final int GREEN = -10764470;
    private static final int GREY = -7363690;
    private static final int ROW = 24;

    private static JsonObject data = new JsonObject();
    private static String openKey = "";
    private static int scroll;
    private static int textScroll;
    private static boolean overText;
    private static int wait;

    private FairPage() {
    }

    // ---- packets ----

    /** The panel was just opened. */
    public static void fresh() {
        data = new JsonObject();
        openKey = "";
        scroll = 0;
        ask("");
    }

    public static void data(String json) {
        data = JsonParser.parseString(json).getAsJsonObject();
        String said = str(data, "said");
        if (!said.isEmpty() && Minecraft.getInstance().screen instanceof AdminPanel p) {
            p.fair$say(said, !data.has("bad"));
        }
    }

    public static void open(String player) {
        if (Minecraft.getInstance().screen instanceof AdminPanel p) {
            p.fair$openPage();
            if (!player.isEmpty()) {
                p.fair$select(player);
            }
        }
    }

    public static void selected(String player) {
        openKey = "";
        scroll = 0;
        textScroll = 0;
        overText = false;
        ask(player);
    }

    /** Keeps the page up to date while someone looks at it, so the answer to "Check now" shows up by itself. */
    public static void tick(AdminPanel p) {
        // The marks on the other pages may be a little behind.
        if (++wait >= (p.fair$onPage() ? 60 : 200)) {
            ask(p.fair$selected() == null || !p.fair$onPage() ? "" : p.fair$selected());
        }
    }

    private static void ask(String player) {
        wait = 0;
        PacketDistributor.sendToServer(new FairNet.PageAsk(player));
    }

    private static void act(AdminPanel p, String action, String player, String key) {
        p.fair$say("Working...", true);
        PacketDistributor.sendToServer(new FairNet.PageAct(action, player, key));
    }

    // ---- marks on the core's own pages ----

    /** 0 nothing, 1 yellow, 2 red. */
    public static int level(String player) {
        JsonObject people = data.getAsJsonObject("people");
        return people != null && people.has(player) ? people.getAsJsonObject(player).get("level").getAsInt() : 0;
    }

    public static void tabCount(GuiGraphics g, int x, int y, int w) {
        JsonObject people = data.getAsJsonObject("people");
        if (people == null) {
            return;
        }
        int n = 0;
        int worst = 0;
        for (var e : people.entrySet()) {
            int l = e.getValue().getAsJsonObject().get("level").getAsInt();
            n += l > 0 ? 1 : 0;
            worst = Math.max(worst, l);
        }
        if (n > 0) {
            Font f = font();
            String s = Integer.toString(n);
            int bw = f.width(s) + 5;
            g.fill(x + w - bw - 2, y + 1, x + w - 2, y + 11, worst == 2 ? RED : YELLOW);
            g.drawString(f, s, x + w - bw + 1, y + 2, worst == 2 ? -1 : -11922928, false);
        }
    }

    public static void rowMark(GuiGraphics g, int x, int y, int w, String player) {
        int l = level(player);
        if (l > 0) {
            g.fill(x, y - 1, x + 2, y + 12, l == 2 ? RED : YELLOW);
            g.drawString(font(), "!", x + w - 12, y + 2, l == 2 ? RED_TEXT : YELLOW, false);
        }
    }

    /** Next to the name on the Players page; leads to this page. */
    public static void nameTag(AdminPanel p, GuiGraphics g, int x, int y, String player) {
        int l = level(player);
        if (l == 0) {
            return;
        }
        String s = l == 2 ? "X-ray: see why" : "Flagged: see why";
        int w = font().width(s) + 8;
        boolean over = p.fair$in(x, y, w, 12);
        g.fill(x, y, x + w, y + 12, l == 2 ? RED : YELLOW);
        g.fill(x + 1, y + 1, x + w - 1, y + 11, over ? BOARD_LINE : BOARD_DARK);
        g.drawString(font(), s, x + 4, y + 2, l == 2 ? RED_TEXT : YELLOW, false);
        p.fair$hit(x, y, w, 12, () -> {
            p.fair$openPage();
            selected(player);
        });
    }

    // ---- the page ----

    public static void draw(AdminPanel p, GuiGraphics g, int x, int y, int w, int h) {
        int lw = 124;
        p.fair$playerList(g, x, y, lw, h);
        int dx = x + lw + 10;
        int dw = w - lw - 10;
        g.fill(dx - 5, y - 2, dx - 4, y + h, BOARD_LINE);
        if (!data.has("people")) {
            g.drawString(font(), data.has("problem") ? p.fair$clip(str(data, "problem"), dw) : "Loading...", dx, y + 4, CHALK_DIM, false);
            return;
        }
        String who = p.fair$selected();
        if (who == null) {
            drawEverybody(p, g, dx, y, dw, h);
        } else {
            drawPlayer(p, g, dx, y, dw, h, who);
        }
    }

    private static void drawEverybody(AdminPanel p, GuiGraphics g, int x, int y, int w, int h) {
        Font f = font();
        g.drawString(f, "Flagged players", x, y, YELLOW, false);
        String list = data.has("problem") ? str(data, "problem") : data.get("approved").getAsInt() + " files approved";
        g.drawString(f, p.fair$clip(list, w - 100), x + w - f.width(p.fair$clip(list, w - 100)), y, data.has("problem") ? RED_TEXT : CHALK_DIM, false);
        JsonArray rows = data.getAsJsonArray("recent");
        if (rows.isEmpty()) {
            g.drawString(f, "Nobody is flagged. Pick a player on the left for details.", x, y + 14, CHALK_DIM, false);
            return;
        }
        drawRows(p, g, x, y + 12, w, h - 12, rows, true);
    }

    private static void drawPlayer(AdminPanel p, GuiGraphics g, int x, int y, int w, int h, String who) {
        Font f = font();
        JsonObject d = data.getAsJsonObject("player");
        if (d == null || !str(d, "name").equals(who)) {
            g.drawString(f, "Loading...", x, y + 4, CHALK_DIM, false);
            return;
        }
        PlayerFaceRenderer.draw(g, p.fair$skin(str(d, "uuid")), x, y, 24);
        g.drawString(f, Component.literal(who).withStyle(ChatFormatting.BOLD), x + 30, y + 1, CHALK, false);
        int level = d.get("level").getAsInt();
        g.fill(x + 30, y + 17, x + 36, y + 23, level == 2 ? RED : level == 1 ? YELLOW : d.has("ok") ? GREEN : GREY);
        g.drawString(f, p.fair$clip(str(d, "status"), w - 42), x + 40, y + 16, level == 2 ? RED_TEXT : level == 1 ? YELLOW : CHALK_DIM, false);
        String now = "Check now";
        int bx = x + w - f.width(now) - 12;
        p.fair$button(g, bx, y - 2, now, CREAM, d.get("online").getAsBoolean(), () -> act(p, "check", who, ""));
        String all = "Everybody";
        p.fair$button(g, bx - f.width(all) - 14, y - 2, all, CREAM, true, p::fair$clear);
        int top = y + 32;
        for (FormattedCharSequence line : f.split(Component.literal(str(d, "mining")), w).stream().limit(3).toList()) {
            g.drawString(f, line, x, top, CHALK_DIM, false);
            top += 10;
        }
        top += top > y + 32 ? 4 : 0;
        JsonArray flags = d.getAsJsonArray("flags");
        g.drawString(f, "What was found", x, top, YELLOW, false);
        if (flags.isEmpty()) {
            g.drawString(f, "Nothing so far.", x, top + 14, CHALK_DIM, false);
            return;
        }
        JsonObject sel = null;
        for (JsonElement e : flags) {
            if (str(e.getAsJsonObject(), "key").equals(openKey)) {
                sel = e.getAsJsonObject();
            }
        }
        if (sel == null) {
            sel = flags.get(0).getAsJsonObject();
            openKey = str(sel, "key");
        }
        int box = 92;
        drawRows(p, g, x, top + 12, w, h - (top - y) - 12 - box - 4, flags, false);
        drawOne(p, g, x, y + h - box, w, box, who, sel);
    }

    private static void drawRows(AdminPanel p, GuiGraphics g, int x, int y, int w, int h, JsonArray rows, boolean names) {
        Font f = font();
        int shown = Math.max(1, h / ROW);
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - shown));
        for (int i = 0; i < shown && scroll + i < rows.size(); i++) {
            JsonObject r = rows.get(scroll + i).getAsJsonObject();
            int ry = y + i * ROW;
            boolean open = !r.has("by");
            int level = r.get("level").getAsInt();
            boolean sel = !names && str(r, "key").equals(openKey);
            g.fill(x, ry, x + w, ry + ROW - 2, sel ? BOARD_LINE : p.fair$in(x, ry, w, ROW - 2) ? OVER : BOARD_DARK);
            g.fill(x, ry, x + 3, ry + ROW - 2, !open || level == 0 ? GREY : level == 2 ? RED : YELLOW);
            String time = when(r.get("last").getAsLong());
            g.drawString(f, time, x + w - f.width(time) - 4, ry + 3, CHALK_DIM, false);
            String title = (names ? str(r, "player") + ": " : "") + str(r, "title");
            g.drawString(f, p.fair$clip(title, w - f.width(time) - 18), x + 7, ry + 3, !open ? CHALK_DIM : sel ? YELLOW : CHALK, false);
            String below = open ? str(r, "detail") : "Marked as fine by " + str(r, "by");
            // The core's clip() takes one letter off at a time.
            below = below.length() > 200 ? below.substring(0, 200) : below;
            g.drawString(f, p.fair$clip(below, w - 12), x + 7, ry + 12, CHALK_DIM, false);
            p.fair$hit(x, ry, w, ROW - 2, () -> {
                if (names) {
                    p.fair$select(str(r, "player"));
                }
                openKey = str(r, "key");
                textScroll = 0;
            });
        }
        if (rows.size() > shown) {
            p.fair$scrollbar(g, x + w + 1, y, shown * ROW, scroll, shown, rows.size());
        }
    }

    private static void drawOne(AdminPanel p, GuiGraphics g, int x, int y, int w, int h, String who, JsonObject r) {
        Font f = font();
        g.fill(x, y, x + w, y + h, CREAM);
        g.fill(x, y + h - 2, x + w, y + h, -2504288);
        boolean open = !r.has("by");
        int ty = y + 5;
        g.drawString(f, p.fair$clip(str(r, "title"), w - 12), x + 6, ty, r.get("level").getAsInt() == 2 ? RED : -11922928, false);
        ty += 12;
        List<FormattedCharSequence> text = f.split(Component.literal(str(r, "detail")), w - 16);
        int fit = r.has("note") ? 7 : 4;
        textScroll = Mth.clamp(textScroll, 0, Math.max(0, text.size() - fit));
        overText = text.size() > fit && p.fair$in(x, y, w, h);
        for (int i = textScroll; i < Math.min(text.size(), textScroll + fit); i++) {
            g.drawString(f, text.get(i), x + 6, ty, -11922928, false);
            ty += 10;
        }
        if (text.size() > fit) {
            p.fair$scrollbar(g, x + w - 6, y + 17, fit * 10, textScroll, fit, text.size());
        }
        if (r.has("note")) {
            return;
        }
        int count = r.get("count").getAsInt();
        String seen = "First " + when(r.get("first").getAsLong()) + ", last " + when(r.get("last").getAsLong()) + (count > 1 ? ", in " + count + " checks" : "") + (r.has("gone") ? ". Not there any more." : "");
        g.drawString(f, p.fair$clip(seen, w - 12), x + 6, y + h - 32, -7706022, false);
        String key = str(r, "key");
        int by = y + h - 21;
        int bx = p.fair$button(g, x + 6, by, open ? "This is fine" : "Flag again", -1187393, true, () -> act(p, open ? "dismiss" : "reopen", who, key));
        if (r.has("allow")) {
            p.fair$button(g, bx, by, "Allow for everyone...", SURE, open, () -> p.fair$confirm("Allow this file for everyone?",
                "Nobody will be flagged for " + str(r, "file") + " any more. Only do this if you know what it is.", "Allow",
                () -> act(p, "allow", who, key)));
        }
    }

    public static boolean scrolled(double sy) {
        int by = sy > 0 ? -1 : 1;
        if (overText) {
            textScroll = Math.max(0, textScroll + by);
        } else {
            scroll = Math.max(0, scroll + by);
        }
        return true;
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) ? o.get(key).getAsString() : "";
    }

    private static String when(long time) {
        long ago = System.currentTimeMillis() - time;
        if (ago < 60_000) {
            return "just now";
        }
        if (ago < 3_600_000) {
            return ago / 60_000 + " min ago";
        }
        boolean today = new SimpleDateFormat("yyyyMMdd").format(new Date(time)).equals(new SimpleDateFormat("yyyyMMdd").format(new Date()));
        return new SimpleDateFormat(today ? "'today' HH:mm" : "d MMM HH:mm", Locale.ENGLISH).format(new Date(time));
    }
}
