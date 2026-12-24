package dev.skm4.core.client;

import dev.skm4.core.net.SkmNetwork;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Shown in the cell: why, how long, and the offer to pay Pak Suharto to look away. */
public class BailScreen extends Screen {
    private static final int BOARD = 0xF0123A30, FRAME = 0xFF7A4E2A, GOLD = 0xFFF7D774, CHALK = 0xFFF4F4EE, SOFT = 0xFFA9D5B9, RED = 0xFFFF9A8A;

    private final SkmNetwork.OpenBail info;
    private final long openedAt = Util.getMillis();
    private int left, top, w, h;

    public BailScreen(SkmNetwork.OpenBail info) {
        super(Component.translatable("screen.skm4core.bail.title"));
        this.info = info;
    }

    @Override
    protected void init() {
        w = Math.min(300, width - 20);
        h = 150;
        left = (width - w) / 2;
        top = (height - h) / 2;
        int bw = (w - 30) / 2, by = top + h - 28;
        Button pay = addRenderableWidget(Button.builder(Component.translatable("screen.skm4core.bail.pay"), b -> {
            minecraft.player.connection.sendCommand("bail pay");
            onClose();
        }).bounds(left + 10, by, bw, 20).build());
        pay.active = info.canPay();
        pay.visible = info.bail();
        addRenderableWidget(Button.builder(Component.translatable("screen.skm4core.bail.wait"), b -> onClose())
                .bounds(info.bail() ? left + 20 + bw : left + (w - bw) / 2, by, bw, 20).build());
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.fill(left - 3, top - 3, left + w + 3, top + h + 3, FRAME);
        g.fill(left, top, left + w, top + h, BOARD);
        int x = left + 12, y = top + 10;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(2, 2, 1);
        g.drawString(font, title, 0, 0, GOLD, false);
        g.pose().popPose();
        y += 24;
        y = lines(g, info.victim().isEmpty() ? Component.translatable("screen.skm4core.bail.reason_admin")
                : Component.translatable("screen.skm4core.bail.reason", info.victim()), x, y, CHALK);
        int left = Math.max(0, info.ticks() - (int) ((Util.getMillis() - openedAt) / 50));
        int s = (left + 19) / 20;
        g.drawString(font, Component.translatable("screen.skm4core.bail.time", String.format("%d:%02d", s / 60, s % 60)), x, y + 4, GOLD, false);
        y += 15;
        y = lines(g, Component.translatable("screen.skm4core.bail.time_note"), x, y, SOFT) + 6;
        if (!info.bail()) {
            lines(g, Component.translatable("screen.skm4core.bail.none"), x, y, CHALK);
        } else {
            y = lines(g, Component.translatable("screen.skm4core.bail.offer", info.price()), x, y, CHALK);
            if (!info.canPay()) lines(g, Component.translatable("screen.skm4core.bail.poor"), x, y, RED);
            else if (!info.victim().isEmpty()) lines(g, Component.translatable("screen.skm4core.bail.share", info.victim()), x, y, SOFT);
        }
    }

    private int lines(GuiGraphics g, Component text, int x, int y, int color) {
        for (FormattedCharSequence line : font.split(text, w - 24)) {
            g.drawString(font, line, x, y, color, false);
            y += 10;
        }
        return y;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
