package dev.skm4.tv;

import dev.skm4.tv.compat.Cameras;
import dev.skm4.tv.compat.Craft;
import dev.skm4.tv.compat.Jail;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Who may do what with a TV. On the server, except for aimed; it never trusts what a game sends. */
public final class Remote {
    private Remote() {}
    static final double NEAR = 14;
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
    static void forget(UUID who) { SEATS.remove(who); POINTED.remove(who); }
    static void forgetAll() { SEATS.clear(); POINTED.clear(); }

    static boolean manages(ServerPlayer p, TvEntity t) { return p.hasPermissions(2) || p.getUUID().equals(t.owner()); }
    private static boolean near(ServerPlayer p, TvEntity t) { return Craft.toWorld(p.level(), t.getBlockPos().getCenter()).distanceToSqr(p.getEyePosition()) <= NEAR * NEAR; }
    private static void no(ServerPlayer p, Component c) { p.displayClientMessage(c.copy().withStyle(ChatFormatting.RED), true); }
    /** Whoever has not typed the password yet is a spectator too. */
    private static boolean away(ServerPlayer p) { return p instanceof FakePlayer || p.isSpectator() || !p.isAlive(); }

    /** Is this TV showing cameras to a guest who may only look at them? Then they are told so, and nothing else happens. */
    private static boolean closed(ServerPlayer p, TvEntity t) {
        if (!SKM4Tv.CAMERAS || t.channel() != Channel.CCTV || !Cameras.handsOff(p)) return false;
        no(p, Net.msg("owner_only"));
        return true;
    }

    /** Somebody has clicked the TV, and nothing has stopped the click. */
    static void open(ServerPlayer p, TvEntity t, boolean watch) {
        if (away(p) || !near(p, t)) return;
        if (Jail.holds(p)) { no(p, Net.msg("jailed")); return; }
        if (closed(p, t)) return;
        Seat old = SEATS.get(p.getUUID()), s = new Seat(p.level().dimension(), t.getBlockPos().immutable());
        // A new click must not refill what has been used up.
        if (old != null) { s.left = old.left; s.last = old.last; }
        s.until = System.currentTimeMillis() + LASTS;
        SEATS.put(p.getUUID(), s);
        PacketDistributor.sendToPlayer(p, new Net.Open(s.at, watch, manages(p, t), t.ownerName()));
    }

    /** The block of a Big TV that somebody looks at, however far their hand reaches, or null. Both sides ask this. */
    public static BlockHitResult aimed(Player p) {
        Vec3 eye = p.getEyePosition();
        BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(p.getViewVector(1).scale(NEAR)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        return hit.getType() == HitResult.Type.BLOCK && p.level().getBlockState(hit.getBlockPos()).getBlock() instanceof BigTvBlock ? hit : null;
    }
    /**
     * The remote of a Big TV that hangs too high for a hand. Where the player looks and what is in between is measured here again; then everybody who may stop
     * an ordinary click is asked: claims, the protection of the spawn, the jail, a closed room.
     */
    static void point(ServerPlayer p, BlockPos at) {
        if (away(p) || !p.getMainHandItem().isEmpty() || !at.closerToCenterThan(p.getEyePosition(), NEAR + 2)) return;
        long now = System.nanoTime();
        Long before = POINTED.get(p.getUUID());
        if (before != null && now - before < 200_000_000L) return;
        POINTED.put(p.getUUID(), now);
        BlockHitResult hit = aimed(p);
        TvEntity t = hit == null ? null : TvBlock.at(p.level(), hit.getBlockPos());
        // The head may have moved a little on the way here, but it has to be the same TV.
        if (t == null || TvBlock.at(p.level(), at) != t || !near(p, t) || !p.serverLevel().mayInteract(p, hit.getBlockPos())) return;
        var click = CommonHooks.onRightClickBlock(p, InteractionHand.MAIN_HAND, hit.getBlockPos(), hit);
        if (!click.isCanceled() && !click.getUseBlock().isFalse()) open(p, t, false);
    }
    private static final Map<UUID, Long> POINTED = new HashMap<>();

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
        // The owner may have switched to the cameras while the window was open.
        if (closed(p, t)) return null;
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
            case Net.CHANNEL -> {
                Channel c = Channel.of(m.value());
                // From there they would not get back to another channel.
                if (c == Channel.CCTV && SKM4Tv.CAMERAS && Cameras.handsOff(p)) no(p, Net.msg("owner_only"));
                else if (SKM4Tv.channels().contains(c)) t.channel(c);
            }
            case Net.VOLUME -> t.volume(m.value());
            case Net.LOCK -> t.lock(m.value() != 0);
            case Net.CAMERAS -> { if (SKM4Tv.CAMERAS && t.channel() == Channel.CCTV) Cameras.open(p, t.getBlockPos()); }
            default -> {}
        }
    }

    static void paste(ServerPlayer p, Net.Paste m) {
        TvEntity t = seated(p, m.at(), true);
        if (t == null) return;
        if (!Rules.LINKS.get() && !p.hasPermissions(2)) { no(p, Net.msg("links_off")); return; }
        Links.Found f = Links.read(m.text());
        if (f == null) { no(p, Net.msg("bad_link")); return; }
        t.link(f);
        SKM4Tv.LOG.info("{} set the TV at {} in {} to {} {}", p.getGameProfile().getName(), t.getBlockPos().toShortString(), p.level().dimension().location(), f.channel(), f.id());
    }
}
