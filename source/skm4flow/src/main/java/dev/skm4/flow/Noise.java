package dev.skm4.flow;

import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** What the winds sound like. All of the game's own sounds. */
final class Noise {
    private Noise() {}

    /** Plays a sound at its place, or in a menu. */
    interface At {
        void play(SoundEvent s, float loud, float pitch);
        default void play(Holder<SoundEvent> s, float loud, float pitch) { play(s.value(), loud, pitch); }
    }

    static At at(net.minecraft.world.phys.Vec3 p) {
        return (s, loud, pitch) -> net.minecraft.client.Minecraft.getInstance().level.playLocalSound(p.x, p.y + 1, p.z, s, SoundSource.PLAYERS, loud, pitch, false);
    }

    /** While it gathers, once in every tick t from 0 on. */
    static void gather(Style s, int t, At at) {
        if (t == 0) switch (s) {
            case BUBBLES -> at.play(SoundEvents.BUCKET_EMPTY, 0.6F, 1.1F);
            case CODEFALL -> at.play(SoundEvents.BEACON_ACTIVATE, 0.45F, 1.7F);
            case DRAGONFIRE -> at.play(SoundEvents.FIRECHARGE_USE, 0.6F, 0.7F);
            case THUNDER -> at.play(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.12F, 0.7F);
            case KITES -> at.play(SoundEvents.PHANTOM_FLAP, 0.6F, 1.1F);
            default -> at.play(SoundEvents.BREEZE_WHIRL, 0.7F, s == Style.SANDSTORM ? 0.8F : 1.1F);
        }
        switch (s) {
            case SANDSTORM -> { if (t % 3 == 0) at.play(SoundEvents.SAND_STEP, 0.5F, 0.8F + t * 0.02F); }
            case PAPERS -> { if (t % 4 == 1) at.play(SoundEvents.BOOK_PAGE_TURN, 0.7F, 0.9F + t * 0.015F); }
            case BUBBLES -> { if (t % 6 == 3) at.play(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 0.6F, 0.9F + t * 0.02F); if (t == 12) at.play(SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, 0.6F, 1.3F); }
            case CODEFALL -> { if (t % 2 == 0) at.play(SoundEvents.NOTE_BLOCK_BIT, 0.22F, new float[] {0.7F, 1.05F, 0.84F, 1.41F, 1.19F}[t * 7 % 5]); }
            case DRAGONFIRE -> { if (t % 7 == 4) at.play(SoundEvents.BLAZE_BURN, 0.5F, 0.9F + t * 0.02F); }
            case THUNDER -> { if (t == 14 || t == 18 || t == 22) at.play(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.25F, 1.7F); if (t == 26 || t == 29 || t == 32) at.play(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5F, 1.2F); }
            case KITES -> { if (t == 10 || t == 20 || t == 30) at.play(SoundEvents.PHANTOM_FLAP, 0.4F, 1.3F); }
            case ANGPAU -> { if (t > 9 && t < 32 && t % 2 == 0) at.play(SoundEvents.FIREWORK_ROCKET_BLAST, 0.18F, 1.8F); }
            case KETUPAT -> { if (t % 3 == 2 && t < 30) at.play(SoundEvents.BAMBOO_WOOD_PLACE, 0.5F, 0.9F + t * 0.025F); }
            default -> {}
        }
        if (t % 4 == 0 && t >= 16) at.play(SoundEvents.AMETHYST_BLOCK_CHIME, s == Style.PETALS || s == Style.FIREFLIES ? 0.35F : 0.2F, 0.9F + 0.9F * t / Bodies.GATHER);
    }

    /** They stand there. */
    static void pop(Style s, At at) {
        at.play(SoundEvents.CHICKEN_EGG, 0.8F, 1.3F);
        at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 1.6F);
        switch (s) {
            case SANDSTORM -> at.play(SoundEvents.SAND_BREAK, 1, 0.8F);
            case FIREFLIES -> at.play(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8F, 1.6F);
            case PAPERS -> at.play(SoundEvents.BOOK_PUT, 1, 0.9F);
            case DRAGONFIRE -> { at.play(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.6F, 0.8F); at.play(SoundEvents.FIRECHARGE_USE, 0.6F, 1.1F); }
            case THUNDER -> at.play(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.4F, 1.1F);
            case BUBBLES -> { at.play(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1, 0.8F); at.play(SoundEvents.PLAYER_SPLASH, 0.25F, 1.5F); }
            case KITES -> at.play(SoundEvents.WOOL_BREAK, 0.9F, 1.3F);
            case ANGPAU -> { at.play(SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.8F, 1.1F); at.play(SoundEvents.CHAIN_PLACE, 0.9F, 1.6F); }
            case KETUPAT -> at.play(SoundEvents.FIRECHARGE_USE, 0.35F, 1.5F);
            case CODEFALL -> at.play(SoundEvents.BEACON_POWER_SELECT, 0.6F, 1.6F);
            default -> at.play(SoundEvents.CHERRY_LEAVES_BREAK, 1, 0.9F);
        }
    }
}
