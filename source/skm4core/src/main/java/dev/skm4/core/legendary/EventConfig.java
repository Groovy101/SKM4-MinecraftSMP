package dev.skm4.core.legendary;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.skm4.core.SKM4Core;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * config/skm4core/legendary_events.json (server only). Admins define events here; none run until
 * an admin starts one (/legendary event start <id>) or its weekly schedule comes round.
 */
public class EventConfig {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public List<String> _help = List.of(
            "Legendary events. Nothing drops unless an event is running: start one with /legendary event start <id> [hours].",
            "reward: any item id (the 5 legendaries are skm4core:tempest_edge, frostfang, soulreaper, emberbrand, voidpiercer).",
            "sources: type 'entity' (id = entity id), 'entity_tag' (id = entity type tag without #), 'any_hostile' (any hostile mob),",
            "  or 'chest' (id = loot table id, a prefix ending in *, or * for any chest).",
            "biomes / structures / dimensions: optional filters on where the kill or chest is. Use ids, or #tags for biomes/structures.",
            "chance: 0..1 per kill/chest. maxDrops: total for the whole event. maxPerPlayer: per player per event.",
            "schedule (optional): {\"day\":\"SATURDAY\",\"hour\":20,\"minute\":0,\"durationHours\":3} starts it automatically every week.",
            "timezone: e.g. Asia/Kuala_Lumpur; empty = the server's own clock.");
    public String timezone = "";
    public List<EventDef> events = new ArrayList<>();

    public static class EventDef {
        public String id;
        public String name;
        public String description = "";
        public String reward;
        public List<Source> sources = new ArrayList<>();
        public List<String> biomes = new ArrayList<>();
        public List<String> structures = new ArrayList<>();
        public List<String> dimensions = new ArrayList<>();
        public double chance = 0.1;
        public int maxDrops = 1;
        public int maxPerPlayer = 1;
        public double durationHours = 168;
        public Schedule schedule;
    }

    public static class Source {
        public String type;
        public String id;

        public Source() {}
        public Source(String type, String id) { this.type = type; this.id = id; }
    }

    public static class Schedule {
        public String day = "SATURDAY";
        public int hour = 20;
        public int minute = 0;
        public double durationHours = 3;
    }

    private static EventDef def(String id, String name, String desc, String reward, double chance, double hours, Source... sources) {
        EventDef d = new EventDef();
        d.id = id;
        d.name = name;
        d.description = desc;
        d.reward = reward;
        d.chance = chance;
        d.durationHours = hours;
        d.sources = new ArrayList<>(List.of(sources));
        return d;
    }

    static EventConfig defaults() {
        EventConfig c = new EventConfig();
        c.events.add(def("storm_hunt", "Storm Hunt",
                "Slay the Cloud Golem or the Possessed Paladin. One Tempest Edge waits for the luckiest hunter.",
                "skm4core:tempest_edge", 0.35, 168,
                new Source("entity", "legendary_monsters:cloud_golem"),
                new Source("entity", "legendary_monsters:posessed_paladin")));
        EventDef frost = def("frost_siege", "Frost Siege",
                "Hunt the frozen bosses: Frostmaw or the Yeti.",
                "skm4core:frostfang", 0.35, 168,
                new Source("entity", "mowziesmobs:frostmaw"),
                new Source("entity", "block_factorys_bosses:yeti"));
        c.events.add(frost);
        c.events.add(def("soul_harvest", "Soul Harvest",
                "The Warden holds a reaper's blade. Bring friends.",
                "skm4core:soulreaper", 0.5, 168,
                new Source("entity", "minecraft:warden")));
        EventDef ember = def("ember_trial", "Ember Trial",
                "Defeat the Infernal Dragon or the Underworld Knight, or search Nether fortresses and bastions (very rare).",
                "skm4core:emberbrand", 0.35, 168,
                new Source("entity", "block_factorys_bosses:infernal_dragon"),
                new Source("entity", "block_factorys_bosses:underworld_knight"),
                new Source("chest", "minecraft:chests/nether_bridge"),
                new Source("chest", "minecraft:chests/bastion*"));
        c.events.add(ember);
        c.events.add(def("void_rift", "Void Rift",
                "Respawn and slay the Ender Dragon, or bring down the Obliterator in the End.",
                "skm4core:voidpiercer", 1.0, 168,
                new Source("entity", "minecraft:ender_dragon"),
                new Source("entity", "legendary_monsters:the_obliterator")));
        EventDef weekly = def("weekend_bounty", "Weekend Bounty",
                "Every Saturday evening: any boss has a small chance to drop a random legendary. Runs automatically for 3 hours.",
                "random", 0.08, 3,
                new Source("entity_tag", "c:bosses"));
        weekly.schedule = new Schedule();
        weekly.maxDrops = 1;
        c.events.add(weekly);
        return c;
    }

    public static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve("skm4core").resolve("legendary_events.json");
    }

    private static List<String> clean(List<String> in) {
        List<String> out = in == null ? new ArrayList<>() : new ArrayList<>(in);
        out.removeIf(x -> x == null || x.isBlank());
        return out;
    }

    public static EventConfig load() {
        Path p = path();
        try {
            if (!Files.exists(p)) {
                Files.createDirectories(p.getParent());
                EventConfig d = defaults();
                Files.writeString(p, GSON.toJson(d), StandardCharsets.UTF_8);
                return d;
            }
            EventConfig c = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), EventConfig.class);
            if (c == null || c.events == null) throw new IOException("empty file");
            // Forgive hand-editing mistakes: drop empty entries, fill missing lists, keep times in range.
            c.events.removeIf(java.util.Objects::isNull);
            c.events.removeIf(d -> {
                if (d.id == null || d.id.isBlank()) {
                    SKM4Core.LOG.warn("[SKM4] Skipping a legendary event with no id.");
                    return true;
                }
                return false;
            });
            for (EventDef d : c.events) {
                if (d.name == null) d.name = d.id;
                if (d.description == null) d.description = "";
                d.sources = d.sources == null ? new ArrayList<>() : new ArrayList<>(d.sources);
                d.sources.removeIf(java.util.Objects::isNull);
                d.biomes = clean(d.biomes);
                d.structures = clean(d.structures);
                d.dimensions = clean(d.dimensions);
                if (d.schedule != null) {
                    if (d.schedule.hour < 0 || d.schedule.hour > 23 || d.schedule.minute < 0 || d.schedule.minute > 59) {
                        SKM4Core.LOG.warn("[SKM4] Event {} has schedule time {}:{}; using {}:{}.", d.id, d.schedule.hour, d.schedule.minute,
                                Math.floorMod(d.schedule.hour, 24), Math.floorMod(d.schedule.minute, 60));
                        d.schedule.hour = Math.floorMod(d.schedule.hour, 24);
                        d.schedule.minute = Math.floorMod(d.schedule.minute, 60);
                    }
                    if (d.schedule.day == null) d.schedule.day = "SATURDAY";
                }
            }
            return c;
        } catch (Exception e) {
            SKM4Core.LOG.error("[SKM4] Could not read {}: {}. Using no events until it is fixed.", p, e.toString());
            EventConfig empty = new EventConfig();
            empty.events = new ArrayList<>();
            return empty;
        }
    }
}
