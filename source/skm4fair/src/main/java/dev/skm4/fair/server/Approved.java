package dev.skm4.fair.server;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.skm4.fair.Hashes;
import dev.skm4.fair.PackHistory;
import dev.skm4.fair.SKM4Fair;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * The files the pack itself ships, read from the live packwiz index, so a mod that is added to the pack is approved without
 * touching this mod. Also approved: every jar in the server's own mods folder, and what an admin allowed by hand.
 */
public final class Approved {
    /** @param hash of the file itself, see {@link Hashes#key}; empty when only its name is known */
    private record Item(String name, String file, String hash, String project, String path, long seen) {
        Item seenNow() {
            return new Item(name, file, hash, project, path, System.currentTimeMillis());
        }

        static boolean whole(Item i) {
            return i != null && i.name != null && i.file != null && i.hash != null && i.project != null && i.path != null;
        }
    }

    /** How long a file stays approved after it was taken out of the pack. Some players start the launcher once a week. */
    private static final long GRACE = 14L * 24 * 3600 * 1000;

    private static final class Cache {
        String index = "";
        /** When the pack's site last answered. */
        long read;
        /** Every entry ever seen, by packwiz hash. Old versions stay, so a player who hasn't updated yet is not taken for a cheat. */
        Map<String, Item> items = new LinkedHashMap<>();
        Set<String> current = new HashSet<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Set<String> KNOWN_FORMATS = Set.of("sha1", "sha256", "sha512");
    private static final long MIN_GAP = 60_000L;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(Thread.ofPlatform().name("skm4fair-list").daemon().factory());

    private static volatile Map<String, String> byHash = Map.of();
    private static volatile Set<String> byName = Set.of();
    private static volatile Set<String> projects = Set.of();
    private static volatile Set<String> packFiles = Set.of();
    private static volatile String problem = "";
    /** The pack has changed, but its new list could not be read yet. */
    private static volatile boolean outdated;
    private static volatile Cache cache = new Cache();
    private static final Map<String, String> serverJars = new HashMap<>();
    private static final Map<String, String> byHand = new LinkedHashMap<>();
    private static long lastTry;
    private static CompletableFuture<Void> running;

    private Approved() {
    }

    /** The list has to be from the last day and match the pack. With an older one, a mod that was just added to the pack would look like a cheat. */
    public static boolean ready() {
        return !outdated && System.currentTimeMillis() - cache.read < 24L * 3600 * 1000;
    }

    /** Is this one of the pack's own projects on Modrinth? Then a file of it that isn't approved is just another version. */
    static boolean isPackProject(String project) {
        return projects.contains(project);
    }

    /** Does the pack have a file of this name? */
    static boolean isPackFile(String name) {
        return packFiles.contains(name);
    }

    public static String problem() {
        return problem;
    }

    public static int size() {
        return byHash.size();
    }

    /** The approved name of a file, or null. The hashes are {@link Hashes} prefixes, in any order. */
    public static String find(String fileName, List<String> hashes) {
        for (String h : hashes) {
            String n = byHash.get(Hashes.key(h));
            if (n != null) {
                return n;
            }
        }
        return byName.contains(fileName) ? fileName : null;
    }

