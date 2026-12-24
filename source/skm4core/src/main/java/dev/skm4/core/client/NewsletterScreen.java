package dev.skm4.core.client;

import dev.skm4.core.SkmRegistry;
import dev.skm4.core.courier.CourierEntity;
import dev.skm4.core.courier.LetterLanguage;
import dev.skm4.core.courier.NewsletterConfig;
import dev.skm4.core.net.SkmNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Two stages: an RPG-style dialogue with the courier (live portrait, typewriter text, choices),
 * then the letter on parchment: news with item icons (if any), the numbered rules, and the consent part with a
 * BM/EN switch and a signature line that writes the player's own name when clicked.
 */
public class NewsletterScreen extends Screen {
    private static final int PAPER = 0xFFF4E8CC, PAPER_EDGE = 0xFFE3D0A4, WOOD = 0xFF6B4423, WOOD_DARK = 0xFF3E2612,
            INK = 0xFF3B2A14, FADED = 0xFF8A6A42, SIGN_INK = 0xFF1C2F7A, SEAL = 0xFFA3201C;

    private enum Stage { DIALOGUE, LETTER }

    private record Row(int kind, FormattedCharSequence text, ItemStack icon, int height, String number) {
        Row(int kind, FormattedCharSequence text, ItemStack icon, int height) { this(kind, text, icon, height, ""); }
    }
    private static final int TEXT = 0, HEADER = 1, SPACER = 2, RULE = 3, SIGNATURE = 4, NUMBERED = 5, CONSENT = 6;
    private static final int NUMBER_WIDTH = 18, SWITCH_W = 22, SWITCH_H = 14;

    private final SkmNetwork.OpenNewsletter data;
    private final NewsletterConfig cfg;
    private final List<String> dialogue;
    private final String playerName;
    private Stage stage = Stage.DIALOGUE;

    // dialogue
    private int line;
    private float reveal;
    private int lastBlip;
    private boolean askedWho;
    private List<FormattedCharSequence> wrapped = List.of();
    private int wrappedChars;
    private int bx, by, bw, bh;

    // letter
    private final List<Row> rows = new ArrayList<>();
    private int contentHeight, maxScroll;
    private double scroll;
    private boolean reachedEnd;
    private int signState; // 0 unsigned, 1 writing, 2 signed
    private float signReveal;
    private boolean resultSent;
    private int px, py, pw, ph, cTop, cBottom, cLeft, cWidth;
    private int sigX, sigY, sigW = 150, sigH = 24;
    private LetterLanguage lang = LetterLanguage.BM;

    private Button readBtn, whoBtn, laterBtn, doneBtn, closeBtn;
    private LivingEntity portrait;
    private int ticks;

    /** Set for the admin editor's preview: nothing goes to the server, and closing goes back to the editor. */
    private final net.minecraft.client.gui.screens.Screen returnTo;

    public NewsletterScreen(SkmNetwork.OpenNewsletter data) {
        this(data, null);
    }

    public NewsletterScreen(SkmNetwork.OpenNewsletter data, net.minecraft.client.gui.screens.Screen returnTo) {
        super(Component.translatable("screen.skm4core.newsletter"));
        this.returnTo = returnTo;
        this.resultSent = returnTo != null;
        this.data = data;
        NewsletterConfig parsed;
        try {
            parsed = NewsletterConfig.GSON.fromJson(data.newsletterJson(), NewsletterConfig.class);
        } catch (Exception e) {
            parsed = null;
        }
        this.cfg = parsed != null ? parsed : new NewsletterConfig();
        this.dialogue = new ArrayList<>(data.dialogue().isEmpty() ? List.of("Kiriman khusus!") : data.dialogue());
        this.playerName = data.playerName();
    }

    // ---- layout -----------------------------------------------------------------------------------

