package dev.skm4.core.admin.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skm4.core.admin.AdminNet;
import dev.skm4.core.client.NewsletterScreen;
import dev.skm4.core.courier.NewsletterConfig;
import dev.skm4.core.net.SkmNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The newsletter editor in /admin: admins change Pak Suharto's letter without touching newsletter.json. Four parts (cover,
 * news, rules, signing), a preview that opens the real letter locally, and three ways to save: keep the issue, publish a new
 * issue (everyone reads and signs again), or publish and send Pak Suharto to everyone online right now.
 */
public class NewsletterEditorScreen extends Screen {
    private static final int BOARD = 0xFF2D5A45, BOARD_DARK = 0xFF234837, BOARD_LINE = 0xFF3F725A, WOOD = 0xFF8A5A36, WOOD_DARK = 0xFF5C3A20,
            CHALK = 0xFFF2F0E4, CHALK_DIM = 0xFFA9C0B3, YELLOW = 0xFFF4C542, GOOD = 0xFF8FE07A, BAD = 0xFFFF9A8A;
    private static final String[] TABS = {"Cover", "News", "Rules", "Signing"};
    private static final String[] TAB_HINTS = {
            "What the letter is called, and what Pak Suharto says first. Colours: &6 gold, &a green, &l bold, &r normal. {player} = reader.",
            "Announcements at the top of the letter: heading, item icon (e.g. minecraft:bell), paragraphs. &-colours work.",
            "The school rules, numbered by the game. One rule per line.",
            "The sentence players sign at the end, in Malay and English (they switch on the letter)."};

    private final Screen parent;
    private NewsletterConfig cfg;
    private String issueId = "";
    private long signed;
    private int online;
    private boolean loaded, dirty, busy, enabled = true;
    private int tab, section;
    private int queryId = -1, saveId = -1;
    private String status = "Loading the letter from the server...";
    private boolean statusOk = true;

    private int px, py, pw, ph, cx, cy, cw, ch;
    // widgets of the current tab
    private EditBox title, issue, date, heading, icon, note;
    private MultiLineEditBox intro, text, rules, signBm, signEn;

    public NewsletterEditorScreen(Screen parent) {
        super(Component.literal("Newsletter editor"));
        this.parent = parent;
        queryId = AdminClient.query("news");
    }

    // ---- packets ------------------------------------------------------------------------------------

    void onData(AdminNet.Data p) {
        if (p.id() != queryId) return;
        JsonObject o = JsonParser.parseString(p.json()).getAsJsonObject();
        if (o.has("error")) {
            status = o.get("error").getAsString();
            statusOk = false;
            return;
        }
        signed = o.get("signed").getAsLong();
        online = o.get("online").getAsInt();
        enabled = !o.has("enabled") || o.get("enabled").getAsBoolean();
        if (!loaded || !dirty) {
            cfg = NewsletterConfig.GSON.fromJson(o.get("letter").getAsString(), NewsletterConfig.class);
            if (cfg.sections == null) cfg.sections = new ArrayList<>();
            issueId = cfg.id;
            loaded = true;
            section = 0;
            status = enabled ? "Loaded. Change anything, then Preview or Save."
                    : "The newsletter is switched off on this server (\"enabled\": false in newsletter.json). Pak Suharto won't deliver until it is on.";
            statusOk = enabled;
            rebuild();
        }
    }

    void onResult(AdminNet.Result p) {
        if (p.id() != saveId) return;
        busy = false;
        status = p.text();
        statusOk = p.ok();
        if (p.ok()) {
            dirty = false;
            try {
                issueId = JsonParser.parseString(p.extra()).getAsJsonObject().get("issue").getAsString();
                cfg.id = issueId;
            } catch (RuntimeException ignored) {}
            queryId = AdminClient.query("news");
        }
        rebuild();
    }

    // ---- layout -------------------------------------------------------------------------------------

    @Override
    protected void init() {
        rebuild();
    }

