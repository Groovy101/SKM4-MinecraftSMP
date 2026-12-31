package dev.skm4.sound.client;

import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.audiochannel.ClientLocationalAudioChannel;
import dev.skm4.sound.Net;
import dev.skm4.sound.SKM4Sound;
import dev.skm4.sound.Sound;
import dev.skm4.sound.Voice;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Plays every voice and every song at the places of the speakers, so that Sound Physics gives each speaker its room.
 * The voice chat's threads only hand the samples over: playing from inside its event could lock it up while it closes. One thread of this mod does the rest.
 */
final class Out implements Voice.Game {
    private static volatile VoicechatClientApi api;
    private static final ThreadPoolExecutor WORK = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingDeque<>(200), r -> { Thread t = new Thread(r, "SKM4 Sound speakers"); t.setDaemon(true); return t; }, new ThreadPoolExecutor.DiscardPolicy());
    /** Only on that thread: the sound of one source at one speaker each. */
    private static final Map<UUID, Map<Net.Speaker, Horn>> PLAYING = new HashMap<>();
    private static final class Horn { final ClientLocationalAudioChannel channel; float gain = -1; Horn(ClientLocationalAudioChannel c) { channel = c; } }
    /** When somebody last talked in a zone (-1: everywhere). Music steps back then. */
    private static final Map<Integer, Long> TALKED = new java.util.concurrent.ConcurrentHashMap<>();

    static boolean ready() { VoicechatClientApi a = api; return a != null && !a.isDisconnected() && !a.isDisabled(); }
    static VoicechatClientApi api() { return api; }
    static boolean talking(int zone) { long now = System.currentTimeMillis(); return now - TALKED.getOrDefault(zone, 0L) < 700 || now - TALKED.getOrDefault(-1, 0L) < 700; }

    @Override public void connected(VoicechatClientApi a, boolean yes) { api = yes ? a : null; WORK.execute(PLAYING::clear); }

    /** A piece of a voice from the server. Gives back silence of the same length: the voice comes out of the speakers instead. An empty piece is the end. */
    @Override public short[] heard(UUID id, int zone, short[] sound) {
        short[] copy = sound == null ? new short[0] : sound.clone();
        if (copy.length > 0) TALKED.put(zone, System.currentTimeMillis());
        WORK.execute(() -> play(id, zone, copy, Speakers.mic(zone), Voice.TALK));
        return new short[copy.length];
    }
    static void song(UUID id, int zone, short[] sound, float volume) { WORK.execute(() -> play(id, zone, sound, volume, Voice.MUSIC)); }
    static void end(UUID id) { WORK.execute(() -> { Map<Net.Speaker, Horn> m = PLAYING.remove(id); if (m != null) for (Horn h : m.values()) h.channel.play(new short[0]); }); }
    static void forget() { WORK.execute(PLAYING::clear); }

    private static void play(UUID id, int zone, short[] sound, float volume, String category) {
        try {
            VoicechatClientApi a = api;
            if (a == null) return;
            if (sound.length == 0) { Map<Net.Speaker, Horn> m = PLAYING.remove(id); if (m != null) for (Horn h : m.values()) h.channel.play(sound); return; }
            List<Net.Speaker> now = Speakers.near.getOrDefault(zone, List.of());
            Map<Net.Speaker, Horn> horns = PLAYING.computeIfAbsent(id, k -> new HashMap<>());
            for (Net.Speaker s : now) {
                Horn h = horns.get(s);
                if (h == null) {
                    ClientLocationalAudioChannel c = a.createLocationalAudioChannel(new UUID(id.getMostSignificantBits() ^ s.at().asLong(), id.getLeastSignificantBits()), a.createPosition(s.at().getX() + .5, s.at().getY() + .5, s.at().getZ() + .5));
                    c.setCategory(category);
                    c.setDistance(Speakers.range(s.zone()));
                    horns.put(s, h = new Horn(c));
                }
                float to = volume * s.volume() / 100F;
                h.channel.play(Sound.louder(sound, h.gain < 0 ? to : h.gain, to));
                h.gain = to;
            }
            for (Iterator<Map.Entry<Net.Speaker, Horn>> i = horns.entrySet().iterator(); i.hasNext(); ) { var e = i.next(); if (!now.contains(e.getKey())) { e.getValue().channel.play(new short[0]); i.remove(); } }
        } catch (RuntimeException x) { SKM4Sound.LOG.warn("[SKM4 sound] A speaker failed", x); PLAYING.remove(id); }
    }
}
