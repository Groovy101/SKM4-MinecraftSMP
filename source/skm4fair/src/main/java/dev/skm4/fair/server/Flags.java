package dev.skm4.fair.server;

import com.google.gson.Gson;
import dev.skm4.fair.SKM4Fair;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/** What was found on whom. Kept in the world folder, so it goes along with the backups. Server thread only. */
public final class Flags {
    /** Evidence of x-ray. */
    public static final int RED = 2;
    /** Something that isn't in the pack; harmless or not, a person has to look. */
    public static final int YELLOW = 1;
    private static final int MAX_PER_PLAYER = 60;
    private static final long KEEP_MS = 90L * 24 * 3600 * 1000;

    public static final class Flag {
        /** The same finding on the same player always has the same key, so it is counted instead of piling up. */
        public String key = "";
        public int level;
        public String title = "";
        public String detail = "";
        /** Fingerprint, when the finding is about one file that an admin could allow. */
        public String hash = "";
        public String file = "";
        public long first;
        public long last;
        public int count;
        /** Still there at the last check. */
        public boolean active;
        /** It was no longer there when an admin marked it as fine. So that was about the past. */
        public boolean wasGone;
        /** Name of the admin who said this is fine; empty while it is open. */
        public String dismissedBy = "";

        public boolean open() {
            return dismissedBy.isEmpty();
        }
    }

    public static final class Person {
        public String name = "";
        /** When the game last answered. 0 = never. */
        public long checked;
        public boolean silent;
        /** Part of the last check could not run. */
        public boolean partly;
        public List<Flag> flags = new ArrayList<>();
        /** At the last check: things that aren't in the pack but are nothing to worry about, in words. */
        public List<String> extras = new ArrayList<>();
        /** The answer is in, but it takes a moment to find out what the unknown files are. */
        transient boolean judging;
        /** Counts the answers, so a slow verdict on an old one doesn't overwrite a newer one. */
        transient int turn;
        transient long lookupHour;
        transient int lookups;
        public Mining.Tally mining;

        public int level() {
            return flags.stream().filter(Flag::open).mapToInt(f -> f.level).max().orElse(0);
        }
    }

    private static final class Saved {
        Map<UUID, Person> players = new LinkedHashMap<>();
    }

    private static final Gson GSON = new Gson();
    private static Saved saved = new Saved();
    private static Path file;
    private static boolean dirty;

    private Flags() {
    }

    static void load(MinecraftServer server) {
        file = server.getWorldPath(LevelResource.ROOT).resolve("skm4fair").resolve("flags.json");
        saved = new Saved();
        dirty = false;
        if (!Files.exists(file)) {
            return;
        }
        try {
            Saved s = GSON.fromJson(Files.readString(file), Saved.class);
            if (s != null && s.players != null) {
                saved = s;
            }
            long old = System.currentTimeMillis() - KEEP_MS;
            for (Person p : saved.players.values()) {
                p.flags.removeIf(f -> f.last < old);
            }
        } catch (IOException | RuntimeException e) {
            SKM4Fair.LOG.error("[SKM4 fair play] Could not read {}: {}. It is kept as flags.json.broken.", file, e.toString());
            try {
                Files.move(file, file.resolveSibling("flags.json.broken"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // Nothing more to save.
            }
        }
    }

    static void saveIfNeeded() {
        if (dirty && file != null) {
            dirty = !Approved.save(file, saved);
        }
    }

    static void touch() {
        dirty = true;
    }

    public static Map<UUID, Person> all() {
        return saved.players;
    }

    public static Person of(UUID id, String name) {
        Person p = saved.players.computeIfAbsent(id, k -> new Person());
        p.name = name;
        return p;
    }

    /** Adds or repeats a finding. True when it is new or was last seen long ago, which is when admins should hear about it. */
    static boolean add(Person p, Flag f) {
        long now = System.currentTimeMillis();
        dirty = true;
        for (Flag old : p.flags) {
            if (old.key.equals(f.key)) {
                // Something that got worse, or that went away and is back, is news again, also after "This is fine".
                boolean worse = f.level > old.level || !old.open() && !old.active && f.level == old.level && (old.wasGone || f.level == RED && now - old.last > 3600 * 1000);
                if (worse) {
                    old.dismissedBy = "";
                }
                boolean again = worse || old.open() && now - old.last > 12L * 3600 * 1000;
                if (old.last < p.checked || old.last < now - 60_000) {
                    old.count++;
                }
                old.last = now;
                // The worst that was seen stays on the page.
                old.active = f.level >= old.level;
                if (old.active) {
                    old.level = f.level;
                    old.title = f.title;
                    old.detail = f.detail;
                }
                return again;
            }
        }
        f.first = f.last = now;
        f.count = 1;
        f.active = true;
        p.flags.addFirst(f);
        if (p.flags.size() > MAX_PER_PLAYER) {
            // Nobody gets rid of a red one by bringing sixty harmless ones. The new one goes first, or they would push each other out for ever.
            Flag out = p.flags.stream().min(Comparator.comparingInt(Flags::weight).thenComparing(x -> x != f).thenComparingLong(x -> x.last)).orElseThrow();
            p.flags.remove(out);
            return out != f;
        }
        return true;
    }

    private static int weight(Flag f) {
        return f.key.startsWith("mining") ? 6 : !f.open() ? 3 : (f.level == RED ? 4 : 1) + (f.active ? 1 : 0);
    }
}
