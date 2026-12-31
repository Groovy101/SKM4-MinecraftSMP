package dev.skm4.sound.client;

import dev.skm4.sound.Kind;
import dev.skm4.sound.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.function.IntConsumer;

/** The window of a speaker, a stand or the console. The console also has the songs. */
final class DeviceScreen extends Screen {
    private static final int PAPER = 0xFFF3E7CF, EDGE = 0xFF6B4A2B, INK = 0xFF4A3220, PALE = 0xFF9A7F5F, RED = 0xFFC0392B, ROW = 12, CROSS = 14;
    private final Net.Open device;
    private final Kind kind;
    private String zone;
    private boolean on;
    private List<Net.Track> tracks;
    private String sure = "";                                     // the own song whose deletion was pressed once
    private Button add;
    private int x, y, w, h, listX, listY, listW, listH, scroll;

    private DeviceScreen(Net.Open m) { super(Component.translatable("block.skm4sound." + List.of("speaker", "mic_stand", "console", "pa").get(m.kind()))); device = m; kind = Kind.values()[m.kind()]; zone = m.zone(); on = m.on(); tracks = m.tracks(); }
    static void open(Net.Open m) { Adding.seen(); Minecraft.getInstance().setScreen(new DeviceScreen(m)); }
    static void songs(Net.Songs m) { if (Minecraft.getInstance().screen instanceof DeviceScreen s) { s.tracks = m.tracks(); s.sure = ""; s.scroll = Mth.clamp(s.scroll, 0, Math.max(0, s.tracks.size() - s.listH / ROW)); } }

    private void press(int what, int value, String text) { PacketDistributor.sendToServer(new Net.Press(device.at(), what, value, text)); }
    private Net.ZoneInfo info() { for (Net.ZoneInfo z : Speakers.plan.zones()) if (z.name().equals(zone)) return z; return new Net.ZoneInfo(0, zone, 100, 60, 36); }

