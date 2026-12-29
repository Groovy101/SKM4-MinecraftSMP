package dev.skm4.cctv.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Stand-in for the class of the mod skm4cctv, only to compile against. */
public final class Displays {
    private Displays() {}
    public static boolean mayView(ServerPlayer player) { throw new AssertionError(); }
    public static boolean handsOff(ServerPlayer player) { throw new AssertionError(); }
    public static void open(ServerPlayer player, Level level, BlockPos display, String title) { throw new AssertionError(); }
}