    private void rebuild() {
        if (title != null || intro != null || heading != null || rules != null || signBm != null) commit();
        clearWidgets();
        title = issue = date = heading = icon = note = null;
        intro = text = rules = signBm = signEn = null;
        pw = Math.min(540, width - 16);
        ph = Math.min(330, height - 16);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx = px + 112;
        cy = py + 44;
        cw = pw - 124;
        ch = ph - 44 - 62;

        for (int i = 0; i < TABS.length; i++) {
            int t = i;
            Button b = addRenderableWidget(Button.builder(Component.literal((tab == i ? "▶ " : "") + TABS[i]), x -> { commit(); tab = t; rebuild(); })
                    .bounds(px + 10, py + 44 + i * 24, 92, 20).build());
            b.active = loaded;
        }
        int by = py + ph - 28;
        addRenderableWidget(Button.builder(Component.literal("◀ Back"), b -> back()).bounds(px + 10, by, 70, 20).build());
        Button preview = addRenderableWidget(Button.builder(Component.literal("Preview"), b -> preview()).bounds(px + pw - 432, by, 70, 20).build());
        Button save = addRenderableWidget(Button.builder(Component.literal("Save"), b -> send("save")).bounds(px + pw - 358, by, 70, 20).build());
        Button publish = addRenderableWidget(Button.builder(Component.literal("Publish new issue"), b -> confirmSend("publish"))
                .bounds(px + pw - 284, by, 120, 20).build());
        Button deliver = addRenderableWidget(Button.builder(Component.literal("Publish + send now").withStyle(ChatFormatting.YELLOW), b -> confirmSend("deliver"))
                .bounds(px + pw - 160, by, 150, 20).build());
        for (Button b : List.of(preview, save, publish, deliver)) b.active = loaded && !busy;
        if (!loaded) return;

        int y = cy + 22;
        switch (tab) {
            case 0 -> {
                title = box(cx, y, cw, cfg.title, 120, "Title");
                y += 34;
                int half = (cw - 8) / 2;
                issue = box(cx, y, half, cfg.issue, 60, "Issue");
                date = box(cx + half + 8, y, half, cfg.date, 60, "Date");
                y += 34;
                intro = area(cx, y, cw, cy + ch - y, String.join("\n", cfg.intro), 6000, "Pak Suharto's lines before the letter. One line each.");
            }
            case 1 -> {
                int n = cfg.sections.size();
                section = Math.max(0, Math.min(section, n - 1));
                addRenderableWidget(Button.builder(Component.literal("◀"), b -> { commit(); section--; rebuild(); })
                        .bounds(cx, y - 2, 20, 18).build()).active = section > 0;
                addRenderableWidget(Button.builder(Component.literal("▶"), b -> { commit(); section++; rebuild(); })
                        .bounds(cx + 112, y - 2, 20, 18).build()).active = section < n - 1;
                addRenderableWidget(Button.builder(Component.literal("+ Add"), b -> addSection()).bounds(cx + 140, y - 2, 50, 18).build())
                        .active = n < 20;
                addRenderableWidget(Button.builder(Component.literal("Move up"), b -> moveUp()).bounds(cx + 194, y - 2, 56, 18).build())
                        .active = section > 0 && n > 1;
                addRenderableWidget(Button.builder(Component.literal("Delete").withStyle(ChatFormatting.RED), b -> deleteSection())
                        .bounds(cx + cw - 56, y - 2, 56, 18).build()).active = n > 0;
                y += 24;
                if (n == 0) return;
                NewsletterConfig.Section s = cfg.sections.get(section);
                heading = box(cx, y + 12, cw - 116, s.heading, 120, "Heading");
                icon = box(cx + cw - 88, y + 12, 88, s.icon == null ? "" : s.icon, 80, "Item icon");
                y += 46;
                text = area(cx, y, cw, cy + ch - y, String.join("\n", s.lines), 8000, "Paragraphs. One per line.");
            }
            case 2 -> {
                rules = area(cx, y, cw, ch - 58, String.join("\n", cfg.rules), 12000, "One rule per line. The game numbers them.");
                note = box(cx, cy + ch - 20, cw, cfg.rulesNote, 300, "Line under the rules");
            }
            default -> {
                int h = (ch - 40) / 2;
                signBm = area(cx, y, cw, h, cfg.signPrompt, 1000, "Bahasa Melayu");
                signEn = area(cx, y + h + 22, cw, h, cfg.signPromptEn, 1000, "English (empty: Malay is used)");
            }
        }
    }