    @Override
    protected void init() {
        Minecraft mc = Minecraft.getInstance();
        if (portrait == null && mc.level != null) {
            Entity e = data.courierId() >= 0 ? mc.level.getEntity(data.courierId()) : null;
            portrait = e instanceof LivingEntity le ? le : new CourierEntity(SkmRegistry.COURIER.get(), mc.level);
        }
        bw = Math.min(400, width - 20);
        bh = 88;
        bx = (width - bw) / 2;
        by = height - bh - 12;
        wrapLine();

        int cw = 180, ch = 20, cx = bx + bw - cw - 6;
        readBtn = addRenderableWidget(Button.builder(Component.literal("✉ ").append(Component.translatable("screen.skm4core.read")),
                b -> openLetter()).bounds(cx, by - 3 * (ch + 4) - 6, cw, ch).build());
        whoBtn = addRenderableWidget(Button.builder(Component.translatable("screen.skm4core.who", cfg.courierName),
                b -> askWho()).bounds(cx, by - 2 * (ch + 4) - 6, cw, ch).build());
        laterBtn = addRenderableWidget(Button.builder(Component.translatable("screen.skm4core.later"),
                b -> onClose()).bounds(cx, by - (ch + 4) - 6, cw, ch).build());

        pw = Math.min(340, width - 30);
        ph = height - 20;
        px = (width - pw) / 2;
        py = 10;
        cTop = py + 54;
        cBottom = py + ph - 34;
        cLeft = px + 20;
        cWidth = pw - 44;
        closeBtn = addRenderableWidget(Button.builder(Component.literal(lang.close), b -> onClose())
                .bounds(px + 12, py + ph - 27, 80, 20).build());
        doneBtn = addRenderableWidget(Button.builder(Component.literal("✔ " + lang.done),
                b -> finish()).bounds(px + pw - 112, py + ph - 27, 100, 20).build());
        buildRows();
        updateButtons();
    }

    private void updateButtons() {
        boolean choices = stage == Stage.DIALOGUE && line == dialogue.size() - 1 && reveal >= wrappedChars;
        readBtn.visible = choices;
        whoBtn.visible = choices && !askedWho;
        laterBtn.visible = choices;
        laterBtn.setMessage(Component.translatable(data.preview() ? "screen.skm4core.close" : "screen.skm4core.later"));
        closeBtn.visible = stage == Stage.LETTER && signState == 0;
        doneBtn.visible = stage == Stage.LETTER && signState == 2;
    }

    private String fill(String s) {
        if (s == null) return "";
        int online = Minecraft.getInstance().getConnection() != null ? Minecraft.getInstance().getConnection().getOnlinePlayers().size() : 1;
        return s.replace("{player}", playerName).replace("{server}", cfg.serverName).replace("{courier}", cfg.courierName)
                .replace("{online}", String.valueOf(online)).replaceAll("&([0-9a-fk-orA-FK-OR])", "§$1");
    }

    private void wrapLine() {
        String text = dialogue.get(Mth.clamp(line, 0, dialogue.size() - 1));
        wrapped = font.split(Component.literal(text), bw - 96);
        wrappedChars = 0;
        for (FormattedCharSequence s : wrapped) wrappedChars += count(s);
    }

    private static int count(FormattedCharSequence s) {
        int[] n = {0};
        s.accept((i, style, cp) -> { n[0]++; return true; });
        return n[0];
    }

    private static FormattedCharSequence prefix(FormattedCharSequence s, int chars) {
        List<Style> styles = new ArrayList<>();
        List<Integer> cps = new ArrayList<>();
        s.accept((i, style, cp) -> {
            if (cps.size() >= chars) return false;
            styles.add(style);
            cps.add(cp);
            return true;
        });
        return sink -> {
            for (int i = 0; i < cps.size(); i++) if (!sink.accept(i, styles.get(i), cps.get(i))) return false;
            return true;
        };
    }

