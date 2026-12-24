package dev.skm4.core.jail;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.guard.GuardConfig;
import dev.skm4.core.guard.GuardEntity;
import dev.skm4.core.net.SkmNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Fights near the gate guard, the arrest, and the time in the cell. Whoever hit first is at fault, wherever the fight
 * began; the guard himself decides when to warn and when to arrest ({@link GuardEntity#sawFight}).
 *
 * <p>A prisoner is held by distance only: every tick they are outside the cell they go back in. That covers pearls,
 * portals, waystones, /home, dying and logging out without knowing any of them. On top of that nobody can hurt or kill
 * them (not even /kill), teleports of theirs are refused, they can't pick anything up, and their things wait in the
 * guard's locker ({@link Locker}) until they are free.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class JailManager {
    /** What everybody sees of an arrested player. Sent to clients by number. */
    public enum Phase { NONE, HANDS_UP, CUFFED, LED, FADE }

    /** A fight is over after this long without a hit. */
    private static final int FIGHT_TICKS = 300;
    /** Whatever goes wrong on the way, after this long the player is in the cell. */
    private static final int LONGEST_ARREST = 400;
    private static final int FADE_TICKS = 24;

    private static final class Arrest {
        GuardEntity guard;
        UUID victim;
        String victimName;
        JailData.Spot back;
        Phase phase = Phase.NONE;
        int ticks, total;
        Vec3 hold;
    }

    private static final class Fight {
        UUID starter;
        long last;
    }

    private record Pair(UUID a, UUID b) {
        static Pair of(Entity x, Entity y) {
            return x.getUUID().compareTo(y.getUUID()) < 0 ? new Pair(x.getUUID(), y.getUUID()) : new Pair(y.getUUID(), x.getUUID());
        }
    }

    private static final Map<UUID, Arrest> ARRESTS = new HashMap<>();
    private static final Map<Pair, Fight> FIGHTS = new HashMap<>();
    /** When each player last hit a mob: a sword's sweep at a zombie also hits the player next to it. */
    private static final Map<UUID, Long> HIT_MOB = new HashMap<>();
    /** Players who started a fight, until it is over. Whoever hits them back, or helps their victim, is not at fault. */
    private static final Map<UUID, Long> AGGRESSORS = new HashMap<>();
    private static final int MOB_SWING_TICKS = 40;

    private JailManager() {}

    // ---- fights ------------------------------------------------------------------------------------

    /** Arrested or in the cell: can't hurt, can't be hurt or killed, can't use anything. */
    public static boolean isHeld(Entity entity) {
        return entity instanceof ServerPlayer p && (ARRESTS.containsKey(p.getUUID()) || JailData.get(p.server).prisoners.containsKey(p.getUUID()));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void protect(LivingIncomingDamageEvent event) {
        if (isHeld(event.getEntity()) || isHeld(event.getSource().getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hit(LivingIncomingDamageEvent event) {
        if (event.getAmount() <= 0 || !(event.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        if (event.getEntity() instanceof ServerPlayer victim) fought(attacker, victim, false);
        else if (event.getEntity() instanceof net.minecraft.world.entity.Mob) HIT_MOB.put(attacker.getUUID(), (long) attacker.server.getTickCount());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void killed(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer victim && event.getSource().getEntity() instanceof ServerPlayer attacker) fought(attacker, victim, true);
    }

    private static void fought(ServerPlayer attacker, ServerPlayer victim, boolean killed) {
        if (attacker == victim) return;
        long now = attacker.server.getTickCount();
        if (!killed && now - HIT_MOB.getOrDefault(attacker.getUUID(), -1000L) < MOB_SWING_TICKS) return;
        // Hitting someone who is attacking others is defending, not starting a fight.
        if (AGGRESSORS.getOrDefault(victim.getUUID(), -1L) > now && !AGGRESSORS.containsKey(attacker.getUUID())) return;
        Pair pair = Pair.of(attacker, victim);
        Fight fight = FIGHTS.get(pair);
        if (fight == null || now - fight.last > FIGHT_TICKS) {
            fight = new Fight();
            fight.starter = attacker.getUUID();
            FIGHTS.put(pair, fight);
        }
        fight.last = now;
        boolean atFault = fight.starter.equals(attacker.getUUID());
        if (atFault) AGGRESSORS.put(attacker.getUUID(), now + FIGHT_TICKS);
        if (killed) FIGHTS.remove(pair);
        if (!atFault) return;
        double range = GuardConfig.get().fightRange;
        attacker.serverLevel().getEntitiesOfClass(GuardEntity.class, attacker.getBoundingBox().minmax(victim.getBoundingBox()).inflate(range),
                        g -> Math.min(g.distanceTo(attacker), g.distanceTo(victim)) <= range && (g.hasLineOfSight(attacker) || g.hasLineOfSight(victim)))
                .stream().min(Comparator.comparingDouble(g -> g.distanceToSqr(attacker)))
                .ifPresent(g -> g.sawFight(attacker, victim, killed));
    }

    // ---- arrest ------------------------------------------------------------------------------------

    /** False if there is no cell to take them to, or they are already held. */
    public static boolean begin(ServerPlayer player, ServerPlayer victim, GuardEntity guard) {
        if (JailData.get(player.server).cell == null || isHeld(player)) return false;
        Arrest arrest = new Arrest();
        arrest.guard = guard;
        arrest.victim = victim.getUUID();
        arrest.victimName = victim.getGameProfile().getName();
        arrest.back = guard.post();
        ARRESTS.put(player.getUUID(), arrest);
        player.stopRiding();
        player.stopUsingItem();
        player.stopFallFlying();
        player.closeContainer();
        setPhase(player, Phase.HANDS_UP);
        return true;
    }

    /** Null when they are no longer being arrested, for example because they logged out. */
    public static Phase phase(UUID player) {
        Arrest arrest = ARRESTS.get(player);
        return arrest == null ? null : arrest.phase;
    }

    public static void setPhase(ServerPlayer player, Phase phase) {
        Arrest arrest = ARRESTS.get(player.getUUID());
        if (arrest == null || arrest.phase == phase) return;
        arrest.phase = phase;
        arrest.ticks = 0;
        arrest.hold = player.position();
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, packet(player, arrest));
    }

    private static SkmNetwork.ArrestState packet(ServerPlayer player, Arrest arrest) {
        return new SkmNetwork.ArrestState(player.getUUID(), arrest == null ? 0 : arrest.phase.ordinal(), arrest == null ? -1 : arrest.guard.getId());
    }

    private static void tickArrest(ServerPlayer player, Arrest arrest) {
        arrest.ticks++;
        if (arrest.phase != Phase.FADE) {
            boolean lost = arrest.guard.isRemoved() || arrest.guard.level() != player.level()
                    || arrest.phase == Phase.LED && arrest.guard.distanceTo(player) > 10;
            if (lost || ++arrest.total > LONGEST_ARREST) setPhase(player, Phase.FADE);
        } else if (arrest.ticks > FADE_TICKS) {
            jail(player, arrest);
            return;
        }
        // Their own game already keeps them in place; this is for lag, knockback, teleport commands and cheats.
        // Falling is allowed: someone arrested in the air comes down.
        Vec3 off = player.position().subtract(arrest.hold);
        if (arrest.phase != Phase.LED && player.isAlive()) {
            if (off.horizontalDistance() > 1.5 || off.y > 1.5 || off.y < -8) {
                player.connection.teleport(arrest.hold.x, arrest.hold.y, arrest.hold.z, player.getYRot(), player.getXRot());
            } else if (player.onGround()) {
                arrest.hold = new Vec3(arrest.hold.x, player.getY(), arrest.hold.z);
            }
        }
    }

    // ---- the cell ----------------------------------------------------------------------------------

    private static void jail(ServerPlayer player, Arrest arrest) {
        ARRESTS.remove(player.getUUID());
        GuardConfig cfg = GuardConfig.get();
        JailData data = JailData.get(player.server);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, packet(player, null));
        if (data.cell == null) return; // an admin removed it meanwhile
        JailData.Arrests before = data.arrests.get(player.getUUID());
        long now = System.currentTimeMillis();
        int earlier = before == null || now - before.last() > cfg.forgetArrestsAfterDays * 86_400_000 ? 0 : before.count();
        data.arrests.put(player.getUUID(), new JailData.Arrests(earlier + 1, now));
        double minutes = Math.min(cfg.jailMaxMinutes, cfg.jailMinutes * (earlier + 1));
        lockUp(player, minutes, Math.min(cfg.bailMaxCoins, cfg.bailCoins << Math.min(earlier, 20)), arrest.back, arrest.victim, arrest.victimName);
        SKM4Core.LOG.info("[SKM4] {} jailed for {} minutes: attacked {} near the guard (arrest {}).", player.getGameProfile().getName(), minutes, arrest.victimName, earlier + 1);
    }

    /** Puts a player in the cell. victim is null when an admin does it. */
    static void lockUp(ServerPlayer player, double minutes, long bail, JailData.Spot back, UUID victim, String victimName) {
        JailData data = JailData.get(player.server);
        JailData.Prisoner p = new JailData.Prisoner();
        p.name = player.getGameProfile().getName();
        p.ticks = (int) Math.max(20, minutes * 1200);
        p.bail = bail;
        p.back = back;
        p.victim = victim;
        p.victimName = victimName;
        data.prisoners.put(player.getUUID(), p);
        data.released.remove(player.getUUID());
        confiscate(player, data);
        data.setDirty();
        if (player.isAlive() && !player.hasDisconnected()) data.cell.send(player);
    }

    /** Takes their things, once; prisoners from before the locker existed lose theirs on the next tick. */
    private static void confiscate(ServerPlayer player, JailData data) {
        if (data.held.containsKey(player.getUUID()) || player.hasDisconnected() && !player.isAlive()) return;
        data.held.put(player.getUUID(), Locker.take(player));
        data.setDirty();
        player.sendSystemMessage(Component.translatable("message.skm4core.jail.locker").withStyle(ChatFormatting.GRAY));
    }

    /** Their things back, once they are out of the cell and online. */
    private static void giveBack(ServerPlayer player, JailData data) {
        if (data.prisoners.containsKey(player.getUUID())) return;
        CompoundTag tag = data.held.remove(player.getUUID());
        if (tag == null) return;
        data.setDirty();
        Locker.giveBack(player, tag);
        player.sendSystemMessage(Component.translatable("message.skm4core.jail.returned").withStyle(ChatFormatting.GREEN));
    }

    private static void tickPrisoner(ServerPlayer player, JailData data, JailData.Prisoner p) {
        if (!player.isAlive() || player.isChangingDimension()) return;
        if (!data.held.containsKey(player.getUUID())) confiscate(player, data);
        if (player.tickCount % 20 == 0) {
            // Nothing that could end or spoil the time: hunger, fire, drowning, or an admin's /gamemode survival.
            Locker.adventure(player, data.held.get(player.getUUID()));
            player.getFoodData().setFoodLevel(20);
            player.clearFire();
            player.setAirSupply(player.getMaxAirSupply());
        }
        double r = GuardConfig.get().cellBlocks;
        Vec3 off = player.position().subtract(data.cell.pos());
        if (player.level().dimension() != data.cell.level() || Math.abs(off.x) > r || Math.abs(off.y) > r || Math.abs(off.z) > r) data.cell.send(player);
        if (p.windowIn > 0 && --p.windowIn == 0) openWindow(player, p);
        if (--p.ticks <= 0) {
            release(player.server, player.getUUID());
            player.sendSystemMessage(Component.translatable("message.skm4core.jail.done"));
            return;
        }
        if (p.ticks % 20 == 0) {
            data.setDirty();
            player.displayClientMessage(Component.translatable("message.skm4core.jail.left", clock(p.ticks)).withStyle(ChatFormatting.GOLD), true);
        }
    }

    static String clock(int ticks) {
        int s = (ticks + 19) / 20;
        return String.format("%d:%02d", s / 60, s % 60);
    }

    /** Back to the gate. Works for players who are offline too. */
    static boolean release(MinecraftServer server, UUID id) {
        JailData data = JailData.get(server);
        JailData.Prisoner p = data.prisoners.remove(id);
        if (p == null) return false;
        data.setDirty();
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null && player.isAlive()) {
            p.back.send(player);
            giveBack(player, data);
        } else data.released.put(id, p.back);
        return true;
    }

    // ---- bail --------------------------------------------------------------------------------------

    static boolean openWindow(ServerPlayer player) {
        JailData.Prisoner p = JailData.get(player.server).prisoners.get(player.getUUID());
        if (p != null) openWindow(player, p);
        return p != null;
    }

    private static void openWindow(ServerPlayer player, JailData.Prisoner p) {
        boolean bail = Coins.present() && p.bail > 0;
        PacketDistributor.sendToPlayer(player, new SkmNetwork.OpenBail(p.ticks, p.victimName, bail, bail && Coins.has(player, p.bail),
                bail ? Coins.text(p.bail) : Component.empty()));
    }

    static boolean payBail(ServerPlayer player) {
        JailData data = JailData.get(player.server);
        JailData.Prisoner p = data.prisoners.get(player.getUUID());
        if (p == null || p.bail <= 0) return false;
        if (!Coins.take(player, p.bail)) {
            player.sendSystemMessage(Component.translatable("message.skm4core.jail.poor", Coins.text(p.bail)).withStyle(ChatFormatting.RED));
            return false;
        }
        release(player.server, player.getUUID());
        player.sendSystemMessage(Component.translatable("entity.skm4core.guard").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(": " + GuardConfig.get().bribedLine.replace("{player}", p.name)).withStyle(ChatFormatting.WHITE)));
        long share = Math.round(p.bail * GuardConfig.get().victimShare);
        if (p.victim != null && share > 0) {
            data.owed.merge(p.victim, share, Long::sum);
            if (player.server.getPlayerList().getPlayer(p.victim) instanceof ServerPlayer victim) payOwed(victim);
        }
        SKM4Core.LOG.info("[SKM4] {} paid bail: {}.", p.name, p.bail);
        return true;
    }

    private static void payOwed(ServerPlayer player) {
        JailData data = JailData.get(player.server);
        if (!Coins.present() || !data.owed.containsKey(player.getUUID())) return;
        long amount = data.owed.remove(player.getUUID()), rest = Coins.give(player, amount);
        if (rest > 0) data.owed.put(player.getUUID(), rest);
        data.setDirty();
        if (rest < amount) player.sendSystemMessage(Component.translatable("message.skm4core.jail.share", Coins.text(amount - rest)).withStyle(ChatFormatting.GREEN));
    }

    // ---- keeping track -----------------------------------------------------------------------------

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!ARRESTS.isEmpty()) for (Map.Entry<UUID, Arrest> e : new ArrayList<>(ARRESTS.entrySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
            if (player == null) ARRESTS.remove(e.getKey());
            else tickArrest(player, e.getValue());
        }
        JailData data = JailData.get(server);
        if (!data.prisoners.isEmpty() && data.cell != null) {
            for (Map.Entry<UUID, JailData.Prisoner> e : new ArrayList<>(data.prisoners.entrySet())) {
                ServerPlayer player = server.getPlayerList().getPlayer(e.getKey());
                if (player != null) tickPrisoner(player, data, e.getValue());
            }
        }
        if (server.getTickCount() % 1200 == 0) {
            long now = server.getTickCount();
            FIGHTS.values().removeIf(f -> now - f.last > FIGHT_TICKS);
            HIT_MOB.values().removeIf(t -> now - t > MOB_SWING_TICKS);
            AGGRESSORS.values().removeIf(t -> t < now);
        }
    }

    /** Logging out during the arrest doesn't help: they join in the cell. */
    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && ARRESTS.get(player.getUUID()) instanceof Arrest arrest) jail(player, arrest);
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        JailData data = JailData.get(player.server);
        backToGate(player, data);
        JailData.Prisoner p = data.prisoners.get(player.getUUID());
        if (p != null) p.windowIn = 60;
        payOwed(player);
    }

    @SubscribeEvent
    public static void respawned(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) backToGate(player, JailData.get(player.server));
    }

    private static void backToGate(ServerPlayer player, JailData data) {
        JailData.Spot back = data.released.remove(player.getUUID());
        if (back != null) {
            data.setDirty();
            back.send(player);
        }
        giveBack(player, data);
    }

    /** Players who come closer see an arrest that is going on, or that it is over if they saw it start. */
    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer seen && event.getEntity() instanceof ServerPlayer viewer) {
            PacketDistributor.sendToPlayer(viewer, packet(seen, ARRESTS.get(seen.getUUID())));
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        ARRESTS.clear();
        FIGHTS.clear();
        HIT_MOB.clear();
        AGGRESSORS.clear();
    }

    // ---- hands off ---------------------------------------------------------------------------------

    private static void stop(Player player, ICancellableEvent event) {
        if (isHeld(player)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attack(AttackEntityEvent event) { stop(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void useItem(PlayerInteractEvent.RightClickItem event) { stop(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void useBlock(PlayerInteractEvent.RightClickBlock event) { stop(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hitBlock(PlayerInteractEvent.LeftClickBlock event) { stop(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void useEntity(PlayerInteractEvent.EntityInteract event) { stop(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void useEntityAt(PlayerInteractEvent.EntityInteractSpecific event) { stop(event.getEntity(), event); }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void breakBlock(BlockEvent.BreakEvent event) { stop(event.getPlayer(), event); }

    /** Pearls, chorus fruit, /tp. Waystones, /home and the like don't fire this; the cell's distance check catches those. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void teleport(EntityTeleportEvent event) {
        if (!JailData.sending && isHeld(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void portal(EntityTravelToDimensionEvent event) {
        if (!JailData.sending && isHeld(event.getEntity())) event.setCanceled(true);
    }

    /** Nothing thrown in through the bars. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pickUp(ItemEntityPickupEvent.Pre event) {
        if (isHeld(event.getPlayer())) event.setCanPickup(TriState.FALSE);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void mount(EntityMountEvent event) {
        if (event.isMounting() && isHeld(event.getEntityMounting())) event.setCanceled(true);
    }
}