    private EditBox box(int x, int y, int w, String value, int max, String label) {
        EditBox b = new EditBox(font, x, y, w, 18, Component.literal(label));
        b.setMaxLength(max);
        b.setValue(value == null ? "" : value);
        b.setResponder(v -> dirty = true);
        labels.add(new Label(x, y - 11, label));
        return addRenderableWidget(b);
    }

    private MultiLineEditBox area(int x, int y, int w, int h, String value, int max, String label) {
        MultiLineEditBox b = new MultiLineEditBox(font, x, y, w, Math.max(30, h), Component.literal(label), Component.literal(label));
        b.setCharacterLimit(max);
        b.setValue(value == null ? "" : value);
        b.setValueListener(v -> dirty = true);
        labels.add(new Label(x, y - 11, label));
        return addRenderableWidget(b);
    }

    private record Label(int x, int y, String text) {}
    private final List<Label> labels = new ArrayList<>();

    @Override
    protected void clearWidgets() {
        super.clearWidgets();
        labels.clear();
    }

    /** Copies what is in the boxes into the working letter. */
    private void commit() {
        if (cfg == null) return;
        if (title != null) cfg.title = title.getValue();
        if (issue != null) cfg.issue = issue.getValue();
        if (date != null) cfg.date = date.getValue();
        if (intro != null) cfg.intro = lines(intro.getValue());
        if (heading != null && section < cfg.sections.size()) {
            NewsletterConfig.Section s = cfg.sections.get(section);
            s.heading = heading.getValue();
            s.icon = icon.getValue().isBlank() ? null : icon.getValue().trim();
            s.lines = lines(text.getValue());
        }
        if (rules != null) cfg.rules = lines(rules.getValue());
        if (note != null) cfg.rulesNote = note.getValue();
        if (signBm != null) cfg.signPrompt = signBm.getValue().replace('\n', ' ').trim();
        if (signEn != null) cfg.signPromptEn = signEn.getValue().replace('\n', ' ').trim();
    }

    private static List<String> lines(String s) {
        List<String> out = new ArrayList<>();
        for (String l : s.split("\n")) if (!l.isBlank()) out.add(l.strip());
        return out;
    }

    // ---- news sections ------------------------------------------------------------------------------

    private void addSection() {
        commit();
        NewsletterConfig.Section s = new NewsletterConfig.Section();
        s.heading = "Pengumuman";
        s.icon = "minecraft:bell";
        s.lines = new ArrayList<>(List.of("Tulis pengumuman di sini."));
        cfg.sections.add(s);
        section = cfg.sections.size() - 1;
        dirty = true;
        rebuild();
    }

    private void moveUp() {
        commit();
        if (section <= 0) return;
        cfg.sections.add(section - 1, cfg.sections.remove(section));
        section--;
        dirty = true;
        rebuild();
    }

    private void deleteSection() {
        commit();
        if (cfg.sections.isEmpty()) return;
        NewsletterConfig.Section s = cfg.sections.get(section);
        minecraft.setScreen(new ConfirmScreen(yes -> {
            if (yes) {
                cfg.sections.remove(section);
                section = Math.max(0, section - 1);
                dirty = true;
            }
            minecraft.setScreen(this);
        }, Component.literal("Delete this news?"), Component.literal("\"" + s.heading + "\" and its text go away when you save.")));
    }

    // ---- actions ------------------------------------------------------------------------------------

    private void confirmSend(String mode) {
        commit();
        Component title = Component.literal(mode.equals("publish") ? "Publish a new issue?" : "Publish and send Pak Suharto now?");
        Component text = Component.literal(mode.equals("publish")
                ? "Every player gets Pak Suharto again and signs this issue, also the ones who already signed. He comes at their next safe moment."
                : "Every player gets Pak Suharto again. The " + online + " player(s) online now get him straight away (as soon as they are safe). Use this for announcements.");
        minecraft.setScreen(new ConfirmScreen(yes -> {
            minecraft.setScreen(this);
            if (yes) send(mode);
        }, title, text));
    }

