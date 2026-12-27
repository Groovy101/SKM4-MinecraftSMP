package dev.skm4.tv;

import dev.skm4.tv.compat.Craft;
import dev.skm4.tv.compat.Jail;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Who may do what with a TV. Only on the server; it never trusts what a game sends. */
final class Remote {
    private Remote() {}
    private static final double NEAR = 8;
    /** How long somebody may go on after the last click, in milliseconds. */
    private static final long LASTS = 5 * 60_000;
    /** Changes per second. */
    private static final int OFTEN = 5;

    /** The TV that a player has clicked. Without that click no packet is accepted, so nobody gets round a claim. */
    private static final class Seat {
        final ResourceKey<Level> dim; final BlockPos at;
        long until; double left = OFTEN; long last = System.nanoTime();
        Seat(ResourceKey<Level> dim, BlockPos at) { this.dim = dim; this.at = at; }
    }
    private static final Map<UUID, Seat> SEATS = new HashMap<>();
    static void forget(UUID who) { SEATS.remove(who); }
    static void forgetAll() { SEATS.clear(); }

    static boolean manages(ServerPlayer p, TvEntity t) { return p.hasPermissions(2) || p.getUUID().equals(t.owner()); }
    private static boolean near(ServerPlayer p, TvEntity t) { return Craft.toWorld(p.level(), t.getBlockPos().getCenter()).distanceToSqr(p.getEyePosition()) <= NEAR * NEAR; }
    private static void no(ServerPlayer p, Component c) { p.displayClientMessage(c.copy().withStyle(ChatFormatting.RED), true); }
    /** Whoever has not typed the password yet is a spectator too. */
    private static boolean away(ServerPlayer p) { return p instanceof FakePlayer || p.isSpectator() || !p.isAlive(); }

    /** Somebody has clicked the TV, and nothing has stopped the click. */
    static void open(ServerPlayer p, TvEntity t, boolean watch) {
        if (away(p) || !near(p, t)) return;
        if (Jail.holds(p)) { no(p, Net.msg("jailed")); return; }
        Seat old = SEATS.get(p.getUUID()), s = new Seat(p.level().dimension(), t.getBlockPos().immutable());
        // A new click must not refill what has been used up.
        if (old != null) { s.left = old.left; s.last = old.last; }
        s.until = System.currentTimeMillis() + LASTS;
        SEATS.put(p.getUUID(), s);
        PacketDistributor.sendToPlayer(p, new Net.Open(s.at, watch, manages(p, t), t.ownerName()));
    }

    /** The TV if this player may change something at it now, or null. */
    private static TvEntity seated(ServerPlayer p, BlockPos at, boolean manage) {
        Seat s = SEATS.get(p.getUUID());
        if (s == null || away(p) || !s.at.equals(at) || s.dim != p.level().dimension() || System.currentTimeMillis() > s.until || !p.level().isLoaded(at)) return null;
        long now = System.nanoTime();
        s.left = Math.min(OFTEN, s.left + (now - s.last) / 1e9 * OFTEN);
        s.last = now;
        if (s.left < 1) return null;
        s.left--;
        if (!(p.level().getBlockEntity(at) instanceof TvEntity t) || !near(p, t)) return null;
        if (Jail.holds(p)) { no(p, Net.msg("jailed")); return null; }
        if (!manages(p, t)) {
            if (manage) { no(p, Net.msg("not_yours")); return null; }
            if (t.locked()) { no(p, Net.msg("locked")); return null; }
        }
        s.until = System.currentTimeMillis() + LASTS;
        return t;
    }

    static void press(ServerPlayer p, Net.Press m) {
        TvEntity t = seated(p, m.at(), m.what() == Net.LOCK);
        if (t == null) return;
        switch (m.what()) {
            case Net.POWER -> t.power(m.value() != 0);
            case Net.CHANNEL -> t.channel(Channel.of(m.value()));
            case Net.VOLUME -> t.volume(m.value());
            case Net.LOCK -> t.lock(m.value() != 0);
            default -> {}
        }
    }

    static void paste(ServerPlayer p, Net.Paste m) {
        TvEntity t = seated(p, m.at(), true);
        if (t == null) return;
        Links.Found f = Links.read(m.text());
        if (f == null) { no(p, Net.msg("bad_link")); return; }
        t.link(f);
        SKM4Tv.LOG.info("{} set the TV at {} in {} to {} {}", p.getGameProfile().getName(), t.getBlockPos().toShortString(), p.level().dimension().location(), f.channel(), f.id());
    }
}