    @Override protected void init() {
        boolean console = kind == Kind.CONSOLE;
        w = console ? Math.min(380, width - 10) : 200; h = console ? Math.min(226, height - 10) : 112;
        x = (width - w) / 2; y = (height - h) / 2;
        int cx = console ? x + w - 158 : x + 10, cw = console ? 148 : w - 20, cy = y + 24;
        List<String> zones = Speakers.plan.zones().stream().map(Net.ZoneInfo::name).toList();
        if (!zones.isEmpty()) addRenderableWidget(CycleButton.<String>builder(Component::literal).withValues(zones).withInitialValue(zones.contains(zone) ? zone : zones.getFirst())
            .create(cx, cy, cw, 20, Net.msg("zone_button"), (b, v) -> { zone = v; press(Net.ZONE, 0, v); rebuildWidgets(); }));
        cy += 24;
        if (kind == Kind.SPEAKER) addRenderableWidget(new Slide(cx, cy, cw, "speaker_volume", device.volume(), 100, v -> press(Net.VOLUME, v, "")));
        else {
            addRenderableWidget(CycleButton.onOffBuilder(on).create(cx, cy, cw, 20, Net.msg("mic_button"), (b, v) -> { on = v; press(Net.SWITCH, v ? 1 : 0, ""); }));
            addRenderableWidget(new Slide(cx, cy + 24, cw, "mic_volume", info().mic(), 150, v -> press(Net.MIC_VOLUME, v, "")));
        }
        if (!console) return;
        cy += 48;
        addRenderableWidget(new Slide(cx, cy, cw, "music_volume", info().music(), 100, v -> press(Net.MUSIC_VOLUME, v, "")));
        cy += 28;
        int q = (cw - 9) / 4;
        String[] face = {"|<", ">||", "[]", ">|"}; int[] what = {Net.BACK, Net.PAUSE, Net.STOP, Net.NEXT}; String[] name = {"back", "pause", "stop", "next"};
        for (int i = 0; i < 4; i++) { int k = i; addRenderableWidget(Button.builder(Component.literal(face[i]), b -> press(what[k], 0, "")).bounds(cx + i * (q + 3), cy, q, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Net.msg(name[i]))).build()); }
        addRenderableWidget(Button.builder(Net.msg("repeat"), b -> press(Net.REPEAT, 0, "")).bounds(cx, cy + 23, cw, 20).build());
        listX = x + 10; listY = y + 24; listW = w - 178; listH = (h - 72) / ROW * ROW;
        add = addRenderableWidget(Button.builder(Net.msg("add"), b -> Adding.choose()).bounds(listX - 1, listY + listH + 4, listW + 2, 20).tooltip(net.minecraft.client.gui.components.Tooltip.create(Net.msg("add_hint"))).build());
        scroll = Mth.clamp(scroll, 0, Math.max(0, tracks.size() - listH / ROW));
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float part) {
        super.renderBackground(g, mx, my, part);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, EDGE);
        g.fill(x, y, x + w, y + h, PAPER);
        g.fill(x, y, x + w, y + 17, 0xFFD9B98A);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float part) {
        super.render(g, mx, my, part);
        g.drawString(font, title, x + 10, y + 5, INK, false);
        if (kind == Kind.SPEAKER) g.drawWordWrap(font, Net.msg("speaker_help"), x + 10, y + 76, w - 20, PALE);
        if (kind != Kind.CONSOLE) return;
        g.fill(listX - 1, listY - 1, listX + listW + 1, listY + listH + 1, 0xFFB08D61);
        g.fill(listX, listY, listX + listW, listY + listH, 0xFFFFF8E8);
        Net.Playing now = Tape.state(info().id());
        for (int i = 0; i < listH / ROW && i + scroll < tracks.size(); i++) {
            Net.Track t = tracks.get(i + scroll);
            int ry = listY + i * ROW;
            boolean here = now != null && now.title().equals(t.title()), under = mx >= listX && mx < listX + listW && my >= ry && my < ry + ROW;
            if (here || under) g.fill(listX, ry, listX + listW, ry + ROW, here ? 0xFFF2C46B : 0xFFF5E6C8);
            boolean asked = t.id().equals(sure);
            boolean cross = added(t), onCross = cross && under && mx >= listX + listW - CROSS;
            if (asked) g.fill(listX, ry, listX + listW, ry + ROW, 0xFFF3C9BF);
            String time = asked ? Net.msg("sure").getString() : t.seconds() > 3600 ? Net.msg("endless").getString() : time(t.seconds());
            int tw = font.width(time) + (cross ? CROSS - 3 : 0);
            g.drawString(font, font.plainSubstrByWidth((t.own() ? "* " : "") + t.title(), listW - tw - 10), listX + 3, ry + 2, t.own() ? 0xFF8A3A12 : INK, false);
            g.drawString(font, time, listX + listW - tw - 5, ry + 2, asked ? RED : PALE, false);
            if (cross) {                                             // always there, so that everybody sees how a song goes away again
                int bx = listX + listW - CROSS;
                g.fill(bx, ry + 1, bx + 10, ry + 11, asked || onCross ? RED : 0xFFE3B9AC);
                g.drawString(font, "x", bx + 3, ry + 2, asked || onCross ? 0xFFFFFFFF : RED, false);
                if (onCross && !asked) setTooltipForNextRenderPass(Net.msg("delete"));
            }
        }
        int all = tracks.size(), seen = listH / ROW;
        if (all > seen) { int bar = Math.max(10, listH * seen / all), at = (listH - bar) * scroll / (all - seen); g.fill(listX + listW - 2, listY + at, listX + listW, listY + at + bar, PALE); }
        int cx = x + w - 158, cy = y + h - 45;
        g.drawString(font, font.plainSubstrByWidth(now == null ? Net.msg("nothing").getString() : now.title(), 148), cx, cy, INK, false);
        if (now != null) {
            int at = Tape.at(now.zone());
            g.fill(cx, cy + 11, cx + 148, cy + 14, 0xFFD9C6A2);
            g.fill(cx, cy + 11, cx + (int) (148L * Math.min(at, now.length()) / Math.max(1, now.length())), cy + 14, 0xFFC0392B);
            g.drawString(font, time(at / 1000) + (now.length() > 3_600_000 ? "" : " / " + time(now.length() / 1000)) + (now.paused() ? "  " + Net.msg("paused").getString() : "") + (now.repeat() ? "  " + Net.msg("repeats").getString() : ""), cx, cy + 17, PALE, false);
        }
        if (tracks.stream().anyMatch(Net.Track::own)) g.drawString(font, Net.msg("own_songs"), cx, cy + 29, 0xFF8A3A12, false);
        add.active = !Adding.busy();
        g.drawString(font, font.plainSubstrByWidth(Adding.news.getString(), listW), listX, listY + listH + 28, Adding.bad ? 0xFFC0392B : PALE, false);
    }
    /** Songs that were added at a console can be deleted there; files in the server's folder can't. */
    private static boolean added(Net.Track t) { return t.own() && t.id().endsWith(".skm"); }
    @Override public void onFilesDrop(List<java.nio.file.Path> files) { if (kind == Kind.CONSOLE) Adding.take(files); }
    private static String time(int s) { return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60; }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (kind == Kind.CONSOLE && button == 0 && mx >= listX && mx < listX + listW && my >= listY && my < listY + listH) {
            int i = (int) (my - listY) / ROW + scroll;
            if (i >= tracks.size()) return true;
            Net.Track t = tracks.get(i);
            if (added(t) && mx >= listX + listW - CROSS) { if (t.id().equals(sure)) press(Net.DELETE, 0, t.id()); sure = t.id().equals(sure) ? "" : t.id(); return true; }
            boolean asked = t.id().equals(sure);
            sure = "";
            if (!asked) press(Net.PLAY, 0, t.id());          // beside the x while it asks: no, so don't remove it, and don't play it either
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }
    @Override public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (kind != Kind.CONSOLE || mx > listX + listW) return super.mouseScrolled(mx, my, dx, dy);
        scroll = Mth.clamp(scroll - (int) Math.signum(dy) * 3, 0, Math.max(0, tracks.size() - listH / ROW));
        return true;
    }
    @Override public boolean isPauseScreen() { return false; }

    /** A volume. The server hears it when the mouse is let go, not with every pixel. */
    private static final class Slide extends AbstractSliderButton {
        private final String key; private final int most; private final IntConsumer tell; private int told;
        Slide(int x, int y, int w, String key, int now, int most, IntConsumer tell) { super(x, y, w, 20, Component.empty(), (double) now / most); this.key = key; this.most = most; this.tell = tell; told = now; updateMessage(); }
        private int now() { return (int) Math.round(value * most / 5) * 5; }
        @Override protected void updateMessage() { setMessage(Net.msg(key, now())); }
        @Override protected void applyValue() {}
        @Override public void onRelease(double mx, double my) { super.onRelease(mx, my); send(); }
        @Override public boolean keyReleased(int k, int s, int m) { send(); return super.keyReleased(k, s, m); }
        private void send() { if (now() != told) tell.accept(told = now()); }
    }
}
