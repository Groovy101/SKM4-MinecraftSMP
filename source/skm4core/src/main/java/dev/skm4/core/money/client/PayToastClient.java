package dev.skm4.core.money.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.money.PlaytimePay;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

import java.util.ArrayDeque;

/**
 * Playtime pay popups: a small translucent box that slides in on the middle right, "Received +RM10.00 / for playing", or the
 * daily limit notice. One at a time; the rest wait in a queue.
 */
public final class PayToastClient {
    private PayToastClient() {}

    private static final int W = 140, H = 30, MARGIN = 6;
    private static final long IN_MS = 220, HOLD_MS = 3500, OUT_MS = 300;
    private static final int FILL = 0xB0101814, EDGE = 0x80E8C25A, GOLD = 0xFFE8C25A, CREAM = 0xFFC9D6C9;

    private static final ArrayDeque<PlaytimePay.PayToast> QUEUE = new ArrayDeque<>();
    private static PlaytimePay.PayToast current;
    private static long shownAt;

    // ---- registration -----------------------------------------------------------------------------

    @EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Setup {
        private Setup() {}

        @SubscribeEvent
        public static void gui(RegisterGuiLayersEvent e) {
            e.registerAbove(VanillaGuiLayers.HOTBAR, SKM4Core.id("pay_toast"), (g, delta) -> render(g));
        }
    }

    @EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT)
    public static final class Events {
        private Events() {}

        @SubscribeEvent
        public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
            QUEUE.clear();
            current = null;
        }
    }

    // ---- packet -----------------------------------------------------------------------------------

    public static void show(PlaytimePay.PayToast t) {
        if (QUEUE.size() < 16) QUEUE.add(t);
    }

    // ---- drawing ----------------------------------------------------------------------------------

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        long now = Util.getMillis();
        if (current != null && now - shownAt >= IN_MS + HOLD_MS + OUT_MS) current = null;
        if (current == null) {
            current = QUEUE.poll();
            if (current == null) return;
            shownAt = now;
            // Pay popups are silent; only the daily cap rings.
            if (current.kind() == PlaytimePay.PayToast.CAP) sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 0.5F);
        }
        if (mc.options.hideGui) return;

        boolean cap = current.kind() == PlaytimePay.PayToast.CAP;
        String line1 = cap ? "Daily limit reached" : "Received +" + rm2(current.amount());
        String line2 = cap ? "No more playtime pay today" : "for playing";
        Font font = mc.font;
        // Fixed 140 wide; only grows if a line would not fit inside it.
        int w = Math.max(W, 20 + Math.max(font.width(line1), font.width(line2)) + 6);

        long t = now - shownAt;
        float off; // 0 = in place, 1 = fully off the right side
        if (t < IN_MS) {
            float c = 1 - t / (float) IN_MS;
            off = c * c * c; // ease-out
        } else if (t < IN_MS + HOLD_MS) {
            off = 0;
        } else {
            float o = Mth.clamp((t - IN_MS - HOLD_MS) / (float) OUT_MS, 0, 1);
            off = o * o; // ease-in on the way out
        }
        int sw = g.guiWidth(), sh = g.guiHeight();
        int x = sw - MARGIN - w + Math.round(off * (w + MARGIN));
        int y = sh / 2 - H / 2 - 20;

        box(g, x, y, w, H, FILL, EDGE);
        g.fill(x, y + 1, x + 2, y + H - 1, GOLD);
        coin(g, x + 8, y + (H - 8) / 2);
        g.drawString(font, line1, x + 20, y + 6, GOLD, true);
        g.drawString(font, line2, x + 20, y + 17, CREAM, false);
    }

    /** Always two decimals: RM10.00, RM2.50. */
    static String rm2(long sen) {
        if (sen < 0) return "-" + rm2(-sen);
        return String.format("RM%d.%02d", sen / 100, sen % 100);
    }

    private static void sound(net.minecraft.sounds.SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    /** A small gold coin (same as the give-money panel's). */
    private static void coin(GuiGraphics g, int x, int y) {
        g.fill(x + 1, y, x + 7, y + 8, 0xFF8A6A1E);
        g.fill(x, y + 1, x + 8, y + 7, 0xFF8A6A1E);
        g.fill(x + 1, y + 1, x + 7, y + 7, GOLD);
        g.fill(x + 3, y + 2, x + 5, y + 6, 0xFFFFF0B0);
    }

    /** Translucent box with a 1 px edge and cut corners. Nothing is drawn twice, so the fill keeps its own alpha. */
    private static void box(GuiGraphics g, int x, int y, int w, int h, int fill, int edge) {
        RenderSystem.enableBlend();
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        g.fill(x + 1, y, x + w - 1, y + 1, edge);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, edge);
        g.fill(x, y + 1, x + 1, y + h - 1, edge);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, edge);
    }
}
