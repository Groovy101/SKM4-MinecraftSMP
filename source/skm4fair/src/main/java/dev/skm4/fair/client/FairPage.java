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

/** The "Fair play" page inside the core's /admin panel, in the colours of the core's Look class. */
public final class FairPage {
    public static final String TITLE = "Fair play";
    public static final int TAB = 0xFF7E57C2;
    public static final String[] NOTES = {
        "Red: x-ray was really seen in the player's game, or a known x-ray file is there.",
        "Yellow: something that isn't in the SKM4 pack, or odd mining. Often harmless, so ask first.",
        "Nothing found is not proof: a tampered game can lie. The mining check can't be fooled that way.",
    };

    private static final int TEXT = 0xFFFFF6DC;
    private static final int DIM = 0xFFB9AC9E;
    private static final int FAINT = 0xFF7A6E66;
    private static final int GOLD = 0xFFF2B01E;
    private static final int RED = 0xFFD6372C;
    private static final int RED_TEXT = 0xFFFF8A7A;
    private static final int GREEN = 0xFF5FD068;
    private static final int LINE = 0x28FFF6DC;
    private static final int INK = 0xFF4A1210;
    /** Faces of the core's buttons. */
    private static final int PAPER = 0xFFF4ECD2;
    private static final int DANGER = 0xFFB8433C;
    private static final int ROW = 25;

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
            box(g, x + w - bw - 3, y + 4, bw, 11, worst == 2 ? RED : GOLD);
            g.drawString(f, s, x + w - bw, y + 6, worst == 2 ? TEXT : INK, false);
        }
    }

    public static void rowMark(GuiGraphics g, int x, int y, int w, int h, String player) {
        int l = level(player);
        if (l > 0) {
            g.fill(x, y + 1, x + 2, y + h - 1, l == 2 ? RED : GOLD);
            g.drawString(font(), "!", x + w - 15, y + 4, l == 2 ? RED_TEXT : GOLD, false);
        }
    }

    /** Next to the name on the Players page; leads to this page. */
    public static void nameTag(AdminPanel p, GuiGraphics g, int x, int y, String player) {
        int l = level(player);
        if (l == 0) {
            return;
        }
        String s = l == 2 ? "X-ray: see why" : "Flagged: see why";
        int w = font().width(s) + 7;
        boolean over = p.fair$in(x, y, w, 12);
        box(g, x, y, w, 12, l == 2 ? over ? 0xFFF05A4C : RED : over ? 0xFFFFD25A : GOLD);
        g.drawString(font(), s, x + 4, y + 2, l == 2 ? TEXT : INK, false);
        p.fair$hit(x, y, w, 12, () -> {
            p.fair$openPage();
            selected(player);
        });
    }

    // ---- the page ----

    public static void draw(AdminPanel p, GuiGraphics g, int x, int y, int w, int h) {
        int lw = 134;
        p.fair$playerList(g, x, y, lw, h);
        x += lw + 3;
        w -= lw + 3;
        p.fair$panel(g, x, y, w, h);
        x += 8;
        w -= 16;
        if (!data.has("people")) {
            g.drawString(font(), data.has("problem") ? p.fair$clip(str(data, "problem"), w) : "Loading...", x, y + 8, DIM, false);
            return;
        }
        String who = p.fair$selected();
        if (who == null) {
            drawEverybody(p, g, x, y + 6, w, h - 10);
        } else {
            drawPlayer(p, g, x, y + 8, w, h - 14, who);
        }
    }

    private static void drawEverybody(AdminPanel p, GuiGraphics g, int x, int y, int w, int h) {
        Font f = font();
        String list = p.fair$clip(data.has("problem") ? str(data, "problem") : data.get("approved").getAsInt() + " files approved", w - 110);
        heading(g, "Flagged players", x, y, w - f.width(list) - 6);
        g.drawString(f, list, x + w - f.width(list), y, data.has("problem") ? RED_TEXT : DIM, false);
        JsonArray rows = data.getAsJsonArray("recent");
        if (rows.isEmpty()) {
            g.drawString(f, "Nobody is flagged. Pick a player on the left for details.", x, y + 16, DIM, false);
            return;
        }
        drawRows(p, g, x, y + 13, w, h - 13, rows, true);
    }

    private static void drawPlayer(AdminPanel p, GuiGraphics g, int x, int y, int w, int h, String who) {
        Font f = font();
        JsonObject d = data.getAsJsonObject("player");
        if (d == null || !str(d, "name").equals(who)) {
            g.drawString(f, "Loading...", x, y + 4, DIM, false);
            return;
        }
        PlayerFaceRenderer.draw(g, p.fair$skin(str(d, "uuid")), x, y, 24);
        g.drawString(f, Component.literal(who).withStyle(ChatFormatting.BOLD), x + 31, y + 2, -1, true);
        int level = d.get("level").getAsInt();
        box(g, x + 31, y + 16, 6, 6, level == 2 ? RED : level == 1 ? GOLD : d.has("ok") ? GREEN : FAINT);
        g.drawString(f, p.fair$clip(str(d, "status"), w - 42), x + 41, y + 15, level == 2 ? RED_TEXT : level == 1 ? GOLD : DIM, false);
        String now = "Check now";
        int bx = x + w - f.width(now) - 12;
        p.fair$button(g, bx, y - 3, now, PAPER, d.get("online").getAsBoolean(), () -> act(p, "check", who, ""));
        String all = "Everybody";
        p.fair$button(g, bx - f.width(all) - 16, y - 3, all, PAPER, true, p::fair$clear);
        int top = y + 31;
        for (FormattedCharSequence line : f.split(Component.literal(str(d, "mining")), w).stream().limit(3).toList()) {
            g.drawString(f, line, x, top, DIM, false);
            top += 10;
        }
        top += top > y + 31 ? 4 : 0;
        JsonArray flags = d.getAsJsonArray("flags");
        heading(g, "What was found", x, top, w);
        if (flags.isEmpty()) {
            g.drawString(f, "Nothing so far.", x, top + 15, DIM, false);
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
        int box = 94;
        drawRows(p, g, x, top + 13, w, h - (top - y) - 13 - box - 4, flags, false);
        drawOne(p, g, x, y + h - box, w, box, who, sel);
    }

    private static void drawRows(AdminPanel p, GuiGraphics g, int x, int y, int w, int h, JsonArray rows, boolean names) {
        Font f = font();
        int shown = Math.max(1, h / ROW);
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - shown));
        if (rows.size() > shown) {
            p.fair$scrollbar(g, x + w - 2, y, shown * ROW - 1, scroll, shown, rows.size());
            w -= 5;
        }
        int rw = w;
        for (int i = 0; i < shown && scroll + i < rows.size(); i++) {
            JsonObject r = rows.get(scroll + i).getAsJsonObject();
            int ry = y + i * ROW;
            boolean open = !r.has("by");
            int level = r.get("level").getAsInt();
            boolean sel = !names && str(r, "key").equals(openKey);
            box(g, x, ry, rw, ROW - 1, sel ? 0x3CF2B01E : p.fair$in(x, ry, rw, ROW - 1) ? 0x2CFFFFFF : 0x14FFFFFF);
            g.fill(x, ry + 1, x + 2, ry + ROW - 2, !open || level == 0 ? FAINT : level == 2 ? RED : GOLD);
            String time = when(r.get("last").getAsLong());
            g.drawString(f, time, x + rw - f.width(time) - 5, ry + 4, DIM, false);
            String title = (names ? str(r, "player") + ": " : "") + str(r, "title");
            g.drawString(f, p.fair$clip(title, rw - f.width(time) - 20), x + 8, ry + 4, !open ? DIM : sel ? GOLD : TEXT, false);
            String below = open ? str(r, "detail") : "Marked as fine by " + str(r, "by");
            // The core's clip() takes one letter off at a time.
            below = below.length() > 200 ? below.substring(0, 200) : below;
            g.drawString(f, p.fair$clip(below, rw - 14), x + 8, ry + 14, DIM, false);
            p.fair$hit(x, ry, rw, ROW - 1, () -> {
                if (names) {
                    p.fair$select(str(r, "player"));
                }
                openKey = str(r, "key");
                textScroll = 0;
            });
        }
    }

    private static void drawOne(AdminPanel p, GuiGraphics g, int x, int y, int w, int h, String who, JsonObject r) {
        Font f = font();
        box(g, x, y, w, h, 0x90F2B01E);
        box(g, x + 1, y + 1, w - 2, h - 2, 0xFF241A20);
        boolean open = !r.has("by");
        int ty = y + 6;
        g.drawString(f, p.fair$clip(str(r, "title"), w - 14), x + 7, ty, r.get("level").getAsInt() == 2 ? RED_TEXT : GOLD, false);
        ty += 12;
        List<FormattedCharSequence> text = f.split(Component.literal(str(r, "detail")), w - 20);
        int fit = r.has("note") ? 7 : 4;
        textScroll = Mth.clamp(textScroll, 0, Math.max(0, text.size() - fit));
        overText = text.size() > fit && p.fair$in(x, y, w, h);
        for (int i = textScroll; i < Math.min(text.size(), textScroll + fit); i++) {
            g.drawString(f, text.get(i), x + 7, ty, TEXT, false);
            ty += 10;
        }
        if (text.size() > fit) {
            p.fair$scrollbar(g, x + w - 6, y + 18, fit * 10, textScroll, fit, text.size());
        }
        if (r.has("note")) {
            return;
        }
        int count = r.get("count").getAsInt();
        String seen = "First " + when(r.get("first").getAsLong()) + ", last " + when(r.get("last").getAsLong()) + (count > 1 ? ", in " + count + " checks" : "") + (r.has("gone") ? ". Not there any more." : "");
        g.drawString(f, p.fair$clip(seen, w - 14), x + 7, y + h - 34, DIM, false);
        String key = str(r, "key");
        int by = y + h - 22;
        int bx = p.fair$button(g, x + 7, by, open ? "This is fine" : "Flag again", PAPER, true, () -> act(p, open ? "dismiss" : "reopen", who, key));
        if (r.has("allow")) {
            p.fair$button(g, bx, by, "Allow for everyone...", DANGER, open, () -> p.fair$confirm("Allow this file for everyone?",
                "Nobody will be flagged for " + str(r, "file") + " any more. Only do this if you know what it is.", "Allow",
                () -> act(p, "allow", who, key)));
        }
    }

    /** Filled box with cut corners. */
    private static void box(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 1, y, x + w - 1, y + 1, color);
        g.fill(x, y + 1, x + w, y + h - 1, color);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, color);
    }

    private static void heading(GuiGraphics g, String s, int x, int y, int w) {
        g.drawString(font(), s, x, y, GOLD, false);
        int lx = x + font().width(s) + 5;
        if (lx < x + w) {
            g.fill(lx, y + 4, x + w, y + 5, LINE);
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
