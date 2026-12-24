package dev.skm4.peek.client;

import dev.skm4.peek.Kind;
import dev.skm4.peek.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** The small signs on the screen: icons in the player list, and who is typing. */
public final class Overlays {
    /** How much wider a row of the player list becomes. */
    public static final int TAB_ROOM = 11;

    private Overlays() {}

    public static boolean tab() {
        return PeekSettings.TAB.get() && !Peers.STATES.isEmpty();
    }

    public static void tabIcon(GuiGraphics g, int x, int y, PlayerInfo info) {
        if (!tab()) return;
        Net.State s = Peers.STATES.get(info.getProfile().getId());
        if (s == null) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 100);
        if ((s.flags() & Net.Doing.IDLE) != 0) g.blit(WorldView.BITS, 0, 0, 8, 8, 28, 8, 9, 9, 64, 64);
        else if ((s.flags() & Net.Doing.TYPING) != 0 || Kind.of(s.kind()) == Kind.CHAT) {
            double t = PeekClient.time();
            boolean typing = (s.flags() & Net.Doing.TYPING) != 0;
            for (int i = 0; i < 3; i++) {
                float jump = typing ? Math.max(0, Mth.sin((float) (t * 7.5 - i * 0.9))) * 2 : 0;
                g.pose().pushPose();
                g.pose().translate(i * 3, 4 - jump, 0);
                g.fill(0, 0, 2, 2, typing ? 0xFFFFFFFF : 0xFF9AA0AA);
                g.pose().popPose();
            }
        } else {
            ItemStack icon = s.icon() == Items.AIR ? Kind.of(s.kind()).icon() : new ItemStack(s.icon());
            if (!icon.isEmpty()) {
                g.pose().scale(0.5F, 0.5F, 0.5F);
                g.renderItem(icon, 0, 0);
            }
        }
        g.pose().popPose();
    }

    static void chat(GuiGraphics g, int height) {
        if (!PeekSettings.CHAT.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null || mc.player == null) return;
        List<String> names = new ArrayList<>();
        for (Net.State s : Peers.STATES.values()) {
            if ((s.flags() & Net.Doing.TYPING) == 0 || Kind.of(s.kind()) != Kind.CHAT || s.player().equals(mc.player.getUUID())) continue;
            PlayerInfo info = mc.getConnection().getPlayerInfo(s.player());
            if (info != null) names.add(info.getProfile().getName());
        }
        if (names.isEmpty()) return;
        names.sort(String::compareToIgnoreCase);
        Component text = switch (names.size()) {
            case 1 -> Component.translatable("skm4peek.typing.one", names.get(0));
            case 2 -> Component.translatable("skm4peek.typing.two", names.get(0), names.get(1));
            case 3 -> Component.translatable("skm4peek.typing.three", names.get(0), names.get(1), names.get(2));
            default -> Component.translatable("skm4peek.typing.many", names.size());
        };
        int y = height - 25, w = mc.font.width(text);
        g.fill(2, y - 1, 2 + w + 17, y + 9, mc.options.getBackgroundColor(0.5F));
        g.drawString(mc.font, text, 4, y, 0xFFFFFFFF, true);
        double t = PeekClient.time();
        for (int i = 0; i < 3; i++) {
            float jump = Math.max(0, Mth.sin((float) (t * 7.5 - i * 0.9))) * 2.5F;
            g.pose().pushPose();
            g.pose().translate(4 + w + 3 + i * 3, y + 6 - jump, 0);
            g.fill(0, 0, 2, 2, 0xFFFFFFFF);
            g.pose().popPose();
        }
    }
}