    public static synchronized void start() {
        try {
            if (Files.exists(cacheFile())) {
                Cache c = GSON.fromJson(Files.readString(cacheFile()), Cache.class);
                if (c != null && c.items != null && c.current != null) {
                    if (c.items.values().removeIf(i -> !Item.whole(i)) | !c.items.keySet().containsAll(c.current)) {
                        SKM4Fair.LOG.warn("[SKM4 fair play] The saved list is damaged, what is missing is read from the pack again");
                        // Neither up to date nor fresh, or the missing files would be taken for strangers until the pack changes.
                        c.index = "";
                        c.read = 0;
                    }
                    cache = c;
                }
            }
        } catch (IOException | RuntimeException e) {
            SKM4Fair.LOG.warn("[SKM4 fair play] Could not read the saved list, it is read from the pack again: {}", e.toString());
        }
        byHand.clear();
        try {
            if (Files.exists(handFile())) {
                Map<String, String> m = GSON.fromJson(Files.readString(handFile()), new TypeToken<LinkedHashMap<String, String>>() { }.getType());
                if (m != null) {
                    byHand.putAll(m);
                }
            }
        } catch (IOException | RuntimeException e) {
            SKM4Fair.LOG.error("[SKM4 fair play] Could not read {}: {}. It is kept as allowed_by_admins.json.broken.", handFile(), e.toString());
            try {
                Files.move(handFile(), handFile().resolveSibling("allowed_by_admins.json.broken"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
                // Nothing more to save.
            }
        }
        publish();
        CompletableFuture.runAsync(Approved::hashServerJars, POOL);
        refresh(true);
    }

    /** Reads the pack's index again, at most once a minute unless forced. The future ends when the list is as fresh as it gets. */
    public static synchronized CompletableFuture<Void> refresh(boolean force) {
        if (running != null && !running.isDone()) {
            return running;
        }
        long now = System.currentTimeMillis();
        if (!force && now - lastTry < MIN_GAP) {
            return CompletableFuture.completedFuture(null);
        }
        lastTry = now;
        running = CompletableFuture.runAsync(Approved::fetch, POOL);
        return running;
    }

    /** An admin says this file is fine for everyone. */
    public static synchronized void allow(String hash, String name) {
        byHand.put(Hashes.key(hash), name);
        save(handFile(), byHand);
        publish();
    }

    public static synchronized boolean disallow(String hash) {
        boolean had = byHand.remove(Hashes.key(hash)) != null;
        if (had) {
            save(handFile(), byHand);
            publish();
        }
        return had;
    }

    private static synchronized void publish() {
        Map<String, String> m = new HashMap<>();
        Set<String> names = new HashSet<>();
        Set<String> ids = new HashSet<>();
        Set<String> files = new HashSet<>();
        Set<String> paths = new HashSet<>();
        cache.current.forEach(h -> {
            Item i = cache.items.get(h);
            if (i != null) {
                paths.add(i.path);
            }
        });
        PackHistory.FILES.forEach((hash, about) -> {
            if (paths.isEmpty() || paths.contains(about.get(3))) {
                m.put(hash, about.get(0));
                files.add(about.get(1));
                ids.add(about.get(2));
            }
        });
        // An older version of something that is still in the pack is fine for good. Something that was thrown out is not.
        long late = System.currentTimeMillis() - GRACE;
        for (Item i : cache.items.values()) {
            if (!paths.contains(i.path) && i.seen < late) {
                continue;
            }
            ids.add(i.project);
            files.add(i.file);
            if (i.hash.isEmpty()) {
                names.add(i.file);
            } else {
                m.put(i.hash, i.name);
            }
        }
        m.putAll(serverJars);
        m.putAll(byHand);
        ids.remove("");
        byHash = m;
        byName = names;
        projects = ids;
        packFiles = files;
    }

    private static void hashServerJars() {
        Map<String, String> found = new HashMap<>();
        try (var files = Files.list(SKM4Fair.gameDir().resolve("mods"))) {
            for (Path p : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".jar"))::iterator) {
                found.put(Hashes.key(Hashes.of(p).get(1)), p.getFileName().toString());
            }
        } catch (IOException e) {
            SKM4Fair.LOG.warn("[SKM4 fair play] Could not hash the server's mods: {}", e.toString());
        }
        synchronized (Approved.class) {
            serverJars.clear();
            serverJars.putAll(found);
        }
        publish();
    }

