package dev.skm4.fair.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.skm4.fair.SKM4Fair;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Asks Modrinth what an unknown file is, by its fingerprint. That finds the real name of a renamed one. Nothing about the player is sent. */
final class Modrinth {
    record Entry(String project, String title, String about) {
        static final Entry NONE = new Entry("", "", "");
    }

    private static final String API = "https://api.modrinth.com/v2/";
    private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();
    /** Since when it doesn't answer; 0 = it does. */
    private static volatile long failing;
    private static volatile long failed;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("skm4fair-modrinth").daemon().factory());

    private Modrinth() {
    }

    static Entry get(String sha1) {
        return CACHE.getOrDefault(sha1, Entry.NONE);
    }

    /** Not asked about this one yet? Then nobody should be flagged for it. But don't wait for longer than an hour. */
    static boolean pending(String sha1) {
        return FairConfig.get().askModrinth && sha1.length() == 40 && !CACHE.containsKey(sha1)
            && (failing == 0 || System.currentTimeMillis() - failing < 3_600_000);
    }

    /** Up to 30 new files at a time and 90 per player and hour, so nobody can keep it busy with made-up ones. */
    static CompletableFuture<Void> look(Flags.Person p, List<String> sha1s) {
        long hour = System.currentTimeMillis() / 3_600_000;
        if (p.lookupHour != hour) {
            p.lookupHour = hour;
            p.lookups = 0;
        }
        List<String> ask = !FairConfig.get().askModrinth || System.currentTimeMillis() - failed < 300_000 ? List.of()
            : sha1s.stream().filter(h -> h.length() == 40 && !CACHE.containsKey(h)).limit(Math.min(30, 90 - p.lookups)).toList();
        p.lookups += ask.size();
        return ask.isEmpty() ? CompletableFuture.completedFuture(null) : CompletableFuture.runAsync(() -> look(ask), POOL).completeOnTimeout(null, 60, TimeUnit.SECONDS);
    }

    private static void look(List<String> sha1s) {
        if (CACHE.size() > 2000) {
            CACHE.values().removeIf(e -> e == Entry.NONE);
        }
        try {
            for (String h : sha1s) {
                JsonObject version = json("version_file/" + h + "?algorithm=sha1");
                if (version == null) {
                    CACHE.put(h, Entry.NONE);
                    continue;
                }
                String id = version.get("project_id").getAsString();
                JsonObject p = json("project/" + URLEncoder.encode(id, StandardCharsets.UTF_8));
                CACHE.put(h, p == null ? new Entry(id, "", "") : new Entry(id, Judge.clean(p.get("title").getAsString(), 60), Judge.clean(p.get("description").getAsString(), 160)));
            }
            failing = 0;
        } catch (IOException | RuntimeException e) {
            long now = System.currentTimeMillis();
            failing = failing == 0 || now - failed > 1_800_000 ? now : failing;
            failed = now;
            SKM4Fair.LOG.debug("[SKM4 fair play] Modrinth could not be asked", e);
        }
    }

    /** Null when Modrinth doesn't know it. */
    private static JsonObject json(String path) throws IOException {
        try {
            return JsonParser.parseString(new String(Approved.get(URI.create(API + path)), StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Approved.NotThere e) {
            return null;
        }
    }
}
