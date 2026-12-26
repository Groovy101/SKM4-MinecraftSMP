package dev.skm4.intro.client;

import dev.skm4.intro.SKM4Intro;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The music and the sounds. The music is by Scott Buckley (CC BY 4.0, sounds/film_license.txt): "The Great Sea", and for the fight a passage of "Goliath".
 * It is one file, cut to the scenes of the film with the dragon. Without the dragon the scenes are others, and the game's own "Aria Math" by C418 plays, from the player's files.
 */
public final class Score {
    /** One beat of the song in seconds: 84 beats a minute. */
    static final float BEAT = 60 / 84F;
    /** The sound needs a moment to begin, so that much is left out. */
    private static final float LAG = 0.08F;
    /** Aria Math: the film starts with the song's first phrase, which is its thirteenth beat. It is a quiet recording, this is as loud as it can be without crackling. */
    private static final float START = 12 * BEAT, LOUDER = 1.5F;
    /** Aria Math in the scene in the dark: the music steps back, and is there again when the land lets go of its blocks. */
    private static final float DARK = 64.88F, DROP = 81.41F, LOW = 0.42F;
    /** All after the scene with the fight and the farm comes so much later, see Life.more(). */
    static float later;
    /** Whether the film is the one that its own music was cut to. */
    static boolean own;
    /** Its name in sounds.json. */
    static String song = "film";
    private static Music music;

    private static final class Music extends AbstractTickableSoundInstance {
        private int fade = -1;
        private float loud = 1;

        Music() {
            super(SoundEvent.createVariableRangeEvent(SKM4Intro.id(song)), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            attenuation = Attenuation.NONE;
            relative = true;
            volume = 1;
        }

        @Override public void tick() {
            if (fade < 0) { volume = loud = own ? 1 : level(Intro.time()); return; }
            volume = Math.max(0.001F, loud * (1 - ++fade / 70F));
            if (fade > 70) stop();
        }

        @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
            return buffers.getStream(sound.getPath(), looping).thenApplyAsync(s -> {
                try {
                    return own ? new Cue(s, LAG, 1) : new Cue(s, START + LAG, LOUDER);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }, Util.nonCriticalIoPool());
        }
    }

    static float level(float t) {
        t -= later;
        return Mth.lerp(Ease.window(t, DARK - 0.3F, DARK + 1.2F, DROP - 0.25F, DROP), 1, LOW);
    }

    /** The song from a moment on, and louder. */
    private static final class Cue implements AudioStream {
        private final AudioStream song;
        private final float loud;
        /** What was read too much on the way to the beginning. */
        private ByteBuffer rest;

        Cue(AudioStream song, float from, float loud) throws IOException {
            this.song = song;
            this.loud = loud;
            AudioFormat f = song.getFormat();
            int skip = Math.round(from * f.getSampleRate()) * f.getFrameSize();
            while (skip > 0) {
                ByteBuffer b = song.read(65536);
                int n = b.remaining();
                if (n == 0) break;
                if (n > skip) { b.position(b.position() + skip); rest = b.slice().order(b.order()); }
                skip -= n;
            }
        }

        @Override public AudioFormat getFormat() { return song.getFormat(); }

        @Override public ByteBuffer read(int size) throws IOException {
            ByteBuffer b = rest != null ? rest : song.read(size);
            rest = null;
            if (loud == 1 || getFormat().getSampleSizeInBits() != 16) return b;
            for (int i = b.position(); i + 1 < b.limit(); i += 2) b.putShort(i, (short) Mth.clamp(Math.round(b.getShort(i) * loud), Short.MIN_VALUE, Short.MAX_VALUE));
            return b;
        }

        @Override public void close() throws IOException {
            rest = null;
            song.close();
        }
    }

    private Score() {}

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.getMusicManager().stopPlaying();
        mc.getSoundManager().stop(null, SoundSource.MUSIC);
        mc.getSoundManager().play(music = new Music());
    }

    static void fade() { if (music != null && music.fade < 0) music.fade = 0; }

    static void cut() { if (music != null) Minecraft.getInstance().getSoundManager().stop(music); music = null; }

    /** A sound that is simply there, not at a place. */
    public static void sound(SoundEvent s, float pitch, float volume) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume)); }

    /** One sound that is as loud as the music would be. */
    static void sample(SoundEvent s) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(s.getLocation(), SoundSource.MUSIC, 1, 1, RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /** A sound at a place in the scene. The ears are at the camera. */
    public static void sound(SoundEvent s, Vec3 at, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(s, SoundSource.NEUTRAL, volume, pitch, RandomSource.create(), at.x, at.y, at.z));
    }
}