    private void buildRows() {
        rows.clear();
        boolean first = true;
        for (NewsletterConfig.Section sec : cfg.sections) {
            if (!first) rows.add(new Row(SPACER, null, null, 8));
            first = false;
            rows.add(new Row(HEADER, Component.literal(fill(sec.heading)).withStyle(ChatFormatting.BOLD).getVisualOrderText(), icon(sec.icon), 22));
            for (String l : sec.lines) {
                for (FormattedCharSequence s : font.split(Component.literal(fill(l)), cWidth)) rows.add(new Row(TEXT, s, null, 11));
                rows.add(new Row(SPACER, null, null, 4));
            }
        }
        buildRules(first);
        if (!cfg.terms.isEmpty()) {
            rows.add(new Row(SPACER, null, null, 6));
            rows.add(new Row(RULE, null, null, 10));
            for (String t : cfg.terms) {
                for (FormattedCharSequence s : font.split(Component.literal(fill(t)), cWidth)) rows.add(new Row(TEXT, s, null, 11));
            }
        }
        rows.add(new Row(SPACER, null, null, 6));
        rows.add(new Row(CONSENT, null, null, 22));
        for (FormattedCharSequence s : font.split(Component.literal(fill(lang.prompt(cfg))).withStyle(ChatFormatting.ITALIC), cWidth)) {
            rows.add(new Row(TEXT, s, null, 11));
        }
        rows.add(new Row(SIGNATURE, null, null, 64));
        contentHeight = 0;
        for (Row r : rows) contentHeight += r.height();
        maxScroll = Math.max(0, contentHeight - (cBottom - cTop));
        scroll = Mth.clamp(scroll, 0, maxScroll);
        reachedEnd |= scroll >= maxScroll - 2;
    }

    /** The rules, numbered with the text lined up behind the number. */
    private void buildRules(boolean alone) {
        if (cfg.rules.isEmpty()) return;
        if (!alone) {
            rows.add(new Row(SPACER, null, null, 8));
            rows.add(new Row(HEADER, Component.literal("Peraturan").withStyle(ChatFormatting.BOLD).getVisualOrderText(), icon(cfg.headerIcon), 22));
        }
        rows.add(new Row(SPACER, null, null, 4));
        for (int i = 0; i < cfg.rules.size(); i++) {
            String number = (i + 1) + ".";
            for (FormattedCharSequence s : font.split(Component.literal(fill(cfg.rules.get(i))), cWidth - NUMBER_WIDTH)) {
                rows.add(new Row(NUMBERED, s, null, 11, number));
                number = "";
            }
            rows.add(new Row(SPACER, null, null, 4));
        }
        if (cfg.rulesNote != null && !cfg.rulesNote.isBlank()) {
            rows.add(new Row(SPACER, null, null, 2));
            for (FormattedCharSequence s : font.split(Component.literal(fill(cfg.rulesNote)).withStyle(ChatFormatting.BOLD), cWidth)) {
                rows.add(new Row(TEXT, s, null, 11));
            }
        }
        rows.add(new Row(SPACER, null, null, 6));
        rows.add(new Row(RULE, null, null, 10));
    }

    private static ItemStack icon(String id) {
        ResourceLocation rl = id == null ? null : ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return new ItemStack(Items.PAPER);
        return new ItemStack(BuiltInRegistries.ITEM.get(rl));
    }

    // ---- actions -----------------------------------------------------------------------------------

    private void advance() {
        if (reveal < wrappedChars) {
            reveal = wrappedChars;
        } else if (line < dialogue.size() - 1) {
            line++;
            reveal = 0;
            wrapLine();
            ui(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.25F);
        }
        updateButtons();
    }

    private void askWho() {
        askedWho = true;
        String offer = dialogue.remove(dialogue.size() - 1);
        dialogue.add(fill("Saya &6{courier}&r! Saya antar berita dari admin ke semua petualang di {server}."));
        dialogue.add(fill("Kalau kamu sibuk, saya datang lagi nanti. Tapi ingat: saya tidak gampang menyerah!"));
        dialogue.add(offer);
        line++;
        reveal = 0;
        wrapLine();
        updateButtons();
    }

    private void openLetter() {
        stage = Stage.LETTER;
        ui(SoundEvents.BOOK_PAGE_TURN, 1.0F, 1.0F);
        updateButtons();
    }

