package dev.skm4.flow;

import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PermissionsChangedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Runs on the server too, like Comers: it tells the players which of them are admins, because a game cannot see that by
 * itself. Optional both ways: without it on the server, or without the mod on a player's side, everything else still works.
 */
@Mod("skm4flow")
public final class Admins {
    /** The players' side of it: who gets the golden entrance. */
    static final Set<UUID> KNOWN = ConcurrentHashMap.newKeySet();

    record Told(List<UUID> players, boolean admin) implements CustomPacketPayload {
        static final Type<Told> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("skm4flow", "admins"));
        static final StreamCodec<ByteBuf, Told> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list(1024)), Told::players, ByteBufCodecs.BOOL, Told::admin, Told::new);

        @Override public Type<Told> type() { return TYPE; }
    }

    public Admins(IEventBus bus) {
        Comers.register(bus);
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").optional().playToClient(Told.TYPE, Told.CODEC, (told, ctx) -> {
            if (told.admin) KNOWN.addAll(told.players); else told.players.forEach(KNOWN::remove);
        }));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            // Also when not: somebody may have lost the rank while away, and the others still remember it.
            tell(p, admin(p));
            List<UUID> here = p.server.getPlayerList().getPlayers().stream().filter(Admins::admin).map(ServerPlayer::getUUID).toList();
            if (!here.isEmpty() && p.connection.hasChannel(Told.TYPE)) PacketDistributor.sendToPlayer(p, new Told(here, true));
        });
        NeoForge.EVENT_BUS.addListener((PermissionsChangedEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && e.getNewLevel() >= 2 != e.getOldLevel() >= 2) tell(p, e.getNewLevel() >= 2);
        });
    }

    /** The same rule as in the core. */
    private static boolean admin(ServerPlayer p) { return p.hasPermissions(2); }

    private static void tell(ServerPlayer about, boolean admin) {
        for (ServerPlayer p : about.server.getPlayerList().getPlayers())
            if (p.connection.hasChannel(Told.TYPE)) PacketDistributor.sendToPlayer(p, new Told(List.of(about.getUUID()), admin));
    }
}
