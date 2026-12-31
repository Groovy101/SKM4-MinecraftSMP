package dev.skm4.sound.client;

import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;
import dev.skm4.sound.Net;
import dev.skm4.sound.SKM4Sound;
import dev.skm4.sound.Sound;
import it.unimi.dsi.fastutil.shorts.ShortArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The songs that run in this game. A song of the game comes out of the game's own files, one from the server's folder out of the parts that arrive ahead of
 * time. One thread hands 20 ms after 20 ms to {@link Out}, by the clock; when it is late it leaves something out, it never hurries.
 */
final class Tape {
    private static final int FRAME = 960, LEAD = 3;
    private static final Map<Integer, Tape> TAPES = new ConcurrentHashMap<>();
    private static Thread thread;

    private volatile Net.Playing song;
    private final UUID id = new UUID(0x534B4D344D555349L, System.nanoTime());
    private volatile long began;                                  // milliseconds of this computer's clock
    private final ResourceLocation file;
    /** From the server, waiting for their time. */
    private final Map<Integer, byte[]> parts = new ConcurrentHashMap<>();
    // Only on the thread of the tapes:
    private int next = -1;
    private float gain;
    private OpusDecoder opus;
    private JOrbisAudioStream ogg;
    private short[] pool = new short[0];
    private int used, oggFrame, base;                             // base: where the present round of an endless song began
    private boolean broken;
    private volatile boolean over;

    private Tape(Net.Playing song, ResourceLocation file) { this.song = song; this.file = file; began = now() - song.at(); }
    private static long now() { return System.nanoTime() / 1_000_000; }

    static Net.Playing state(int zone) { Tape t = TAPES.get(zone); return t == null ? null : t.song; }
    static int at(int zone) { Tape t = TAPES.get(zone); return t == null ? 0 : t.song.paused() ? t.song.at() : (int) Math.min(t.song.length(), now() - t.began); }

    static void playing(Net.Playing m) {
        Tape old = TAPES.get(m.zone());
        if (m.song() == 0) { if (old != null) { TAPES.remove(m.zone()); old.over = true; } return; }
        // The same song, only paused, going on or switched to "again and again": the tape stays, nothing is read twice.
        if (old != null && old.song.song() == m.song()) { old.began = now() - m.at(); old.song = m; return; }
        ResourceLocation file = null;
        if (!m.sound().isEmpty()) {
            WeighedSoundEvents w = Minecraft.getInstance().getSoundManager().getSoundEvent(ResourceLocation.parse(m.sound()));
            var s = w == null ? null : w.getSound(RandomSource.create());
            if (s != null) file = s.getPath();
        }
        Tape n = new Tape(m, file);
        TAPES.put(m.zone(), n);
        if (old != null) old.over = true;
        synchronized (TAPES) { if (thread == null || !thread.isAlive()) { thread = new Thread(Tape::run, "SKM4 Sound music"); thread.setDaemon(true); thread.start(); } }
    }
    static void part(Net.Part m) {
        Tape t = TAPES.get(m.zone());
        if (t == null || t.song.song() != m.song()) return;
        for (int i = 0; i < m.frames().size(); i++) t.parts.put(m.first() + i, m.frames().get(i));
    }
    static void forget() { TAPES.values().forEach(t -> t.over = true); TAPES.clear(); }

    private static void run() {
        List<Tape> mine = new java.util.ArrayList<>();
        try {
            while (true) {
                for (Tape t : TAPES.values()) if (!mine.contains(t)) mine.add(t);
                for (var i = mine.iterator(); i.hasNext(); ) { Tape t = i.next(); if (t.over) { t.close(); i.remove(); } else t.turn(); }
                synchronized (TAPES) { if (mine.isEmpty() && TAPES.isEmpty()) { thread = null; return; } }
                Thread.sleep(10);
            }
        } catch (InterruptedException x) { mine.forEach(Tape::close); }
    }

    private void turn() {
        if (broken) return;
        if (song.paused()) { if (next >= 0) { Out.end(id); next = -1; } return; }
        int zone = song.zone();
        if (Speakers.near.getOrDefault(zone, List.of()).isEmpty() || !Out.ready()) { if (next >= 0) { Out.end(id); next = -1; } return; }
        int due = (int) ((now() - began) / 20) + LEAD;
        if (next < 0 || due - next > 25) {
            next = Math.max(0, due - LEAD);
            // A few pieces were already read ahead: go on behind them instead of reading the file again.
            if (ogg != null && next - base < oggFrame && oggFrame + base - next < 20) next = oggFrame + base;
        }
        parts.keySet().removeIf(k -> k < next - 5);
        try {
            while (next < due) {
                if ((long) next * 20 >= song.length()) { if (gain >= 0) { Out.end(id); gain = -1; } return; }
                short[] f = song.sound().isEmpty() ? fromServer(next) : fromGame(next);
                next++;
                if (f == null) continue;
                // While somebody talks here the music goes down to a third, and it comes back slowly.
                float to = Speakers.music(zone) * (Out.talking(zone) ? .3F : 1);
                gain = gain < 0 ? to : gain + (to - gain) * (to < gain ? .12F : .03F);
                Out.song(id, zone, f, gain);
            }
        } catch (Exception x) { broken = true; Out.end(id); SKM4Sound.LOG.warn("[SKM4 sound] {} can't be played", song.title(), x); }
    }

    private short[] fromServer(int frame) {
        byte[] b = parts.remove(frame);
        VoicechatClientApi api = Out.api();
        if (api == null) return null;
        if (opus == null) { if (b == null) return null; opus = api.createDecoder(); }
        // Not here in time: the decoder makes something up that fits.
        return b == null ? opus.decode(null) : opus.decode(b);
    }

    private short[] fromGame(int at) throws IOException {
        int frame = at - base;
        if (frame < 0) { base = 0; frame = at; }
        if (file == null) { broken = true; return null; }
        if (ogg == null || frame < oggFrame) { if (ogg != null) ogg.close(); ogg = new JOrbisAudioStream(Minecraft.getInstance().getResourceManager().open(file)); pool = new short[0]; used = 0; oggFrame = 0; }
        boolean endless = song.length() > 3_600_000;
        while (true) {
            if (pool.length - used < FRAME) {
                // About a second at once: the change of the rate then has few seams.
                int channels = ogg.getFormat().getChannels(); float rate = ogg.getFormat().getSampleRate();
                ShortArrayList raw = new ShortArrayList();
                boolean more = true;
                while (more && raw.size() < rate * channels) more = ogg.readChunk(v -> raw.add(Sound.clip(v * 32767)));
                if (raw.isEmpty()) {
                    if (!endless || oggFrame == 0) return null;
                    // Rain and the like go round and round; whoever comes late skips the whole rounds at once.
                    base += oggFrame * Math.max(1, (at - base) / oggFrame);
                    ogg.close(); ogg = null;
                    return fromGame(at);
                }
                short[] fresh = Sound.mono48(raw.elements(), raw.size(), channels, rate), all = new short[pool.length - used + fresh.length];
                System.arraycopy(pool, used, all, 0, pool.length - used);
                System.arraycopy(fresh, 0, all, pool.length - used, fresh.length);
                pool = all; used = 0;
                if (pool.length < FRAME) return null;
            }
            if (oggFrame++ < frame) { used += FRAME; continue; }
            short[] out = java.util.Arrays.copyOfRange(pool, used, used + FRAME);
            used += FRAME;
            return out;
        }
    }

    private void close() {
        Out.end(id);
        if (opus != null) opus.close();
        try { if (ogg != null) ogg.close(); } catch (IOException ignored) {}
        opus = null; ogg = null;
    }
}
