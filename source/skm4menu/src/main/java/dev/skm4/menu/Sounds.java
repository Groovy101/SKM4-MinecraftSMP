package dev.skm4.menu;

import dev.skm4.menu.stage.Show;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** Short and quiet: a tick when the mouse comes onto a button, wood when it goes down and up, the school bell for Join. */
final class Sounds {
    private static long lastTick;

    private Sounds() {}

    private static void play(SoundEvent e, float pitch, float volume) { if (Settings.sounds) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, volume)); }

    static void over() {
        long now = System.nanoTime();
        if (now - lastTick < 70_000_000L) return;
        lastTick = now;
        play(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.9F, .11F);
    }
    static void down() { play(SoundEvents.WOODEN_BUTTON_CLICK_ON, .95F, .5F); }
    static void up(String id) {
        play(SoundEvents.WOODEN_BUTTON_CLICK_OFF, 1.15F, .4F);
        if (id.equals("join") || id.equals("again")) play(SoundEvents.BELL_BLOCK, 1.15F, .45F);
    }

    static void scene(Show.Cue c) {
        switch (c) {
            case DOOR -> play(SoundEvents.WOODEN_DOOR_OPEN, .85F, .45F);
            case SLAM -> play(SoundEvents.WOODEN_DOOR_CLOSE, .7F, .6F);
            case WHOOSH -> play(SoundEvents.PHANTOM_FLAP, .75F, .13F);
            case LAND -> play(SoundEvents.PLAYER_SMALL_FALL, .9F, .4F);
            case STEP -> {}
        }
    }
}
