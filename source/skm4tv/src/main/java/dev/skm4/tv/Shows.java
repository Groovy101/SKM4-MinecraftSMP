package dev.skm4.tv;

import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** The TVs in the loaded part of the world. TVs near each other show the same moment of the film or of a video, so one film, one browser and one sound are enough for all of them. */
final class Shows {
    private Shows() {}
    private static final double TOGETHER = 48;
    private static final Set<TvEntity> ALL = Collections.newSetFromMap(new IdentityHashMap<>());

    static void add(TvEntity t) { ALL.add(t); }
    static void remove(TvEntity t) { ALL.remove(t); }
    static void clear() { ALL.clear(); }

    /** Every ten seconds the players hear what time it is, so that all of them see the same moment. Not on servers without a TV. */
    static void tick(MinecraftServer s) { if (s.getTickCount() % 200 == 0 && !ALL.isEmpty() && s.getPlayerCount() > 0) PacketDistributor.sendToAllPlayers(new Net.Now(Clock.wall())); }

    /** When the film of this TV began: with the nearest one that is already showing it, otherwise now. */
    static long start(TvEntity t) {
        TvEntity best = null;
        double far = TOGETHER * TOGETHER;
        for (TvEntity o : ALL) {
            if (o == t || !o.plays() || o.isRemoved() || o.getLevel() != t.getLevel() || o.channel() != t.channel() || !o.link(o.channel()).equals(t.link(t.channel()))) continue;
            double d = o.getBlockPos().distSqr(t.getBlockPos());
            if (d < far) { far = d; best = o; }
        }
        return best == null ? Clock.wall() : best.start();
    }
}