    /** Only the wording around the rules changes; the rules stay as the school wrote them. */
    private void setLanguage(LetterLanguage to) {
        if (to == lang) return;
        lang = to;
        boolean bottom = scroll >= maxScroll - 2;
        closeBtn.setMessage(Component.literal(lang.close));
        doneBtn.setMessage(Component.literal("✔ " + lang.done));
        buildRows();
        if (bottom) scroll = maxScroll;
        ui(SoundEvents.UI_BUTTON_CLICK.value(), 1.2F, 0.3F);
    }

    private void finish() {
        if (!resultSent) {
            resultSent = true;
            PacketDistributor.sendToServer(new SkmNetwork.NewsletterAction("sign", cfg.id));
        }
        close();
    }

    @Override
    public void onClose() {
        if (!resultSent && signState == 2) {
            resultSent = true;
            PacketDistributor.sendToServer(new SkmNetwork.NewsletterAction("sign", cfg.id));
        }
        close();
    }

    private void close() {
        if (returnTo != null) minecraft.setScreen(returnTo);
        else super.onClose();
    }

    /** Runs however the screen goes away (closed, or replaced by another mod's screen), so the server is always told. */
    @Override
    public void removed() {
        if (!resultSent) {
            resultSent = true;
            PacketDistributor.sendToServer(new SkmNetwork.NewsletterAction("later", cfg.id));
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static void ui(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    @Override
    public void tick() {
        ticks++;
        if (stage == Stage.DIALOGUE && reveal < wrappedChars) {
            reveal = Math.min(wrappedChars, reveal + 1.6F);
            if ((int) reveal / 3 != lastBlip) {
                lastBlip = (int) reveal / 3;
                ui(SoundEvents.NOTE_BLOCK_HAT.value(), 1.5F + (ticks % 4) * 0.1F, 0.18F);
            }
            if (reveal >= wrappedChars) updateButtons();
        }
        if (signState == 1) {
            signReveal += 0.45F;
            if (ticks % 3 == 0) ui(SoundEvents.VILLAGER_WORK_CARTOGRAPHER, 1.4F + (ticks % 5) * 0.08F, 0.5F);
            if (signReveal >= playerName.length()) {
                signState = 2;
                ui(SoundEvents.UI_STONECUTTER_TAKE_RESULT, 0.8F, 0.8F);
                ui(SoundEvents.PLAYER_LEVELUP, 1.8F, 0.35F);
                updateButtons();
            }
        }
    }

    // ---- input -------------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (stage == Stage.DIALOGUE) {
            if (button == 0) advance();
            return true;
        }
        if (button == 0 && my >= cTop && my <= cBottom) {
            int wy = rowY(CONSENT) + 2, wx = switchX();
            if (my >= wy && my < wy + SWITCH_H && mx >= wx && mx < wx + 2 * SWITCH_W) {
                setLanguage(mx < wx + SWITCH_W ? LetterLanguage.BM : LetterLanguage.EN);
                return true;
            }
        }
        if (button == 0 && signState == 0 && reachedEnd) {
            int sy = sigScreenY();
            if (mx >= sigX && mx <= sigX + sigW && my >= sy && my <= sy + sigH && sy >= cTop - 4 && sy + sigH <= cBottom + 4) {
                signState = 1;
                signReveal = 0;
                ui(SoundEvents.BOOK_PAGE_TURN, 1.4F, 0.6F);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (stage == Stage.LETTER) {
            scroll = Mth.clamp(scroll - sy * 20, 0, maxScroll);
            if (scroll >= maxScroll - 2) reachedEnd = true;
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (stage == Stage.DIALOGUE && (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER)) {
            boolean choices = line == dialogue.size() - 1 && reveal >= wrappedChars;
            if (choices) openLetter(); else advance();
            return true;
        }
        if (stage == Stage.LETTER) {
            if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_PAGE_DOWN) return mouseScrolled(0, 0, 0, key == GLFW.GLFW_KEY_DOWN ? -1 : -6);
            if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_PAGE_UP) return mouseScrolled(0, 0, 0, key == GLFW.GLFW_KEY_UP ? 1 : 6);
        }
        return super.keyPressed(key, scan, mods);
    }

    // ---- drawing -----------------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        if (stage == Stage.DIALOGUE) {
            g.fillGradient(0, 0, width, height, 0x10000000, 0x90000000);
            drawDialogue(g, mx, my);
        } else {
            g.fill(0, 0, width, height, 0xB0000000);
            drawLetter(g, pt);
        }
    }

