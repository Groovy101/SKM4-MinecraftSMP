package dev.skm4.intro.client.scene.life;

import dev.skm4.intro.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/** One of the five little pictures. t counts from its own beginning, b is the same in beats (there are eight, unless it says otherwise in length()). */
public abstract class Part {
    public static final float LENGTH = 2 * Film.BAR;
    protected static final float BEAT = Moves.BEAT;

    /** A sound at a moment of the film, at a place that is only known later. */
    public interface Cues { void at(float beat, Runnable what); }

    /** The pupils that all parts share. Every part uses other ones first, so that they look like many. */
    public static final class Pupils {
        public final Actor aiman, balqis, chong, devi, ezra, farah, hakim;

        public Pupils(Cast c) {
            aiman = c.actor("pupil_a", false);
            balqis = c.actor("pupil_b", true);
            chong = c.actor("pupil_c", false);
            devi = c.actor("pupil_d", true);
            ezra = c.actor("pupil_e", false);
            farah = c.actor("pupil_f", true);
            hakim = c.actor("pupil_g", false);
        }

        public Actor[] all() { return new Actor[] {aiman, balqis, chong, devi, ezra, farah, hakim}; }
    }

    protected Set set;
    protected Shot shot;

    /** In seconds. Always whole beats of the song (BAR / 3). */
    public float length() { return LENGTH; }
    /** When its word comes and goes. */
    public float wordIn() { return 0.25F; }
    public float wordOut() { return 2.6F; }

    /** Makes the picture brighter where trees keep the light away. */
    public float lift = 1;
    /** 0: there is sky behind the actors, 1: only trees or a slope. */
    public float wood;

    /** Looks for the camera's place. */
    public void prepare(Set set, Stage.Spot spot) {
        this.set = set;
        lift = 1 + 0.035F * Math.min(6, 15 - set.level.getBrightness(LightLayer.SKY, BlockPos.containing(spot.at()).above()));
    }
    public void enter() {}
    /** Animals and things that are not in the picture while another part is on. */
    public void away() {}
    public abstract void pose(Pupils p, float t, float b);
    public void draw(WorldDraw w, float t, float b) { Deck.draw(w, shot.mark.spot()); }
    public View camera(float t) { return shot.at(t).breathe(t + 7, 0.8F); }
    public abstract float sun(float t);
    public Look.Grade grade(float t) { return Look.PLAIN; }
    public void sounds(Cues c) {}
    /** On which side the word is, see Titles.word. */
    public int side() { return -1; }
    /** It is on land of its own above the clouds, see Vale. */
    public boolean aloft() { return false; }
    /** Called for every picture while another part is on. most: how many slices of land may go to the graphics card, returns how many are left of that. */
    public int warm(int most) { return most; }
    /** The colours of the sky: at the horizon, above it, high up. */
    public int[] sky(float t) { return new int[] {0x9CCDF5, 0x62A8EE, 0x2C70D2}; }
    /** Mist that people and animals stand in as well: where it begins, where it is thick, its colour. null: that of the land. */
    public float[] haze(float t) { return null; }
    public void close() {}
    /** How strong the beams of sunlight are. */
    public float shafts() { return 0.05F; }

    /** A shadow on the ground and light from behind for somebody who stands here. up: how high the feet are in the air. */
    protected void lit(WorldDraw w, Vec3 feet, double up) {
        Vec3 sun = Look.sun(set.level);
        Bits.shadow(w, new Vec3(feet.x, feet.y - up, feet.z), sun, 1.5F, 0.42F, (float) (0.5 / (1 + up)));
        Bits.rim(w, feet, 0xFFE0A0, 0.22F);
    }

    protected static void sound(SoundEvent s, Vec3 at, float pitch, float volume) { Score.sound(s, at, pitch, volume); }
    /** Feet, cloth and small things that all parts need. */
    protected static void thud(Vec3 at) { Score.sound(SoundEvents.PLAYER_SMALL_FALL, at, 0.9F, 0.5F); }
}
