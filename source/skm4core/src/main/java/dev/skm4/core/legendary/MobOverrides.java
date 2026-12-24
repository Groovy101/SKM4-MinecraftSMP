package dev.skm4.core.legendary;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.skm4.core.SKM4Core;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * config/skm4core/mob_overrides.json: forces base max health, armor and attack damage for chosen mobs.
 * Some mods (Antarchy) only read their own health settings at startup before the config exists,
 * so their bosses ignore it; this applies the numbers every time such a mob enters the world.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class MobOverrides {
    private MobOverrides() {}

    public static final class Stats {
        public Double max_health, armor, attack_damage;
        Stats() {}
        Stats(Double hp, Double armor, Double dmg) { this.max_health = hp; this.armor = armor; this.attack_damage = dmg; }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Map<String, Stats> overrides = new LinkedHashMap<>();

    static Map<String, Stats> defaults() {
        Map<String, Stats> m = new LinkedHashMap<>();
        m.put("antarchy:king", new Stats(700.0, 20.0, null));
        m.put("antarchy:queen", new Stats(850.0, 15.0, null));
        m.put("antarchy:kraken", new Stats(450.0, null, null));
        m.put("antarchy:emperor_scorpion", new Stats(300.0, 12.0, 18.0));
        m.put("antarchy:alpha_mantis", new Stats(300.0, null, 14.0));
        m.put("antarchy:hercules_beetle", new Stats(350.0, null, 18.0));
        m.put("antarchy:basilisk", new Stats(null, null, 22.0));
        return m;
    }

    @SubscribeEvent
    public static void onStarted(ServerStartedEvent event) {
        Path file = FMLPaths.CONFIGDIR.get().resolve("skm4core").resolve("mob_overrides.json");
        try {
            if (Files.exists(file)) {
                Map<String, Stats> read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), new TypeToken<LinkedHashMap<String, Stats>>() {}.getType());
                overrides = read != null ? read : new LinkedHashMap<>();
            } else {
                overrides = defaults();
                Files.createDirectories(file.getParent());
                Files.writeString(file, GSON.toJson(overrides), StandardCharsets.UTF_8);
            }
            SKM4Core.LOG.info("[SKM4] Mob overrides loaded for {} mob type(s).", overrides.size());
        } catch (Exception e) {
            SKM4Core.LOG.error("[SKM4] Could not read {}: {}", file, e.toString());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || overrides.isEmpty() || !(event.getEntity() instanceof LivingEntity mob)) return;
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        Stats s = overrides.get(id.toString());
        if (s == null) return;
        boolean fresh = !event.loadedFromDisk();
        set(mob, Attributes.ARMOR, s.armor);
        set(mob, Attributes.ATTACK_DAMAGE, s.attack_damage);
        if (s.max_health != null && set(mob, Attributes.MAX_HEALTH, s.max_health)) {
            if (fresh || mob.getHealth() > mob.getMaxHealth()) mob.setHealth(mob.getMaxHealth());
        }
    }

    private static boolean set(LivingEntity mob, Holder<Attribute> attr, Double value) {
        if (value == null) return false;
        AttributeInstance inst = mob.getAttribute(attr);
        if (inst == null) return false;
        inst.setBaseValue(value);
        return true;
    }
}
