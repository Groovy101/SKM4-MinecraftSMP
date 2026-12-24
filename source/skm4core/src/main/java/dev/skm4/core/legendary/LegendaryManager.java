package dev.skm4.core.legendary;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.SkmRegistry;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@EventBusSubscriber(modid = SKM4Core.MODID)
public final class LegendaryManager {
    private LegendaryManager() {}

    private static MinecraftServer server;
    private static EventConfig config = new EventConfig();

    // ---- lifecycle --------------------------------------------------------------------------

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        server = event.getServer();
        reload();
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        server = null;
    }

    public static void reload() {
        config = EventConfig.load();
        SKM4Core.LOG.info("[SKM4] Loaded {} legendary event definition(s).", config.events.size());
    }

    public static EventConfig config() { return config; }

    public static LegendaryData data(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(LegendaryData.factory(), LegendaryData.NAME);
    }

    // ---- items --------------------------------------------------------------------------------

    public static void stamp(MinecraftServer s, ItemStack stack, String owner, String origin) {
        LegendaryData d = data(s);
        stack.set(SkmRegistry.LEGEND_INFO.get(), new LegendInfo(d.nextSerial++, owner, origin, System.currentTimeMillis()));
        d.setDirty();
    }

    /** Creates the reward stack. "random" picks one of the five legendaries. */
    public static ItemStack makeReward(String reward) {
        if (reward == null || reward.equalsIgnoreCase("random")) {
            Legend[] all = Legend.values();
            return new ItemStack(SkmRegistry.weapon(all[(int) (Math.random() * all.length)]));
        }
        ResourceLocation rl = ResourceLocation.tryParse(reward);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.get(rl));
    }

    /** Gives a prize (stamped if legendary); if the inventory is full it waits for /legendary claim. */
    public static ItemStack grant(ServerPlayer player, ItemStack stack, String origin) {
        if (stack.getItem() instanceof LegendaryWeapon) stamp(player.server, stack, player.getGameProfile().getName(), origin);
        ItemStack copy = stack.copy();
        if (!player.getInventory().add(stack)) {
            LegendaryData d = data(player.server);
            d.pending.computeIfAbsent(player.getUUID(), k -> new ArrayList<>()).add(stack);
            d.setDirty();
            player.sendSystemMessage(Component.translatable("msg.skm4core.claim_pending").withStyle(ChatFormatting.GOLD));
        }
        return copy;
    }

    public static int claim(ServerPlayer player) {
        LegendaryData d = data(player.server);
        List<ItemStack> list = d.pending.get(player.getUUID());
        if (list == null || list.isEmpty()) return 0;
        int given = 0;
        var it = list.iterator();
        while (it.hasNext()) {
            ItemStack s = it.next();
            if (player.getInventory().getFreeSlot() < 0) break;
            player.getInventory().add(s);
            it.remove();
            given++;
        }
        if (list.isEmpty()) d.pending.remove(player.getUUID());
        d.setDirty();
        return given;
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        // Keep legendary ability cooldowns across death.
        var oldData = event.getOriginal().getPersistentData();
        for (String k : oldData.getAllKeys()) {
            if (k.startsWith("skm4core_cd_")) event.getEntity().getPersistentData().putLong(k, oldData.getLong(k));
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            List<ItemStack> list = data(sp.server).pending.get(sp.getUUID());
            if (list != null && !list.isEmpty()) {
                sp.sendSystemMessage(Component.translatable("msg.skm4core.claim_pending").withStyle(ChatFormatting.GOLD));
            }
            for (Map.Entry<String, LegendaryData.Active> e : data(sp.server).active.entrySet()) {
                EventConfig.EventDef def = find(e.getKey());
                if (def != null) sp.sendSystemMessage(eventLine(def, e.getValue(), "msg.skm4core.event_running"));
            }
        }
    }

    // ---- events -------------------------------------------------------------------------------

    public static EventConfig.EventDef find(String id) {
        for (EventConfig.EventDef d : config.events) if (d.id != null && d.id.equalsIgnoreCase(id)) return d;
        return null;
    }

    public static boolean start(MinecraftServer s, EventConfig.EventDef def, double hours) {
        LegendaryData d = data(s);
        if (d.active.containsKey(def.id)) return false; // already running: keep its drop counts
        LegendaryData.Active a = new LegendaryData.Active();
        a.start = System.currentTimeMillis();
        a.end = a.start + (long) (hours * 3600_000L);
        d.active.put(def.id, a);
        d.setDirty();
        broadcast(s, Component.empty()
                .append(Component.literal("⚔ ").withStyle(ChatFormatting.GOLD))
                .append(Component.translatable("msg.skm4core.event_start", def.name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(Component.literal("\n" + def.description).withStyle(ChatFormatting.YELLOW))
                .append(Component.literal("\n").append(Component.translatable("msg.skm4core.event_ends", formatDuration(a.end - a.start))).withStyle(ChatFormatting.GRAY)));
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            p.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.MASTER, 1.0F, 0.8F);
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 0.6F, 1.2F);
        }
        return true;
    }

    public static boolean stop(MinecraftServer s, String id, boolean expired) {
        LegendaryData d = data(s);
        LegendaryData.Active a = d.active.remove(id);
        if (a == null) return false;
        d.setDirty();
        EventConfig.EventDef def = find(id);
        String name = def != null ? def.name : id;
        broadcast(s, Component.literal("⚔ ").withStyle(ChatFormatting.GRAY)
                .append(Component.translatable(expired ? "msg.skm4core.event_over" : "msg.skm4core.event_stopped", name, a.drops)
                        .withStyle(ChatFormatting.GRAY)));
        return true;
    }

    private static MutableComponent eventLine(EventConfig.EventDef def, LegendaryData.Active a, String key) {
        long left = Math.max(0, a.end - System.currentTimeMillis());
        return Component.literal("⚔ ").withStyle(ChatFormatting.GOLD)
                .append(Component.translatable(key, def.name, formatDuration(left)).withStyle(ChatFormatting.YELLOW))
                .append(Component.literal(" " + def.description).withStyle(ChatFormatting.GRAY));
    }

    public static String formatDuration(long ms) {
        Duration d = Duration.ofMillis(ms);
        long days = d.toDays(), hours = d.toHoursPart(), mins = d.toMinutesPart();
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + mins + "m";
        return Math.max(1, mins) + "m";
    }

    public static void broadcast(MinecraftServer s, Component c) {
        s.getPlayerList().broadcastSystemMessage(c, false);
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        MinecraftServer s = event.getServer();
        if (s.getTickCount() % 1200 != 0) return; // once a minute
        long now = System.currentTimeMillis();
        LegendaryData d = data(s);
        for (String id : new ArrayList<>(d.active.keySet())) {
            if (d.active.get(id).end <= now) stop(s, id, true);
        }
        ZoneId zone;
        try {
            zone = config.timezone == null || config.timezone.isBlank() ? ZoneId.systemDefault() : ZoneId.of(config.timezone);
        } catch (Exception e) {
            zone = ZoneId.systemDefault();
        }
        ZonedDateTime t = ZonedDateTime.now(zone);
        for (EventConfig.EventDef def : config.events) {
          try {
            if (def == null || def.schedule == null || def.schedule.day == null || def.id == null || d.active.containsKey(def.id)) continue;
            DayOfWeek day;
            try {
                day = DayOfWeek.valueOf(def.schedule.day.toUpperCase(Locale.ROOT));
            } catch (Exception e) {
                continue;
            }
            ZonedDateTime begin = t.with(java.time.temporal.TemporalAdjusters.previousOrSame(day))
                    .withHour(Math.floorMod(def.schedule.hour, 24)).withMinute(Math.floorMod(def.schedule.minute, 60)).withSecond(0).withNano(0);
            if (begin.isAfter(t)) begin = begin.minusWeeks(1);
            long beginMs = begin.toInstant().toEpochMilli();
            long endMs = beginMs + (long) (def.schedule.durationHours * 3600_000L);
            if (now >= beginMs && now < endMs && d.lastScheduled.getOrDefault(def.id, 0L) < beginMs) {
                d.lastScheduled.put(def.id, beginMs);
                start(s, def, (endMs - now) / 3600_000.0);
            }
          } catch (Exception e) {
            SKM4Core.LOG.error("[SKM4] Bad schedule for event {}", def == null ? null : def.id, e);
          }
        }
    }

    // ---- drops ---------------------------------------------------------------------------------

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void onDeath(LivingDeathEvent event) {
        try {
            handleDeath(event);
        } catch (Exception e) {
            SKM4Core.LOG.error("[SKM4] Legendary drop check failed", e);
        }
    }

    private static void handleDeath(LivingDeathEvent event) {
        if (event.isCanceled()) return;
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level) || server == null) return;
        Entity killer = event.getSource().getEntity();
        if (!(killer instanceof ServerPlayer player) || killer instanceof FakePlayer) return;
        LegendaryData d = data(server);
        if (d.active.isEmpty()) return;
        for (String id : new ArrayList<>(d.active.keySet())) {
            EventConfig.EventDef def = find(id);
            if (def == null || def.sources == null) continue;
            boolean matches = false;
            for (EventConfig.Source src : def.sources) {
                if (src == null || src.type == null) continue;
                switch (src.type.toLowerCase(Locale.ROOT)) {
                    case "entity" -> matches |= src.id != null && src.id.equals(BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString());
                    case "entity_tag" -> {
                        ResourceLocation rl = src.id == null ? null : ResourceLocation.tryParse(src.id.replace("#", ""));
                        if (rl != null) matches |= dead.getType().is(TagKey.create(Registries.ENTITY_TYPE, rl));
                    }
                    case "any_hostile" -> matches |= dead instanceof Enemy;
                    default -> {}
                }
            }
            if (matches && where(level, dead.blockPosition(), def)) roll(player, def, d, describe(dead.getType()));
        }
    }

    private static String describe(EntityType<?> type) {
        return type.getDescription().getString();
    }

    /** Called by the global loot modifier for every loot table roll. */
    static void onLoot(ObjectArrayList<ItemStack> loot, LootContext ctx) {
        try {
            handleLoot(ctx);
        } catch (Exception e) {
            SKM4Core.LOG.error("[SKM4] Legendary chest check failed", e);
        }
    }

    private static void handleLoot(LootContext ctx) {
        if (server == null) return;
        LegendaryData d = data(server);
        if (d.active.isEmpty()) return;
        String table = ctx.getQueriedLootTableId().toString();
        if (!table.contains(":chests/") && !table.contains("/chests/") && !table.contains(":chest")) return;
        if (!(ctx.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        Vec3 origin = ctx.getParamOrNull(LootContextParams.ORIGIN);
        ServerLevel level = ctx.getLevel();
        BlockPos pos = origin != null ? BlockPos.containing(origin) : player.blockPosition();
        for (String id : new ArrayList<>(d.active.keySet())) {
            EventConfig.EventDef def = find(id);
            if (def == null || def.sources == null) continue;
            boolean matches = false;
            for (EventConfig.Source src : def.sources) {
                if (src == null || !"chest".equalsIgnoreCase(src.type) || src.id == null) continue;
                String sid = src.id;
                if (sid.equals("*")) matches = true;
                else if (sid.endsWith("*")) matches |= table.startsWith(sid.substring(0, sid.length() - 1));
                else matches |= table.equals(sid);
            }
            if (matches && where(level, pos, def)) {
                ItemStack won = roll(player, def, d, "a chest");
                if (!won.isEmpty()) {
                    // The prize already went to the player's inventory; nothing extra in the chest.
                    SKM4Core.LOG.info("[SKM4] {} won {} from chest {}", player.getGameProfile().getName(), def.reward, table);
                }
            }
        }
    }

    private static boolean where(ServerLevel level, BlockPos pos, EventConfig.EventDef def) {
        if (def.dimensions != null && !def.dimensions.isEmpty()
                && !def.dimensions.contains(level.dimension().location().toString())) return false;
        if (def.biomes != null && !def.biomes.isEmpty()) {
            Holder<Biome> biome = level.getBiome(pos);
            boolean ok = false;
            for (String b : def.biomes) {
                if (b == null) continue;
                if (b.startsWith("#")) {
                    ResourceLocation rl = ResourceLocation.tryParse(b.substring(1));
                    if (rl != null && biome.is(TagKey.create(Registries.BIOME, rl))) ok = true;
                } else {
                    ResourceLocation rl = ResourceLocation.tryParse(b);
                    if (rl != null && biome.is(rl)) ok = true;
                }
            }
            if (!ok) return false;
        }
        if (def.structures != null && !def.structures.isEmpty()) {
            var reg = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
            boolean ok = false;
            for (String st : def.structures) {
                if (st == null) continue;
                if (st.startsWith("#")) {
                    ResourceLocation rl = ResourceLocation.tryParse(st.substring(1));
                    if (rl != null && level.structureManager().getStructureWithPieceAt(pos, TagKey.create(Registries.STRUCTURE, rl)).isValid()) ok = true;
                } else {
                    ResourceLocation rl = ResourceLocation.tryParse(st);
                    Structure structure = rl == null ? null : reg.get(rl);
                    if (structure != null && level.structureManager().getStructureWithPieceAt(pos, structure).isValid()) ok = true;
                }
            }
            if (!ok) return false;
        }
        return true;
    }

    private static ItemStack roll(ServerPlayer player, EventConfig.EventDef def, LegendaryData d, String from) {
        LegendaryData.Active a = d.active.get(def.id);
        if (a == null || a.drops >= def.maxDrops) return ItemStack.EMPTY;
        String name = player.getGameProfile().getName();
        if (a.perPlayer.getOrDefault(name, 0) >= def.maxPerPlayer) return ItemStack.EMPTY;
        if (player.getRandom().nextDouble() >= def.chance) return ItemStack.EMPTY;
        ItemStack prize = makeReward(def.reward);
        if (prize.isEmpty()) {
            SKM4Core.LOG.warn("[SKM4] Event {} has an unknown reward '{}'", def.id, def.reward);
            return ItemStack.EMPTY;
        }
        a.drops++;
        a.perPlayer.merge(name, 1, Integer::sum);
        ItemStack given = grant(player, prize, def.name);
        LegendInfo info = given.get(SkmRegistry.LEGEND_INFO.get());
        d.winners.add(new LegendaryData.Winner(def.id, BuiltInRegistries.ITEM.getKey(given.getItem()).toString(), name,
                info != null ? info.serial() : 0, System.currentTimeMillis()));
        d.setDirty();
        MinecraftServer s = player.server;
        broadcast(s, Component.literal("✦ ").withStyle(ChatFormatting.LIGHT_PURPLE)
                .append(Component.translatable("msg.skm4core.winner", name, given.getHoverName(), from, def.name)
                        .withStyle(ChatFormatting.LIGHT_PURPLE)));
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            p.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.MASTER, 0.8F, 1.0F);
        }
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 20));
        player.connection.send(new ClientboundSetTitleTextPacket(given.getHoverName().copy()));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("msg.skm4core.winner_sub", def.name).withStyle(ChatFormatting.GOLD)));
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.MASTER, 1.0F, 0.7F);
        if (a.drops >= def.maxDrops) {
            broadcast(s, Component.literal("⚔ ").withStyle(ChatFormatting.GRAY)
                    .append(Component.translatable("msg.skm4core.event_claimed", def.name).withStyle(ChatFormatting.GRAY)));
        }
        return given;
    }

    public static Item legendItem(Legend l) {
        return SkmRegistry.weapon(l);
    }
}
