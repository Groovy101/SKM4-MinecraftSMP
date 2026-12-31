package dev.skm4.sound;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatClientApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.ClientVoicechatConnectionEvent;
import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.LocationalSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.SoundPacketEvent;
import de.maxhenkel.voicechat.api.events.StaticSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStoppedEvent;

import java.util.UUID;

/**
 * The connection to Simple Voice Chat, on the server and in the game. Its events come on its own threads.
 * A voice travels once to each listener, as a sound without a place. Its number says zone and purpose, so the game needs no second message to understand it.
 */
@ForgeVoicechatPlugin
public final class Voice implements VoicechatPlugin {
    /** The first half of every sound number of this mod: "SKM4" and the zone. */
    private static final long MARK = 0x534B4D34L << 32;
    public static final String TALK = "skm_speakers", MUSIC = "skm_music";
    static volatile VoicechatServerApi server;
    /** For turning songs into pieces; there on both sides as soon as the voice chat has started its plugins. */
    static volatile VoicechatApi api;

    /** The game's side, set by the client package. */
    public interface Game { void connected(VoicechatClientApi api, boolean yes); short[] heard(UUID id, int zone, short[] sound); }
    public static volatile Game game;

    static UUID number(int zone, long count) { return new UUID(MARK | (zone + 1), count); }
    static boolean ours(UUID id) { return (id.getMostSignificantBits() & 0xFFFFFFFF00000000L) == MARK; }
    static int zone(UUID id) { return (int) (id.getMostSignificantBits() & 0xFFFF) - 1; }

    @Override public String getPluginId() { return SKM4Sound.MODID; }

    @Override public void registerEvents(EventRegistration e) {
        e.registerEvent(VoicechatServerStartedEvent.class, q -> {
            server = q.getVoicechat();
            server.registerVolumeCategory(server.volumeCategoryBuilder().setId(TALK).setName("SKM4 speakers").setDescription("Voices and announcements from the speakers").build());
            server.registerVolumeCategory(server.volumeCategoryBuilder().setId(MUSIC).setName("SKM4 music").setDescription("Music from the speakers. Turn it down before you stream").build());
        });
        e.registerEvent(VoicechatServerStoppedEvent.class, q -> server = null);
        e.registerEvent(MicrophonePacketEvent.class, q -> { if (q.getSenderConnection() != null) Live.spoken(q.getSenderConnection().getPlayer().getUuid(), q.getPacket().getOpusEncodedData()); });
        // Whoever hears a voice from the speakers does not get it a second time from the mouth: the two would arrive a moment apart, like an echo.
        e.registerEvent(EntitySoundPacketEvent.class, Voice::twice);
        e.registerEvent(StaticSoundPacketEvent.class, Voice::twice);
        e.registerEvent(LocationalSoundPacketEvent.class, Voice::twice);

        e.registerEvent(ClientVoicechatConnectionEvent.class, q -> { Game g = game; if (g != null) g.connected(q.getVoicechat(), q.isConnected()); });
        e.registerEvent(ClientReceiveSoundEvent.StaticSound.class, q -> { Game g = game; if (g != null && ours(q.getId())) q.setRawAudio(g.heard(q.getId(), zone(q.getId()), q.getRawAudio())); });
    }
    private static void twice(SoundPacketEvent<?> q) {
        if (q.getSenderConnection() != null && q.getReceiverConnection() != null && Live.gets(q.getSenderConnection().getPlayer().getUuid(), q.getReceiverConnection().getPlayer().getUuid())) q.cancel();
    }
    @Override public void initialize(VoicechatApi a) { api = a; }
}