    private void send(String mode) {
        commit();
        if (busy || cfg == null) return;
        String json = NewsletterConfig.GSON.toJson(cfg);
        // A packet from the game to the server can carry about 32 KB.
        if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 29000 || json.length() > 29000) {
            status = "The letter is too long to send from here (about 29,000 characters at most). Shorten it, or edit newsletter.json on the server.";
            statusOk = false;
            return;
        }
        busy = true;
        status = "Saving...";
        statusOk = true;
        saveId = 900_000 + (int) (System.nanoTime() & 0xFFFF);
        PacketDistributor.sendToServer(new AdminNet.NewsSave(saveId, mode, json));
        rebuild();
    }

    /** Opens the real letter on this screen only. Nothing is sent to the server. */
    private void preview() {
        commit();
        String me = minecraft.getUser().getName();
        List<String> dialogue = new ArrayList<>();
        dialogue.add(fill("Ini cuma &opratinjau&r surat, jadi tidak ada yang dicatat.", me));
        for (String l : cfg.intro) dialogue.add(fill(l, me));
        dialogue.add(fill("Ini dia: &6" + cfg.title + "&r. Mau dibaca?", me));
        var data = new SkmNetwork.OpenNewsletter(NewsletterConfig.GSON.toJson(cfg), dialogue, me, -1, true, 1);
        minecraft.setScreen(new NewsletterScreen(data, this));
    }

    private String fill(String s, String me) {
        return s.replace("{player}", me).replace("{server}", cfg.serverName).replace("{courier}", cfg.courierName)
                .replace("{online}", String.valueOf(Math.max(1, online))).replaceAll("&([0-9a-fk-orA-FK-OR])", "§$1");
    }

    private void back() {
        commit();
        if (!dirty) {
            minecraft.setScreen(parent);
            return;
        }
        minecraft.setScreen(new ConfirmScreen(yes -> minecraft.setScreen(yes ? parent : this),
                Component.literal("Leave without saving?"), Component.literal("Your changes to the letter are lost.")));
    }

    @Override
    public void onClose() {
        back();
    }

    // ---- drawing ------------------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float pt) {
        g.fill(0, 0, width, height, minecraft.level == null ? 0xFF1B2A22 : 0xA0000000);
        g.fill(px - 6, py - 6, px + pw + 6, py + ph + 6, WOOD_DARK);
        g.fill(px - 5, py - 5, px + pw + 5, py + ph + 5, WOOD);
        g.fill(px - 1, py - 1, px + pw + 1, py + ph + 1, BOARD_DARK);
        g.fill(px, py, px + pw, py + ph, BOARD);
        g.fill(px, py + 22, px + pw, py + 23, BOARD_LINE);
        g.fill(px + 106, py + 23, px + 107, py + ph - 36, BOARD_LINE);
        g.fill(px, py + ph - 36, px + pw, py + ph - 35, BOARD_LINE);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        super.render(g, mouseX, mouseY, pt);
        g.drawString(font, "✉ Newsletter editor", px + 10, py + 7, YELLOW, false);
        String info = loaded ? "Issue " + issueId + "  ·  " + signed + " signed" + (dirty ? "  ·  not saved" : "") : "";
        g.drawString(font, info, px + pw - 10 - font.width(info), py + 7, dirty ? YELLOW : CHALK_DIM, false);
        if (loaded) {
            String hint = tab == 1 && cfg.sections.isEmpty() ? "No news yet. Press + Add for an announcement." : TAB_HINTS[tab];
            g.drawWordWrap(font, Component.literal(hint), cx, cy - 16, cw, CHALK_DIM);
            if (tab == 1 && !cfg.sections.isEmpty()) {
                g.drawCenteredString(font, "News " + (section + 1) + " of " + cfg.sections.size(), cx + 66, cy + 25, CHALK);
                if (icon != null) g.renderItem(item(icon.getValue()), cx + cw - 108, cy + 60);
            }
        }
        for (Label l : labels) g.drawString(font, l.text(), l.x(), l.y(), CHALK, false);
        // The last answer from the server, on up to two lines above the buttons.
        var st = font.split(Component.literal(status), pw - 20);
        for (int i = 0; i < Math.min(2, st.size()); i++) g.drawString(font, st.get(i), px + 10, py + ph - 33 - 22 + i * 10 - (st.size() > 1 ? 0 : -5), statusOk ? GOOD : BAD, false);
    }

    private static ItemStack item(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id.trim());
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return new ItemStack(Items.PAPER);
        return new ItemStack(BuiltInRegistries.ITEM.get(rl));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    static List<String> tabs() {
        return Arrays.asList(TABS);
    }
}
