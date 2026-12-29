package dev.skm4.tv.client;

import dev.skm4.tv.SKM4Tv;
import dev.skm4.tv.Channel;
import dev.skm4.tv.Links;
import dev.skm4.tv.Net;
import dev.skm4.tv.TvEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** The remote. It shows what the TV really does and only sends wishes; the server decides. */
final class TvScreen extends Screen {
    private static final int CREAM = 0xFFF4EAD0, GOLD = 0xFFF2B01E, DARK = 0xFF2A1A16, LINE = 0xFF5C3B2E, WOOD = 0xFF6B4530, GREY = 0xFFB5A898, RED = 0xFFFF7A66, GREEN = 0xFF9BD36A;
    private static final int WIDE = 244, HIGH = 190, PAD = 8;
    /** Further away than this the window closes; the server allows 14 blocks. */
    private static final double FAR = 15 * 15;

    private final BlockPos at;
    private final boolean manage;
    private final String owner;
    private int left, top;
    /** What the window was built for. When the TV changes, it is built again. */
    private int built;
    private String video = "";
    private EditBox field;
    private String typed = "";
    private Component note = Component.empty();
    private int noteColor;
    private Volume slider;
    private Key playKey;
    /** The loudness that still has to be sent, or -1. */
    private int volume = -1, wait;

    private TvScreen(BlockPos at, boolean manage, String owner) {
        super(tr("title"));
        this.at = at; this.manage = manage; this.owner = owner;
    }
    private static Component tr(String k, Object... a) { return Component.translatable("gui.skm4tv." + k, a); }