    private void frame(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, WOOD_DARK);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, WOOD);
        g.fill(x, y, x + w, y + h, PAPER);
        g.fill(x, y, x + w, y + 1, PAPER_EDGE);
        g.fill(x, y + h - 1, x + w, y + h, PAPER_EDGE);
    }

    private void drawDialogue(GuiGraphics g, int mx, int my) {
        frame(g, bx, by, bw, bh);
        // name tab
        String tab = cfg.courierName + "  ·  " + cfg.serverName + " Courier";
        int tw = font.width(tab) + 14;
        g.fill(bx + 6, by - 16, bx + 6 + tw, by - 2, WOOD_DARK);
        g.fill(bx + 7, by - 15, bx + 5 + tw, by - 2, WOOD);
        g.drawString(font, tab, bx + 13, by - 12, 0xFFFFE9B0, false);
        // portrait
        int fx = bx + 8, fy = by + 10, fs = 68;
        g.fill(fx - 1, fy - 1, fx + fs + 1, fy + fs + 1, WOOD);
        g.fill(fx, fy, fx + fs, fy + fs, 0xFFB9D7E8);
        g.fillGradient(fx, fy + fs / 2, fx + fs, fy + fs, 0x0089B7D0, 0xFF89B7D0);
        if (portrait != null) drawPortrait(g, fx, fy, fs, mx, my);
        // text
        int tx = bx + 86, ty = by + 12, left = (int) reveal;
        for (FormattedCharSequence s : wrapped) {
            int n = count(s);
            if (left <= 0) break;
            g.drawString(font, n <= left ? s : prefix(s, left), tx, ty, INK, false);
            left -= n;
            ty += 11;
        }
        boolean done = reveal >= wrappedChars;
        boolean last = line == dialogue.size() - 1;
        if (done && !last && (ticks / 10) % 2 == 0) g.drawString(font, "▼", bx + bw - 14, by + bh - 13, FADED, false);
        String hint = Component.translatable(last && done ? "screen.skm4core.hint_choose" : "screen.skm4core.hint_next").getString();
        g.drawString(font, hint, bx + bw - 24 - font.width(hint), by + bh - 13, FADED, false);
        g.drawString(font, (line + 1) + "/" + dialogue.size(), tx, by + bh - 13, PAPER_EDGE - 0x00303030, false);
    }

    /**
     * Follows the cursor like the player in the inventory, framed from the chest up. Only the head looks up and
     * down: vanilla also leans the whole body, which would tip him out of this small frame.
     */
    private void drawPortrait(GuiGraphics g, int x, int y, int size, int mx, int my) {
        LivingEntity e = portrait;
        float toX = (float) Math.atan((x + size / 2F - mx) / 70F);
        float toY = (float) Math.atan((y + size * 0.45F - my) / 70F);
        float body = e.yBodyRot, yaw = e.getYRot(), pitch = e.getXRot(), headO = e.yHeadRotO, head = e.yHeadRot;
        e.yBodyRot = 180 + toX * 20;
        e.setYRot(180 + toX * 45);
        e.setXRot(-toY * 22);
        e.yHeadRot = e.yHeadRotO = e.getYRot();
        CourierRenderer.hideName = true;
        g.enableScissor(x, y, x + size, y + size);
        InventoryScreen.renderEntityInInventory(g, x + size / 2F, y + size / 2F, 50, new Vector3f(0, 1.55F, 0),
                new Quaternionf().rotateZ(Mth.PI), null, e);
        g.disableScissor();
        CourierRenderer.hideName = false;
        e.yBodyRot = body;
        e.setYRot(yaw);
        e.setXRot(pitch);
        e.yHeadRotO = headO;
        e.yHeadRot = head;
    }

    private int sigScreenY() {
        return rowY(SIGNATURE) + 18;
    }

    private int rowY(int kind) {
        int y = cTop - (int) scroll;
        for (Row r : rows) {
            if (r.kind() == kind) return y;
            y += r.height();
        }
        return y;
    }

    private int switchX() {
        return cLeft + cWidth - 2 * SWITCH_W;
    }

    private void drawLetter(GuiGraphics g, float pt) {
        frame(g, px, py, pw, ph);
        // header
        ItemStack head = icon(cfg.headerIcon);
        g.pose().pushPose();
        g.pose().translate(px + 14, py + 10, 0);
        g.pose().scale(2.0F, 2.0F, 1.0F);
        g.renderItem(head, 0, 0);
        g.pose().popPose();
        g.pose().pushPose();
        g.pose().translate(px + 52, py + 11, 0);
        g.pose().scale(1.35F, 1.35F, 1.0F);
        g.drawString(font, Component.literal(fill(cfg.title)).withStyle(ChatFormatting.BOLD), 0, 0, INK, false);
        g.pose().popPose();
        g.drawString(font, fill(cfg.issue) + "  ·  " + fill(cfg.date), px + 52, py + 28, FADED, false);
        String forWho = String.format(lang.forPlayer, playerName);
        g.drawString(font, forWho, px + pw - 12 - font.width(forWho), py + 40, FADED, false);
        if (data.preview()) g.drawString(font, "PREVIEW", px + pw - 12 - font.width("PREVIEW"), py + 12, SEAL, false);
        g.fill(px + 10, py + 50, px + pw - 10, py + 51, WOOD);
        g.fill(px + 10, py + 52, px + pw - 10, py + 53, PAPER_EDGE);

        // content
        g.enableScissor(px + 4, cTop, px + pw - 4, cBottom);
        int y = cTop - (int) scroll;
        for (Row r : rows) {
            if (y + r.height() >= cTop && y <= cBottom) {
                switch (r.kind()) {
                    case HEADER -> {
                        g.renderItem(r.icon(), cLeft - 2, y + 1);
                        g.drawString(font, r.text(), cLeft + 20, y + 6, INK, false);
                        g.fill(cLeft + 20, y + 17, cLeft + 20 + Math.min(cWidth - 20, font.width(r.text()) + 10), y + 18, PAPER_EDGE - 0x00202020);
                    }
                    case TEXT -> g.drawString(font, r.text(), cLeft, y + 1, INK, false);
                    case NUMBERED -> {
                        g.drawString(font, r.number(), cLeft + NUMBER_WIDTH - 5 - font.width(r.number()), y + 1, SEAL, false);
                        g.drawString(font, r.text(), cLeft + NUMBER_WIDTH, y + 1, INK, false);
                    }
                    case CONSENT -> drawConsentHead(g, y);
                    case RULE -> {
                        int mid = px + pw / 2;
                        g.fill(cLeft + 10, y + 4, mid - 8, y + 5, FADED);
                        g.fill(mid + 8, y + 4, cLeft + cWidth - 10, y + 5, FADED);
                        g.drawString(font, "✦", mid - 3, y, FADED, false);
                    }
                    case SIGNATURE -> drawSignature(g, y);
                    default -> {}
                }
            }
            y += r.height();
        }
        g.disableScissor();

        // scrollbar + hint
        if (maxScroll > 0) {
            int track = cBottom - cTop;
            int thumb = Math.max(18, track * track / (contentHeight));
            int ty = cTop + (int) ((track - thumb) * (scroll / maxScroll));
            g.fill(px + pw - 9, cTop, px + pw - 6, cBottom, PAPER_EDGE);
            g.fill(px + pw - 9, ty, px + pw - 6, ty + thumb, WOOD);
        }
        if (!reachedEnd) {
            String s = "▼ " + lang.scroll;
            g.drawString(font, s, hintX(s), py + ph - 21, FADED, false);
        } else if (signState == 0) {
            String s = lang.signHint;
            g.drawString(font, s, hintX(s), py + ph - 21, (ticks / 8) % 2 == 0 ? SEAL : INK, false);
        }
    }

    /** Centred in the room right of the close button. */
    private int hintX(String s) {
        int from = px + 98, to = px + pw - 10;
        return Math.max(from, (from + to - font.width(s)) / 2);
    }

    private void drawConsentHead(GuiGraphics g, int y) {
        g.drawString(font, Component.literal(lang.consent).withStyle(ChatFormatting.BOLD), cLeft, y + 5, INK, false);
        int x = switchX();
        g.fill(x - 1, y + 1, x + 2 * SWITCH_W + 1, y + 3 + SWITCH_H, WOOD_DARK);
        for (LetterLanguage l : LetterLanguage.values()) {
            boolean on = l == lang;
            g.fill(x, y + 2, x + SWITCH_W, y + 2 + SWITCH_H, on ? WOOD : PAPER_EDGE);
            g.drawString(font, l.label, x + (SWITCH_W - font.width(l.label)) / 2 + 1, y + 5, on ? 0xFFFFE9B0 : FADED, false);
            x += SWITCH_W;
        }
    }

    private void drawSignature(GuiGraphics g, int y) {
        sigX = cLeft + 4;
        int sy = y + 18;
        g.drawString(font, lang.signature, cLeft, y + 4, FADED, false);
        String date = lang.date;
        int dx = cLeft + cWidth - 90;
        g.drawString(font, date, dx, y + 4, FADED, false);
        String signDate = new SimpleDateFormat("d MMM yyyy", lang.locale).format(new Date());
        g.drawString(font, signState == 2 ? signDate : "____________", dx, sy + 10, signState == 2 ? SIGN_INK : FADED, false);
        // signing box with dotted base line
        boolean hover = signState == 0 && reachedEnd;
        if (hover && (ticks / 8) % 2 == 0) g.fill(sigX - 2, sy - 2, sigX + sigW + 2, sy + sigH + 2, 0x30A3201C);
        for (int x = sigX; x < sigX + sigW; x += 4) g.fill(x, sy + sigH - 2, x + 2, sy + sigH - 1, INK);
        if (signState == 0) {
            String s = reachedEnd ? lang.clickToSign : lang.readFirst;
            g.drawString(font, Component.literal(s).withStyle(ChatFormatting.ITALIC), sigX + 4, sy + 8, reachedEnd ? SEAL : FADED, false);
        } else {
            int n = signState == 2 ? playerName.length() : Math.min(playerName.length(), (int) signReveal);
            g.pose().pushPose();
            g.pose().translate(sigX + 6, sy + 3, 0);
            g.pose().scale(1.6F, 1.6F, 1.0F);
            g.drawString(font, Component.literal(playerName.substring(0, n)).withStyle(ChatFormatting.ITALIC), 0, 0, SIGN_INK, false);
            g.pose().popPose();
            if (signState == 1 && n < playerName.length()) {
                int qx = sigX + 6 + (int) (font.width(playerName.substring(0, n)) * 1.6F);
                g.renderItem(new ItemStack(Items.FEATHER), qx, sy - 8);
            }
        }
        if (signState == 2) {
            int cx = sigX + sigW + 28, cy = sy + 10, r = 14;
            for (int dy = -r; dy <= r; dy++) {
                int w = (int) Math.sqrt(r * r - dy * dy);
                g.fill(cx - w, cy + dy, cx + w + 1, cy + dy + 1, SEAL);
            }
            for (int dy = -r + 3; dy <= r - 3; dy++) {
                int w = (int) Math.sqrt((r - 3) * (r - 3) - dy * dy);
                g.fill(cx - w, cy + dy, cx + w + 1, cy + dy + 1, 0xFFC0342E);
            }
            String mark = cfg.serverName.isEmpty() ? "✔" : cfg.serverName.substring(0, Math.min(4, cfg.serverName.length()));
            g.pose().pushPose();
            g.pose().translate(cx, cy, 0);
            g.pose().scale(0.7F, 0.7F, 1.0F);
            g.drawString(font, mark, -font.width(mark) / 2 + 1, -4, 0xFFFFE0C0, false);
            g.pose().popPose();
        }
    }
}
