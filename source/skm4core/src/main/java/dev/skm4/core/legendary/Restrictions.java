package dev.skm4.core.legendary;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.skm4.core.SKM4Core;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * config/skm4core/gear_balance.json, shipped to server and clients so tooltips match.
 * Two tiers: "normal" caps everything players can craft or loot at netherite level; "event" is the
 * slightly stronger ceiling for legendaries and for "restricted" items, which lose every recipe and
 * loot-table drop and can only come from admins or events.
 */
public final class Restrictions {
    private Restrictions() {}

    public static class Caps {
        public double helmet, chestplate, leggings, boots, toughness, knockbackResistance, maxAttackDamage, maxDamagePerSecond;

        Caps(double h, double c, double l, double b, double t, double k, double dmg, double dps) {
            helmet = h; chestplate = c; leggings = l; boots = b; toughness = t; knockbackResistance = k;
            maxAttackDamage = dmg; maxDamagePerSecond = dps;
        }
    }

    public static class File {
        public List<String> _help = List.of(
                "normal: ceiling for every armor piece and weapon players can craft or loot (netherite level).",
                "  Armor values are per piece; toughness and knockbackResistance are per piece too.",
                "  maxAttackDamage is the tooltip number; maxDamagePerSecond = damage x attack speed (netherite sword 8 x 1.6 = 12.8).",
                "event: ceiling for the legendaries and for restricted items (admin / event rewards).",
                "restricted: item ids or #tags. They lose all recipes and loot drops; admins give them or events award them.",
                "uncapped: item ids or #tags that ignore both ceilings (leave empty unless you are sure).",
                "Changes need a server restart; ship the same file to players so their tooltips match.");
        public Caps normal = new Caps(3, 8, 6, 3, 3, 0.1, 10, 13);
        public Caps event = new Caps(4, 9, 7, 4, 3.5, 0.15, 15, 22);
        public List<String> restricted = new ArrayList<>();
        public List<String> uncapped = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static File file = new File();
    private static volatile Set<Item> restrictedItems, uncappedItems;
    private static volatile List<TagKey<Item>> restrictedTags, uncappedTags;

    public static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve("skm4core").resolve("gear_balance.json");
    }

    public static synchronized void load() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                File f = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), File.class);
                if (f != null && f.normal != null && f.event != null) file = f;
            } else {
                Files.createDirectories(p.getParent());
                Files.writeString(p, GSON.toJson(file), StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            SKM4Core.LOG.error("[SKM4] Could not read {}: {}. Using built-in netherite caps.", p, e.toString());
            file = new File();
        }
        if (file.restricted == null) file.restricted = new ArrayList<>();
        if (file.uncapped == null) file.uncapped = new ArrayList<>();
        restrictedItems = null;
    }

    public static File config() { return file; }

    /** Called on every item attribute look-up, so the usual case takes no lock. */
    private static void resolve() {
        if (restrictedItems == null) resolveLocked();
    }

    private static synchronized void resolveLocked() {
        if (restrictedItems != null) return;
        // Build fully before publishing: other threads read restrictedItems without the lock.
        Set<Item> ri = new HashSet<>(), ui = new HashSet<>();
        List<TagKey<Item>> rt = new ArrayList<>(), ut = new ArrayList<>();
        fill(file.restricted, ri, rt);
        fill(file.uncapped, ui, ut);
        uncappedItems = ui;
        restrictedTags = rt;
        uncappedTags = ut;
        restrictedItems = ri;
    }

    private static void fill(List<String> ids, Set<Item> items, List<TagKey<Item>> tags) {
        for (String raw : ids) {
            if (raw == null || raw.isBlank()) continue;
            String s = raw.trim();
            if (s.startsWith("#")) {
                ResourceLocation rl = ResourceLocation.tryParse(s.substring(1));
                if (rl != null) tags.add(TagKey.create(Registries.ITEM, rl));
                continue;
            }
            ResourceLocation rl = ResourceLocation.tryParse(s);
            if (rl != null && BuiltInRegistries.ITEM.containsKey(rl)) items.add(BuiltInRegistries.ITEM.get(rl));
        }
    }

    public static boolean isLegendary(ItemStack stack) {
        return stack.getItem() instanceof LegendaryWeapon;
    }

    /** Admin / event only: no recipe, no loot. */
    public static boolean isRestricted(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (isLegendary(stack)) return true;
        resolve();
        if (restrictedItems.contains(stack.getItem())) return true;
        for (TagKey<Item> t : restrictedTags) if (stack.is(t)) return true;
        return false;
    }

    public static boolean isRestrictedLoot(ItemStack stack) {
        return isRestricted(stack);
    }

    public static boolean isUncapped(ItemStack stack) {
        resolve();
        if (uncappedItems.contains(stack.getItem())) return true;
        for (TagKey<Item> t : uncappedTags) if (stack.is(t)) return true;
        return false;
    }

    public static Caps capsFor(ItemStack stack) {
        return isRestricted(stack) ? file.event : file.normal;
    }
}