    /** The server has said yes. */
    static void open(BlockPos at, boolean watch, boolean manage, String owner) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getBlockEntity(at) instanceof TvEntity tv)) return;
        if (watch && tv.address() != null) ask(tv.address(), null);
        else if (mc.screen == null) mc.setScreen(new TvScreen(at, manage, owner));
    }
    /** The question of the game, which shows the whole address and warns about links of strangers. */
    private static void ask(String address, Screen back) { if (Minecraft.getInstance().screen == back) ConfirmLinkScreen.confirmLinkNow(back, address, false); }

    private TvEntity tv() { return minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(at) instanceof TvEntity t && !t.isRemoved() ? t : null; }
    private void send(int what, int value) { PacketDistributor.sendToServer(new Net.Press(at, what, value)); }
    @Override public boolean isPauseScreen() { return false; }

    // ---- building ----

    private static int state(TvEntity t) { return java.util.Objects.hash(t.on(), t.locked(), t.channel(), t.link(Channel.YOUTUBE), t.link(Channel.TWITCH)); }

    @Override protected void init() {
        left = (width - WIDE) / 2;
        top = Math.max(2, (height - HIGH) / 2);
        TvEntity t = tv();
        if (t == null) return;
        built = state(t);
        playKey = null;
        video = videoState(t);
        boolean may = manage || !t.locked();
        int x = left + PAD, w = WIDE - 2 * PAD, y = top + 22;

        key(x, y, 92, tr(t.on() ? "power.on" : "power.off"), t.on(), may, null, () -> send(Net.POWER, t.on() ? 0 : 1));
        key(x + 96, y, 30, Component.literal("CH -"), false, may, null, () -> step(-1));
        key(x + 128, y, 30, Component.literal("CH +"), false, may, null, () -> step(1));
        key(x + 162, y, w - 162, tr(t.locked() ? "locked" : "open"), t.locked(), manage, tr(t.locked() ? "locked.tip" : "open.tip"), () -> send(Net.LOCK, t.locked() ? 0 : 1));
        y += 22;
        int each = (w - 4 * (SKM4Tv.channels().size() - 1)) / SKM4Tv.channels().size();
        for (Channel c : SKM4Tv.channels()) key(x + c.ordinal() * (each + 4), y, each, tr("channel." + c.number()), t.channel() == c, may, null, () -> send(Net.CHANNEL, c.number()));
        y += 22;
        slider = addRenderableWidget(new Volume(x, y, w, volume >= 0 ? volume : t.volume()));
        slider.active = may;

        y = top + 122;
        if (t.address() != null) {
            boolean two = Video.installed();
            Key k = key(x, y, two ? (w - 4) / 2 : w, tr(two ? "watch.short" : "watch"), !two, true, Component.literal(t.address()), () -> ask(t.address(), this));
            k.setHeight(20);
            // Only this game: whether a browser is loaded and used at all.
            if (two) (playKey = key(x + (w - 4) / 2 + 4, y, w - (w - 4) / 2 - 4, Video.label(), Video.on(), Video.canPress(), tr("play.tip"), () -> { Video.press(); rebuildWidgets(); })).setHeight(20);
        } else if (t.channel() == Channel.CCTV && SKM4Tv.CAMERAS) {
            key(x, y, w, tr("cameras"), true, may, null, () -> { onClose(); send(Net.CAMERAS, 0); }).setHeight(20);
        }
        y += 24;
        if (manage) {
            field = addRenderableWidget(new EditBox(font, x + 1, y, w - 52, 16, tr("field")));
            field.setMaxLength(Links.LONGEST);
            field.setHint(tr("hint").copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            field.setValue(typed);
            field.setResponder(s -> { typed = s; note = Component.empty(); });
            key(x + w - 48, y - 1, 48, tr("set"), false, true, null, this::paste);
        } else field = null;
    }
    private Key key(int x, int y, int w, Component c, boolean lit, boolean active, Component tip, Runnable does) {
        Key k = addRenderableWidget(new Key(x, y, w, c, lit, does));
        k.active = active;
        if (tip != null) k.setTooltip(Tooltip.create(tip));
        return k;
    }

    private void step(int by) { TvEntity t = tv(); if (t != null) send(Net.CHANNEL, Math.floorMod(t.channel().ordinal() + by, SKM4Tv.channels().size()) + 1); }
    /** Changes when the key has to be built again. Its text, which counts up while loading, is set without that: the slider and the field stay usable. */
    private static String videoState(TvEntity t) { return t.address() == null || !Video.installed() ? "" : "" + Video.on() + Video.canPress(); }
    private void paste() {
        Links.Found f = Links.read(typed);
        if (f == null) { say(tr(typed.isBlank() ? "empty" : "bad"), RED); return; }
        PacketDistributor.sendToServer(new Net.Paste(at, typed.strip()));
        say(tr(f.channel() == Channel.YOUTUBE ? "done.video" : "done.name", f.id()), GREEN);
        typed = "";
        field.setValue("");
        say(note, noteColor);
    }
    private void say(Component c, int color) { note = c; noteColor = color; }

    // ---- running ----

    @Override public void tick() {
        TvEntity t = tv();
        if (t == null || minecraft.player == null || !minecraft.player.isAlive() || View.of(t).at.distanceToSqr(minecraft.player.getEyePosition()) > FAR) { onClose(); return; }
        if (wait > 0) wait--;
        if (playKey != null) playKey.setMessage(Video.label());
        // While the slider moves, the server gets four values a second and not every single one.
        if (volume >= 0 && wait == 0) { send(Net.VOLUME, volume); volume = -1; wait = 5; }
        if (state(t) != built || !videoState(t).equals(video)) {
            boolean typing = field != null && getFocused() == field;
            Component n = note;
            rebuildWidgets();
            note = n;
            if (typing && field != null) setFocused(field);
        } else if (slider != null && volume < 0 && wait == 0 && !slider.held) slider.show(t.volume());
    }
    @Override public void removed() { if (volume >= 0 && minecraft.getConnection() != null) send(Net.VOLUME, volume); volume = -1; }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        boolean typing = field != null && field.isFocused();
        if (typing && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) { paste(); return true; }
        if (super.keyPressed(key, scan, mods)) return true;
        if (!typing && minecraft.options.keyInventory.matches(key, scan)) { onClose(); return true; }
        return false;
    }

    // ---- drawing ----

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float t) {
        // The world stays clear, so that the TV behind can be seen while switching.
        g.fill(left - 2, top - 2, left + WIDE + 2, top + HIGH + 2, 0x60000000);
        g.fill(left, top, left + WIDE, top + HIGH, DARK);
        g.fill(left + 1, top + 1, left + WIDE - 1, top + HIGH - 1, WOOD);
        g.fill(left + 3, top + 3, left + WIDE - 3, top + HIGH - 3, 0xFF3A2620);
        g.fill(left + 3, top + 3, left + WIDE - 3, top + 18, LINE);
        TvEntity tv = tv();
        if (tv == null) return;
        // The little screen in the remote.
        g.fill(left + PAD, top + 86, left + WIDE - PAD, top + 120, DARK);
        g.fill(left + PAD + 1, top + 87, left + WIDE - PAD - 1, top + 119, 0xFF1A100E);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float t) {
        super.render(g, mx, my, t);
        g.drawString(font, title, left + PAD, top + 7, GOLD, false);
        String name = owner.isEmpty() ? tr("no_owner").getString() : tr("owner", owner).getString();
        name = font.plainSubstrByWidth(name, WIDE - 2 * PAD - 10 - font.width(title));
        g.drawString(font, name, left + WIDE - PAD - font.width(name), top + 7, CREAM, false);
        TvEntity tv = tv();
        if (tv == null) return;
        Channel c = tv.channel();
        int x = left + PAD + 5, y = top + 90, w = WIDE - 2 * PAD - 10;
        if (c == Channel.TRAILER) lines(g, tr("music"), x, y, w, 3, GREY);
        else if (c == Channel.CCTV) lines(g, tr(SKM4Tv.CAMERAS ? "cctv" : "cctv.none"), x, y, w, 3, GREY);
        else if (tv.address() == null) lines(g, tr(manage ? "nothing.mine" : "nothing"), x, y, w, 3, GREY);
        else {
            Web.Entry e = Web.known(c, tv.link(c));
            int n = lines(g, Component.literal(e == null ? tv.link(c) : e.title()), x, y, w, 2, CREAM);
            g.drawString(font, font.plainSubstrByWidth(tv.address().substring("https://www.".length()), w), x, y + n * 9 + 1, GREY, false);
        }
        int below = top + HIGH - 22;
        if (!note.getString().isEmpty()) lines(g, note, left + PAD, below, WIDE - 2 * PAD, 2, noteColor);
        else if (manage) lines(g, tr("field"), left + PAD, below, WIDE - 2 * PAD, 2, GREY);
        else lines(g, tr(tv.locked() ? "is_locked" : "only_owner"), left + PAD, below - 20, WIDE - 2 * PAD, 2, GREY);
    }
    private int lines(GuiGraphics g, Component c, int x, int y, int w, int most, int color) {
        List<FormattedCharSequence> l = font.split(c, w);
        int n = Math.min(most, l.size());
        for (int i = 0; i < n; i++) g.drawString(font, l.get(i), x, y + i * 9, color, false);
        return n;
    }

    // ---- controls ----

    /** A cream key on the wooden remote. */
    private static final class Key extends AbstractWidget {
        private final Runnable does;
        private final boolean lit;
        Key(int x, int y, int w, Component c, boolean lit, Runnable does) { super(x, y, w, 18, c); this.lit = lit; this.does = does; }
        @Override public void onClick(double x, double y) { does.run(); }
        @Override public boolean keyPressed(int key, int scan, int mods) {
            if (!active || !visible || key != GLFW.GLFW_KEY_ENTER && key != GLFW.GLFW_KEY_KP_ENTER && key != GLFW.GLFW_KEY_SPACE) return false;
            playDownSound(Minecraft.getInstance().getSoundManager());
            does.run();
            return true;
        }
        @Override protected void renderWidget(GuiGraphics g, int mx, int my, float t) {
            int x = getX(), y = getY(), face = !active ? 0xFF8A7A6C : lit ? GOLD : isHoveredOrFocused() ? 0xFFFFF8E6 : CREAM, shade = !active ? 0xFF6B5C50 : lit ? 0xFFB87C10 : 0xFFC4B08A;
            g.fill(x, y, x + width, y + height, DARK);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, shade);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 3, face);
            var f = Minecraft.getInstance().font;
            String s = f.plainSubstrByWidth(getMessage().getString(), width - 2);
            g.drawString(f, s, x + (width - f.width(s) + 1) / 2, y + (height - 9) / 2, active ? DARK : 0xFF4A3C34, false);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput n) { defaultButtonNarrationText(n); }
    }

    private final class Volume extends AbstractSliderButton {
        boolean held;
        Volume(int x, int y, int w, int now) { super(x, y, w, 16, Component.empty(), now / 100.0); updateMessage(); }
        private int percent() { return (int) Math.round(value * 100); }
        void show(int v) { if (percent() != v) { value = v / 100.0; updateMessage(); } }
        @Override protected void updateMessage() { setMessage(tr("volume", percent())); }
        @Override protected void applyValue() { volume = percent(); }
        @Override public void onClick(double x, double y) { held = true; super.onClick(x, y); }
        @Override public void onRelease(double x, double y) { held = false; super.onRelease(x, y); }
        @Override public void renderWidget(GuiGraphics g, int mx, int my, float t) {
            int x = getX(), y = getY(), k = x + 2 + (int) (value * (width - 10));
            g.fill(x, y, x + width, y + height, DARK);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF1A100E);
            g.fill(x + 1, y + 1, k + 3, y + height - 1, active ? 0xFF9A5F1E : 0xFF4A3C34);
            g.fill(k - 1, y, k + 7, y + height, DARK);
            g.fill(k, y + 1, k + 6, y + height - 1, !active ? 0xFF8A7A6C : isHoveredOrFocused() ? 0xFFFFF8E6 : CREAM);
            var f = Minecraft.getInstance().font;
            g.drawString(f, getMessage(), x + (width - f.width(getMessage())) / 2, y + 4, 0xFFFFFFFF, true);
        }
    }
}
