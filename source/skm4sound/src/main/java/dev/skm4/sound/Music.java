package dev.skm4.sound;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The songs of the zones. A song of the game is only named, each game plays it from its own files. A song from the server's folder is sent over the
 * normal connection some seconds ahead, to everybody near a speaker. Main thread only.
 */
final class Music {
    private Music() {}
    private static final int AHEAD = 6;                     // seconds sent before their time

    private static final class Song {
        final int number; final Net.Track track; final byte[][] frames;       // frames: null for a song of the game
        long began; int stopped; boolean paused, repeat;                      // milliseconds; stopped: where a paused song stands
        final Map<UUID, Integer> sent = new HashMap<>();                      // the next frame for each listener
        Song(int number, Net.Track track, byte[][] frames) { this.number = number; this.track = track; this.frames = frames; }
        int at() { return paused ? stopped : (int) (now() - began); }
        int length() { return frames != null ? frames.length * 20 : track.seconds() * 1000; }
    }
    private static final Map<Integer, Song> SONGS = new HashMap<>();
    private static int count;
    private static long now() { return System.nanoTime() / 1_000_000; }

    static boolean play(MinecraftServer s, Zones.Zone z, String id) {
        Net.Track t = Library.find(s, id);
        if (t == null || Zones.of(s).off) return false;
        byte[][] frames = t.own() ? Library.frames(t.id()) : null;
        if (t.own() && frames == null) return false;
        Song old = SONGS.get(z.id), n = new Song(++count, t, frames);
        n.repeat = old != null && old.repeat;
        n.began = now();
        SONGS.put(z.id, n);
        tell(s, z.id);
        SKM4Sound.LOG.info("[SKM4 sound] {} plays {}", z.name, t.title());
        return true;
    }
    static void pause(MinecraftServer s, Zones.Zone z) {
        Song n = SONGS.get(z.id);
        if (n == null) return;
        if (n.paused) n.began = now() - n.stopped; else n.stopped = n.at();
        n.paused = !n.paused;
        n.sent.clear();
        tell(s, z.id);
    }
    static void stop(MinecraftServer s, Zones.Zone z) { if (SONGS.remove(z.id) != null) tell(s, z.id); }
    static void repeat(MinecraftServer s, Zones.Zone z) { Song n = SONGS.get(z.id); if (n != null) { n.repeat = !n.repeat; tell(s, z.id); } }
    /** The next or previous song of the same kind: own songs stay among themselves, so that a stream-safe evening stays one. */
    static void skip(MinecraftServer s, Zones.Zone z, int by) {
        Song n = SONGS.get(z.id);
        if (n == null) return;
        List<Net.Track> all = Library.tracks(s).stream().filter(t -> t.own() == n.track.own()).toList();
        int i = 0;
        while (i < all.size() && !all.get(i).id().equals(n.track.id())) i++;
        if (all.isEmpty() || !play(s, z, all.get(Math.floorMod(i + by, all.size())).id())) stop(s, z);
    }

    private static Net.Playing state(int zone) {
        Song n = SONGS.get(zone);
        return n == null ? new Net.Playing(zone, 0, "", "", 0, 0, false, false) : new Net.Playing(zone, n.number, n.frames != null ? "" : Library.sound(n.track.id()), n.track.title(), Math.max(0, n.at()), n.length(), n.paused, n.repeat);
    }
    private static void tell(MinecraftServer s, int zone) { PacketDistributor.sendToAllPlayers(state(zone)); }
    static void greet(ServerPlayer p) { for (int z : SONGS.keySet()) PacketDistributor.sendToPlayer(p, state(z)); }

    static void tick(MinecraftServer s) {
        if (SONGS.isEmpty() || s.getTickCount() % 10 != 0) return;
        Zones z = Zones.of(s);
        for (int id : List.copyOf(SONGS.keySet())) {
            Song n = SONGS.get(id);
            Zones.Zone q = z.zones.get(id);
            if (q == null) { SONGS.remove(id); tell(s, id); continue; }
            if (n.paused) continue;
            if (n.at() >= n.length() + 500) { if (n.repeat) play(s, q, n.track.id()); else skip(s, q, 1); continue; }
            if (n.frames == null) continue;
            int now = n.at() / 20;
            for (ServerPlayer p : s.getPlayerList().getPlayers()) {
                if (!z.hears(p, id, 1, 16)) { n.sent.remove(p.getUUID()); continue; }
                int next = Math.max(n.sent.getOrDefault(p.getUUID(), now), now);
                // At most two seconds of song at a time, so that a slow line keeps room for the game.
                for (int k = 0; k < 2 && next < n.frames.length && next < now + AHEAD * Library.SECOND; k++) {
                    int end = Math.min(next + Library.SECOND, n.frames.length);
                    PacketDistributor.sendToPlayer(p, new Net.Part(id, n.number, next, List.of(n.frames).subList(next, end)));
                    next = end;
                }
                n.sent.put(p.getUUID(), next);
            }
        }
    }

    static void clear() { SONGS.clear(); }
    static void silence(MinecraftServer s) { for (int id : List.copyOf(SONGS.keySet())) { SONGS.remove(id); tell(s, id); } }
    static String report(MinecraftServer s) {
        StringBuilder b = new StringBuilder();
        SONGS.forEach((id, n) -> b.append("\n  ").append(Zones.of(s).zones.get(id).name).append(": ").append(n.track.title()).append(", ").append(n.at() / 1000).append(" of ").append(n.length() / 1000).append(" s").append(n.paused ? ", paused" : "").append(n.repeat ? ", again and again" : "").append(n.frames == null ? "" : ", sent to " + n.sent.size()));
        return b.isEmpty() ? "\n  none" : b.toString();
    }
}
