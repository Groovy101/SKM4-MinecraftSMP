package dev.skm4.sound;

import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The open microphones. The main thread decides who talks where and who hears it; the voice chat's thread only passes the sound on ({@link #spoken}).
 * Whatever is unclear closes the microphone: no rights any more, too far away, dead, the device gone, the time over.
 */
final class Live {
    private Live() {}
    enum How { WIRELESS, STAND, PA }

    /** One open microphone. out: every listener's own channel, with its own number, because a number that starts again from 0 would be thrown away as late. */
    private static final class Mic {
        final How how; final int zone; final GlobalPos at; final Map<UUID, StaticAudioChannel> out = new ConcurrentHashMap<>();
        /** Listeners who hear the speakers well: for them the voice from the mouth is left out. Further away the speakers are faint, then the mouth counts, too. */
        final Set<UUID> well = ConcurrentHashMap.newKeySet();
        Mic(How how, int zone, GlobalPos at) { this.how = how; this.zone = zone; this.at = at; }
        boolean same(Mic o) { return o != null && how == o.how && zone == o.zone && java.util.Objects.equals(at, o.at); }
    }
    private static final Map<UUID, Mic> MICS = new ConcurrentHashMap<>();
    /** Who holds the use key with the wireless microphone in the hand. */
    private static final Set<UUID> HOLDING = new HashSet<>();
    private static final AtomicLong COUNT = new AtomicLong(System.nanoTime());

    /** The announcement that is on, or null. The microphone opens at liveAt, when the chime is over. */
    private static final class Call { final UUID who; final GlobalPos at; final int liveAt, end; Call(UUID who, GlobalPos at, int liveAt, int end) { this.who = who; this.at = at; this.liveAt = liveAt; this.end = end; } }
    private static Call call;
    private static final int CHIME = 42;                    // ticks, the length of pa_open
    /** After an announcement players wait a little for the next one, so that nobody plays with the chime. Staff need not wait. */
    private static final int PAUSE = 15 * 20;
    private static int quietUntil;

    // ---- from the voice chat's threads ----
    static void spoken(UUID who, byte[] opus) {
        Mic m = MICS.get(who);
        if (m == null) return;
        for (StaticAudioChannel c : m.out.values()) { if (opus.length == 0) c.flush(); else c.send(opus); }
    }
    static boolean gets(UUID who, UUID listener) { Mic m = MICS.get(who); return m != null && m.well.contains(listener) && m.out.containsKey(listener); }

