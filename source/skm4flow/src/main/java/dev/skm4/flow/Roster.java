package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Who is online: faces that pop in one by one during the entrance, and small cards when somebody comes or goes later. */
final class Roster {
    private static final int FIRST = 12, STEP = 2, FACE = 14, GAP = 4;
    private static final double CARD = 3600;

    /** The player and not their skin: it is often still being downloaded when the card appears. */
    private record Notice(String name, PlayerInfo player, boolean joined, boolean admin, double since) {}

    private static final List<Notice> NOTICES = new ArrayList<>();
    private static int sounded;

    private Roster() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post e) -> {
            if (!NOTICES.isEmpty()) Flow.guard("The joined and left cards", () -> cards(e.getGuiGraphics()));
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> NOTICES.clear());
    }

    static void begin() { sounded = 0; }

    static void notice(PlayerInfo player, boolean joined, boolean admin) {
        if (!FlowConfig.notices()) return;
        if (NOTICES.size() >= 4) NOTICES.remove(0);
        NOTICES.add(new Notice(player.getProfile().getName(), player, joined, admin, Flow.now()));
        if (!Arrival.active()) Flow.sound(SoundEvents.CHICKEN_EGG, joined ? 1.5F : 1.0F, 0.25F);
    }

    /** t: ticks since the entrance began. here: ticks since the own player stood there, or below 0. */
    static void draw(GuiGraphics g, float t, float alpha, int bar, float here) {
        Minecraft mc = Minecraft.getInstance();
        float in = Flow.out((t - 6) / 10) * alpha;
        if (in < 0.04F || mc.getConnection() == null) return;
        Font font = mc.font;
        int w = g.guiWidth(), x = 24;
        List<PlayerInfo> others = new ArrayList<>(mc.getConnection().getListedOnlinePlayers());
        others.removeIf(i -> i.getProfile().getId().equals(mc.player.getUUID()));
        others.sort(Comparator.comparing(i -> i.getProfile().getName(), String.CASE_INSENSITIVE_ORDER));

        // Your own card first, then as many of the others as fit in two rows.
        List<Object[]> cards = new ArrayList<>();
        cards.add(new Object[]{mc.player.getGameProfile().getName(), mc.player.getSkin(), 0, 0});
        int right = Math.max(170, w * 43 / 100), cx = x + width(font, mc.player.getGameProfile().getName()) + GAP, row = 0, shown = 0;
        for (PlayerInfo i : others) {
            String name = i.getProfile().getName();
            int cw = width(font, name);
            if (cx + cw > right) {
                if (row == 1) break;
                row++;
                cx = x;
            }
            cards.add(new Object[]{name, i.getSkin(), cx - x, row});
            cx += cw + GAP;
            shown++;
        }
        int more = others.size() - shown;
        int bottom = g.guiHeight() - bar - 10, top = bottom - (row + 1) * (FACE + 4 + GAP) + GAP;
        int slide = Math.round((1 - Flow.out((t - 6) / 10)) * -14);

        g.pose().pushPose();
        g.pose().translate(slide, 0, 0);
        int head = top - 40;
        g.fill(x, head, x + 2, top - 6, Flow.argb(in, Flow.GOLD));
        g.pose().pushPose();
        g.pose().translate(x + 8, head, 0);
        g.pose().scale(2, 2, 1);
        text(g, font, Component.literal("SKM4"), 0, 0, Flow.CREAM, in);
        g.pose().popPose();
        text(g, font, Component.translatable("skm4flow.welcome", mc.player.getGameProfile().getName()), x + 8, head + 17, Flow.GOLD, in);
        text(g, font, others.isEmpty() ? Component.translatable("skm4flow.online.one") : Component.translatable("skm4flow.online", others.size() + 1),
                x + 8, head + 27, Flow.CREAM, in);
        g.pose().popPose();

        for (int n = 0; n < cards.size(); n++) {
            Object[] c = cards.get(n);
            // The others are already there and wait. The own card pops at the moment you do.
            float k = n == 0 ? here / 7F : (t - FIRST - (n - 1) * STEP) / 7F;
            if (k <= 0) continue;
            if (n > sounded) { sounded = n; Flow.sound(SoundEvents.ITEM_PICKUP, 0.9F + Math.min(n, 12) * 0.07F, 0.12F); }
            card(g, font, (String) c[0], (PlayerSkin) c[1], x + (int) c[2], top + (int) c[3] * (FACE + 4 + GAP), Flow.pop(k), alpha, n == 0 ? Flow.GOLD : Flow.CREAM, null, false);
        }
        if (more > 0 && t > FIRST + shown * STEP) text(g, font, Component.translatable("skm4flow.more", more), x + cx - x + 2, bottom - FACE + 1, Flow.CREAM, alpha);
    }

    private static int width(Font font, String name) { return FACE + 11 + font.width(name); }

    private static void text(GuiGraphics g, Font font, Component c, int x, int y, int rgb, float a) {
        if (a > 0.04F) g.drawString(font, c, x, y, Flow.argb(a, rgb), true);
    }

    private static void card(GuiGraphics g, Font font, String name, PlayerSkin skin, int x, int y, float size, float a, int rgb, Component tail, boolean admin) {
        if (a < 0.04F || size <= 0.01F) return;
        int w = width(font, name) + (tail == null ? 0 : font.width(tail) + 4), h = FACE + 4;
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x + h / 2F, y + h / 2F, 0);
        ps.scale(size, size, 1);
        ps.translate(-h / 2F, -h / 2F, 0);
        if (admin) g.fill(-1, -1, w + 1, h + 1, Flow.argb(a, Flow.GOLD));
        g.fill(0, 0, w, h, Flow.argb(admin ? a : 0.62F * a, admin ? Flow.MAROON : 0x1C0806));
        g.fill(0, 0, 1, h, Flow.argb(a, rgb));
        g.setColor(1, 1, 1, a);
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        PlayerFaceRenderer.draw(g, skin, 3, 2, FACE);
        g.setColor(1, 1, 1, 1);
        text(g, font, Component.literal(name), FACE + 7, 5, rgb, a);
        if (tail != null) text(g, font, tail, FACE + 11 + font.width(name), 5, 0xCDB89C, a);
        ps.popPose();
    }

    private static void cards(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        double now = Flow.now();
        NOTICES.removeIf(n -> now - n.since > CARD);
        if (Arrival.active() || mc.options.hideGui || mc.screen != null) return;
        // Left edge, growing upwards from just above the chat lines, so the two never lie on top of each other.
        int chat = net.minecraft.util.Mth.ceil(mc.gui.getChat().getHeight() * mc.gui.getChat().getScale());
        int y = Math.min(Math.round(g.guiHeight() * 0.42F), g.guiHeight() - 40 - chat - FACE - 8);
        for (Notice n : NOTICES) {
            float t = (float) (now - n.since);
            float away = Flow.in((t - (float) CARD + 300) / 300);
            int x = 6 - Math.round(away * 60);
            card(g, mc.font, n.name, skin(mc, n.player), x, y, Flow.pop(t / 330), 1 - away, n.joined ? n.admin ? 0xFFE08A : Flow.GOLD : 0xB9A08C,
                    Component.translatable((n.joined ? "skm4flow.joined" : "skm4flow.left") + (n.admin ? ".admin" : "")), n.admin);
            y -= FACE + 4 + GAP;
        }
    }

    /** The newest skin known: a server mod that changes skins sends the player to the list once more. */
    private static PlayerSkin skin(Minecraft mc, PlayerInfo player) {
        PlayerInfo now = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(player.getProfile().getId());
        return (now == null ? player : now).getSkin();
    }

    static void clear() { NOTICES.clear(); }
}
