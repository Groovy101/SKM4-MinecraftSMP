package dev.skm4.core.money;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import dev.skm4.core.jail.Coins;
import dev.skm4.core.jail.JailManager;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Giving money to another player: look at them, press the give key, pick an amount, click. The client only asks; the server
 * checks every time that it is safe (no fight, no monsters, nobody in jail, riding or flying, close and in sight) and that the
 * money is there and fits the receiver's wallet, then moves it from wallet to wallet and plays the counting machine for both.
 */
public final class GiveMoney {
    private GiveMoney() {}

    /** How far apart two players may be. The client shows the prompt a little closer. */
    public static final double RANGE = 5.5;
    /** No giving this long after hitting or being hit. */
    private static final int FIGHT_TICKS = 200;

    private static final Map<UUID, Long> LAST_FIGHT = new HashMap<>();
    private static final Map<UUID, Long> LAST_GIVE = new HashMap<>();
    private static final Map<UUID, Long> LAST_ASK = new HashMap<>();

    // ---- packets ----------------------------------------------------------------------------------

    /** Client -> server: can I give to this player? open = the player pressed the key (answer with the balance). */
    public record Ask(int target, boolean open) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(SKM4Core.id("give_ask"));
        public static final StreamCodec<ByteBuf, Ask> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Ask::target, ByteBufCodecs.BOOL, Ask::open, Ask::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> client: the answer. reason is empty when giving is fine. */
    public record State(int target, boolean ok, boolean open, long balance, String reason) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(SKM4Core.id("give_state"));
        public static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, State::target, ByteBufCodecs.BOOL, State::ok, ByteBufCodecs.BOOL, State::open,
                ByteBufCodecs.VAR_LONG, State::balance, ByteBufCodecs.stringUtf8(256), State::reason, State::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Client -> server: give this much (sen). */
    public record Give(int target, long amount) implements CustomPacketPayload {
        public static final Type<Give> TYPE = new Type<>(SKM4Core.id("give_money"));
        public static final StreamCodec<ByteBuf, Give> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Give::target, ByteBufCodecs.VAR_LONG, Give::amount, Give::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> both players: what happened. given: this player gave (false: received). */
    public record Done(boolean ok, boolean given, String other, long amount, long balance, String text) implements CustomPacketPayload {
        public static final Type<Done> TYPE = new Type<>(SKM4Core.id("give_done"));
        public static final StreamCodec<ByteBuf, Done> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Done::ok, ByteBufCodecs.BOOL, Done::given, ByteBufCodecs.stringUtf8(64), Done::other,
                ByteBufCodecs.VAR_LONG, Done::amount, ByteBufCodecs.VAR_LONG, Done::balance, ByteBufCodecs.stringUtf8(256), Done::text, Done::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = SKM4Core.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Net {
        private Net() {}

        @SubscribeEvent
        public static void register(RegisterPayloadHandlersEvent event) {
            PayloadRegistrar r = event.registrar("1").optional();
            r.playToServer(Ask.TYPE, Ask.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) ask(sp, p);
            }));
            r.playToServer(Give.TYPE, Give.CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) give(sp, p);
            }));
            r.playToClient(State.TYPE, State.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.skm4.core.money.client.GiveMoneyClient.state(p)));
            r.playToClient(Done.TYPE, Done.CODEC, (p, ctx) -> ctx.enqueueWork(() -> dev.skm4.core.money.client.GiveMoneyClient.done(p)));
        }
    }

    // ---- fights -----------------------------------------------------------------------------------

    @EventBusSubscriber(modid = SKM4Core.MODID)
    public static final class Events {
        private Events() {}

        @SubscribeEvent
        public static void hurt(LivingIncomingDamageEvent e) {
            // Only hits by someone or something count as a fight; falling, hunger or fire do not.
            if (e.getSource().getEntity() == null) return;
            if (e.getEntity() instanceof ServerPlayer p) LAST_FIGHT.put(p.getUUID(), p.server.getTickCount() + 0L);
            if (e.getSource().getEntity() instanceof ServerPlayer p) LAST_FIGHT.put(p.getUUID(), p.server.getTickCount() + 0L);
        }

        @SubscribeEvent
        public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e) {
            LAST_FIGHT.clear();
            LAST_GIVE.clear();
            LAST_ASK.clear();
        }

        @SubscribeEvent
        public static void attack(AttackEntityEvent e) {
            if (e.getEntity() instanceof ServerPlayer p) LAST_FIGHT.put(p.getUUID(), p.server.getTickCount() + 0L);
        }

        @SubscribeEvent
        public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
            LAST_FIGHT.remove(e.getEntity().getUUID());
            LAST_GIVE.remove(e.getEntity().getUUID());
            LAST_ASK.remove(e.getEntity().getUUID());
        }
    }

    // ---- checks -----------------------------------------------------------------------------------

    /** Null when giving is fine, else why not (shown to the giver). */
    static String unsafe(ServerPlayer from, Entity target) {
        if (!Coins.present()) return "Money is not set up on this server.";
        if (!(target instanceof ServerPlayer to) || to == from) return "That is not a player.";
        if (!from.isAlive() || !to.isAlive() || from.isSpectator() || to.isSpectator()) return "Not now.";
        if (to.level() != from.level() || to.distanceTo(from) > RANGE) return "Too far away.";
        if (!from.hasLineOfSight(to)) return "You can't see them.";
        if (JailManager.isHeld(from) || JailManager.isHeld(to)) return "Not in jail.";
        for (ServerPlayer p : new ServerPlayer[]{from, to}) {
            if (p.isPassenger() || p.isSleeping() || p.isFallFlying() || p.isInLava() || p.isOnFire() || p.isUnderWater())
                return "Not while " + (p == from ? "you are" : to.getGameProfile().getName() + " is") + " busy.";
            Long f = LAST_FIGHT.get(p.getUUID());
            if (f != null && p.server.getTickCount() - f < FIGHT_TICKS) return "Not during a fight.";
            for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(8), m -> m instanceof Enemy && m.isAlive())) {
                if (m.getTarget() instanceof Player || m.distanceTo(p) < 5) return "Not with monsters around.";
            }
        }
        return null;
    }

    static void ask(ServerPlayer from, Ask a) {
        long now = from.server.getTickCount();
        Long last = LAST_ASK.get(from.getUUID());
        if (!a.open() && last != null && now - last < 5) return; // the client asks about once a second
        LAST_ASK.put(from.getUUID(), now);
        Entity target = from.level().getEntity(a.target());
        String why = unsafe(from, target);
        long balance = a.open() && why == null ? Coins.balance(from) : 0;
        if (a.open() && why == null && balance <= 0) why = "Your wallet is empty.";
        PacketDistributor.sendToPlayer(from, new State(a.target(), why == null, a.open(), balance, why == null ? "" : why));
    }

    static void give(ServerPlayer from, Give g) {
        long now = from.server.getTickCount();
        Long last = LAST_GIVE.get(from.getUUID());
        if (last != null && now - last < 20) { // one at a time
            PacketDistributor.sendToPlayer(from, new Done(false, true, "", g.amount(), Coins.balance(from), "Slow down a moment."));
            return;
        }
        LAST_GIVE.put(from.getUUID(), now);
        Entity target = from.level().getEntity(g.target());
        String why = unsafe(from, target);
        long amount = g.amount();
        if (why == null && (amount <= 0 || amount > 1_000_000_000_000L)) why = "Pick an amount first.";
        if (why == null && !Coins.has(from, amount)) why = "You don't have that much in your wallet.";
        ServerPlayer to = target instanceof ServerPlayer p ? p : null;
        if (why == null && !Coins.canReceive(to, amount)) why = to.getGameProfile().getName() + " has no coin wallet to put it in.";
        if (why != null) {
            PacketDistributor.sendToPlayer(from, new Done(false, true, to == null ? "" : to.getGameProfile().getName(), amount, Coins.balance(from), why));
            return;
        }
        if (!Coins.take(from, amount)) {
            PacketDistributor.sendToPlayer(from, new Done(false, true, to.getGameProfile().getName(), amount, Coins.balance(from), "You don't have that much in your wallet."));
            return;
        }
        long back = Coins.give(to, amount);
        if (back > 0) {
            // Should not happen after canReceive. Give it back; if even that fails, the log says who is owed what.
            long lost = Coins.give(from, back);
            if (lost > 0) SKM4Core.LOG.error("[SKM4 money] {} sen from {} to {} could not be delivered or returned. Give it back by hand.",
                    lost, from.getGameProfile().getName(), to.getGameProfile().getName());
        }
        long moved = amount - back;
        SKM4Core.LOG.info("[SKM4 money] {} gave {} sen to {}", from.getGameProfile().getName(), moved, to.getGameProfile().getName());
        // The hand crank: done. Heard by both and anyone standing by.
        from.level().playSound(null, from.getX(), from.getY(), from.getZ(), SkmRegistry.MONEY_DONE.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
        if (to.level() != from.level() || to.distanceTo(from) > 2)
            to.level().playSound(null, to.getX(), to.getY(), to.getZ(), SkmRegistry.MONEY_DONE.get(), SoundSource.PLAYERS, 0.8F, 1.0F);
        String text = Coins.rm(moved);
        PacketDistributor.sendToPlayer(from, new Done(true, true, to.getGameProfile().getName(), moved, Coins.balance(from), "You gave " + text + " to " + to.getGameProfile().getName() + "."));
        PacketDistributor.sendToPlayer(to, new Done(true, false, from.getGameProfile().getName(), moved, Coins.balance(to), from.getGameProfile().getName() + " gave you " + text + "."));
        to.sendSystemMessage(net.minecraft.network.chat.Component.literal("💰 " + from.getGameProfile().getName() + " gave you " + text + ".")
                .withStyle(net.minecraft.ChatFormatting.GOLD));
    }
}