    // ---- main thread ----
    static void hold(ServerPlayer p, boolean on) {
        if (on && !Rules.mayTalk(p)) { p.displayClientMessage(Net.msg("staff"), true); return; }
        if (on ? HOLDING.add(p.getUUID()) : HOLDING.remove(p.getUUID())) { PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new Net.Holding(p.getId(), on)); decide(p); }
    }
    static void show(ServerPlayer to, ServerPlayer other) { PacketDistributor.sendToPlayer(to, new Net.Holding(other.getId(), HOLDING.contains(other.getUUID()))); }

    /** A click on the PA device: starts an announcement or ends the own one. */
    static void pa(ServerPlayer p, BlockPos at) {
        MinecraftServer s = p.server;
        if (call != null) {
            ServerPlayer other = s.getPlayerList().getPlayer(call.who);
            // Staff can end the announcement of a player.
            if (call.who.equals(p.getUUID()) || Rules.may(p) && (other == null || !Rules.may(other))) hangUp(s); else p.displayClientMessage(Net.msg("pa_busy"), true);
            return;
        }
        if (Zones.of(s).off) { p.displayClientMessage(Net.msg("off"), true); return; }
        int now = s.getTickCount();
        if (now < quietUntil && !Rules.may(p)) { p.displayClientMessage(Net.msg("pa_pause", (quietUntil - now + 19) / 20), true); return; }
        call = new Call(p.getUUID(), GlobalPos.of(p.level().dimension(), at.immutable()), now + CHIME, now + CHIME + Rules.PA_SECONDS.get() * 20);
        if (p.level().getBlockEntity(at) instanceof DeviceEntity d) DeviceBlock.light(d, true);
        PacketDistributor.sendToAllPlayers(new Net.Chime(true));
        PacketDistributor.sendToPlayer(p, new Net.OnAir(How.PA.ordinal() + 1, "", false));
        SKM4Sound.LOG.info("[SKM4 sound] {} opens the PA device", p.getScoreboardName());
    }
    private static void hangUp(MinecraftServer s) {
        Call c = call;
        if (c == null) return;
        call = null;
        quietUntil = s.getTickCount() + PAUSE;
        if (s.getLevel(c.at.dimension()) instanceof net.minecraft.server.level.ServerLevel l && l.isLoaded(c.at.pos()) && l.getBlockEntity(c.at.pos()) instanceof DeviceEntity d) DeviceBlock.light(d, false);
        PacketDistributor.sendToAllPlayers(new Net.Chime(false));
        ServerPlayer p = s.getPlayerList().getPlayer(c.who);
        if (p != null) { set(p, null); PacketDistributor.sendToPlayer(p, new Net.OnAir(0, "", false)); decide(p); } else drop(c.who);
        SKM4Sound.LOG.info("[SKM4 sound] The PA device is closed");
    }

    static void tick(MinecraftServer s) {
        int t = s.getTickCount();
        if (call != null) {
            ServerPlayer p = s.getPlayerList().getPlayer(call.who);
            if (p == null || t >= call.end || !p.isAlive() || p.isSpectator() || !Rules.mayTalk(p) || p.level().dimension() != call.at.dimension() || !call.at.pos().closerToCenterThan(p.position(), 5)
                || !(p.level().getBlockEntity(call.at.pos()) instanceof DeviceEntity) || Zones.of(s).off) hangUp(s);
            else if (t == call.liveAt) decide(p);
        }
        if (t % 5 != 0) return;
        for (ServerPlayer p : s.getPlayerList().getPlayers()) decide(p);
        if (t % 10 == 0) for (var e : MICS.entrySet()) { ServerPlayer p = s.getPlayerList().getPlayer(e.getKey()); if (p == null) drop(e.getKey()); else listeners(p, e.getValue()); }
    }

    /** Which microphone is this player at now? */
    private static void decide(ServerPlayer p) {
        Zones z = Zones.of(p.server);
        Mic want = null;
        ItemStack hand = p.getItemInHand(InteractionHand.MAIN_HAND);
        if (HOLDING.contains(p.getUUID()) && !(hand.getItem() instanceof MicItem)) hold(p, false);
        if (!z.off && p.isAlive() && !p.isSpectator() && Rules.mayTalk(p)) {
            if (call != null && call.who.equals(p.getUUID())) { if (p.server.getTickCount() < call.liveAt) { set(p, null); return; } want = new Mic(How.PA, Zones.ALL, call.at); }
            else if (HOLDING.contains(p.getUUID())) want = new Mic(How.WIRELESS, z.or(hand.get(SKM4Sound.ZONE.get())).id, null);
            else want = stand(p, z);
        }
        Mic now = MICS.get(p.getUUID());
        if (want == null ? now == null : want.same(now)) return;
        if (want != null && want.how == How.WIRELESS && !Rules.may(p)) {   // staff always get through; whoever only stands at a stand does not take a place away
            int busy = 0;
            for (var e : MICS.entrySet()) if (!e.getKey().equals(p.getUUID()) && e.getValue().how == How.WIRELESS && e.getValue().zone == want.zone) busy++;
            if (busy >= Rules.TALKERS.get()) { if (p.server.getTickCount() % 40 < 5) p.displayClientMessage(Net.msg("busy"), true); want = null; if (now == null) return; }
        }
        set(p, want);
        PacketDistributor.sendToPlayer(p, want == null ? new Net.OnAir(0, "", false) : new Net.OnAir(want.how.ordinal() + 1, want.zone == Zones.ALL ? "" : z.zones.get(want.zone).name, true));
    }
    /** A switched-on stand or console within two and a half blocks: the nearest one counts. */
    private static Mic stand(ServerPlayer p, Zones z) {
        Mic best = null;
        double near = 2.5 * 2.5;
        for (var e : z.devices.entrySet()) {
            Zones.Device d = e.getValue();
            if (!d.on() || d.kind() != Kind.STAND && d.kind() != Kind.CONSOLE || e.getKey().dimension() != p.level().dimension()) continue;
            double q = e.getKey().pos().distToCenterSqr(p.getX(), p.getY() + .5, p.getZ());
            if (q < near && z.zones.containsKey(d.zone())) { near = q; best = new Mic(How.STAND, d.zone(), e.getKey()); }
        }
        return best;
    }
    private static void set(ServerPlayer p, Mic m) {
        drop(p.getUUID());
        if (m == null) return;
        listeners(p, m);
        MICS.put(p.getUUID(), m);
    }
    private static void drop(UUID who) { Mic m = MICS.remove(who); if (m != null) m.out.values().forEach(StaticAudioChannel::flush); }

    /** Everybody near a speaker of the zone, except the talker. Only changes are touched, so nobody loses a word. */
    private static void listeners(ServerPlayer talker, Mic m) {
        VoicechatServerApi api = Voice.server;
        if (api == null) return;
        Zones z = Zones.of(talker.server);
        for (ServerPlayer p : talker.server.getPlayerList().getPlayers()) {
            VoicechatConnection c = p == talker ? null : api.getConnectionOf(p.getUUID());
            boolean hears = c != null && c.isInstalled() && c.isConnected() && !c.isDisabled() && z.hears(p, m.zone, 1, 4);
            if (hears && z.hears(p, m.zone, .65, 0)) m.well.add(p.getUUID()); else m.well.remove(p.getUUID());
            if (hears == m.out.containsKey(p.getUUID())) continue;
            if (!hears) { StaticAudioChannel old = m.out.remove(p.getUUID()); if (old != null) old.flush(); continue; }
            StaticAudioChannel n = api.createStaticAudioChannel(Voice.number(m.zone, COUNT.incrementAndGet()), api.fromServerLevel(p.serverLevel()), c);
            if (n == null) continue;
            n.setBypassGroupIsolation(true);
            n.setCategory(Voice.TALK);
            m.out.put(p.getUUID(), n);
        }
        m.out.keySet().removeIf(id -> talker.server.getPlayerList().getPlayer(id) == null);
    }

    static void gone(UUID who) { HOLDING.remove(who); drop(who); }
    /** The lamp of the PA device must not stay lit in the saved world. */
    static void stopping(MinecraftServer s) { hangUp(s); }
    static void clear() { HOLDING.clear(); MICS.clear(); call = null; quietUntil = 0; }
    /** /sound off */
    static void silence(MinecraftServer s) { hangUp(s); for (ServerPlayer p : s.getPlayerList().getPlayers()) decide(p); }
    /** For /sound list. */
    static String report(MinecraftServer s) {
        StringBuilder b = new StringBuilder();
        MICS.forEach((id, m) -> { ServerPlayer p = s.getPlayerList().getPlayer(id); b.append("\n  ").append(p == null ? id : p.getScoreboardName()).append(": ").append(m.how).append(m.zone == Zones.ALL ? ", all speakers" : ", " + Zones.of(s).zones.get(m.zone).name).append(", ").append(m.out.size()).append(" listening"); });
        return b.isEmpty() ? "\n  none" : b.toString();
    }
}
