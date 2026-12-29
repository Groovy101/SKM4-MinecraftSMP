package dev.skm4.tv.compat;

import dev.skm4.cctv.api.Displays;
import dev.skm4.tv.Net;
import dev.skm4.tv.SKM4Tv;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

/** The window of skm4cctv in which cameras are put onto a TV. Only called when that mod is there. */
public final class Cameras {
    private Cameras() {}

    /** A guest in a closed room of SKM4 Core: they look at the cameras there and touch nothing that shows them. */
    public static boolean handsOff(ServerPlayer p) {
        try { return Displays.handsOff(p); } catch (LinkageError e) { return false; }
    }

    public static void open(ServerPlayer p, BlockPos tv) {
        try {
            if (Displays.mayView(p)) Displays.open(p, p.level(), tv, "TV");
            else p.displayClientMessage(Net.msg("no_cameras").withStyle(ChatFormatting.RED), true);
        } catch (LinkageError e) { SKM4Tv.LOG.warn("[SKM4 TV] The cameras do not fit this TV", e); }
    }
}