    private static void fetch() {
        String packUrl = FairConfig.get().packUrl;
        if (packUrl.isBlank()) {
            return;
        }
        try {
            URI pack = URI.create(packUrl);
            // The question mark makes the site skip its ten minute old copy.
            UnmodifiableConfig index = new TomlParser().parse(text(get(URI.create(pack + "?t=" + System.currentTimeMillis() / 60_000)))).get("index");
            String want = index.get("hash");
            if (want.equals(cache.index)) {
                problem = "";
                outdated = false;
                cache.read = System.currentTimeMillis();
                save(cacheFile(), cache);
                return;
            }
            outdated = true;
            URI indexUri = pack.resolve(((String) index.get("file")).replace(" ", "%20"));
            byte[] raw = get(URI.create(indexUri + "?t=" + want.substring(0, 12)));
            if (!Hashes.hex("SHA-256", raw).equals(want) && "sha256".equals(index.get("hash-format"))) {
                throw new IOException("the index does not match pack.toml yet, trying again later");
            }
            List<UnmodifiableConfig> files = new TomlParser().parse(text(raw)).get("files");
            Map<String, Item> items;
            synchronized (Approved.class) {
                items = new LinkedHashMap<>(cache.items);
                // What was in the pack until now starts its grace period now, not when the index last changed.
                cache.current.forEach(h -> items.computeIfPresent(h, (k, old) -> old.seenNow()));
            }
            Set<String> current = new HashSet<>();
            Map<String, Future<Item>> wait = new LinkedHashMap<>();
            try (ExecutorService many = Executors.newFixedThreadPool(6, Thread.ofPlatform().daemon().factory())) {
                for (UnmodifiableConfig f : files) {
                    String path = f.get("file");
                    String hash = f.get("hash");
                    if (!path.startsWith("mods/") && !path.startsWith("resourcepacks/") && !path.startsWith("shaderpacks/")) {
                        continue;
                    }
                    current.add(hash);
                    if (items.containsKey(hash)) {
                        items.computeIfPresent(hash, (k, old) -> old.seenNow());
                        continue;
                    }
                    if (f.getOrElse("metafile", false)) {
                        wait.put(hash, many.submit(() -> meta(indexUri, path, hash)));
                    } else {
                        String name = path.substring(path.lastIndexOf('/') + 1);
                        items.put(hash, new Item(name, name, Hashes.key(hash), "", path, System.currentTimeMillis()));
                    }
                }
                try {
                    for (var e : wait.entrySet()) {
                        items.put(e.getKey(), e.getValue().get());
                    }
                } catch (ExecutionException e) {
                    // Don't sit through the other few hundred. What did arrive needn't be read again next time.
                    many.shutdownNow();
                    wait.forEach((k, v) -> {
                        if (v.state() == Future.State.SUCCESS) {
                            items.put(k, v.resultNow());
                        }
                    });
                    synchronized (Approved.class) {
                        Cache c = new Cache();
                        c.index = cache.index;
                        c.read = cache.read;
                        c.current = cache.current;
                        c.items = items;
                        cache = c;
                    }
                    publish();
                    throw e;
                }
            }
            synchronized (Approved.class) {
                Cache c = new Cache();
                c.index = want;
                c.items = items;
                c.current = current;
                c.read = System.currentTimeMillis();
                cache = c;
                save(cacheFile(), c);
            }
            problem = "";
            outdated = false;
            publish();
            SKM4Fair.LOG.info("[SKM4 fair play] Approved list: {} files in the pack, {} of them read just now.", current.size(), wait.size());
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            Throwable t = e.getCause() != null ? e.getCause() : e;
            problem = "Could not read the pack's mod list: " + (t.getMessage() == null ? t.toString() : t.getMessage());
            SKM4Fair.LOG.warn("[SKM4 fair play] {}{}", problem, ready() ? " (using the saved one)" : "");
        }
    }

    private static Item meta(URI index, String path, String want) throws IOException {
        StringBuilder enc = new StringBuilder();
        for (String part : path.split("/")) {
            enc.append(enc.isEmpty() ? "" : "/").append(java.net.URLEncoder.encode(part, StandardCharsets.UTF_8).replace("+", "%20"));
        }
        byte[] raw = get(URI.create(index.resolve(enc.toString()) + "?t=" + want.substring(0, Math.min(12, want.length()))));
        if (want.length() == 64 && !Hashes.hex("SHA-256", raw).equals(want)) {
            throw new IOException(path + " does not match the index yet, trying again later");
        }
        UnmodifiableConfig c = new TomlParser().parse(text(raw));
        String format = c.get("download.hash-format");
        String hash = c.get("download.hash");
        // A hash we don't compute (murmur2 from CurseForge): fall back to the file name rather than accuse everybody.
        String key = KNOWN_FORMATS.contains(format) ? Hashes.key(hash.toLowerCase(Locale.ROOT)) : "";
        String project = c.contains("update.modrinth.mod-id") ? c.get("update.modrinth.mod-id") : "";
        return new Item(c.get("name"), c.get("filename"), key, project, path, System.currentTimeMillis());
    }

    static final class NotThere extends IOException {
        NotThere(URI uri) {
            super("HTTP 404 for " + uri.getPath());
        }
    }

    static byte[] get(URI uri) throws IOException {
        IOException last = null;
        for (int i = 0; i < 3; i++) {
            try {
                HttpURLConnection c = (HttpURLConnection) uri.toURL().openConnection();
                c.setConnectTimeout(10_000);
                c.setReadTimeout(20_000);
                c.setRequestProperty("User-Agent", "skm4fair");
                c.setRequestProperty("Cache-Control", "no-cache");
                if (c.getResponseCode() == 404) {
                    throw new NotThere(uri);
                }
                if (c.getResponseCode() != 200) {
                    throw new IOException("HTTP " + c.getResponseCode() + " for " + uri.getPath());
                }
                try (InputStream in = c.getInputStream()) {
                    return in.readNBytes(4 << 20);
                }
            } catch (NotThere e) {
                throw e;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }

    private static String text(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }

    private static Path cacheFile() {
        return FairConfig.dir().resolve("pack_list.json");
    }

    private static Path handFile() {
        return FairConfig.dir().resolve("allowed_by_admins.json");
    }

    static boolean save(Path file, Object what) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(tmp, GSON.toJson(what).getBytes(StandardCharsets.UTF_8));
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            SKM4Fair.LOG.error("[SKM4 fair play] Could not save {}: {}", file, e.toString());
            return false;
        }
    }
}
