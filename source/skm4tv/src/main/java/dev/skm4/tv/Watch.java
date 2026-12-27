package dev.skm4.tv;

import net.minecraft.core.BlockPos;

/** What only the game of a player does. A server never sets it, so it never touches a class of the client. */
public interface Watch {
    /** A TV has come into the loaded world. */
    default void added(TvEntity tv) {}
    /** The server lets this player use the remote. watch: ask about the link right away. manage: may set the link and the lock. */
    default void open(BlockPos pos, boolean watch, boolean manage, String owner) {}

    final class Hook {
        private Hook() {}
        public static Watch now = new Watch() {};
    }
}
