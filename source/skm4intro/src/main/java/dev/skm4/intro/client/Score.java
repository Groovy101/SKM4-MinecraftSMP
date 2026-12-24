package dev.skm4.intro.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** The music and the sounds. The music is the game's own "Creator" by Lena Raine, played from the player's files. */
public final class Score {
    private static Music music;

    private static final class Music extends AbstractTickableSoundInstance {
        private int fade = -1;

        Music() {
            super(SoundEvents.MUSIC_DISC_CREATOR.value(), SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            attenuation = Attenuation.NONE;
            relative = true;
            volume = 1;
        }

        @Override public void tick() {
            if (fade < 0) return;
            volume = Math.max(0.001F, 1 - ++fade / 70F);
            if (fade > 70) stop();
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

    /** A sound at a place in the scene. The ears are at the camera. */
    public static void sound(SoundEvent s, Vec3 at, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(s, SoundSource.NEUTRAL, volume, pitch, RandomSource.create(), at.x, at.y, at.z));
    }
}
