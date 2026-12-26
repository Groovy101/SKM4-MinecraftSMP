package dev.skm4.portal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ExplosionKnockbackEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The server's half: knows who comes out of a portal for the first time, puts them on a safe spot in front of it and looks after them while their game shows the scene.
 * Only real portals count (see EntityMixin). Commands, teleporters, rides and respawning never come by here.
 */
public final class Arrivals {
    private static final String KEY = "skm4portal";
    /** In ticks. LOADING: how long a slow game may take until its scene starts. PLAYING: longer than any scene. AFTER: a moment to look around when it is over. */
    private static final int LOADING = 500, PLAYING = 140, AFTER = 30, LOADING_BRIEF = 160, PLAYING_BRIEF = 60, AFTER_BRIEF = 8;
    private static final double NEAR = 64;

    /** test: started by a command, and not remembered. until: how long nothing can hurt them. */
    private static final class Scene {
        final ServerLevel level; final Vec3 at; final boolean test, brief;
        int until; boolean started, over;
        Scene(ServerLevel level, Vec3 at, boolean test, boolean brief, int until) { this.level = level; this.at = at; this.test = test; this.brief = brief; this.until = until; }
    }

    /** Somebody whose arrival is not finished yet. The Deep Blue moves its travellers twice. */
    private record Waiting(ServerPlayer who, ResourceKey<Level> to, int since, int due) {}

    private static final Map<UUID, Scene> SCENES = new HashMap<>();
    private static final List<Waiting> WAITING = new ArrayList<>();

