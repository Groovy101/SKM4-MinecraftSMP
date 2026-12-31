package dev.skm4.flow;

import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.ICommonPacketListener;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The server's part of Comer: it knows whose game is still loading and tells the others when that is over. Only what the others see waits for it, the player is on the server from the first moment on.
 * Optional both ways: without it on the server everybody is seen at once, as before, and so is somebody whose game can't say when it is ready.
 */
final class Comers {
    /** here: this player may be seen from now on. If not, they have joined but their game is still loading. */
    record Here(UUID who, boolean here) implements CustomPacketPayload {
        static final Type<Here> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("skm4flow", "here"));
        static final StreamCodec<ByteBuf, Here> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Here::who, ByteBufCodecs.BOOL, Here::here, Here::new);

        @Override public Type<Here> type() { return TYPE; }
    }

    /** From the player's game: my entrance begins now. */
    record Stands() implements CustomPacketPayload {
        static final Type<Stands> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("skm4flow", "stands"));
        static final StreamCodec<ByteBuf, Stands> CODEC = StreamCodec.unit(new Stands());

        @Override public Type<Stands> type() { return TYPE; }
    }

    /** What this game knows of the others. */
    static final Comer.Others OTHERS = new Comer.Others();

    /** The server's side: everybody who is not to be seen yet. */
    private static final Map<UUID, Comer.Door> DOORS = new HashMap<>();

    private Comers() {}

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("1").optional();
            r.playToClient(Here.TYPE, Here.CODEC, (h, ctx) -> OTHERS.told(h.who, h.here));
            r.playToServer(Stands.TYPE, Stands.CODEC, (s, ctx) -> { if (ctx.player() instanceof ServerPlayer p) in(p); });
        });
        var game = NeoForge.EVENT_BUS;
        game.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) joins(p); });
        game.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer) DOORS.remove(e.getEntity().getUUID()); });
        game.addListener((PlayerTickEvent.Post e) -> { if (e.getEntity() instanceof ServerPlayer p) tick(p); });
        // Whoever does something, or gets hurt, is in the game, and the others have to see them.
        game.addListener((AttackEntityEvent e) -> acts(e.getEntity()));
        game.addListener((LivingDamageEvent.Post e) -> { if (e.getEntity() instanceof Player p) acts(p); });
        Consumer<PlayerInteractEvent> acts = e -> acts(e.getEntity());
        game.addListener(PlayerInteractEvent.RightClickItem.class, acts::accept);
        game.addListener(PlayerInteractEvent.RightClickBlock.class, acts::accept);
        game.addListener(PlayerInteractEvent.LeftClickBlock.class, acts::accept);
        game.addListener(PlayerInteractEvent.EntityInteract.class, acts::accept);
    }

    private static void joins(ServerPlayer p) {
        UUID id = p.getUUID();
        boolean waits = p.connection.hasChannel(Stands.TYPE);
        if (p.connection.hasChannel(Here.TYPE)) for (UUID other : DOORS.keySet()) if (!other.equals(id)) PacketDistributor.sendToPlayer(p, new Here(other, false));
        if (waits) DOORS.put(id, new Comer.Door(System.currentTimeMillis(), p.getX(), p.getZ())); else DOORS.remove(id);
        tell(p, !waits);
    }

    private static void tick(ServerPlayer p) {
        Comer.Door d = DOORS.get(p.getUUID());
        // A server with passwords keeps players as blind spectators until they have typed theirs.
        if (d != null && d.over(System.currentTimeMillis(), p.getX(), p.getZ(), p.isSpectator(), p.isSpectator() && p.hasEffect(MobEffects.BLINDNESS))) in(p);
    }

    /** In a world of your own client and server share this memory, so only the server's side counts. */
    private static void acts(Player p) { if (p instanceof ServerPlayer s && !s.isSpectator()) in(s); }

    private static void in(ServerPlayer p) { if (DOORS.remove(p.getUUID()) != null) tell(p, true); }

    private static void tell(ServerPlayer about, boolean here) {
        for (ServerPlayer p : about.server.getPlayerList().getPlayers())
            if (p != about && p.connection.hasChannel(Here.TYPE)) PacketDistributor.sendToPlayer(p, new Here(about.getUUID(), here));
    }

    /** Whether this server says when somebody is there. */
    static boolean speaks(ICommonPacketListener c) { return c.hasChannel(Here.TYPE); }

    /** From the player's own game. */
    static void stands(ICommonPacketListener c) { if (c.hasChannel(Stands.TYPE)) c.send(new Stands()); }
}
