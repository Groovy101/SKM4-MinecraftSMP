package dev.skm4.sound;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/**
 * All songs: the game's music discs, and own mp3 and wav files in config/skm4sound/music, and songs that staff added at a console (config/skm4sound/added). An own file is turned once, in the background, into the
 * voice chat's format (mono, 48 kHz, pieces of 20 ms) and kept in config/skm4sound/ready; playing it then costs next to nothing.
 */
final class Library {
    private Library() {}
    static final int SECOND = Pieces.SECOND, MOST = 100;
    private static final int MARK = 0x534B4D32;
    private static final Map<String, byte[][]> OWN = java.util.Collections.synchronizedMap(new TreeMap<>(String.CASE_INSENSITIVE_ORDER));
    private static ExecutorService work;
    /** What the last look into the folder found, for /sound list. */
    static volatile String report = "";

    static Path folder() { return FMLPaths.CONFIGDIR.get().resolve("skm4sound").resolve("music"); }

    static void start(MinecraftServer s) { scan(); }
    static synchronized void stop() { if (work != null) work.shutdownNow(); work = null; OWN.clear(); COMING.clear(); }

    private static synchronized ExecutorService worker() {
        if (work == null) work = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "SKM4 Sound songs"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
        return work;
    }
    static Path added() { return folder().resolveSibling("added"); }
    /** The file of an added song. The name stands inside: not every server can write file names in every script. */
    private static Path file(String song) { return added().resolve(UUID.nameUUIDFromBytes(song.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)) + ".skm"); }
    private record Kept(String name, byte[][] all) {}

    /** Looks for new, changed and removed files. */
    static synchronized void scan() {
        worker().execute(() -> {
            StringBuilder bad = new StringBuilder();
            Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
            try {
                Files.createDirectories(folder());
                List<Path> files;
                try (Stream<Path> q = Files.list(folder())) { files = q.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(mp3|wav)")).sorted().toList(); }
                for (Path f : files) {
                    String name = f.getFileName().toString();
                    if (name.length() > 100 || seen.size() >= MOST) { bad.append("\n  ").append(name.length() > 100 ? name.substring(0, 40) + "...: the name is too long" : name + ": only " + MOST + " songs"); continue; }
                    try { OWN.put(name, ready(f)); seen.add(name); }
                    catch (Throwable x) { if (Thread.currentThread().isInterrupted()) return; bad.append("\n  ").append(name).append(": ").append(x.getMessage()); SKM4Sound.LOG.warn("[SKM4 sound] {} can't be played: {}", name, x.toString()); }
                }
                Files.createDirectories(added());
                try (Stream<Path> q = Files.list(added())) { files = q.filter(f -> f.getFileName().toString().endsWith(".skm")).sorted().toList(); }
                for (Path f : files) {
                    try { Kept k = load(f, 0, 0); if (k == null) throw new IOException("not a song of this mod"); OWN.put(k.name + ".skm", k.all); seen.add(k.name + ".skm"); }
                    catch (IOException x) { bad.append("\n  added/").append(f.getFileName()).append(": ").append(x.getMessage()); }
                }
            } catch (IOException x) { bad.append("\n  ").append(x.getMessage()); }
            synchronized (OWN) { OWN.keySet().removeIf(n -> !seen.contains(n)); }
            report = seen.size() + " own songs ready" + (bad.isEmpty() ? "" : "; not playable:" + bad);
            SKM4Sound.LOG.info("[SKM4 sound] {}", report);
        });
    }

    private static byte[][] ready(Path f) throws Exception {
        long size = Files.size(f), time = Files.getLastModifiedTime(f).toMillis();
        Path kept = folder().resolveSibling("ready").resolve(f.getFileName() + ".skm");
        if (Files.isRegularFile(kept)) try { Kept k = load(kept, size, time); if (k != null) return k.all; } catch (IOException x) { SKM4Sound.LOG.warn("[SKM4 sound] {} is damaged and is made again", kept.getFileName()); }
        byte[][] all = Pieces.read(f);
        write(kept, "", all, size, time);
        return all;
    }
    private static void write(Path to, String name, byte[][] all, long size, long time) throws IOException {
        Files.createDirectories(to.getParent());
        Path part = to.resolveSibling(to.getFileName() + ".part");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(part)))) { out.writeInt(MARK); out.writeLong(size); out.writeLong(time); out.writeUTF(name); out.writeInt(all.length); for (byte[] b : all) { out.writeShort(b.length); out.write(b); } }
        Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
    }
    /** The pieces out of a kept file, or null when it belongs to another version of the song. */
    private static Kept load(Path kept, long size, long time) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(kept)))) {
            if (in.readInt() != MARK || in.readLong() != size || in.readLong() != time) return null;
            String name = in.readUTF();
            int n = in.readInt();
            if (n < 1 || n > Pieces.LONGEST * SECOND) throw new IOException("wrong length");
            byte[][] all = new byte[n][];
            for (int i = 0; i < n; i++) { all[i] = new byte[in.readUnsignedShort()]; in.readFully(all[i]); }
            return new Kept(name, all);
        }
    }

    // ---- songs that are added at the console ----
    private static final class Coming { final int job; final String name; final byte[][] all; int got; Coming(int job, String name, int total) { this.job = job; this.name = name; all = new byte[total][]; } }
    private static final Map<UUID, Coming> COMING = new HashMap<>();
    static void forget(UUID who) { COMING.remove(who); }

    /** The next pieces of a song from a member of the staff. Every answer lets the game send more. */
    static void add(ServerPlayer p, Net.Add m) {
        Coming c = COMING.get(p.getUUID());
        if (m.first() == 0) {
            String name = Pieces.name(m.name());
            if (name.isEmpty() || m.total() < SECOND || m.total() > Pieces.LONGEST * SECOND) { answer(p, m.job(), 0, m.total(), "this song can't be added"); return; }
            if (OWN.size() >= MOST && !OWN.containsKey(name + ".skm")) { answer(p, m.job(), 0, m.total(), "there are already " + MOST + " songs"); return; }
            COMING.put(p.getUUID(), c = new Coming(m.job(), name, m.total()));
        }
        if (c == null || m.job() != c.job || m.first() != c.got || m.frames().isEmpty() || c.got + m.frames().size() > c.all.length || m.frames().stream().anyMatch(b -> b.length == 0 || b.length > Pieces.LARGEST)) { COMING.remove(p.getUUID()); answer(p, m.job(), 0, m.total(), "it broke off"); return; }
        for (byte[] b : m.frames()) c.all[c.got++] = b;
        if (c.got < c.all.length) { answer(p, m.job(), c.got, c.all.length, ""); return; }
        COMING.remove(p.getUUID());
        Coming done = c;
        MinecraftServer s = p.server;
        SKM4Sound.LOG.info("[SKM4 sound] {} adds the song {} ({} s)", p.getScoreboardName(), c.name, c.all.length / SECOND);
        worker().execute(() -> {
            String bad = "";
            try {
                // Everything is played once in silence, so that a broken song never reaches the players.
                OpusDecoder d = Voice.api.createDecoder();
                try { for (byte[] b : done.all) if (d.decode(b).length != Pieces.FRAME) throw new IOException("the song is damaged"); } finally { d.close(); }
                write(file(done.name), done.name, done.all, 0, 0);
                OWN.put(done.name + ".skm", done.all);
                report = OWN.size() + " own songs ready";
            } catch (Throwable x) { bad = "the song is damaged"; SKM4Sound.LOG.warn("[SKM4 sound] {} could not be added", done.name, x); }
            String why = bad;
            s.execute(() -> { answer(p, done.job, why.isEmpty() ? done.all.length : 0, done.all.length, why); if (why.isEmpty() && !p.hasDisconnected()) PacketDistributor.sendToPlayer(p, new Net.Songs(tracks(s))); });
        });
    }
    private static void answer(ServerPlayer p, int job, int got, int total, String problem) { if (!p.hasDisconnected()) PacketDistributor.sendToPlayer(p, new Net.Added(job, got, total, problem)); }
    /** Only songs that were added at a console can go this way; files in the folder music belong to whoever put them there. */
    static void delete(ServerPlayer p, String id) {
        String n = id.startsWith("own:") ? id.substring(4) : "";
        if (!n.endsWith(".skm") || OWN.remove(n) == null) return;
        report = OWN.size() + " own songs ready";
        SKM4Sound.LOG.info("[SKM4 sound] {} deletes the song {}", p.getScoreboardName(), n);
        worker().execute(() -> { try { Files.deleteIfExists(file(n.substring(0, n.length() - 4))); } catch (IOException x) { SKM4Sound.LOG.warn("[SKM4 sound] {} could not be deleted", n, x); } });
        PacketDistributor.sendToPlayer(p, new Net.Songs(tracks(p.server)));
    }

    static List<Net.Track> tracks(MinecraftServer s) {
        List<Net.Track> all = new ArrayList<>();
        synchronized (OWN) { OWN.forEach((n, f) -> all.add(new Net.Track("own:" + n, n.replaceFirst("\\.[^.]+$", ""), f.length / SECOND, true))); }
        s.registryAccess().registryOrThrow(Registries.JUKEBOX_SONG).holders().sorted(Comparator.comparing((net.minecraft.core.Holder.Reference<net.minecraft.world.item.JukeboxSong> h) -> h.value().lengthInSeconds() > 3600).thenComparing(h -> !h.key().location().getNamespace().equals("minecraft")).thenComparing(h -> h.value().description().getString(), String.CASE_INSENSITIVE_ORDER)).forEach(h -> {
            if (all.size() < 500) all.add(new Net.Track(h.key().location().toString(), cut(h.value().description().getString()), Math.round(h.value().lengthInSeconds()), false));
        });
        return all;
    }
    private static String cut(String t) { return t.length() > 60 ? t.substring(0, 60) : t; }
    /** By number or by name; for the command also by the beginning of a name. */
    static Net.Track find(MinecraftServer s, String id) {
        List<Net.Track> all = tracks(s);
        for (Net.Track t : all) if (t.id().equals(id)) return t;
        String q = id.toLowerCase(Locale.ROOT);
        for (Net.Track t : all) if (t.title().toLowerCase(Locale.ROOT).startsWith(q) || t.id().equals("minecraft:" + q)) return t;
        return null;
    }
    static byte[][] frames(String id) { return OWN.get(id.startsWith("own:") ? id.substring(4) : id); }
    /** The sound event of a disc. */
    static String sound(String id) {
        MinecraftServer s = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        ResourceLocation at = ResourceLocation.tryParse(id);
        var song = s == null || at == null ? null : s.registryAccess().registryOrThrow(Registries.JUKEBOX_SONG).get(at);
        return song == null ? "" : song.soundEvent().value().getLocation().toString();
    }
}