    private Arrivals() {}

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ServerTickEvent.Post e) -> tick(e.getServer().getTickCount()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) moved(p, e.getFrom(), e.getTo()); });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) forget(p); });
        bus.addListener((LivingDeathEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) forget(p); });
        bus.addListener((LivingIncomingDamageEvent e) -> { if (e.getEntity() instanceof ServerPlayer p && shielded(p) && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) e.setCanceled(true); });
        bus.addListener((LivingChangeTargetEvent e) -> { if (e.getNewAboutToBeSetTarget() instanceof ServerPlayer p && shielded(p)) e.setCanceled(true); });
        bus.addListener((ExplosionKnockbackEvent e) -> { if (e.getAffectedEntity() instanceof ServerPlayer p && shielded(p)) e.setKnockbackVelocity(Vec3.ZERO); });
        // Whoever fights is not watching.
        bus.addListener((AttackEntityEvent e) -> { Scene s = SCENES.get(e.getEntity().getUUID()); if (s != null && e.getEntity() instanceof ServerPlayer) s.until = 0; });
        bus.addListener((ServerStoppedEvent e) -> { SCENES.clear(); WAITING.clear(); });
    }

    // ---- what is remembered ----

    private static CompoundTag memory(Player p) {
        CompoundTag all = p.getPersistentData();
        // This part of a player's data survives death and the way back from the End.
        CompoundTag kept = all.getCompound(Player.PERSISTED_NBT_TAG);
        if (!all.contains(Player.PERSISTED_NBT_TAG)) all.put(Player.PERSISTED_NBT_TAG, kept);
        return kept;
    }

    static List<String> seen(ServerPlayer p) { return memory(p).getList(KEY, Tag.TAG_STRING).stream().map(Tag::getAsString).toList(); }

    /** dimension null: everything. */
    static void reset(ServerPlayer p, ResourceLocation dimension) {
        if (dimension == null) memory(p).remove(KEY);
        else memory(p).getList(KEY, Tag.TAG_STRING).removeIf(t -> t.getAsString().equals(dimension.toString()));
    }

    private static void remember(ServerPlayer p, ResourceLocation dimension) {
        if (seen(p).contains(dimension.toString())) return;
        ListTag l = memory(p).getList(KEY, Tag.TAG_STRING);
        l.add(StringTag.valueOf(dimension.toString()));
        memory(p).put(KEY, l);
    }

    // ---- arriving ----

    private static boolean wanted(ServerPlayer p, ResourceKey<Level> to) {
        return PortalConfig.enabled() && !PortalConfig.leftOut(to.location()) && PortalNet.reaches(p) && Site.fits(p) && (!brief(p, to) || PortalConfig.again() && (to != Level.OVERWORLD || PortalConfig.home()));
    }

    /** Not the first time there. Everybody knows the overworld. */
    private static boolean brief(ServerPlayer p, ResourceKey<Level> to) { return to == Level.OVERWORLD || seen(p).contains(to.location().toString()); }

    /** Right after a portal block has sent somebody to another dimension. */
    public static void throughPortal(ServerPlayer p) {
        ResourceKey<Level> to = p.level().dimension();
        if (!wanted(p, to)) return;
        List<Vec3> taken = taken(p);
        Theme look = to == Level.END ? Theme.END : Theme.OTHER;
        var portal = Site.near(p.serverLevel(), p.position(), look);
        // The way home from the End leads to a bed or to the place where everybody starts, and there is nothing to come out of.
        if (portal == null && to == Level.OVERWORLD) return;
        Theme theme = Theme.of(to, portal == null ? null : p.serverLevel().getBlockState(portal).getBlock());
        Site site = theme.falls() ? Site.above(p.serverLevel(), p.position(), p.getYRot()) : Site.find(p.serverLevel(), p.position(), theme, taken);
        if (site == null) { SKM4Portal.LOG.info("[SKM4 Portal] No room for a scene for {} in {}", p.getGameProfile().getName(), to.location()); return; }
        begin(p, theme, site, false, brief(p, to));
    }

    /** The portal of the Deep Blue is a copper door, and functions of its data pack move the traveller. They mark them for a quarter of a second, commands do not. */
    private static void moved(ServerPlayer p, ResourceKey<Level> from, ResourceKey<Level> to) {
        SCENES.remove(p.getUUID());
        WAITING.removeIf(w -> w.who.getUUID().equals(p.getUUID()));
        int now = p.server.getTickCount();
        if ((to == Theme.DEEP_BLUE || from == Theme.DEEP_BLUE && to == Level.OVERWORLD) && wanted(p, to)) WAITING.add(new Waiting(p, to, now, now + 1));
    }

    private static void tick(int now) {
        SCENES.values().removeIf(s -> s.over && now > s.until || now > s.until + PLAYING);
        if (WAITING.isEmpty()) return;
        List<Waiting> next = new ArrayList<>();
        for (Iterator<Waiting> it = WAITING.iterator(); it.hasNext(); ) {
            Waiting w = it.next();
            if (now < w.due) continue;
            it.remove();
            ServerPlayer p = w.who;
            if (p.hasDisconnected() || p.level().dimension() != w.to) continue;
            boolean marked = p.getTags().contains("on_maker");
            if (now - w.since <= 2 && !marked) continue;
            if (now - w.since <= 2) PacketDistributor.sendToPlayer(p, new PortalNet.Hold(Theme.DEEP));
            // The door on the other side is built up to two seconds after the first journey.
            if (marked || Site.door(p.serverLevel(), p.position()) == null && now - w.since < 50) { next.add(new Waiting(p, w.to, w.since, now + 1)); continue; }
            Site site = Site.find(p.serverLevel(), p.position(), Theme.DEEP, taken(p));
            if (site == null || !wanted(p, w.to)) { SKM4Portal.LOG.info("[SKM4 Portal] No room for a scene for {} in {}", p.getGameProfile().getName(), w.to.location()); PacketDistributor.sendToPlayer(p, new PortalNet.Cue(p.getId(), false)); continue; }
            // The two seconds of blindness are the data pack's own way to hide the journey. The scene does that now.
            var blind = p.getEffect(MobEffects.BLINDNESS);
            if (blind != null && blind.getDuration() <= 40) p.removeEffect(MobEffects.BLINDNESS);
            begin(p, Theme.DEEP, site, false, brief(p, w.to));
        }
        WAITING.addAll(next);
    }

    private static List<Vec3> taken(ServerPlayer p) {
        List<Vec3> l = new ArrayList<>();
        SCENES.forEach((id, s) -> { if (!s.over && s.level == p.level() && !id.equals(p.getUUID())) l.add(s.at); });
        return l;
    }

    static void begin(ServerPlayer p, Theme theme, Site site, boolean test, boolean brief) {
        Vec3 at = site.land();
        p.connection.teleport(at.x, at.y, at.z, site.yaw(), 0);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        SCENES.put(p.getUUID(), new Scene(p.serverLevel(), at, test, brief, p.server.getTickCount() + (brief ? LOADING_BRIEF : LOADING)));
        var begin = new PortalNet.Begin(p.getId(), theme, brief, site);
        for (ServerPlayer o : p.serverLevel().players()) if (o == p || o.distanceToSqr(at) < NEAR * NEAR && PortalNet.reaches(o)) PacketDistributor.sendToPlayer(o, begin);
        SKM4Portal.LOG.debug("[SKM4 Portal] {} for {} at {} {}", theme, p.getGameProfile().getName(), at, BuiltInRegistries.BLOCK.getKey(site.block().getBlock()));
    }

    static void state(ServerPlayer p, int state) {
        Scene s = SCENES.get(p.getUUID());
        if (s == null || s.over || s.level != p.level()) return;
        int now = p.server.getTickCount();
        if (state == PortalNet.State.STARTED) {
            if (s.started) return;
            s.started = true;
            s.until = Math.min(s.until, now + (s.brief ? PLAYING_BRIEF : PLAYING));
            // From here on it counts, also if they skip it or lose the connection.
            if (!s.test && !s.brief) remember(p, s.level.dimension().location());
            tell(p, s, true);
        } else {
            s.over = true;
            s.until = s.started ? Math.min(s.until, now + (s.brief ? AFTER_BRIEF : AFTER)) : 0;
            tell(p, s, false);
        }
    }

    private static void tell(ServerPlayer p, Scene s, boolean go) {
        for (ServerPlayer o : s.level.players()) if (o != p && o.distanceToSqr(s.at) < NEAR * NEAR && PortalNet.reaches(o)) PacketDistributor.sendToPlayer(o, new PortalNet.Cue(p.getId(), go));
    }

    private static void forget(ServerPlayer p) {
        Scene s = SCENES.remove(p.getUUID());
        if (s != null && !s.over) tell(p, s, false);
        WAITING.removeIf(w -> w.who == p);
    }

    /** Whoever walks away is not watching. */
    private static boolean shielded(ServerPlayer p) {
        Scene s = SCENES.get(p.getUUID());
        return s != null && s.level == p.level() && p.server.getTickCount() <= s.until && p.position().distanceToSqr(s.at) < 9;
    }

    /** For other mods that want to wait until the scene is over. */
    public static boolean busy(ServerPlayer p) { return shielded(p); }
}
