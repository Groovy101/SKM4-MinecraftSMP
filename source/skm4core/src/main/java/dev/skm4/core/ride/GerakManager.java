package dev.skm4.core.ride;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import dev.skm4.core.jail.Coins;
import dev.skm4.core.jail.JailManager;
import dev.skm4.core.parcel.VanRoute;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gerak, the ride service (overworld only). /gerak calls a car; it parks beside the caller and waits. The caller gets in
 * (up to two friends may get in too), picks where to go in the ride window — another player (who must accept, like a
 * TPA), a spot they have explored (GPS or typed coordinates), or an admin stop — and presses Go. The fare is taken then: a base
 * for one rider or for a group, plus distance; stops are a flat price. The car drives off, the screen fades, and a new car
 * drives in at the destination and drops everyone off.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class GerakManager {
    private GerakManager() {}

    enum Kind { STOP, PLAYER, MAP }

    static final class Dest {
        Kind kind;
        String label;
        double x, y, z;
        boolean hasY;
        UUID target;
        boolean accepted;
    }

    enum Stage { FINDING, COMING, WAITING, RIDING, DROPPING }

    static final class Ride {
        final UUID caller;
        GerakCar car;
        Stage stage = Stage.COMING;
        long boardSince, seatedSince = -1, goTick;
        /** FINDING: when the driver sets off, and where the call was made (it counts as a Gerak in the area meanwhile). */
        long dispatchAt, calledAt;
        Vec3 callPos;
        Dest dest;
        long paid;
        ChunkPos ticket;
        boolean fadedOut;
        boolean panelDirty;
        /** Who paid for wrecking this ride's car: once each. */
        final java.util.Set<UUID> paidDamage = new java.util.HashSet<>();

        Ride(UUID caller) { this.caller = caller; }
    }

    record Request(UUID caller, long expires) {}

    private static final Map<UUID, Ride> RIDES = new HashMap<>();
    /** Open ride requests, by the player asked. */
    private static final Map<UUID, Request> REQUESTS = new HashMap<>();
    private static final Map<UUID, Long> LAST_HURT = new HashMap<>();
    private static final Map<UUID, Long> CALL_AFTER_MS = new HashMap<>();
    /** Strikes for wrecking cars and the block they earn; kept through relogs, cleared at server start (the daily restart). */
    private static final Map<UUID, int[]> STRIKES = new HashMap<>();
    private static final Map<UUID, Long> BLOCKED_UNTIL_MS = new HashMap<>();

    /** Minutes left of a Gerak block, 0 if none. */
    private static long blockedMinutes(UUID id) {
        long left = BLOCKED_UNTIL_MS.getOrDefault(id, 0L) - System.currentTimeMillis();
        return left <= 0 ? 0 : (left + 59_999) / 60_000;
    }
    private static final TicketType<ChunkPos> TICKET = TicketType.create("skm4core_gerak", Comparator.comparingLong(ChunkPos::toLong), 20 * 20);
    private static GerakConfig config = new GerakConfig();

    public static GerakConfig config() { return config; }

    private static MutableComponent tag() {
        return Component.literal("🚗 ").withStyle(ChatFormatting.GREEN);
    }

    private static void say(ServerPlayer p, ChatFormatting color, String text) {
        p.sendSystemMessage(tag().append(Component.literal(text).withStyle(color)));
    }

    private static void bar(ServerPlayer p, String text) {
        p.displayClientMessage(tag().append(Component.literal(text).withStyle(ChatFormatting.YELLOW)), true);
    }

    private static ServerPlayer online(MinecraftServer server, UUID id) {
        return id == null ? null : server.getPlayerList().getPlayer(id);
    }

    private static Ride rideOf(GerakCar car) {
        for (Ride r : RIDES.values()) if (r.car == car) return r;
        return null;
    }

    /** The ride whose car the player sits in, if any. */
    private static Ride seatedRide(ServerPlayer p) {
        return p.getVehicle() instanceof GerakCar car ? rideOf(car) : null;
    }

    private static List<ServerPlayer> riders(Ride r) {
        List<ServerPlayer> out = new ArrayList<>();
        if (r.car != null) for (Entity e : r.car.getPassengers()) if (e instanceof ServerPlayer sp) out.add(sp);
        return out;
    }

    /** True while the car waits with its caller inside, before Go. */
    static boolean awaitingCaller(GerakCar car) {
        Ride r = rideOf(car);
        return r != null && r.stage == Stage.WAITING && seated(r, r.caller);
    }

    private static boolean seated(Ride r, UUID id) {
        if (r.car == null) return false;
        for (Entity e : r.car.getPassengers()) if (e.getUUID().equals(id)) return true;
        return false;
    }

    // ---- events ----------------------------------------------------------------------------------

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent e) {
        RIDES.clear();
        REQUESTS.clear();
        STRIKES.clear();
        BLOCKED_UNTIL_MS.clear();
        config = GerakConfig.load();
        GerakData data = GerakData.get(e.getServer());
        SKM4Core.LOG.info("[SKM4] Gerak loaded (enabled={}, {} stops).", config.enabled, data.stops.size());
    }

    @SubscribeEvent
    public static void onHurt(LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer)) LAST_HURT.put(p.getUUID(), (long) p.server.getTickCount());
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        REQUESTS.remove(p.getUUID());
        Ride r = RIDES.get(p.getUUID());
        if (r != null && (r.stage == Stage.FINDING || r.stage == Stage.COMING || r.stage == Stage.WAITING))
            cancel(p, r, "You logged out before the ride", r.stage != Stage.FINDING);
        LAST_HURT.remove(p.getUUID());
    }

    @SubscribeEvent
    public static void onChangeDim(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Ride r = RIDES.get(p.getUUID());
        if (r != null && (r.stage == Stage.FINDING || r.stage == Stage.COMING || r.stage == Stage.WAITING))
            cancel(p, r, "You left the overworld", r.stage != Stage.FINDING);
    }

    /** Nobody gets out of a moving car; the caller getting out starts the boarding wait again. */
    @SubscribeEvent
    public static void onMount(EntityMountEvent e) {
        if (!(e.getEntityBeingMounted() instanceof GerakCar car) || !(e.getEntityMounting() instanceof ServerPlayer p)) return;
        if (e.isDismounting()) {
            if (!car.letGo && car.phase() != GerakCar.Phase.WAITING) {
                e.setCanceled(true);
                return;
            }
            Ride r = rideOf(car);
            if (r == null || car.letGo) return;
            MinecraftServer server = p.server;
            if (p.getUUID().equals(r.caller)) {
                r.seatedSince = -1;
                r.boardSince = server.getTickCount();
                say(p, ChatFormatting.YELLOW, "You got out. The driver waits " + config.boardSeconds + " s for you to get back in.");
            } else {
                ServerPlayer caller = online(server, r.caller);
                if (caller != null) bar(caller, p.getGameProfile().getName() + " got out.");
            }
            // The rider is still in the car while this event runs: the window is refreshed on the next tick.
            r.panelDirty = true;
        }
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        long now = server.getTickCount();
        if (now % 20 == 0) exploreTick(server);
        for (Iterator<Map.Entry<UUID, Request>> it = REQUESTS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Request> en = it.next();
            if (now < en.getValue().expires()) continue;
            it.remove();
            Ride r = RIDES.get(en.getValue().caller());
            if (r != null && r.dest != null && r.dest.kind == Kind.PLAYER && en.getKey().equals(r.dest.target) && !r.dest.accepted) {
                ServerPlayer caller = online(server, r.caller);
                if (caller != null) say(caller, ChatFormatting.GRAY, r.dest.label + " didn't answer your ride request.");
                r.dest = null;
                sendPanel(r, false);
            }
        }
        if (!RIDES.isEmpty()) for (Ride r : new ArrayList<>(RIDES.values())) tickRide(server, r, now);
    }

    private static void exploreTick(MinecraftServer server) {
        GerakData data = GerakData.get(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p instanceof FakePlayer || p.isSpectator() || p.level().dimension() != Level.OVERWORLD) continue;
            data.explore(p.getUUID(), p.getX(), p.getZ(), config.exploreCell, config.exploreRadius);
        }
    }

    private static void tickRide(MinecraftServer server, Ride r, long now) {
        ServerPlayer caller = online(server, r.caller);
        boolean carGone = r.car == null || r.car.isRemoved();
        switch (r.stage) {
            case FINDING -> tickFinding(server, r, caller, now);
            case COMING, WAITING -> {
                if (carGone || caller == null) {
                    end(r);
                    return;
                }
                if (r.stage == Stage.COMING && r.car.phase() == GerakCar.Phase.WAITING) r.stage = Stage.WAITING;
                if (JailManager.isHeld(caller)) {
                    cancel(caller, r, "Rides are off while you are held", false);
                    return;
                }
                if (r.panelDirty) {
                    r.panelDirty = false;
                    sendPanel(r, false);
                }
                boolean in = seated(r, r.caller);
                if (in) {
                    if (r.seatedSince < 0) r.seatedSince = now;
                    if (now - r.seatedSince > config.goSeconds * 20L) cancel(caller, r, "The driver waited too long for Go", true);
                    else if ((now - r.seatedSince) % 1200 == 600) bar(caller, "Pick a destination and press Go (/gerak opens the ride window).");
                } else if (r.stage == Stage.WAITING) {
                    if (now - r.boardSince > config.boardSeconds * 20L) cancel(caller, r, "The driver waited too long", true);
                    else if (caller.distanceToSqr(r.car) > 32 * 32) cancel(caller, r, "You walked away from your Gerak", true);
                    else if ((now - r.boardSince) % 600 == 300) bar(caller, "Your Gerak is waiting. Right-click the car to get in.");
                }
            }
            case RIDING -> {
                if (carGone) {
                    refund(server, r, "The ride broke off");
                    end(r);
                    return;
                }
                long t = now - r.goTick;
                if (t == 25) {
                    r.fadedOut = true;
                    for (ServerPlayer p : riders(r)) PacketDistributor.sendToPlayer(p, new Fade(true));
                }
                if (t < 55) return;
                ServerLevel level = server.overworld();
                boolean loaded = level.hasChunksAt(BlockPos.containing(r.dest.x - 40, 0, r.dest.z - 40), BlockPos.containing(r.dest.x + 40, 0, r.dest.z + 40));
                if (loaded || t > 55 + 300) arrive(server, r, loaded);
            }
            case DROPPING -> {
                if (carGone) {
                    end(r);
                    return;
                }
                if (r.car.phaseTicks() == 6 && r.fadedOut) {
                    r.fadedOut = false;
                    for (ServerPlayer p : riders(r)) PacketDistributor.sendToPlayer(p, new Fade(false));
                }
            }
        }
    }

    // ---- calling ---------------------------------------------------------------------------------

    /** /gerak: calls a car, or opens the ride window when already sitting in one's own. */
    public static void call(ServerPlayer p) {
        Ride mine = RIDES.get(p.getUUID());
        Ride seat = seatedRide(p);
        if (seat != null) {
            if (seat.caller.equals(p.getUUID())) sendPanel(seat, true);
            else say(p, ChatFormatting.YELLOW, "You're riding with " + nameOf(p.server, seat.caller) + ". They pick where to go.");
            return;
        }
        if (mine != null) {
            say(p, ChatFormatting.YELLOW, mine.stage == Stage.FINDING ? "Still finding you a driver. /gerak cancel is free until then."
                    : mine.stage == Stage.COMING ? "Your Gerak is on its way." : "Your Gerak is waiting. Right-click the car to get in.");
            return;
        }
        if (!config.enabled) {
            say(p, ChatFormatting.GRAY, "Gerak is closed right now.");
            return;
        }
        if (JailManager.isHeld(p)) {
            say(p, ChatFormatting.GRAY, "Rides are off while you are held.");
            return;
        }
        if (p.level().dimension() != Level.OVERWORLD) {
            say(p, ChatFormatting.RED, "Gerak only drives in the overworld.");
            return;
        }
        long blocked = blockedMinutes(p.getUUID());
        if (blocked > 0) {
            say(p, ChatFormatting.RED, "You can't use Gerak for " + blocked + " more min (you wrecked a car).");
            return;
        }
        long waitMs = CALL_AFTER_MS.getOrDefault(p.getUUID(), 0L) - System.currentTimeMillis();
        if (waitMs > 0) {
            bar(p, "Wait " + ((waitMs + 999) / 1000) + " s before calling again.");
            return;
        }
        long cheapest = Math.min(config.stopSen, config.soloSen);
        if (Coins.present() && Coins.balance(p) < cheapest) {
            say(p, ChatFormatting.RED, "You need at least " + Coins.rm(cheapest) + " for a ride.");
            return;
        }
        ServerLevel level = p.serverLevel();
        if (gerakNearby(level, p.position(), p.getUUID())) {
            say(p, ChatFormatting.YELLOW, "Another Gerak is already around here. Ride along with them, or wait until it has gone.");
            return;
        }
        if (pickupPlan(level, p) == null) {
            say(p, ChatFormatting.RED, p.onGround() ? "No room for a car here. Stand somewhere open, by a road or a field."
                    : "Stand on the ground to call a Gerak.");
            return;
        }
        // A driver takes a while to accept, like the real apps; the car sets off from tickFinding.
        Ride r = new Ride(p.getUUID());
        r.stage = Stage.FINDING;
        r.callPos = p.position();
        int secs = config.findMinSeconds + p.getRandom().nextInt(config.findMaxSeconds - config.findMinSeconds + 1);
        r.calledAt = p.server.getTickCount();
        r.dispatchAt = r.calledAt + secs * 20L;
        RIDES.put(p.getUUID(), r);
        say(p, ChatFormatting.GREEN, "Finding you a Gerak driver... (/gerak cancel is free until one is found)");
        SKM4Core.LOG.info("[SKM4 gerak] {} called a car ({} s to find a driver)", p.getGameProfile().getName(), secs);
    }

    /** Seconds as m:ss. */
    public static String clock(long secs) {
        return secs / 60 + ":" + (secs % 60 < 10 ? "0" : "") + secs % 60;
    }

    /** Another car, or another player's call still finding a driver, within config.areaRadius. */
    private static boolean gerakNearby(ServerLevel level, Vec3 at, UUID except) {
        if (config.areaRadius <= 0) return false;
        double r2 = (double) config.areaRadius * config.areaRadius;
        if (!level.getEntitiesOfClass(GerakCar.class, new net.minecraft.world.phys.AABB(at, at).inflate(config.areaRadius), c -> !c.isRemoved()).isEmpty()) return true;
        for (Ride o : RIDES.values()) if (o.stage == Stage.FINDING && !o.caller.equals(except) && o.callPos != null && o.callPos.distanceToSqr(at) < r2) return true;
        return false;
    }

    private static void tickFinding(MinecraftServer server, Ride r, ServerPlayer p, long now) {
        if (p == null) {
            end(r);
            return;
        }
        if (JailManager.isHeld(p)) {
            cancel(p, r, "Rides are off while you are held", false);
            return;
        }
        long left = r.dispatchAt - now;
        if (left > 0) {
            // Counts up: how long it has been searching, not when a driver will turn up.
            if (left % 20 == 0) bar(p, "Searching for a Gerak driver... " + clock((now - r.calledAt) / 20));
            return;
        }
        // Can't be reached yet: look again once a second, not every tick.
        if (left < 0 && -left % 20 != 0) {
            if (-left > 1200) cancel(p, r, "Your driver couldn't reach you, so the call is off. No fee", false);
            return;
        }
        ServerLevel level = p.serverLevel();
        VanRoute.Plan plan = pickupPlan(level, p);
        if (plan == null) {
            // Found a driver, but he can't reach them where they stand: they get a minute to move somewhere open.
            if (-left > 1200) cancel(p, r, "Your driver couldn't reach you, so the call is off. No fee", false);
            else if (-left % 60 == 0) bar(p, "Driver found, but he can't reach you here. Stand somewhere open, on the ground.");
            return;
        }
        dispatch(p, r, level, plan);
    }

    /** A straight drive in beside the player, or else a winding road in (between buildings, rough ground), or null. */
    private static VanRoute.Plan pickupPlan(ServerLevel level, ServerPlayer p) {
        VanRoute.Plan plan = VanRoute.plan(level, p);
        return plan != null ? plan : dev.skm4.core.parcel.VanPathfinder.windIn(level, p);
    }

    private static void dispatch(ServerPlayer p, Ride r, ServerLevel level, VanRoute.Plan plan) {
        GerakCar car = SkmRegistry.GERAK_CAR.get().create(level);
        if (car == null) return;
        UUID id = p.getUUID();
        car.setup(id, plan, GerakCar.Phase.ARRIVING, () -> {
            Ride rr = RIDES.get(id);
            ServerPlayer c = online(level.getServer(), id);
            if (rr == null || c == null) return;
            rr.stage = Stage.WAITING;
            rr.boardSince = level.getServer().getTickCount();
            say(c, ChatFormatting.GREEN, "Your Gerak is here! Right-click the car to get in. Friends can get in too (3 riders max).");
        });
        if (!level.addFreshEntity(car)) return;
        car.poof();
        r.car = car;
        r.stage = Stage.COMING;
        r.boardSince = level.getServer().getTickCount();
        say(p, ChatFormatting.GREEN, "Driver found! Your Gerak is on its way.");
    }

    /** Whether a waiting car's doors open for this player (anyone may get in; the caller can ask them out from the window). */
    static boolean mayBoard(GerakCar car, ServerPlayer p) {
        Ride r = rideOf(car);
        return r != null && r.stage == Stage.WAITING && !p.isPassenger() && !JailManager.isHeld(p) && blockedMinutes(p.getUUID()) <= 0;
    }

    static void onCarClicked(ServerPlayer p, GerakCar car) {
        Ride r = rideOf(car);
        if (r == null || r.stage != Stage.WAITING || car.phase() != GerakCar.Phase.WAITING || p.isPassenger()) return;
        if (JailManager.isHeld(p)) return;
        long blocked = blockedMinutes(p.getUUID());
        if (blocked > 0) {
            bar(p, "You can't ride Gerak for " + blocked + " more min.");
            return;
        }
        boolean isCaller = p.getUUID().equals(r.caller);
        // The seat behind the door they walked up to (the nearest free one).
        int seat = car.freeSeatNear(p.position());
        if (seat < 0) {
            bar(p, "The car is full (3 riders).");
            return;
        }
        car.claimSeat(seat, p);
        if (!p.startRiding(car, true)) return;
        if (isCaller) {
            r.seatedSince = p.server.getTickCount();
            sendPanel(r, true);
        } else {
            say(p, ChatFormatting.GREEN, "You got in " + nameOf(p.server, r.caller) + "'s Gerak. They pay and pick where to go. Sneak to get out.");
            ServerPlayer caller = online(p.server, r.caller);
            if (caller != null) bar(caller, p.getGameProfile().getName() + " got in.");
            sendPanel(r, false);
        }
    }

    /** /gerak cancel or the window's Cancel: free while still finding a driver, the fee once a car is on its way. */
    static void cancelCall(ServerPlayer p) {
        Ride r = RIDES.get(p.getUUID());
        if (r == null || (r.stage != Stage.FINDING && r.stage != Stage.COMING && r.stage != Stage.WAITING)) {
            say(p, ChatFormatting.GRAY, "You have no Gerak to cancel.");
            return;
        }
        cancel(p, r, "You cancelled your Gerak", r.stage != Stage.FINDING);
    }

    /** Ends a ride before Go: riders get out, the car drives off, and the fee if charge. */
    private static void cancel(ServerPlayer caller, Ride r, String why, boolean charge) {
        CALL_AFTER_MS.put(r.caller, System.currentTimeMillis() + config.cancelCooldownSeconds * 1000L);
        long paid = 0;
        if (charge && config.cancelFeeSen > 0 && Coins.present()) {
            paid = Math.min(config.cancelFeeSen, Coins.balance(caller));
            if (paid > 0 && !Coins.take(caller, paid)) paid = 0;
        }
        if (caller.isAlive() && !caller.hasDisconnected())
            say(caller, ChatFormatting.GOLD, why + (charge ? ". Cancellation fee: " + Coins.rm(paid) + "." : "."));
        for (ServerPlayer rider : riders(r)) {
            if (!rider.getUUID().equals(r.caller)) say(rider, ChatFormatting.GRAY, "The ride was cancelled.");
        }
        SKM4Core.LOG.info("[SKM4 gerak] {}: {} (fee {})", caller.getGameProfile().getName(), why, Coins.rm(paid));
        if (r.car != null && !r.car.isRemoved()) {
            if (r.car.phase() == GerakCar.Phase.WAITING) r.car.driverSay(SoundEvents.VILLAGER_NO);
            r.car.letGo = true;
            r.car.ejectPassengers();
            r.car.letGo = false;
            if (r.car.phase() == GerakCar.Phase.WAITING) r.car.depart(GerakCar.Phase.LEAVING);
            else r.car.vanish();
        }
        closePanel(caller);
        end(r);
    }

    private static void end(Ride r) {
        RIDES.remove(r.caller, r);
        REQUESTS.values().removeIf(q -> q.caller().equals(r.caller));
    }

    // ---- wrecking a car ---------------------------------------------------------------------------

    private static long damageFee() {
        return config.cancelFeeSen + config.insuranceSen;
    }

    /** A player dented a car (not wrecked yet): a warning of what it costs. */
    static void onCarHit(GerakCar car, ServerPlayer attacker) {
        Ride r = rideOf(car);
        if (r == null && car.served.contains(attacker.getUUID()))
            bar(attacker, "Hey! You just rode in this Gerak. Wrecking it costs you " + Coins.rm(config.insuranceSen) + " insurance care.");
        else if (r == null || !r.paidDamage.contains(attacker.getUUID()))
            bar(attacker, "Stop! Wrecking a Gerak costs " + Coins.rm(damageFee()) + " and can get you banned from Gerak.");
    }

    /**
     * A player blew up a car. Its ride is over: the caller pays no fee unless they did it themselves, and may call again at
     * once. The one who did it pays the cancellation fee plus insurance care, and gets a strike.
     */
    static void onCarWrecked(GerakCar car, ServerPlayer attacker) {
        Ride r = rideOf(car);
        MinecraftServer server = attacker.server;
        if (r != null) {
            ServerPlayer caller = online(server, r.caller);
            for (ServerPlayer rider : riders(r)) if (rider != attacker) say(rider, ChatFormatting.YELLOW, attacker.getGameProfile().getName() + " wrecked the car.");
            if (caller != null) {
                closePanel(caller);
                if (!caller.getUUID().equals(attacker.getUUID())) {
                    CALL_AFTER_MS.remove(r.caller);
                    say(caller, ChatFormatting.YELLOW, attacker.getGameProfile().getName() + " wrecked your Gerak. No fee for you; call again with /gerak.");
                }
            }
            if (r.stage == Stage.RIDING && r.paid > 0) refund(server, r, "The ride broke off. Your fare is back.");
            end(r);
        }
        chargeDamage(attacker, r, r == null && car.served.contains(attacker.getUUID()));
    }

    /** afterRide: they wrecked the car that just dropped them off. Their trip stands; they pay insurance care only. */
    private static void chargeDamage(ServerPlayer p, Ride r, boolean afterRide) {
        if (r != null && !r.paidDamage.add(p.getUUID())) return;
        long total = afterRide ? config.insuranceSen : damageFee();
        long paid = 0;
        if (total > 0 && Coins.present()) {
            paid = Math.min(total, Coins.balance(p));
            if (paid > 0 && !Coins.take(p, paid)) paid = 0;
        }
        int paused = strike(p);
        MutableComponent line = tag().append(Component.literal(afterRide
                ? "Wah, you wrecked the Gerak that just dropped you off! Your trip still counts, but the driver's insurance care is on you: " + Coins.rm(paid) + " charged."
                : "You wrecked a Gerak car: " + Coins.rm(paid) + " charged (cancellation " + Coins.rm(config.cancelFeeSen) + " + insurance care " + Coins.rm(config.insuranceSen) + ").").withStyle(ChatFormatting.GOLD));
        if (paused > 0) line.append(Component.literal(" No Gerak for " + paused + " min.").withStyle(ChatFormatting.RED));
        p.sendSystemMessage(line);
        if (paused > 0) {
            // Blocked now: their own car goes away (no fee on top) and they get out of anyone else's.
            Ride own = RIDES.get(p.getUUID());
            if (own != null && (own.stage == Stage.FINDING || own.stage == Stage.COMING || own.stage == Stage.WAITING)) cancel(p, own, "Your Gerak was sent away", false);
            if (p.getVehicle() instanceof GerakCar car && (car.phase() == GerakCar.Phase.WAITING)) {
                car.letGo = true;
                p.stopRiding();
                car.letGo = false;
            }
        }
        SKM4Core.LOG.info("[SKM4 gerak] {} wrecked a car: charged {}", p.getGameProfile().getName(), Coins.rm(paid));
    }

    /** First config.warnings strikes are silent warnings; each one after blocks Gerak for the next step of config.blockMinutes. */
    private static int strike(ServerPlayer p) {
        int[] n = STRIKES.computeIfAbsent(p.getUUID(), k -> new int[1]);
        n[0]++;
        if (n[0] <= config.warnings) return 0;
        int[] steps = config.blockMinutes;
        int minutes = steps[Math.min(n[0] - config.warnings - 1, steps.length - 1)];
        BLOCKED_UNTIL_MS.put(p.getUUID(), System.currentTimeMillis() + minutes * 60_000L);
        SKM4Core.LOG.info("[SKM4 gerak] {} strike {}: blocked from Gerak for {} min", p.getGameProfile().getName(), n[0], minutes);
        return minutes;
    }

    // ---- picking a destination ----------------------------------------------------------------------

    private static Ride editable(ServerPlayer p) {
        Ride r = seatedRide(p);
        if (r == null || !r.caller.equals(p.getUUID()) || r.stage != Stage.WAITING) return null;
        return r;
    }

    static void setStop(ServerPlayer p, String name) {
        Ride r = editable(p);
        if (r == null) return;
        GerakData.Stop s = GerakData.get(p.server).stops.get(name.toLowerCase(Locale.ROOT));
        if (s == null) {
            status(r, "No stop called " + name + ".");
            return;
        }
        Dest d = new Dest();
        d.kind = Kind.STOP;
        d.label = s.name();
        d.x = s.x();
        d.y = s.y();
        d.z = s.z();
        d.hasY = true;
        r.dest = d;
        sendPanel(r, false);
    }

    /** A spot from the GPS or typed in the window: only where the caller has been. */
    static void setMap(ServerPlayer p, double x, double z, Double y) {
        Ride r = editable(p);
        if (r == null) {
            say(p, ChatFormatting.YELLOW, "Call a Gerak with /gerak and get in first, then pick a spot on your map.");
            return;
        }
        if (!p.serverLevel().getWorldBorder().isWithinBounds(x, z)) {
            status(r, "That spot is outside the world border.");
            say(p, ChatFormatting.RED, "That spot is outside the world border.");
            return;
        }
        if (!GerakData.get(p.server).hasExplored(p.getUUID(), x, z, config.exploreCell)) {
            status(r, "Not explored yet. Gerak only goes where you have been.");
            say(p, ChatFormatting.RED, "Not explored yet. Gerak only goes where you have been.");
            return;
        }
        Dest d = new Dest();
        d.kind = Kind.MAP;
        d.x = Math.floor(x) + 0.5;
        d.z = Math.floor(z) + 0.5;
        d.hasY = y != null;
        d.y = y == null ? 0 : y;
        d.label = "Map spot " + (int) Math.floor(x) + ", " + (int) Math.floor(z);
        r.dest = d;
        bar(p, "Destination: " + d.label + ". Press Go in the ride window (/gerak).");
        sendPanel(r, !(p.containerMenu != p.inventoryMenu));
    }

    /** Asks another player whether the car may bring the riders to them. */
    static void setPlayer(ServerPlayer p, String name) {
        Ride r = editable(p);
        if (r == null) return;
        ServerPlayer target = p.server.getPlayerList().getPlayerByName(name);
        if (target == null || target == p || target instanceof FakePlayer) {
            status(r, name + " isn't online.");
            return;
        }
        if (seated(r, target.getUUID())) {
            status(r, name + " is in the car already.");
            return;
        }
        if (target.level().dimension() != Level.OVERWORLD) {
            status(r, name + " isn't in the overworld.");
            return;
        }
        Dest d = new Dest();
        d.kind = Kind.PLAYER;
        d.label = target.getGameProfile().getName();
        d.target = target.getUUID();
        d.x = target.getX();
        d.y = target.getY();
        d.z = target.getZ();
        r.dest = d;
        REQUESTS.put(target.getUUID(), new Request(r.caller, p.server.getTickCount() + config.requestSeconds * 20L));
        int n = riders(r).size();
        String who = n > 1 ? p.getGameProfile().getName() + " and " + (n - 1) + " friend" + (n > 2 ? "s" : "") : p.getGameProfile().getName();
        MutableComponent line = tag().append(Component.literal(who + " wants to ride to you with Gerak. ").withStyle(ChatFormatting.YELLOW))
                .append(button("[Accept]", ChatFormatting.GREEN, "/gerak accept", "Let them come to you"))
                .append(Component.literal(" "))
                .append(button("[Deny]", ChatFormatting.RED, "/gerak deny", "Say no"));
        target.sendSystemMessage(line);
        status(r, "Asked " + d.label + ". Waiting for them to accept...");
        sendPanel(r, false);
    }

    private static MutableComponent button(String text, ChatFormatting color, String command, String hover) {
        return Component.literal(text).withStyle(Style.EMPTY.withColor(color).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(hover))));
    }

    static void answer(ServerPlayer target, boolean yes) {
        Request q = REQUESTS.remove(target.getUUID());
        Ride r = q == null ? null : RIDES.get(q.caller());
        if (r == null || r.dest == null || r.dest.kind != Kind.PLAYER || !target.getUUID().equals(r.dest.target) || r.stage != Stage.WAITING) {
            say(target, ChatFormatting.GRAY, "No ride request to answer.");
            return;
        }
        ServerPlayer caller = online(target.server, r.caller);
        if (yes) {
            r.dest.accepted = true;
            say(target, ChatFormatting.GREEN, "Accepted. They will arrive near you after they press Go.");
            if (caller != null) say(caller, ChatFormatting.GREEN, target.getGameProfile().getName() + " accepted. Press Go when everyone is in.");
        } else {
            r.dest = null;
            say(target, ChatFormatting.GRAY, "Request denied.");
            if (caller != null) say(caller, ChatFormatting.GRAY, target.getGameProfile().getName() + " said no.");
        }
        sendPanel(r, false);
    }

    static void kick(ServerPlayer p, String name) {
        Ride r = editable(p);
        if (r == null) return;
        for (ServerPlayer rider : riders(r)) {
            if (rider.getGameProfile().getName().equalsIgnoreCase(name) && !rider.getUUID().equals(r.caller)) {
                r.car.letGo = true;
                rider.stopRiding();
                r.car.letGo = false;
                say(rider, ChatFormatting.GRAY, p.getGameProfile().getName() + " asked you to get out.");
            }
        }
        sendPanel(r, false);
    }

    // ---- the ride ----------------------------------------------------------------------------------

    private static Vec3 currentTarget(MinecraftServer server, Dest d) {
        if (d.kind == Kind.PLAYER) {
            ServerPlayer t = online(server, d.target);
            if (t == null || t.level().dimension() != Level.OVERWORLD) return null;
            return t.position();
        }
        return new Vec3(d.x, d.y, d.z);
    }

    static void go(ServerPlayer p) {
        Ride r = editable(p);
        if (r == null) return;
        MinecraftServer server = p.server;
        if (r.dest == null) {
            status(r, "Pick where to go first.");
            return;
        }
        if (r.dest.kind == Kind.PLAYER && !r.dest.accepted) {
            status(r, r.dest.label + " hasn't accepted yet.");
            return;
        }
        Vec3 target = currentTarget(server, r.dest);
        if (target == null) {
            status(r, r.dest.label + " isn't in the overworld any more.");
            r.dest = null;
            sendPanel(r, false);
            return;
        }
        List<ServerPlayer> riders = riders(r);
        long now = server.getTickCount();
        for (ServerPlayer rider : riders) {
            if (JailManager.isHeld(rider)) {
                status(r, rider.getGameProfile().getName() + " can't ride right now.");
                return;
            }
            if (now - LAST_HURT.getOrDefault(rider.getUUID(), -10000L) < 200) {
                status(r, rider.getGameProfile().getName() + " was hurt just now. Wait a few seconds.");
                return;
            }
        }
        double dist = Math.sqrt(Math.pow(target.x - r.car.getX(), 2) + Math.pow(target.z - r.car.getZ(), 2));
        if (dist < 48) {
            status(r, "That's close enough to walk.");
            return;
        }
        long fare = config.fare(r.dest.kind == Kind.STOP, riders.size(), dist);
        if (Coins.present()) {
            if (!Coins.take(p, fare)) {
                status(r, "You need " + Coins.rm(fare) + " for this ride.");
                return;
            }
        } else if (fare > 0) {
            SKM4Core.LOG.warn("[SKM4 gerak] Lightman's Currency is missing: {} rides for free.", p.getGameProfile().getName());
            fare = 0;
        }
        r.paid = fare;
        r.dest.x = target.x;
        r.dest.z = target.z;
        r.stage = Stage.RIDING;
        r.goTick = now;
        r.ticket = new ChunkPos(BlockPos.containing(target));
        server.overworld().getChunkSource().addRegionTicket(TICKET, r.ticket, 3, r.ticket);
        r.car.driverSay(SoundEvents.VILLAGER_YES);
        r.car.depart(GerakCar.Phase.DEPARTING);
        closePanel(p);
        for (ServerPlayer rider : riders) {
            say(rider, ChatFormatting.GREEN, "Off to " + r.dest.label + "!" + (rider == p ? " Paid " + Coins.rm(fare) + "." : ""));
        }
        SKM4Core.LOG.info("[SKM4 gerak] {} rides to {} ({} riders, {} blocks), paid {}", p.getGameProfile().getName(), r.dest.label,
                riders.size(), (int) dist, Coins.rm(fare));
    }

    /** Behind the black screen: everyone moves to the destination, where a new car drives in. */
    private static void arrive(MinecraftServer server, Ride r, boolean loaded) {
        ServerLevel level = server.overworld();
        Vec3 target = loaded ? currentTarget(server, r.dest) : null;
        // A map spot without a height lands on the surface; stops, players and map spots with a height land at that height.
        if (target != null) target = r.dest.kind == Kind.MAP && !r.dest.hasY ? surface(level, target) : solidNear(level, target);
        if (target == null) {
            abort(server, r, loaded ? "Gerak can't reach that spot (water or no ground). Your fare is back." : "The road there didn't load. Your fare is back.");
            return;
        }
        List<ServerPlayer> riders = riders(r);
        GerakCar old = r.car;
        // Everyone keeps their seat in the car that drops them off.
        Map<UUID, Integer> seats = new HashMap<>();
        for (ServerPlayer rider : riders) seats.put(rider.getUUID(), old.seatOf(rider));
        old.letGo = true;
        old.ejectPassengers();
        old.discard();
        GerakCar car = SkmRegistry.GERAK_CAR.get().create(level);
        if (car == null) {
            for (ServerPlayer rider : riders) rider.teleportTo(level, target.x, target.y, target.z, Set.of(), rider.getYRot(), rider.getXRot());
            fadeIn(riders);
            end(r);
            return;
        }
        long t0 = System.nanoTime();
        VanRoute.Plan plan = VanRoute.planAt(level, target, level.getRandom().nextFloat() * 360, null);
        boolean straight = plan != null;
        // No straight run in (a yard, between buildings): a winding road in to a spot the car fits, close by.
        if (plan == null) plan = windingIn(level, target);
        UUID id = r.caller;
        Runnable dropped = () -> dropOff(server, id);
        SKM4Core.LOG.info("[SKM4 gerak] drop-off at {} {} {}: {} ({} ms)", (int) target.x, (int) target.y, (int) target.z,
                plan == null ? "no room, stops there" : straight ? "drives in" : "winds in", (System.nanoTime() - t0) / 1_000_000);
        if (plan != null) car.setup(r.caller, plan, GerakCar.Phase.DROPPING, dropped);
        else {
            car.park(target, old.getYRot(), GerakCar.Phase.DROPPING);
            car.whenParked(dropped);
        }
        if (!level.addFreshEntity(car)) {
            for (ServerPlayer rider : riders) rider.teleportTo(level, target.x, target.y, target.z, Set.of(), rider.getYRot(), rider.getXRot());
            fadeIn(riders);
            end(r);
            return;
        }
        r.car = car;
        r.stage = Stage.DROPPING;
        for (ServerPlayer rider : riders) {
            if (!rider.isAlive() || rider.hasDisconnected()) continue;
            rider.teleportTo(level, car.getX(), car.getY(), car.getZ(), Set.of(), car.getYRot(), 0);
            car.claimSeat(seats.getOrDefault(rider.getUUID(), car.freeSeatNear(rider.position())), rider);
            rider.startRiding(car, true);
        }
    }

    /** A drive in along a found road to the nearest spot within a few blocks of target where the car fits, or null. */
    private static VanRoute.Plan windingIn(ServerLevel level, Vec3 target) {
        Vec3 eye = target.add(0, 1.6, 0);
        // Each try is a search: stop trying after a few, so the arrival never holds the server up for long.
        long giveUp = System.nanoTime() + 60_000_000L;
        for (int r = 0; r <= 4; r++) {
            for (int k = 0; k < Math.max(1, r * 8); k++) {
                if (System.nanoTime() > giveUp) return null;
                double a = k * Math.PI * 2 / Math.max(1, r * 8);
                double x = target.x + Math.cos(a) * r, z = target.z + Math.sin(a) * r;
                double y = VanRoute.ground(level, x, target.y, z, 1.5, 2.5);
                if (Double.isNaN(y)) continue;
                VanRoute.Plan plan = dev.skm4.core.parcel.VanPathfinder.approach(level, new Vec3(x, y, z), level.getRandom().nextFloat() * 360, eye);
                if (plan != null) return plan;
            }
        }
        return null;
    }

    private static void dropOff(MinecraftServer server, UUID callerId) {
        Ride r = RIDES.get(callerId);
        if (r == null || r.car == null || r.car.isRemoved()) return;
        List<ServerPlayer> riders = riders(r);
        if (r.fadedOut) fadeIn(riders);
        for (ServerPlayer rider : riders) r.car.served.add(rider.getUUID());
        r.car.letGo = true;
        r.car.openDoors(r.car.occupiedDoors(), 24);
        r.car.ejectPassengers();
        r.car.letGo = false;
        for (ServerPlayer rider : riders) say(rider, ChatFormatting.GREEN, "You've arrived at " + r.dest.label + ". Terima kasih for riding Gerak!");
        // Drives off after a moment; on its way out it goes when nobody sees it (and within 45 s whatever happens).
        r.car.leaveIn(40);
        end(r);
    }

    private static void fadeIn(List<ServerPlayer> riders) {
        for (ServerPlayer p : riders) PacketDistributor.sendToPlayer(p, new Fade(false));
    }

    /** Before the riders moved: the fare goes back, the screen clears and the car waits again where it is. */
    private static void abort(MinecraftServer server, Ride r, String why) {
        refund(server, r, why);
        fadeIn(riders(r));
        r.fadedOut = false;
        r.car.park(r.car.position(), r.car.getYRot(), GerakCar.Phase.WAITING);
        r.stage = Stage.WAITING;
        r.dest = null;
        r.seatedSince = server.getTickCount();
        sendPanel(r, false);
    }

    private static void refund(MinecraftServer server, Ride r, String why) {
        ServerPlayer caller = online(server, r.caller);
        if (r.paid > 0 && caller != null) Coins.give(caller, r.paid);
        if (caller != null) say(caller, ChatFormatting.GOLD, why);
        SKM4Core.LOG.info("[SKM4 gerak] ride of {} broke off: {} (refund {})", nameOf(server, r.caller), why, Coins.rm(r.paid));
        r.paid = 0;
    }

    /** The top dry ground at x, z, or a dry spot close by; null if it's all water. */
    private static Vec3 surface(ServerLevel level, Vec3 at) {
        for (int ring = 0; ring <= 48; ring += 4) {
            for (int dx = -ring; dx <= ring; dx += 4) {
                for (int dz = -ring; dz <= ring; dz += 4) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    double x = at.x + dx, z = at.z + dz;
                    int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
                    double y = VanRoute.ground(level, x, top, z, 1.5, 3);
                    if (!Double.isNaN(y)) return new Vec3(x, y, z);
                }
            }
        }
        return null;
    }

    /** Ground right at the given height (a stop, a map spot with a known height), or the surface. */
    private static Vec3 solidNear(ServerLevel level, Vec3 at) {
        double y = VanRoute.ground(level, at.x, at.y, at.z, 3, 6);
        return Double.isNaN(y) ? surface(level, at) : new Vec3(at.x, y, at.z);
    }

    private static String nameOf(MinecraftServer server, UUID id) {
        ServerPlayer p = online(server, id);
        return p != null ? p.getGameProfile().getName() : "someone";
    }

    // ---- the ride window ---------------------------------------------------------------------------

    private static final Map<UUID, String> STATUS = new HashMap<>();

    private static void status(Ride r, String text) {
        STATUS.put(r.caller, text);
        sendPanel(r, false);
    }

    /** Sends the caller the window's state; open: open it if it isn't. Only while they sit in their waiting car. */
    static void sendPanel(Ride r, boolean open) {
        if (r == null || r.car == null || r.car.getServer() == null) return;
        MinecraftServer server = r.car.getServer();
        ServerPlayer p = online(server, r.caller);
        if (p == null || !seated(r, r.caller) || r.stage != Stage.WAITING) return;
        List<ServerPlayer> riders = riders(r);
        int n = Math.max(1, riders.size());
        JsonObject o = new JsonObject();
        o.addProperty("open", open);
        JsonArray rs = new JsonArray();
        for (ServerPlayer rider : riders) rs.add(rider.getGameProfile().getName());
        o.add("riders", rs);
        o.addProperty("caller", p.getGameProfile().getName());
        o.addProperty("balance", Coins.present() ? Coins.balance(p) : -1);
        o.addProperty("solo", config.soloSen);
        o.addProperty("group", config.groupSen);
        o.addProperty("per100", config.perHundredBlocksSen);
        o.addProperty("stopFare", config.stopSen);
        o.addProperty("fee", config.cancelFeeSen);
        double cx = r.car.getX(), cz = r.car.getZ();
        o.addProperty("carX", cx);
        o.addProperty("carZ", cz);
        JsonArray stops = new JsonArray();
        for (GerakData.Stop s : GerakData.get(server).stops.values()) {
            JsonObject so = new JsonObject();
            so.addProperty("name", s.name());
            so.addProperty("dist", (int) Math.hypot(s.x() - cx, s.z() - cz));
            so.addProperty("x", s.x());
            so.addProperty("z", s.z());
            so.addProperty("fare", config.stopSen);
            stops.add(so);
        }
        o.add("stops", stops);
        JsonArray players = new JsonArray();
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other instanceof FakePlayer || seated(r, other.getUUID()) || other.level().dimension() != Level.OVERWORLD || other.isSpectator()) continue;
            double d = Math.hypot(other.getX() - cx, other.getZ() - cz);
            JsonObject po = new JsonObject();
            po.addProperty("name", other.getGameProfile().getName());
            po.addProperty("dist", (int) d);
            po.addProperty("x", other.getX());
            po.addProperty("z", other.getZ());
            po.addProperty("fare", config.fare(false, n, d));
            players.add(po);
        }
        o.add("players", players);
        if (r.dest != null) {
            Vec3 t = currentTarget(server, r.dest);
            double d = t == null ? 0 : Math.hypot(t.x - cx, t.z - cz);
            JsonObject d0 = new JsonObject();
            d0.addProperty("kind", r.dest.kind.name());
            d0.addProperty("label", r.dest.label);
            d0.addProperty("dist", (int) d);
            d0.addProperty("fare", config.fare(r.dest.kind == Kind.STOP, n, d));
            d0.addProperty("ready", r.dest.kind != Kind.PLAYER || r.dest.accepted);
            o.add("dest", d0);
        }
        o.addProperty("status", STATUS.getOrDefault(r.caller, ""));
        STATUS.remove(r.caller);
        PacketDistributor.sendToPlayer(p, new Panel(o.toString()));
    }

    private static void closePanel(ServerPlayer p) {
        if (!p.hasDisconnected()) PacketDistributor.sendToPlayer(p, new Panel("{\"close\":true}"));
    }

    static void onAction(ServerPlayer p, Action a) {
        switch (a.action()) {
            case "stop" -> setStop(p, a.arg());
            case "player" -> setPlayer(p, a.arg());
            case "map" -> {
                String[] xz = a.arg().trim().split("\\s+");
                try {
                    setMap(p, Double.parseDouble(xz[0]), Double.parseDouble(xz[1]), null);
                } catch (RuntimeException e) {
                    Ride r = editable(p);
                    if (r != null) status(r, "Type two numbers: X and Z.");
                }
            }
            case "clear" -> {
                Ride r = editable(p);
                if (r != null) {
                    r.dest = null;
                    sendPanel(r, false);
                }
            }
            case "kick" -> kick(p, a.arg());
            case "go" -> go(p);
            case "cancel" -> cancelCall(p);
            default -> {}
        }
    }

    // ---- commands --------------------------------------------------------------------------------

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        CommandDispatcher<CommandSourceStack> d = e.getDispatcher();
        d.register(Commands.literal("gerak")
                .executes(c -> {
                    call(c.getSource().getPlayerOrException());
                    return 1;
                })
                .then(Commands.literal("cancel").executes(c -> {
                    cancelCall(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("go").executes(c -> {
                    go(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("accept").executes(c -> {
                    answer(c.getSource().getPlayerOrException(), true);
                    return 1;
                }))
                .then(Commands.literal("deny").executes(c -> {
                    answer(c.getSource().getPlayerOrException(), false);
                    return 1;
                }))
                .then(Commands.literal("stop").requires(src -> src.hasPermission(2))
                        .then(Commands.literal("add").then(Commands.argument("name", StringArgumentType.greedyString()).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            if (p.level().dimension() != Level.OVERWORLD) {
                                c.getSource().sendFailure(Component.literal("Stops must be in the overworld."));
                                return 0;
                            }
                            String name = StringArgumentType.getString(c, "name").trim();
                            GerakData data = GerakData.get(p.server);
                            data.stops.put(name.toLowerCase(Locale.ROOT), new GerakData.Stop(name, p.getX(), p.getY(), p.getZ(), p.getYRot()));
                            data.setDirty();
                            c.getSource().sendSuccess(() -> Component.literal("Gerak stop \"" + name + "\" set here."), true);
                            return 1;
                        })))
                        .then(Commands.literal("remove").then(Commands.argument("name", StringArgumentType.greedyString()).executes(c -> {
                            String name = StringArgumentType.getString(c, "name").trim();
                            GerakData data = GerakData.get(c.getSource().getServer());
                            if (data.stops.remove(name.toLowerCase(Locale.ROOT)) == null) {
                                c.getSource().sendFailure(Component.literal("No stop called " + name + "."));
                                return 0;
                            }
                            data.setDirty();
                            c.getSource().sendSuccess(() -> Component.literal("Gerak stop \"" + name + "\" removed."), true);
                            return 1;
                        })))
                        .then(Commands.literal("list").executes(c -> {
                            GerakData data = GerakData.get(c.getSource().getServer());
                            if (data.stops.isEmpty()) c.getSource().sendSuccess(() -> Component.literal("No Gerak stops yet. /gerak stop add <name>"), false);
                            for (GerakData.Stop s : data.stops.values()) {
                                String line = s.name() + ": " + (int) s.x() + " " + (int) s.y() + " " + (int) s.z();
                                c.getSource().sendSuccess(() -> Component.literal(line), false);
                            }
                            return data.stops.size();
                        })))
                .then(Commands.literal("reload").requires(src -> src.hasPermission(2)).executes(c -> {
                    config = GerakConfig.load();
                    c.getSource().sendSuccess(() -> Component.literal("Gerak settings read again (enabled=" + config.enabled + ")."), true);
                    return 1;
                })));
    }

    // ---- packets ---------------------------------------------------------------------------------

    /** Client -> server: a ride window button. */
    public record Action(String action, String arg) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(SKM4Core.id("gerak_action"));
        public static final StreamCodec<ByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(16), Action::action,
                ByteBufCodecs.stringUtf8(64), Action::arg,
                Action::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> client: the ride window's state as JSON ({"close":true} closes it). */
    public record Panel(String json) implements CustomPacketPayload {
        public static final Type<Panel> TYPE = new Type<>(SKM4Core.id("gerak_panel"));
        public static final StreamCodec<ByteBuf, Panel> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32767), Panel::json, Panel::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Server -> client: fade the screen to black (true) or back (false). */
    public record Fade(boolean out) implements CustomPacketPayload {
        public static final Type<Fade> TYPE = new Type<>(SKM4Core.id("gerak_fade"));
        public static final StreamCodec<ByteBuf, Fade> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Fade::out, Fade::new);
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    /** Set by the client; does nothing on a dedicated server. */
    public static final class Sink {
        private Sink() {}
        public static java.util.function.Consumer<Panel> panel = x -> {};
        public static java.util.function.Consumer<Fade> fade = x -> {};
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
            r.playToClient(Panel.TYPE, Panel.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> Sink.panel.accept(payload)));
            r.playToClient(Fade.TYPE, Fade.CODEC, (payload, ctx) -> ctx.enqueueWork(() -> Sink.fade.accept(payload)));
        }
    }
}
