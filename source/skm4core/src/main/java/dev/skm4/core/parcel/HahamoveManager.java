package dev.skm4.core.parcel;

import com.mojang.brigadier.CommandDispatcher;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import dev.skm4.core.courier.CourierEntity;
import dev.skm4.core.jail.Coins;
import dev.skm4.core.jail.JailManager;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Hahamove, the player parcel service. A player calls a rider with /hahamove (no key, on purpose: a call can cost a fee); he comes in the van where it can
 * drive, else on foot. Clicking him opens the parcel window: up to 9 stacks, a receiver, RM20 from the wallet. The
 * parcel travels for a minute, then a rider brings it to the receiver (on their next login if they are offline).
 * Uncollected parcels go back to the sender after 7 days; a receiver can also send one back.
 * Pak Suharto keeps the newsletter and announcements; he carries no parcels.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class HahamoveManager {
    private HahamoveManager() {}

    static final class Visit {
        HahamoveRider rider;
        HahamoveVan van;
        /** The player called to send something. */
        boolean pickup, sent, carryBack;
        /** The parcel handed over on this visit, by id (-1 none): lost with the van if it blows up before driving off. */
        int sentParcel = -1;
        /** The caller cancelled before the rider got out: the van parks and drives off again. */
        boolean cancelled;
        long since, started;
        /** Where the van parks, and in which world: walking away from it ends a call. */
        Vec3 parkedAt;
        net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> parkedIn;
        /** The parcel window open now, by parcel id. */
        int openParcel = -1;
        boolean reading;
        long lastReminder;
        /** A player hurt the rider away, killed him or blew up the van: the visit is off. */
        boolean broken;
        /** Who paid for hurting the rider or the van this visit: once each, however many times they hit. */
        final java.util.Set<UUID> paidDamage = new java.util.HashSet<>();
    }

    static final class PState {
        long loginTick;
        long snoozeUntil;
        long lastHurt = -10000, lastAttack = -10000;
        long lastCall = -1_000_000;
        /** After /hahamove: the van sets off only once a courier is found, at this tick. */
        long findUntil;
        long lastNoRoom = -1_000_000;
        boolean called;
        Visit visit;
    }

    private static final Map<UUID, PState> STATES = new HashMap<>();

    /**
     * Per player, kept through logouts and forgotten at the next server start (the daily restart): strikes for hurting
     * riders and wrecking vans, the service block they earn, and the wait after a cancel.
     */
    static final class Conduct {
        int strikes;
        long blockedUntilMs, callAfterMs;
    }

    private static final Map<UUID, Conduct> CONDUCT = new HashMap<>();

    private static Conduct conduct(UUID id) {
        return CONDUCT.computeIfAbsent(id, k -> new Conduct());
    }

    /** Minutes left of a service block, 0 if none. */
    private static long blockedMinutes(UUID id) {
        Conduct c = CONDUCT.get(id);
        long left = c == null ? 0 : c.blockedUntilMs - System.currentTimeMillis();
        return left <= 0 ? 0 : (left + 59_999) / 60_000;
    }
    private static HahamoveConfig config = new HahamoveConfig();

    public static HahamoveConfig config() { return config; }

    private static PState state(ServerPlayer p) {
        return STATES.computeIfAbsent(p.getUUID(), k -> {
            PState s = new PState();
            s.loginTick = p.server.getTickCount();
            return s;
        });
    }

    private static net.minecraft.network.chat.MutableComponent tag() {
        return Component.literal("📦 ").withStyle(ChatFormatting.GOLD);
    }

    private static void say(ServerPlayer p, String key, ChatFormatting color, Object... args) {
        p.sendSystemMessage(tag().append(Component.translatable(key, args).withStyle(color)));
    }

    private static void bar(ServerPlayer p, String key, Object... args) {
        p.displayClientMessage(tag().append(Component.translatable(key, args).withStyle(ChatFormatting.YELLOW)), true);
    }

    // ---- events ----------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        STATES.clear();
        CONDUCT.clear();
        config = HahamoveConfig.load();
        ParcelData data = ParcelData.get(e.getServer());
        SKM4Core.LOG.info("[SKM4] Hahamove loaded (enabled={}, {} parcels on their way).", config.enabled, data.parcels.size());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p instanceof FakePlayer) return;
        PState s = new PState();
        s.loginTick = p.server.getTickCount();
        STATES.put(p.getUUID(), s);
        ParcelData data = ParcelData.get(p.server);
        String name = p.getGameProfile().getName();
        if (!name.equals(data.known.get(p.getUUID()))) {
            data.known.put(p.getUUID(), name);
            data.setDirty();
        }
        // Someone else had this name before: it is theirs no longer.
        if (data.known.entrySet().removeIf(en -> !en.getKey().equals(p.getUUID()) && en.getValue().equalsIgnoreCase(name))) data.setDirty();
        payRefunds(p, data);
        List<String> news = data.notices.remove(p.getUUID());
        if (news != null) {
            data.setDirty();
            for (String n : news) p.sendSystemMessage(tag().append(Component.literal(n).withStyle(ChatFormatting.YELLOW)));
        }
        long waiting = data.parcels.values().stream().filter(x -> p.getUUID().equals(x.holder())).count();
        if (waiting > 0 && config.enabled) say(p, "msg.skm4core.hahamove.waiting_login", ChatFormatting.YELLOW, waiting);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        PState s = STATES.remove(e.getEntity().getUUID());
        if (e.getEntity() instanceof ServerPlayer p) {
            // The window closes only after the player file is saved, and would drop the items on the ground then.
            if (p.containerMenu instanceof ParcelMenu m && m.info.mode == ParcelMenu.SEND && !m.sent) {
                for (int i = 0; i < ParcelData.SLOTS; i++) p.getInventory().placeItemBackInInventory(m.parcel.removeItemNoUpdate(i));
            }
            if (s != null && s.visit != null && owesFee(s.visit)) chargeFee(p, "msg.skm4core.hahamove.fee_logout");
            ParcelData.saveNow(p.server);
        }
        if (s != null) endVisit(s);
    }

    @SubscribeEvent
    public static void onChangeDim(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PState s = STATES.get(p.getUUID());
            if (s != null && s.visit != null) {
                if (owesFee(s.visit) && !s.visit.cancelled && s.visit.van != null) chargeFee(p, "msg.skm4core.hahamove.fee_walked");
                endVisit(s);
                s.snoozeUntil = p.server.getTickCount() + 200;
            }
        }
    }

    private static void endVisit(PState s) {
        if (s.visit == null) return;
        if (s.visit.rider != null) s.visit.rider.discard();
        if (s.visit.van != null) s.visit.van.vanish();
        s.visit = null;
    }

    @SubscribeEvent
    public static void onHurt(LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer)) state(p).lastHurt = p.server.getTickCount();
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent e) {
        // Hitting the rider or the van is not a danger he flees from; it has its own price (onRiderHurt, onVanHit).
        if (e.getTarget() instanceof HahamoveRider || e.getTarget() instanceof VanPart || e.getTarget() instanceof HahamoveVan) return;
        if (e.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer)) state(p).lastAttack = p.server.getTickCount();
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        long now = server.getTickCount();
        if (now % 10 != 0 || !config.enabled) return;
        ParcelData data = ParcelData.get(server);
        long ms = System.currentTimeMillis();
        if (now % 200 == 0) expire(server, data, ms);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p instanceof FakePlayer) continue;
            PState s = state(p);
            Visit v = s.visit;
            if (v != null) {
                tickVisit(p, s, v, now);
                continue;
            }
            boolean ready = hasReady(data, p.getUUID(), ms);
            if (!s.called && !ready) continue;
            if (!s.called && (now < s.loginTick + config.loginDelaySeconds * 20L || now < s.snoozeUntil)) continue;
            // Still finding a courier for their call (a parcel for them comes at once and picks theirs up too).
            if (s.called && !ready && now < s.findUntil) {
                // Counts up: how long it has been searching, not when a courier will turn up.
                if ((now - s.lastCall) % 20 == 0) bar(p, "msg.skm4core.hahamove.finding", dev.skm4.core.ride.GerakManager.clock((now - s.lastCall) / 20));
                continue;
            }
            if (!safe(p, s, now) || p.containerMenu != p.inventoryMenu || JailManager.isHeld(p)) continue;
            // Blocked from the service: parcels for them wait until the block is over.
            if (blockedMinutes(p.getUUID()) > 0) continue;
            dispatch(p, s, ready, now);
        }
    }

    private static void tickVisit(ServerPlayer p, PState s, Visit v, long now) {
        boolean riderGone = v.rider == null || v.rider.isRemoved();
        boolean vanGone = v.van == null || v.van.isRemoved();
        if (riderGone && vanGone) {
            s.visit = null;
            return;
        }
        // Whatever went wrong (an entity that never ticks), a visit never lasts past this.
        if (now - v.started > config.waitSeconds * 20L + 2400) {
            endVisit(s);
            return;
        }
        if (JailManager.isHeld(p) && !v.reading) {
            if (!riderGone && v.rider.phase() != CourierEntity.Phase.LEAVING) riderLeaves(v, 0);
            return;
        }
        if (!v.cancelled && owesFee(v) && v.parkedAt != null
                && (p.level().dimension() != v.parkedIn || p.position().distanceToSqr(v.parkedAt) > 32 * 32)) {
            cancel(p, v, "msg.skm4core.hahamove.fee_walked");
            return;
        }
        if (riderGone || v.rider.phase() == CourierEntity.Phase.LEAVING || v.reading) return;
        if (!safe(p, s, now)) {
            // Danger: he goes back and comes again once it is calm. The call stays.
            riderLeaves(v, 0);
            s.called |= v.pickup && !v.sent;
            s.snoozeUntil = now + 200;
            bar(p, "msg.skm4core.hahamove.danger");
            return;
        }
        if (now - v.since > config.waitSeconds * 20L) {
            if (owesFee(v)) {
                cancel(p, v, "msg.skm4core.hahamove.fee_ignored");
                return;
            }
            riderLeaves(v, 2);
            s.snoozeUntil = now + config.snoozeMinutes * 1200L;
            say(p, hasReady(ParcelData.get(p.server), p.getUUID(), System.currentTimeMillis())
                    ? "msg.skm4core.hahamove.ignored_parcel" : "msg.skm4core.hahamove.ignored", ChatFormatting.GRAY, config.snoozeMinutes);
            return;
        }
        if (v.rider.phase() == CourierEntity.Phase.WAIT && now - v.lastReminder > 600) {
            v.lastReminder = now;
            v.rider.remind();
            bar(p, "msg.skm4core.hahamove.remind");
        }
    }

    private static void riderLeaves(Visit v, int type) {
        if (v.rider == null || v.rider.isRemoved()) return;
        boolean carrying = v.rider.carrying();
        v.rider.leave(type, carrying);
    }

    static boolean safe(ServerPlayer p, PState s, long now) {
        if (p.isSpectator() || p.isSleeping() || p.isFallFlying() || p.isInLava() || p.isOnFire()
                || p.isUnderWater() || p.isDeadOrDying()) return false;
        if (p.getHealth() < p.getMaxHealth() * 0.4F) return false;
        if (now - s.lastHurt < 300 || now - s.lastAttack < 200) return false;
        if (!p.onGround() && !p.getAbilities().flying && !p.isPassenger() && !p.isInWater()) return false;
        ServerLevel level = p.serverLevel();
        boolean threat = !level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(12, 6, 12),
                m -> m.isAlive() && m instanceof Enemy && (m.getTarget() == p || m.distanceToSqr(p) < 49)).isEmpty();
        if (threat) return false;
        return level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(48),
                le -> le.isAlive() && le.getType().is(Tags.EntityTypes.BOSSES)).isEmpty();
    }

    private static boolean hasReady(ParcelData data, UUID player, long ms) {
        for (ParcelData.Parcel x : data.parcels.values()) {
            if (player.equals(x.holder()) && x.readyAt <= ms && !isOpen(x.id)) return true;
        }
        return false;
    }

    private static ParcelData.Parcel nextReady(ParcelData data, UUID player, long ms) {
        for (ParcelData.Parcel x : data.parcels.values()) {
            if (player.equals(x.holder()) && x.readyAt <= ms && !isOpen(x.id)) return x;
        }
        return null;
    }

    private static boolean isOpen(int id) {
        for (PState s : STATES.values()) if (s.visit != null && s.visit.openParcel == id) return true;
        return false;
    }

    // ---- the visit -------------------------------------------------------------------------------

    private static void dispatch(ServerPlayer p, PState s, boolean delivering, long now) {
        ServerLevel level = p.serverLevel();
        VanRoute.Plan plan = config.useVan ? VanRoute.plan(level, p) : null;
        // No straight run in (between buildings): a winding road in, if one parks beside them.
        boolean wound = false;
        if (plan == null && config.useVan) {
            plan = VanPathfinder.windIn(level, p);
            wound = plan != null;
            SKM4Core.LOG.info("[SKM4 hahamove] {}: no straight run in, {}", p.getGameProfile().getName(), wound ? "van winds in" : "no road in either");
        }
        if (plan == null && config.useVan) {
            // No room for the van: a call is off, a parcel waits until they stand somewhere open.
            if (s.called) {
                s.called = false;
                s.lastCall = -1_000_000;
                say(p, "msg.skm4core.hahamove.no_room", ChatFormatting.RED);
            } else if (now - s.lastNoRoom > 6000) {
                s.lastNoRoom = now;
                say(p, "msg.skm4core.hahamove.no_room_parcel", ChatFormatting.YELLOW);
            }
            s.snoozeUntil = now + 200;
            return;
        }
        Visit v = new Visit();
        v.pickup = s.called;
        s.called = false;
        v.since = now;
        v.started = now;
        v.lastReminder = now;
        s.visit = v;
        if (plan != null) {
            // Round corners where the ground allows; the straight drive in otherwise.
            if (!wound) plan = VanPathfinder.arrival(level, p, plan);
            HahamoveVan van = SkmRegistry.HAHAMOVE_VAN.get().create(level);
            if (van != null) {
                UUID id = p.getUUID();
                van.setup(p, plan, () -> vanParked(id, delivering));
                if (level.addFreshEntity(van)) {
                    v.van = van;
                    v.parkedAt = plan.stop();
                    v.parkedIn = level.dimension();
                }
                else van.discard();
            }
        }
        if (v.van == null) spawnRider(p, v, delivering, null);
        bar(p, delivering ? "msg.skm4core.hahamove.coming_parcel" : "msg.skm4core.hahamove.coming");
    }

    private static void vanParked(UUID player, boolean delivering) {
        PState s = STATES.get(player);
        if (s == null || s.visit == null || s.visit.van == null || s.visit.van.isRemoved()) return;
        if (s.visit.cancelled || !(s.visit.van.level().getPlayerByUUID(player) instanceof ServerPlayer p)) return;
        spawnRider(p, s.visit, delivering, s.visit.van);
    }

    private static void spawnRider(ServerPlayer p, Visit v, boolean delivering, HahamoveVan van) {
        ServerLevel level = p.serverLevel();
        HahamoveRider rider = SkmRegistry.HAHAMOVE_RIDER.get().create(level);
        if (rider == null) return;
        Vec3 out = null;
        if (van != null) {
            Vec3 spot = delivering ? van.rearSpot() : van.doorSpot();
            double y = VanRoute.ground(level, spot.x, van.stop().y, spot.z, 1.05, 1.6);
            if (!Double.isNaN(y)) out = new Vec3(spot.x, y, spot.z);
        }
        if (out != null) {
            rider.setupFromVan(p, van, out, delivering);
            if (delivering) van.openDoors(22);
            van.rider = rider;
        } else {
            rider.setupOnFoot(p, delivering);
        }
        if (!level.addFreshEntity(rider)) {
            rider.discard();
            return;
        }
        v.rider = rider;
        v.since = p.server.getTickCount();
        v.lastReminder = v.since;
    }

    /** A player asks for a rider (/hahamove). */
    public static void call(ServerPlayer p) {
        long now = p.server.getTickCount();
        if (!config.enabled) {
            say(p, "msg.skm4core.hahamove.closed", ChatFormatting.GRAY);
            return;
        }
        if (JailManager.isHeld(p)) {
            say(p, "msg.skm4core.hahamove.jail", ChatFormatting.GRAY);
            return;
        }
        long blocked = blockedMinutes(p.getUUID());
        if (blocked > 0) {
            say(p, "msg.skm4core.hahamove.blocked", ChatFormatting.RED, blocked);
            return;
        }
        PState s = state(p);
        if (s.called && s.visit == null) {
            say(p, "msg.skm4core.hahamove.already", ChatFormatting.YELLOW, Coins.rm(config.cancelFeeSen));
            return;
        }
        if (s.visit != null) {
            Visit v = s.visit;
            boolean leaving = v.rider != null && v.rider.phase() == CourierEntity.Phase.LEAVING;
            if (owesFee(v) && !v.cancelled) {
                say(p, "msg.skm4core.hahamove.already", ChatFormatting.YELLOW, Coins.rm(config.cancelFeeSen));
            } else if (!v.pickup && !v.sent && !v.cancelled && !leaving) {
                // He is bringing them a parcel anyway: he takes one back too.
                if (Coins.present() && Coins.balance(p) < config.priceSen) {
                    say(p, "msg.skm4core.hahamove.poor", ChatFormatting.RED, Coins.rm(config.priceSen));
                    return;
                }
                v.pickup = true;
                s.lastCall = now;
                bar(p, "msg.skm4core.hahamove.called");
            } else {
                bar(p, "msg.skm4core.hahamove.busy_visit");
            }
            return;
        }
        long wait = s.lastCall + config.callCooldownSeconds * 20L - now;
        // Just cancelled: a wait of its own, kept through a relog.
        wait = Math.max(wait, (conduct(p.getUUID()).callAfterMs - System.currentTimeMillis()) / 50);
        if (wait > 0) {
            bar(p, "msg.skm4core.hahamove.cooldown", (wait + 19) / 20);
            return;
        }
        if (Coins.present() && Coins.balance(p) < config.priceSen) {
            say(p, "msg.skm4core.hahamove.poor", ChatFormatting.RED, Coins.rm(config.priceSen));
            return;
        }
        boolean safeNow = safe(p, s, now);
        if (safeNow && config.useVan && VanRoute.plan(p.serverLevel(), p) == null && VanPathfinder.windIn(p.serverLevel(), p) == null) {
            say(p, "msg.skm4core.hahamove.no_room", ChatFormatting.RED);
            return;
        }
        s.called = true;
        s.lastCall = now;
        s.findUntil = now + (config.findMinSeconds + p.getRandom().nextInt(config.findMaxSeconds - config.findMinSeconds + 1)) * 20L;
        if (safeNow) say(p, "msg.skm4core.hahamove.finding_start", ChatFormatting.GREEN);
        else say(p, "msg.skm4core.hahamove.called_later", ChatFormatting.YELLOW);
    }

    /** /hahamove cancel: free while the van has not left, the fee once it has. */
    public static void cancelCall(ServerPlayer p) {
        PState s = state(p);
        if (s.called && s.visit == null) {
            s.called = false;
            cancelWait(p);
            say(p, "msg.skm4core.hahamove.cancel_free", ChatFormatting.GRAY);
        } else if (s.visit != null && owesFee(s.visit) && !s.visit.cancelled && !s.visit.reading) {
            cancel(p, s.visit, "msg.skm4core.hahamove.fee_cancel");
        } else {
            say(p, "msg.skm4core.hahamove.nothing_to_cancel", ChatFormatting.GRAY);
        }
    }

    public static void onRiderClicked(ServerPlayer p, HahamoveRider rider) {
        PState s = state(p);
        Visit v = s.visit;
        if (v == null || v.rider != rider || v.reading || p.containerMenu != p.inventoryMenu || JailManager.isHeld(p) || !config.enabled) return;
        openNext(p, s);
    }

    /** Parcels for them first, then the send window if they called, else he says goodbye. */
    private static void openNext(ServerPlayer p, PState s) {
        Visit v = s.visit;
        if (v == null || v.rider == null || v.rider.isRemoved() || v.rider.phase() == CourierEntity.Phase.LEAVING) return;
        ParcelData data = ParcelData.get(p.server);
        long ms = System.currentTimeMillis();
        ParcelData.Parcel next = nextReady(data, p.getUUID(), ms);
        if (next != null) {
            openReceive(p, v, data, next, ms);
        } else if (v.pickup && !v.sent) {
            openSend(p, v, data);
        } else {
            v.rider.cheer();
            v.rider.leave(1, v.carryBack);
        }
    }

    private static void openReceive(ServerPlayer p, Visit v, ParcelData data, ParcelData.Parcel parcel, long ms) {
        SimpleContainer box = new SimpleContainer(ParcelData.SLOTS);
        for (int i = 0; i < ParcelData.SLOTS; i++) box.setItem(i, parcel.items.get(i).copy());
        // Every change is written straight back, so a crash can't leave the items in both places.
        box.addListener(c -> {
            for (int i = 0; i < ParcelData.SLOTS; i++) parcel.items.set(i, c.getItem(i).copy());
            data.setDirty();
        });
        ParcelMenu.Info info = new ParcelMenu.Info();
        info.mode = ParcelMenu.RECEIVE;
        info.riderId = v.rider.getId();
        info.otherName = parcel.returned ? parcel.toName : parcel.fromName;
        info.returned = parcel.returned;
        info.canRefuse = !parcel.returned;
        info.index = 1;
        info.total = (int) data.parcels.values().stream().filter(x -> p.getUUID().equals(x.holder()) && x.readyAt <= ms).count();
        v.openParcel = parcel.id;
        v.reading = true;
        v.rider.setPhase(CourierEntity.Phase.READING);
        v.rider.setCarrying(false);
        var opened = p.openMenu(new SimpleMenuProvider((id, inv, pl) -> {
            ParcelMenu m = new ParcelMenu(id, inv, box, info);
            m.parcelId = parcel.id;
            return m;
        }, Component.translatable("gui.skm4core.hahamove.title")), info::write);
        if (opened.isEmpty()) {
            v.openParcel = -1;
            v.reading = false;
            v.rider.setPhase(CourierEntity.Phase.WAIT);
        }
    }

    private static void openSend(ServerPlayer p, Visit v, ParcelData data) {
        ParcelMenu.Info info = new ParcelMenu.Info();
        info.mode = ParcelMenu.SEND;
        info.riderId = v.rider.getId();
        info.price = config.priceSen;
        info.balance = Coins.present() ? Coins.balance(p) : -1;
        info.blockFilled = config.blockFilledContainers;
        info.fee = config.cancelFeeSen;
        List<String> names = new ArrayList<>();
        data.known.forEach((id, name) -> { if (!id.equals(p.getUUID())) names.add(name); });
        names.sort(String.CASE_INSENSITIVE_ORDER);
        info.names = names;
        v.reading = true;
        v.rider.setPhase(CourierEntity.Phase.READING);
        var opened = p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new ParcelMenu(id, inv, new SimpleContainer(ParcelData.SLOTS), info),
                Component.translatable("gui.skm4core.hahamove.title")), info::write);
        if (opened.isEmpty()) {
            v.reading = false;
            v.rider.setPhase(CourierEntity.Phase.WAIT);
        }
    }

    static boolean menuStillValid(ServerPlayer p, ParcelMenu menu) {
        PState s = STATES.get(p.getUUID());
        if (s == null || s.visit == null || s.visit.rider == null || s.visit.rider.isRemoved()) return false;
        return s.visit.rider.getId() == menu.info.riderId && s.visit.rider.distanceToSqr(p) < 10 * 10;
    }

    /** From ParcelMenu.removed: the window is gone, however it was closed. */
    static void menuClosed(ServerPlayer p, ParcelMenu menu) {
        PState s = STATES.get(p.getUUID());
        Visit v = s == null ? null : s.visit;
        ParcelData data = ParcelData.get(p.server);
        if (menu.info.mode == ParcelMenu.RECEIVE) {
            ParcelData.Parcel parcel = data.parcels.get(menu.parcelId);
            boolean resolved = false;
            if (parcel != null) {
                for (int i = 0; i < ParcelData.SLOTS; i++) parcel.items.set(i, menu.parcel.getItem(i).copy());
                data.setDirty();
                if (menu.refused && !parcel.returned && !parcel.isEmpty()) {
                    parcel.returned = true;
                    parcel.readyAt = System.currentTimeMillis() + config.deliverySeconds * 1000L;
                    tell(p.server, data, parcel.from, Component.translatable("msg.skm4core.hahamove.refused", parcel.toName).getString());
                    SKM4Core.LOG.info("[SKM4 hahamove] #{} refused by {}, back to {}", parcel.id, parcel.toName, parcel.fromName);
                    refund(p.server, data, parcel);
                    if (v != null) v.carryBack = true;
                    resolved = true;
                } else if (parcel.isEmpty()) {
                    data.parcels.remove(parcel.id);
                    if (!parcel.returned) {
                        tell(p.server, data, parcel.from, Component.translatable("msg.skm4core.hahamove.collected", parcel.toName).getString());
                    }
                    SKM4Core.LOG.info("[SKM4 hahamove] #{} collected by {}", parcel.id, p.getGameProfile().getName());
                    resolved = true;
                }
            } else {
                resolved = true;
            }
            if (resolved) ParcelData.saveNow(p.server);
            if (v == null) return;
            v.openParcel = -1;
            v.reading = false;
            if (v.broken || v.rider == null || v.rider.isRemoved()) return;
            if (resolved) {
                v.rider.setPhase(CourierEntity.Phase.WAIT);
                // The next window can't open from inside this one's closing.
                p.server.tell(new TickTask(p.server.getTickCount() + 1, () -> {
                    if (p.isAlive() && !p.hasDisconnected() && s.visit == v) openNext(p, s);
                }));
            } else {
                v.rider.setPhase(CourierEntity.Phase.WAIT);
                v.rider.setCarrying(true);
                v.rider.leave(2, true);
                s.snoozeUntil = p.server.getTickCount() + config.snoozeMinutes * 1200L;
                say(p, "msg.skm4core.hahamove.left_some", ChatFormatting.GRAY, config.snoozeMinutes);
            }
            return;
        }
        // SEND
        if (v == null) return;
        v.reading = false;
        if (v.broken || v.rider == null || v.rider.isRemoved()) return;
        v.rider.setPhase(CourierEntity.Phase.WAIT);
        if (menu.sent) {
            v.sent = true;
            v.rider.setCarrying(true);
            v.rider.cheer();
            v.rider.leave(1, true);
        } else if (menu.cancelled) {
            cancel(p, v, "msg.skm4core.hahamove.fee_cancel");
        } else {
            // Just closed: he waits again, with a fresh wait before it counts as ignored.
            v.since = p.server.getTickCount();
            v.lastReminder = v.since;
            bar(p, "msg.skm4core.hahamove.closed_window", Coins.rm(config.cancelFeeSen));
        }
    }

    /** A call that ends now without a parcel sent costs the fee: the van came for nothing. */
    private static boolean owesFee(Visit v) {
        return v.pickup && !v.sent;
    }

    /** Ends a call with the fee: the rider leaves (or never gets out) and the van drives off. */
    private static void cancel(ServerPlayer p, Visit v, String why) {
        v.cancelled = true;
        v.pickup = false;
        if (v.rider != null && !v.rider.isRemoved()) v.rider.leave(2, v.rider.carrying());
        chargeFee(p, why);
    }

    /** No new call for a while after any cancel. */
    private static void cancelWait(ServerPlayer p) {
        conduct(p.getUUID()).callAfterMs = System.currentTimeMillis() + config.cancelCooldownSeconds * 1000L;
    }

    /** Takes the fee, or what the wallet has if that is less. Every way a call is cancelled ends here. */
    private static void chargeFee(ServerPlayer p, String why) {
        cancelWait(p);
        long fee = config.cancelFeeSen;
        long paid = 0;
        if (fee > 0 && Coins.present()) {
            paid = Math.min(fee, Coins.balance(p));
            if (paid > 0 && !Coins.take(p, paid)) paid = 0;
        }
        say(p, why, ChatFormatting.GOLD, Coins.rm(paid));
        SKM4Core.LOG.info("[SKM4 hahamove] {} cancelled a call ({}), fee {}", p.getGameProfile().getName(), why.substring(why.lastIndexOf('.') + 1), Coins.rm(paid));
    }

    // ---- hurting the rider, wrecking the van --------------------------------------------------------

    private static long damageFee() {
        return config.cancelFeeSen + config.insuranceSen;
    }

    /** The visit the rider or van belongs to, with its customer's id; null if none (a van driving off after its visit ended). */
    private static Map.Entry<UUID, PState> visitOf(Object entity) {
        for (Map.Entry<UUID, PState> en : STATES.entrySet()) {
            Visit v = en.getValue().visit;
            if (v != null && (v.rider == entity || v.van == entity)) return en;
        }
        return null;
    }

    /** A player hurt the rider. retreat: enough hits, he gives up and goes back. */
    static void onRiderHurt(HahamoveRider rider, ServerPlayer attacker, boolean retreat) {
        Map.Entry<UUID, PState> en = visitOf(rider);
        Visit v = en == null ? null : en.getValue().visit;
        if (!retreat) {
            if (v == null || !v.paidDamage.contains(attacker.getUUID())) bar(attacker, "msg.skm4core.hahamove.hurt_warn");
            return;
        }
        breakOff(en, attacker, attacker.server);
        rider.retreat();
        chargeDamage(attacker, v, "msg.skm4core.hahamove.fee_hurt");
    }

    /** The rider died: the van is gone at once. killer null: not a player (a command). */
    static void onRiderKilled(HahamoveRider rider, ServerPlayer killer) {
        Map.Entry<UUID, PState> en = visitOf(rider);
        Visit v = en == null ? null : en.getValue().visit;
        breakOff(en, killer, rider.getServer());
        HahamoveVan van = v != null && v.van != null ? v.van : rider.van();
        if (van != null && !van.isRemoved()) van.vanish();
        if (en != null) en.getValue().visit = null;
        if (killer != null) chargeDamage(killer, v, "msg.skm4core.hahamove.fee_killed");
    }

    /** A player dented the van (not wrecked yet). */
    static void onVanHit(HahamoveVan van, ServerPlayer attacker) {
        Map.Entry<UUID, PState> en = visitOf(van);
        Visit v = en == null ? null : en.getValue().visit;
        if (v == null || !v.paidDamage.contains(attacker.getUUID())) bar(attacker, "msg.skm4core.hahamove.van_warn");
    }

    /**
     * A player blew up the van: the rider, if out, walks off on foot. After the job (the rider on his way back or already
     * in the van) the customer's finished job stays as it is: only the one who did it pays.
     */
    static void onVanWrecked(HahamoveVan van, ServerPlayer attacker) {
        Map.Entry<UUID, PState> en = visitOf(van);
        Visit v = en == null ? null : en.getValue().visit;
        boolean jobDone = v != null && (v.rider == null || v.rider.isRemoved() || v.rider.phase() == dev.skm4.core.courier.CourierEntity.Phase.LEAVING);
        if (!jobDone) breakOff(en, attacker, attacker.server);
        if (v != null && v.rider != null && !v.rider.isRemoved()) v.rider.retreat();
        boolean lost = v != null && dropParcel(van, en.getKey(), v, attacker);
        // The customer it just served (nothing of theirs on board): their job stands, they pay insurance care only.
        if (jobDone && !lost && en.getKey().equals(attacker.getUUID())) chargeDamage(attacker, v, "msg.skm4core.hahamove.fee_wrecked_after", config.insuranceSen);
        else chargeDamage(attacker, v, "msg.skm4core.hahamove.fee_wrecked");
    }

    /**
     * The van blew up with a parcel handed over on this visit: its items fall out where it blew up and the parcel is off.
     * The sender gets the price back unless they blew it up themselves. True if a parcel was lost.
     */
    private static boolean dropParcel(HahamoveVan van, UUID customer, Visit v, ServerPlayer attacker) {
        if (v.sentParcel < 0) return false;
        MinecraftServer server = attacker.server;
        ParcelData data = ParcelData.get(server);
        ParcelData.Parcel parcel = data.parcels.get(v.sentParcel);
        v.sentParcel = -1;
        if (parcel == null || parcel.returned || !parcel.from.equals(customer)) return false;
        ServerLevel level = (ServerLevel) van.level();
        for (ItemStack st : parcel.items) {
            if (st.isEmpty()) continue;
            net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(level, van.getX(), van.getY() + 1.0, van.getZ(), st.copy());
            item.setDeltaMovement((level.random.nextDouble() - 0.5) * 0.3, 0.25, (level.random.nextDouble() - 0.5) * 0.3);
            item.setPickUpDelay(20);
            level.addFreshEntity(item);
        }
        data.parcels.remove(parcel.id);
        ParcelData.saveNow(server);
        boolean own = attacker.getUUID().equals(customer);
        ServerPlayer sender = server.getPlayerList().getPlayer(customer);
        if (!own && config.priceSen > 0 && Coins.present()) {
            if (sender != null) Coins.give(sender, config.priceSen);
            else data.refunds.merge(customer, (long) config.priceSen, Long::sum);
        }
        BlockPos at = van.blockPosition();
        if (sender != null) say(sender, own ? "msg.skm4core.hahamove.parcel_lost_own" : "msg.skm4core.hahamove.parcel_lost", ChatFormatting.YELLOW,
                at.getX(), at.getY(), at.getZ(), Coins.rm(config.priceSen));
        ServerPlayer receiver = server.getPlayerList().getPlayer(parcel.to);
        if (receiver != null) say(receiver, "msg.skm4core.hahamove.parcel_lost_to", ChatFormatting.YELLOW, parcel.fromName);
        SKM4Core.LOG.info("[SKM4 hahamove] #{} lost: van wrecked by {}, items dropped at {}", parcel.id, attacker.getGameProfile().getName(), at.toShortString());
        return true;
    }

    /**
     * Ends the visit for its customer without their usual fee: an open parcel window closes (items stay safe), parcels for
     * them come again later and a call can be made again. The customer who did it pays in chargeDamage instead.
     */
    private static void breakOff(Map.Entry<UUID, PState> en, ServerPlayer attacker, MinecraftServer server) {
        if (en == null || en.getValue().visit == null || en.getValue().visit.broken || server == null) return;
        PState s = en.getValue();
        Visit v = s.visit;
        v.broken = true;
        v.cancelled = true;
        v.pickup = false;
        long now = server.getTickCount();
        ServerPlayer customer = server.getPlayerList().getPlayer(en.getKey());
        if (customer == null) return;
        if (customer.containerMenu instanceof ParcelMenu) customer.closeContainer();
        if (attacker != null && attacker.getUUID().equals(customer.getUUID())) {
            s.snoozeUntil = now + config.snoozeMinutes * 1200L;
        } else {
            s.lastCall = -1_000_000;
            s.snoozeUntil = now + 200;
            if (attacker != null) say(customer, "msg.skm4core.hahamove.hurt_other", ChatFormatting.YELLOW, attacker.getGameProfile().getName());
        }
    }

    /** Cancellation fee plus insurance care, once per visit per player; what the wallet has if that is less. */
    private static void chargeDamage(ServerPlayer p, Visit v, String why) {
        chargeDamage(p, v, why, damageFee());
    }

    private static void chargeDamage(ServerPlayer p, Visit v, String why, long total) {
        if (v != null && !v.paidDamage.add(p.getUUID())) return;
        long paid = 0;
        if (total > 0 && Coins.present()) {
            paid = Math.min(total, Coins.balance(p));
            if (paid > 0 && !Coins.take(p, paid)) paid = 0;
        }
        int paused = strike(p);
        // One plain line: what was charged and why, plus the pause if this offence earned one. Strikes are never shown.
        var line = tag().append(Component.translatable(why, Coins.rm(paid), Coins.rm(config.cancelFeeSen), Coins.rm(config.insuranceSen)).withStyle(ChatFormatting.GOLD));
        if (paused > 0) line.append(" ").append(Component.translatable("msg.skm4core.hahamove.paused", paused).withStyle(ChatFormatting.RED));
        p.sendSystemMessage(line);
        SKM4Core.LOG.info("[SKM4 hahamove] {} {}: charged {}", p.getGameProfile().getName(), why.substring(why.lastIndexOf('.') + 1), Coins.rm(paid));
    }

    /**
     * One strike per paid offence. The first config.warnings strikes are silent warnings; each one after pauses the
     * service for the next step of config.blockMinutes. Returns the pause in minutes, 0 for a warning.
     */
    private static int strike(ServerPlayer p) {
        Conduct c = conduct(p.getUUID());
        c.strikes++;
        int warnings = config.warnings;
        if (c.strikes <= warnings) {
            SKM4Core.LOG.info("[SKM4 hahamove] {} strike {} of {} (warning)", p.getGameProfile().getName(), c.strikes, warnings);
            return 0;
        }
        int[] steps = config.blockMinutes;
        int minutes = steps[Math.min(c.strikes - warnings - 1, steps.length - 1)];
        c.blockedUntilMs = System.currentTimeMillis() + minutes * 60_000L;
        SKM4Core.LOG.info("[SKM4 hahamove] {} strike {}: blocked from Hahamove for {} min", p.getGameProfile().getName(), c.strikes, minutes);
        return minutes;
    }

    /** Part of the price back to the sender when the parcel goes back to them. Owed if they are offline or their wallet is full. */
    private static void refund(MinecraftServer server, ParcelData data, ParcelData.Parcel parcel) {
        if (config.refundSen <= 0 || !Coins.present()) return;
        data.refunds.merge(parcel.from, config.refundSen, Long::sum);
        data.setDirty();
        ServerPlayer sender = server.getPlayerList().getPlayer(parcel.from);
        if (sender != null) payRefunds(sender, data);
    }

    private static void payRefunds(ServerPlayer p, ParcelData data) {
        Long owed = data.refunds.get(p.getUUID());
        if (owed == null || owed <= 0 || !Coins.present()) return;
        long left = Coins.give(p, owed);
        long paid = owed - left;
        if (left > 0) data.refunds.put(p.getUUID(), left);
        else data.refunds.remove(p.getUUID());
        data.setDirty();
        if (paid > 0) {
            say(p, "msg.skm4core.hahamove.refund", ChatFormatting.GREEN, Coins.rm(paid));
            SKM4Core.LOG.info("[SKM4 hahamove] refund {} to {}", Coins.rm(paid), p.getGameProfile().getName());
        }
    }

    /** Now if they are online, else at their next login. */
    private static void tell(MinecraftServer server, ParcelData data, UUID who, String text) {
        ServerPlayer p = server.getPlayerList().getPlayer(who);
        if (p != null) p.sendSystemMessage(tag().append(Component.literal(text).withStyle(ChatFormatting.YELLOW)));
        else data.notice(who, text);
    }

    // ---- window buttons ------------------------------------------------------------------------

    static void onAction(ServerPlayer p, Action a) {
        if (!(p.containerMenu instanceof ParcelMenu menu)) return;
        PState s = STATES.get(p.getUUID());
        if (s == null || s.visit == null || !menuStillValid(p, menu)) return;
        switch (a.action()) {
            case "send" -> send(p, s, menu, a.arg());
            case "takeall" -> {
                if (menu.info.mode != ParcelMenu.RECEIVE) return;
                menu.takeAll();
                if (menu.parcelEmpty()) p.closeContainer();
                else status(p, false, Component.translatable("gui.skm4core.hahamove.full").getString(), -1);
            }
            case "cancel" -> {
                if (menu.info.mode != ParcelMenu.SEND || menu.sent) return;
                menu.cancelled = true;
                p.closeContainer();
            }
            case "return" -> {
                if (menu.info.mode != ParcelMenu.RECEIVE || !menu.info.canRefuse) return;
                menu.refused = true;
                p.closeContainer();
            }
            default -> {}
        }
    }

    private static void send(ServerPlayer p, PState s, ParcelMenu menu, String name) {
        if (menu.info.mode != ParcelMenu.SEND || menu.sent || !config.enabled) return;
        ParcelData data = ParcelData.get(p.server);
        UUID to = null;
        String toName = null;
        for (Map.Entry<UUID, String> e : data.known.entrySet()) {
            if (e.getValue().equalsIgnoreCase(name.trim())) {
                to = e.getKey();
                toName = e.getValue();
                break;
            }
        }
        if (to == null) {
            status(p, false, Component.translatable("gui.skm4core.hahamove.no_player", name.trim()).getString(), -1);
            return;
        }
        if (to.equals(p.getUUID())) {
            status(p, false, Component.translatable("gui.skm4core.hahamove.self").getString(), -1);
            return;
        }
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < ParcelData.SLOTS; i++) {
            ItemStack st = menu.parcel.getItem(i);
            if (!st.isEmpty() && !ParcelMenu.allowed(st, config.blockFilledContainers)) {
                status(p, false, Component.translatable("gui.skm4core.hahamove.filled").getString(), -1);
                return;
            }
            items.add(st.copy());
        }
        if (items.stream().allMatch(ItemStack::isEmpty)) {
            status(p, false, Component.translatable("gui.skm4core.hahamove.empty").getString(), -1);
            return;
        }
        if (Coins.present()) {
            if (!Coins.take(p, config.priceSen)) {
                status(p, false, Component.translatable("gui.skm4core.hahamove.poor", Coins.rm(config.priceSen)).getString(), Coins.balance(p));
                return;
            }
        } else if (config.priceSen > 0) {
            SKM4Core.LOG.warn("[SKM4 hahamove] Lightman's Currency is missing: {} sends for free.", p.getGameProfile().getName());
        }
        long ready = System.currentTimeMillis() + config.deliverySeconds * 1000L;
        ParcelData.Parcel parcel = data.create(p.getUUID(), p.getGameProfile().getName(), to, toName, items, ready);
        if (s.visit != null) s.visit.sentParcel = parcel.id;
        for (int i = 0; i < ParcelData.SLOTS; i++) menu.parcel.setItem(i, ItemStack.EMPTY);
        menu.sent = true;
        p.closeContainer();
        ParcelData.saveNow(p.server);
        SKM4Core.LOG.info("[SKM4 hahamove] #{} {} -> {}: {} stacks, paid {}", parcel.id, parcel.fromName, toName, parcel.stacks(), Coins.rm(config.priceSen));
        ServerPlayer receiver = p.server.getPlayerList().getPlayer(to);
        say(p, receiver != null ? "msg.skm4core.hahamove.sent" : "msg.skm4core.hahamove.sent_offline", ChatFormatting.GREEN,
                toName, Coins.rm(config.priceSen), Math.max(1, (config.deliverySeconds + 30) / 60));
        if (receiver != null) say(receiver, "msg.skm4core.hahamove.incoming", ChatFormatting.YELLOW, parcel.fromName);
    }

    private static void status(ServerPlayer p, boolean ok, String text, long balance) {
        PacketDistributor.sendToPlayer(p, new Status(ok, text, balance));
    }

    // ---- returns ---------------------------------------------------------------------------------

    private static void expire(MinecraftServer server, ParcelData data, long ms) {
        long limit = config.returnAfterDays * 86_400_000L;
        for (ParcelData.Parcel x : data.parcels.values()) {
            if (x.returned || ms - x.sentAt < limit || isOpen(x.id)) continue;
            x.returned = true;
            x.readyAt = ms;
            data.setDirty();
            tell(server, data, x.from, Component.translatable("msg.skm4core.hahamove.expired", x.toName, config.returnAfterDays).getString());
            SKM4Core.LOG.info("[SKM4 hahamove] #{} not collected by {} in {} days, back to {}", x.id, x.toName, config.returnAfterDays, x.fromName);
            refund(server, data, x);
        }
    }

    // ---- commands --------------------------------------------------------------------------------

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
        d.register(Commands.literal("hahamove")
                .executes(c -> {
                    call(c.getSource().getPlayerOrException());
                    return 1;
                })
                .then(Commands.literal("cancel").executes(c -> {
                    cancelCall(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("status").executes(c -> {
                    status(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("list").requires(src -> src.hasPermission(2)).executes(c -> {
                    ParcelData data = ParcelData.get(c.getSource().getServer());
                    if (data.parcels.isEmpty()) c.getSource().sendSuccess(() -> Component.literal("No parcels on their way."), false);
                    for (ParcelData.Parcel x : data.parcels.values()) {
                        String line = "#" + x.id + " " + x.fromName + " -> " + x.toName + ", " + x.stacks() + " stacks"
                                + (x.returned ? ", going back" : "") + ", sent " + ago(x.sentAt);
                        c.getSource().sendSuccess(() -> Component.literal(line), false);
                    }
                    return data.parcels.size();
                }))
                .then(Commands.literal("reset").requires(src -> src.hasPermission(2))
                        .then(Commands.argument("players", net.minecraft.commands.arguments.EntityArgument.players()).executes(c -> {
                            // Ops only: clear the call wait, the wait after a cancel, strikes and any service pause.
                            var targets = net.minecraft.commands.arguments.EntityArgument.getPlayers(c, "players");
                            for (ServerPlayer t : targets) {
                                CONDUCT.remove(t.getUUID());
                                PState s = STATES.get(t.getUUID());
                                if (s != null) s.lastCall = -1_000_000;
                            }
                            String who = targets.size() == 1 ? targets.iterator().next().getGameProfile().getName() : targets.size() + " players";
                            c.getSource().sendSuccess(() -> Component.literal("Hahamove cooldowns, strikes and pause cleared for " + who + "."), true);
                            return targets.size();
                        })))
                .then(Commands.literal("reload").requires(src -> src.hasPermission(2)).executes(c -> {
                    config = HahamoveConfig.load();
                    if (!config.enabled) STATES.values().forEach(st -> { st.called = false; endVisit(st); });
                    c.getSource().sendSuccess(() -> Component.literal("Hahamove settings read again (enabled=" + config.enabled + ")."), true);
                    return 1;
                })));
    }

    private static void status(ServerPlayer p) {
        ParcelData data = ParcelData.get(p.server);
        long ms = System.currentTimeMillis();
        int n = 0;
        for (ParcelData.Parcel x : data.parcels.values()) {
            boolean mine = p.getUUID().equals(x.from), forMe = p.getUUID().equals(x.holder());
            if (!mine && !forMe) continue;
            n++;
            String key = forMe ? (x.readyAt <= ms ? "msg.skm4core.hahamove.st_for_you" : "msg.skm4core.hahamove.st_for_you_soon")
                    : "msg.skm4core.hahamove.st_sent";
            say(p, key, ChatFormatting.YELLOW, "#" + x.id, x.returned ? x.toName : forMe ? x.fromName : x.toName, x.stacks(), ago(x.sentAt));
        }
        if (n == 0) say(p, "msg.skm4core.hahamove.st_none", ChatFormatting.GRAY);
    }

    private static String ago(long ms) {
        long min = (System.currentTimeMillis() - ms) / 60000;
        if (min < 1) return "just now";
        if (min < 60) return min + " min ago";
        if (min < 2880) return (min / 60) + " h ago";
        return (min / 1440) + " days ago";
    }

    // ---- packets ---------------------------------------------------------------------------------

    /** Client -> server: a window button. send (arg = receiver), takeall, return. */
    public record Action(String action, String arg) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(SKM4Core.id("hahamove_action"));
        public static final StreamCodec<ByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(16), Action::action,
                ByteBufCodecs.stringUtf8(32), Action::arg,
                Action::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> client: a line for the open window (a refusal), and the new balance if it changed (-1 = unchanged). */
    public record Status(boolean ok, String text, long balance) implements CustomPacketPayload {
        public static final Type<Status> TYPE = new Type<>(SKM4Core.id("hahamove_status"));
        public static final StreamCodec<ByteBuf, Status> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Status::ok,
                ByteBufCodecs.stringUtf8(256), Status::text,
                ByteBufCodecs.VAR_LONG, Status::balance,
                Status::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = SKM4Core.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Net {
        private Net() {}

        @SubscribeEvent
        public static void register(RegisterPayloadHandlersEvent event) {
            PayloadRegistrar r = event.registrar("1").optional();
            r.playToServer(Action.TYPE, Action.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp) onAction(sp, payload);
            }));
            r.playToClient(Status.TYPE, Status.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> ParcelStatusSink.accept(payload)));
        }
    }

    /** Set by the client so the open window can show server replies; empty on a dedicated server. */
    public static final class ParcelStatusSink {
        private ParcelStatusSink() {}
        public static java.util.function.Consumer<Status> sink = st -> {};

        static void accept(Status st) {
            Objects.requireNonNull(sink).accept(st);
        }
    }

}
