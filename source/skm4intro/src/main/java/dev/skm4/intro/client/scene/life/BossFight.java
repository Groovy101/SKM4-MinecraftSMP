package dev.skm4.intro.client.scene.life;

import dev.skm4.intro.client.*;
import dev.skm4.intro.client.scene.Air;
import java.util.function.Consumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * A shield, a sword, a bow, and the Infernal Dragon of Block Factory's Bosses. Two of them stand far apart like before a duel and run at each other,
 * a shadow falls on them in mid-air, the dragon comes down and throws both back to the same side. It roars, and an arrow is the answer: one sees the third
 * let it go, flies with it and into the dragon's face. That is the opening for the sword, up over the shield and across its head. Then it breathes in,
 * everything is still for one beat, and then comes the fire. The shield holds as long as anything can be seen, so nobody knows who wins.
 */
public final class BossFight extends Part {
    private static final String MOD = "block_factorys_bosses", FIRE = "animation.dragon.fire_breathing", IDLE = "animation.fight_idle", UP = "animation.hit", BITE = "animation.bite_attack", REAR = "animation.claw_attack", FLYING = "animation.flying";
    private static final ItemStack SHIELD = new ItemStack(Items.SHIELD), SWORD = new ItemStack(Items.DIAMOND_SWORD), BOW = new ItemStack(Items.BOW), ARROW = new ItemStack(Items.ARROW);
    /** One beat of the song in seconds of the film. Everything here is counted in those (s), there are 22. The landing (10) and the fire (18) are where the music has its blows. */
    private static final float SONG = Film.BAR / 3, ALL = 22;
    /** The focus goes to her, her blade shines, the focus comes back, they run, leap, her sword meets his shield, the dragon lands and roars. */
    private static final float PULL = 1.6F, SHINE = 3, BACK = 4.1F, RUN = 6, WIDE = 7.5F, LEAP = 8.3F, SWOOP = 8.55F, MEET = 9, SLAM = 10, DOWN = 10.95F, ROAR = 11;
    /** The archer slides into the picture, lets go, one flies with the arrow, it hits, and only then the head is thrown back. */
    private static final float ARCHER = 11.6F, LOOSE = 12.2F, FLY = 12.3F, HIT = 13, STUCK = 13.2F;
    /** She runs, steps on the shield, is thrown up, and strikes. */
    private static final float OPENING = 13.6F, STEP = 13.85F, OFF = 14.1F, STRIKE = 14.55F;
    /** Behind the three: she lands, it breathes in, everything stands still, fire, and from the side how the shield splits it, until there is nothing but fire. */
    private static final float BEHIND = 15, LANDS = 15.25F, BREATH = 15.6F, STILL = 17, BURN = 18, SIDE = 19, FLOOD = 21.2F;
    public static final int GLOW = 0xFFD9A0;
    /** The dragon's size, 1 as in the game. Seen from behind them it is a third larger. */
    private static final float BIG = 0.85F;

    private final Beast dragon;
    /** She stands so far to the left. */
    private static final float FAR = -13;
    private Vale field;
    /** What the arrow and what the sword hits. */
    private Vec3 nose = Vec3.ZERO, face = Vec3.ZERO, skull = Vec3.ZERO;

    private BossFight(Beast dragon) { this.dragon = dragon; }

    /** other: for a pack without that mod. */
    public static Part or(Part other) {
        Beast b = Beast.of(MOD, "dragon_phase1", "anim_bosses_rise/entity", "all", FIRE, IDLE, UP, BITE, REAR, FLYING);
        return b == null ? other : new BossFight(b);
    }

    @Override public float length() { return ALL * SONG; }
    @Override public float wordIn() { return (SLAM + 0.15F) * SONG; }
    @Override public float wordOut() { return (ARCHER - 0.05F) * SONG; }
    @Override public int side() { return 1; }

    // ---- the camera ----

    private Shot.Frame frame(Mark m, float s) {
        if (s < RUN) {
            // Close to him, she is small behind his shoulder. A long lens brings the two together, so that one sees at once who stands there.
            float k = Ease.glide(s / RUN), a = 12.7F * Mth.DEG_TO_RAD;
            Vec3 eye = m.air(8.47 - 0.5 * k, 1.5, 1.2 - 0.12 * k);
            return new Shot.Frame(eye, eye.add(m.air(-2 * Mth.cos(a), 0.03, -2 * Mth.sin(a)).subtract(m.air(0, 0, 0))), 25 - 3 * pull(s));
        }
        if (s < WIDE) {
            // Low beside her, as fast as she is.
            double x = sword(m, s).subtract(m.air(0, 0, 0)).dot(m.air(1, 0, 0).subtract(m.air(0, 0, 0)));
            float k = Ease.span(s, RUN, WIDE);
            return new Shot.Frame(m.air(x + 2.3 - 1.1 * k, 0.75, 3.5), m.air(x + 0.9 + 0.5 * k, 1.05, 0), 58);
        }
        if (s < ARCHER) {
            float near = Ease.smooth(s, WIDE, SLAM - 0.3F), back = Ease.out(Ease.span(s, SLAM, SLAM + 1)), up = Ease.smooth(s, ROAR - 0.4F, ROAR + 0.3F);
            return new Shot.Frame(m.air(0.1 - 0.5 * back, 1.15, 9.8 - 3 * near + 3.9 * back), m.air(0.1 + 0.6 * back, 2.15 + 0.35 * near + 0.9 * up, 0), 52 + 5 * up);
        }
        if (s < FLY) {
            // The archer from the front, over the point of the arrow.
            float k = Ease.out(Ease.span(s, ARCHER, LOOSE));
            return new Shot.Frame(m.air(-7.0 - 0.3 * k, 0.8, 3.1 - 0.25 * k), m.air(-9.15, 0.88, 0.9), 50 - 5 * k);
        }
        if (s < OPENING) {
            // With the arrow. It stops where the arrow does, or a little before.
            float k = Math.min(flown(s), 0.83F);
            Vec3 at = loosed(m).lerp(nose, k), way = nose.subtract(loosed(m)).normalize(), side = m.air(0, 0, 1).subtract(m.air(0, 0, 0));
            Vec3 eye = at.subtract(way.scale(1.75)).add(side.scale(0.62)).add(0, 0.34, 0);
            return new Shot.Frame(eye, at.add(way.scale(3)).add(side.scale(-0.1)).lerp(nose, Ease.smooth(s, HIT - 0.2F, HIT + 0.1F)), 60 - 6 * Ease.smooth(s, HIT - 0.3F, HIT + 0.3F));
        }
        if (s < BEHIND) {
            // Low beside the shield, and up with her.
            float k = Ease.smooth(s, OFF - 0.1F, STRIKE), after = Ease.smooth(s, STRIKE, BEHIND);
            return new Shot.Frame(m.air(-3.9 + 0.7 * k, 0.8 + 0.35 * k, 5.6 + 0.9 * k), m.air(-3.3, 1.25, 0).lerp(skull.add(m.air(-0.9, 0.1, 0).subtract(m.air(0, 0, 0))), 0.86 * k - 0.12 * after), 54 + 4 * k);
        }
        if (s >= SIDE) {
            // From the side: the shield, the fire, the two who hold him, and then more and more of the dragon.
            float k = Ease.glide(Ease.span(s, SIDE + 0.15F, ALL - 0.4F));
            return new Shot.Frame(m.air(-1.9 + 3 * k, 0.75 + 1.2 * k, 7.6 + 7.2 * k), m.air(-1.7 + 4.4 * k, 1.7 + 1.9 * k, 0), 52);
        }
        // Low behind them, a little to the left, where one sees the shield. It looks up with the dragon, stands still with everything else, and is pushed back by the fire.
        float k = Ease.glide(Ease.span(s, BEHIND, STILL)), up = Ease.smooth(s, BREATH, STILL - 0.1F), burn = Ease.out(Ease.span(s, BURN, BURN + 0.5F)), a = (20.5F - 2.5F * burn) * Mth.DEG_TO_RAD;
        Vec3 eye = m.air(-9.7 + 0.9 * k - 0.3 * burn, 0.75, -2.3);
        return new Shot.Frame(eye, eye.add(m.air(10 * Mth.cos(a), 0.95 + 1.35 * up - 1.0 * burn, 10 * Mth.sin(a)).subtract(m.air(0, 0, 0))), 52 - 2 * k + 6 * burn);
    }

    /** 0: he is sharp, 1: she is. */
    private static float pull(float s) { return Ease.smooth(s, PULL, PULL + 0.8F) - Ease.smooth(s, BACK, BACK + 0.65F); }

    @Override public void prepare(Set set, Stage.Spot spot) {
        this.set = set;
        field = Vale.moor(set.stage);
        shot = Shot.find(set.stage, new Stage.Spot(field.at(0, 0, 0), 8, true, 0), 320, 180, length(), (m, t) -> frame(m, Mth.clamp(t / SONG, WIDE, ARCHER - 0.01F)), new Vec3(-2.8, 1.6, 0), new Vec3(2, 1.6, 0), new Vec3(4, 3, -0.5));
        // Where its face is when the arrow comes and when she does: both fly to that place.
        beast(HIT * SONG, HIT);
        face = dragon.middle("head_rot");
        nose = face.add(dragon.middle("jaw").subtract(dragon.middle("head_rot")).normalize().scale(0.45));
        nose = nose.subtract(nose.subtract(loosed(shot.mark)).normalize().scale(1.15));
        beast(STRIKE * SONG, STRIKE);
        skull = dragon.middle("head_rot");
    }

    @Override public boolean aloft() { return true; }
    @Override public int warm(int most) { return field.warm(most); }
    @Override public void close() { field.close(); }

    private static float dusk(float s) { return Ease.smooth(s, BREATH, STILL - 0.05F); }
    private static int air(float s) { return Fx.blend(0xBCC8D0, 0x8A5648, dusk(s)); }
    @Override public int[] sky(float t) {
        float k = dusk(t / SONG);
        return new int[] {air(t / SONG), Fx.blend(0x8CA6BC, 0x4C405C, k), Fx.blend(0x4A6C94, 0x1C2240, k)};
    }

    @Override public View camera(float t) {
        float s = t / SONG;
        Shot.Frame f = frame(shot.mark, s);
        // Only the wide picture may be moved out of the way of something: the others are too close to everybody for that.
        View v = s >= WIDE && s < ARCHER ? shot.at(t) : View.at(f.eye(), f.aim(), f.fov());
        v = v.breathe(t + 7, 0.8F * (1 - Ease.window(s, STILL - 0.3F, STILL, BURN, BURN + 0.1F)));
        float roar = Ease.window(s, ROAR - 0.05F, ROAR + 0.1F, ROAR + 0.5F, ARCHER), burn = Ease.window(s, BURN, BURN + 0.08F, ALL, ALL + 1);
        float knock = 2.2F * Moves.wobble((s - SLAM) * SONG) + 1.6F * Moves.wobble((s - HIT) * SONG) + 1.3F * Moves.wobble((s - STRIKE) * SONG) * (s < BEHIND ? 1 : 0) + 0.5F * Moves.wobble((s - LOOSE) * SONG) * (s < FLY ? 1 : 0) + 0.9F * Moves.wobble((s - BURN) * SONG) + 0.8F * Moves.wobble((s - 19) * SONG) + 0.7F * Moves.wobble((s - 20) * SONG) + 0.8F * Moves.wobble((s - MEET) * SONG);
        float shake = 0.24F * roar * Mth.sin(t * 61) + 0.2F * burn * Mth.sin(t * 53);
        return new View(v.pos(), v.yaw() + shake, v.pitch() + knock + 0.7F * shake, v.roll() + shake + 0.25F * knock, v.fov());
    }

    /** It breathes in the daylight as well: the fire comes in the dusk. */
    @Override public float sun(float t) { return 3600 + t * 18 + 8700 * Ease.smooth(t / SONG, BREATH, STILL - 0.05F); }

    @Override public Look.Grade grade(float t) {
        float s = t / SONG, dark = Ease.window(s, MEET + 0.15F, MEET + 0.6F, SLAM, SLAM + 0.4F), breath = Ease.window(s, BREATH, STILL, BURN, BURN + 0.05F), burn = Ease.smooth(s, BURN, BURN + 0.2F);
        Look.Grade g = Look.PLAIN.warmth(0.3F + 0.3F * burn).bloom(0.45F + 0.25F * burn).fade(Ease.smooth(s, FLOOD, ALL - 0.08F), GLOW);
        if (s < RUN) g = g.focus((float) Math.exp(Mth.lerp(pull(s), Math.log(3), Math.log(8.2 - FAR))), Mth.lerp(pull(s), 0.6F, 2));
        else if (s < WIDE) g = g.focus(3.6F, 0.9F);
        else if (s < ARCHER) g = g.focus(9.5F, 0.35F);
        else if (s < FLY) g = g.focus(2.7F, 1.1F);
        else if (s < OPENING) g = g.focus(Mth.lerp(Ease.smooth(flown(s), 0.25F, 0.7F), 1.9F, 5), 0.6F);
        else g = s < BEHIND ? g.focus(6.5F, 0.35F) : s < SIDE ? g.focus(12, 0.4F) : g.focus(8, 0.3F);
        return new Look.Grade(g.warmth(), g.light() * (1 - 0.3F * dark) + 0.1F * breath, g.bloom(), g.vignette() + 0.12F * breath, g.fade(), g.fadeColor(), g.focus(), g.blur());
    }

    // ---- where everybody is ----

    /** Through the leap: 1 where they meet, a little back from each other after the blow, and then nearly standing in the air. */
    private static float hang(float s) { float k = Ease.span(s, LEAP, MEET); return 0.55F * k + 0.45F * Ease.out(k) - 0.14F * Ease.out(Ease.span(s, MEET, SLAM)); }
    private static double height(float s, double most) { float k = Ease.span(s, LEAP, MEET), f = Ease.span(s, MEET, SLAM + 0.5F); return most * (1 - (1 - k) * (1 - k)) + 0.12 * Moves.arc(Ease.clamp(f * 3)) - 0.35 * f * f; }

    /** It takes them a moment to be thrown: the picture stands still for a blink when the dragon hits the ground. */
    private static float thrown(float s, float late) { return Ease.span(s, SLAM + 0.08F, DOWN + late); }

    /** The arrow on its way, 0 to 1: it hangs before the lens at first, then it is gone. */
    private static float flown(float s) { float k = Ease.span(s, LOOSE, HIT); return 0.22F * k + 0.78F * k * k * k; }

    private static Vec3 loosed(Mark m) { return m.along(-8.62, 0.9).add(0, 0.82, 0); }

    /** Breathing in pulls at everybody, until they dig in. */
    private static float drawn(float s) { return 0.3F * Ease.smooth(s, BREATH + 0.5F, BREATH + 1.1F); }

    /** How far the shield has been pushed back by the fire. */
    private static float pushed(float s) {
        return 0.4F * Ease.out(Ease.span(s, BURN, BURN + 0.5F)) + 0.45F * Ease.out(Ease.span(s, 19, 19.4F)) + 0.55F * Ease.out(Ease.span(s, 20, 20.4F)) - 0.45F * Ease.smooth(s, 20.85F, 21.25F);
    }

    private static Vec3 shield(Mark m, float s) {
        if (s < RUN) return m.along(5.5, 0);
        if (s < LEAP) return m.along(12.5 - 9.9 * Ease.span(s, RUN, LEAP), 0);
        if (s < SLAM + 0.08F) { return m.along(2.6 - 2.1 * hang(Math.min(s, SLAM)), 0).add(0, height(Math.min(s, SLAM), 1.75), 0); }
        if (s < ARCHER) {
            float k = thrown(s, 0);
            if (k < 1) return shield(m, SLAM).lerp(m.along(-2.3, 0), k).add(0, 0.7 * Moves.arc(k), 0);
            return m.along(-2.3 - 1.1 * Ease.out(Ease.span(s, DOWN, DOWN + 0.7F)) - 0.12 * roared(s), 0);
        }
        if (s < BEHIND) return m.along(-2.9, 0);
        return m.along(-3 + drawn(s) - pushed(s) + (s > BURN ? 0.025 * Mth.sin(s * 37) : 0), 0);
    }

    private Vec3 sword(Mark m, float s) {
        if (s < RUN) return m.along(FAR, 0);
        if (s < LEAP) return m.along(-14.5 + 11.9 * Ease.span(s, RUN, LEAP), 0);
        if (s < SLAM + 0.08F) { return m.along(-2.6 + 1.5 * hang(Math.min(s, SLAM)), 0.1).add(0, height(Math.min(s, SLAM), 2), 0); }
        if (s < ARCHER) {
            float k = thrown(s, 0.15F);
            if (k < 1) return sword(m, SLAM).lerp(m.along(-3.9, 0.7), k).add(0, 1.3 * Moves.arc(k), 0);
            return m.along(-3.9 - 1.2 * Ease.out(Ease.span(s, DOWN + 0.15F, DOWN + 0.8F)), 0.7);
        }
        // The arrow passes close beside her.
        if (s < OPENING - 0.01F) return m.along(-5.1, -0.75);
        Vec3 on = m.along(-2.02, 0.12).add(0, 1.24, 0), top = skull.add(m.air(-1.95, -1.0, 0.4).subtract(m.air(0, 0, 0)));
        if (s < STEP) { float k = Ease.span(s, OPENING - 0.09F, STEP); float jump = Ease.span(k, 0.58F, 1); return m.along(Mth.lerp(k, -6.8, -2.02), Mth.lerp(Ease.smooth(jump), 1.15, 0.12)).add(0, 1.24 * Ease.out(jump) + 0.25 * Moves.arc(jump), 0); }
        if (s < OFF) return on.add(0, -0.3 * Mth.sin(Ease.span(s, STEP, OFF) * Mth.PI), 0);
        if (s < STRIKE) { float k = Ease.span(s, OFF, STRIKE); return new Vec3(Mth.lerp(k, on.x, top.x), Mth.lerp(1 - (1 - k) * (1 - k), on.y, top.y), Mth.lerp(k, on.z, top.z)); }
        Vec3 land = m.along(-4, 1.35);
        // Behind them she comes down to the right of him, not over his head.
        if (s >= BEHIND && s < LANDS) return m.along(Mth.lerp(Ease.span(s, BEHIND, LANDS), -3.2, -4), Mth.lerp(Ease.span(s, BEHIND, LANDS), 2.1, 1.35)).add(0, 1.5 * (1 - Ease.in(Ease.span(s, BEHIND, LANDS))), 0);
        if (s < LANDS) { float k = Ease.span(s, STRIKE + 0.06F, LANDS); return top.lerp(land, k).add(0, 1.1 * Moves.arc(k), 0); }
        float help = Ease.smooth(s, BURN + 0.1F, BURN + 0.5F);
        return m.along(Mth.lerp(help, -4 + 0.8 * drawn(s), -3.95 - pushed(s)), Mth.lerp(help, 1.35, 0.45));
    }

    private static Vec3 bow(Mark m, float s) {
        if (s < FLY) return m.along(-12.4 + 2.9 * Ease.out(Ease.span(s, ARCHER - 0.15F, ARCHER + 0.45F)), 0.9);
        if (s < BEHIND) return m.along(-9.5, 0.9);
        float help = Ease.smooth(s, BURN + 0.2F, BURN + 0.65F);
        double x = -6.6 + 1.9 * Ease.out(Ease.span(s, BEHIND, BEHIND + 0.55F));
        return m.along(Mth.lerp(help, x + 0.5 * drawn(s), -5.2 - pushed(s)), Mth.lerp(help, 2.35, 0.85));
    }

    /** How much its roar presses everybody back. */
    private static float roared(float s) { return Ease.window(s, ROAR - 0.05F, ROAR + 0.15F, ARCHER, ARCHER + 0.35F); }

    private void beast(float t, float s) {
        Mark m = shot.mark;
        if (s < BEHIND) {
            float land = 0.42F * Ease.out(Ease.span(s, SLAM, SLAM + 0.12F)), stand = Ease.smooth(s, SLAM + 0.3F, SLAM + 0.9F), flare = Ease.smooth(s, SLAM - 0.5F, SLAM - 0.1F), roar = Ease.window(s, ROAR - 0.35F, ROAR + 0.05F, OPENING - 0.02F, OPENING), rear = 1 - Math.max(land, stand) + roar, come = 1 - Ease.span(s, SWOOP, SLAM);
            dragon.pose(FLYING, t * 1.15F % 1.5F).mix(REAR, 1.35F, flare).mix(BITE, 1.02F, land).mix(IDLE, 0.3F + t * 0.6F, stand).mix(UP, 0.2F, 0.7F * Ease.window(s, ROAR - 0.7F, ROAR - 0.3F, ROAR - 0.2F, ROAR + 0.05F))
                    .mix(REAR, 1.5F + 0.012F * Mth.sin((s >= HIT && s < STUCK ? HIT * SONG : t) * 53), roar).mix("wing", "torso", FIRE, 0.885F + 0.04F * Mth.sin(t * 9), 0.9F * rear * flare)
                    .mix(UP, 0.2F, 0.12F * Ease.window(s, STUCK, STUCK + 0.12F, OPENING, OPENING + 0.35F)).mix(UP, 0.2F, 0.8F * Ease.window(s, OPENING - 0.01F, OPENING, OPENING + 0.15F, OPENING + 0.6F)).mix(UP, 0.24F, Ease.window(s, STRIKE, STRIKE + 0.07F, STRIKE + 0.4F, STRIKE + 1));
            float tall = 1 - 0.2F * Moves.wobble((s - SLAM) * SONG) + 0.05F * roar - 0.1F * Moves.wobble((s - STUCK) * SONG) - 0.12F * Moves.wobble((s - STRIKE) * SONG);
            // Both hits push it back.
            float hurt = 0.5F * Ease.out(Ease.span(s, STUCK, STUCK + 0.3F)) + 0.7F * Ease.out(Ease.span(s, STRIKE, STRIKE + 0.35F));
            dragon.place(m.along(6.3 - 2.3 * rear + hurt + 1.3 * (1 - Ease.smooth(s, SLAM + 0.3F, SLAM + 1.1F)) + 0.55 * Ease.out(Ease.span(s, STUCK, STUCK + 0.2F)), -0.9).add(m.air(3 * come * come + 8 * come * (1 - come), 17 * come * come + 4 * come * (1 - come), -34 * come * come - 22 * come * (1 - come)).subtract(m.air(0, 0, 0))), m.face(-68 * Ease.smooth(s, SLAM - 0.7F, SLAM)), BIG, tall);
            return;
        }
        float in = Ease.smooth(s, BREATH, STILL - 0.1F), burn = Ease.in(Ease.span(s, BURN - 0.36F, BURN + 0.02F));
        // In that animation the mouth is crooked for a moment, so it comes from a later one.
        dragon.pose(IDLE, 0.3F + Math.min(s, STILL) * SONG * 0.6F).mix(REAR, 1.35F, in).mix("wing", "torso", FIRE, 0.885F, 0.9F * in).mix(FIRE, 0.87F + 0.01F * Mth.sin(t * 7), burn).mix("jaw", "head_rot", FIRE, 0.74F, burn);
        float tall = 1 + 0.06F * in * (1 - burn) - 0.08F * Moves.wobble((s - BURN) * SONG);
        Vec3 root = m.along(8.2 + 0.5 * in + 0.9 * burn, 0).add(0, 0.03 * burn * Mth.sin(t * 61), 0);
        dragon.place(root, m.face(-90), 1.35F * BIG, tall);
        // Its head is always right behind the shield in the picture.
        Vec3 side = m.air(0, 0, 1).subtract(m.air(0, 0, 0));
        dragon.place(root.subtract(side.scale(dragon.middle("jaw").subtract(m.air(0, 0, 0)).dot(side))), m.face(-90), 1.35F * BIG, tall);
    }

    // ---- what they do ----

    // Her, the sword in the right hand.
    private static final Stance
            RAISED = Stance.of().chest(0.04F).hip(1.5F, 0).torso(0, -0.1F, 0).right(-4, 1.5F, 0).left(4, 1.5F, 0).rightArm(2.7F, 0.2F, 0, 0.1F, 0).leftArm(0.2F, 0.35F, 0, 0.5F, 0),
            READY = Stance.of().hip(3.4F, 0).torso(0.3F, -0.45F, 0).right(-7, 2, 0).left(6, 1, 0).rightArm(0.55F, 0.45F, 0, 0.9F, 0).leftArm(1.05F, 0.2F, 0.2F, 0.9F, 0.4F),
            CROUCH = Stance.of().chest(-0.1F).hip(5, 1).torso(0.75F, -0.3F, 0).right(-5, 1, 0).left(5, 1, 0).rightArm(-0.9F, 0.5F, 0, 0.3F, 0).leftArm(-0.6F, 0.4F, 0, 0.6F, 0),
            // In the air: the back an arch, both hands far behind the head, the heels up.
            OVERHEAD = Stance.of().chest(0.09F).hip(0, 0).torso(-0.42F, 0, 0).right(-7, 1, 7).left(1, 1, 5).rightArm(3.05F, 0, 0.25F, 1.05F, 0).leftArm(2.9F, 0, 0.35F, 1.2F, 0),
            STARTLED = Stance.of().chest(0.05F).hip(0, 0).torso(-0.3F, 0.35F, 0.12F).right(-5, 2, 4).left(4, 2, 6).rightArm(1.7F, 1.1F, 0, 0.6F, 0).leftArm(2.2F, 0.7F, 0, 0.9F, 0),
            BLOWN = Stance.of().chest(0.05F).hip(0, 0).torso(0.75F, 0, 0).right(9, 2, 6).left(6, 2, 8).rightArm(1.7F, 0.5F, 0, 0.2F, 0).leftArm(1.9F, 0.7F, 0, 0.2F, 0),
            TUCKED = Stance.of().chest(-0.07F).hip(0, 0).torso(0.9F, 0, 0).right(5, 0.5F, 9).left(5, 0.5F, 9).rightArm(0.9F, 0.6F, 0, 0.5F, 0).leftArm(1.3F, 0, 0.3F, 0.9F, 0),
            // On one knee and one hand, the blade swept back.
            THREE = Stance.of().chest(-0.08F).hip(7.6F, 0).torso(0.98F, -0.3F, 0).right(-9, 3, 0).left(5, 3.5F, 0).rightArm(-0.75F, 1.05F, 0, 0.15F, 0).leftArm(0.35F, 0.3F, 0, 0.05F, 0),
            WOUND = Stance.of().chest(0.09F).hip(0.5F, 0).torso(-0.45F, 0.15F, 0).right(-6, 0.5F, 7).left(2, 0.5F, 5).rightArm(3.15F, 0, 0.2F, 1.0F, 0).leftArm(2.95F, 0, 0.35F, 1.15F, 0),
            CUT = Stance.of().chest(-0.09F).hip(0, 0).torso(0.75F, -0.25F, 0).right(5, 1.5F, 3).left(-6, 1, 4).rightArm(0.75F, 0, 0.25F, 0, 0).leftArm(0.95F, 0, 0.5F, 0.15F, 0),
            // Her blade across, down on his shield.
            CHOP = Stance.of().chest(-0.09F).hip(0, 0).torso(0.35F, -0.15F, 0).right(-6, 1.5F, 5).left(3, 1, 7).rightArm(0.8F, 0, 0.25F, 0.05F, 0).leftArm(1.0F, 0, 0.5F, 0.1F, 0),
            BRACED = Stance.of().hip(4, -1).torso(0.42F, -0.35F, 0).right(-8, 2.5F, 0).left(6.5F, 1.5F, 0).rightArm(0.8F, 0.25F, 0.15F, 0.95F, 0).leftArm(0.95F, 0, 0.55F, 0.8F, 0.6F),
            LEANING = Stance.of().chest(0.05F).hip(5.6F, -4).torso(0.7F, -0.2F, 0).right(-9, 3, 0).left(7, 2.5F, 0).rightArm(0.55F, 0.4F, 0, 0.9F, 0).leftArm(1.25F, 0.1F, 0.3F, 0.9F, 0.4F);
    // Him, the shield in the left hand. With the elbow it is again as steep as it has to be to stand upright.
    private static final Stance
            WALL = Stance.of().hip(3.6F, 0).torso(0.22F, -0.35F, 0).right(-7, 2, 0).left(6, 1.5F, 0).rightArm(0.35F, 0.35F, 0, 1.3F, 0).leftArm(0.3F, 0, 0.5F, 0.68F, 0),
            RAM = Stance.of().chest(0.05F).hip(0, 0).torso(0.25F, -0.5F, 0).right(-7, 1, 7).left(5, 1, 6).rightArm(-0.7F, 0.7F, 0, 1.5F, 0).leftArm(0.5F, 0, 0.45F, 0.6F, 0),
            BLOCKS = Stance.of().chest(-0.09F).hip(1, 0).torso(-0.12F, -0.3F, 0).right(-6, 1.5F, 6).left(6, 1.5F, 6).rightArm(0.9F, 0.2F, 0.3F, 1.1F, 0).leftArm(0.75F, 0, 0.5F, 0.75F, 0),
            LOOKUP = Stance.of().chest(0.05F).hip(0, 0).torso(-0.25F, 0.2F, -0.1F).right(-3, 2, 5).left(5, 2, 7).rightArm(2.0F, 0.9F, 0, 0.8F, 0).leftArm(0.9F, 0.3F, 0.3F, 0.75F, 0),
            SKID = Stance.of().chest(-0.05F).hip(6.6F, -3).torso(0.62F, -0.25F, 0).right(-8, 2.5F, 0).left(7, 2.5F, 0).rightArm(-0.3F, 0.9F, 0, 0.5F, 0).leftArm(0.35F, 0, 0.4F, 0.65F, 0),
            // The shield as a step for her: flat, over the knees.
            STEPSTONE = Stance.of().chest(-0.08F).hip(6.8F, 0).torso(0.35F, 0, 0).right(-6, 3, 0).left(6, 3, 0).rightArm(1.5F, 0, 0.35F, 1.0F, 0).leftArm(1.5F, 0, 0.3F, 1.0F, 0),
            HEAVE = Stance.of().chest(0.09F).hip(-0.5F, 0).torso(-0.2F, 0, 0).right(-3, 3, 0).left(3, 3, 0).rightArm(2.6F, 0, 0.25F, 0.05F, 0).leftArm(2.5F, 0, 0.2F, 0.05F, 0),
            HOLD = Stance.of().hip(4.6F, 0.5F).torso(0.3F, -0.3F, 0).right(-8.5F, 2, 0).left(6.5F, 2, 0).rightArm(0.75F, 0, 0.55F, 0.95F, 0.5F).leftArm(0.3F, 0, 0.5F, 0.68F, 0),
            BURNING = Stance.of().chest(-0.07F).hip(6.8F, 2).torso(0.58F, -0.2F, 0).right(-10, 2.5F, 0).left(5.5F, 2.5F, 0).rightArm(0.95F, 0, 0.6F, 0.95F, 0.5F).leftArm(0.45F, 0, 0.5F, 0.55F, 0);
    // The bow in the right hand, the string in the left.
    private static final Stance
            KNEE = Stance.of().hip(2.8F, 0).torso(0.02F, 0.55F, 0).right(7, 1.5F, 0).left(-6.5F, 1.5F, 0).rightArm(1.45F, 0, -0.5F, 0, 0).leftArm(1.35F, 0, 0.95F, 0.25F, 1.4F),
            DRAWN = Stance.of().chest(0.05F).hip(3.0F, -1).torso(-0.04F, 0.8F, 0).right(7.5F, 1.5F, 0).left(-7, 1.5F, 0).rightArm(1.52F, 0, -0.78F, 0, 0).leftArm(1.5F, 0, -1.05F, 2.3F, 1.5F),
            LET = Stance.of().chest(-0.03F).hip(2.8F, 0).torso(0, 0.85F, 0).right(7.5F, 1.5F, 0).left(-7, 1.5F, 0).rightArm(1.45F, 0, -0.8F, 0, 0).leftArm(1.4F, 0, -1.35F, 0.6F, 1.5F),
            // Behind somebody's back, with all their weight.
            SHOVE = Stance.of().chest(-0.05F).hip(5, 4).torso(0.72F, 0, 0).right(-9.5F, 1.5F, 0).left(1.5F, 1.5F, 0).rightArm(1.35F, 0, 0.1F, 0.45F, 0).leftArm(1.35F, 0, 0.1F, 0.45F, 0),
            SHOVE_SWORD = Stance.of().chest(-0.05F).hip(5.6F, 4).torso(0.75F, 0.25F, 0).right(2, 1.5F, 0).left(-9.5F, 1.5F, 0).rightArm(0.7F, 0.5F, 0, 0.7F, 0).leftArm(1.45F, 0, 0.2F, 0.35F, 0);

    /** She is known here once she has been posed, for the light behind her blade. */
    private Actor her;

    /** The feet give way one after the other when the fire pushes: j moves them, so that nobody glides. */
    private static Stance shuffle(Stance s, float t, float hard) {
        float a = Mth.sin(t * 15), b = Mth.sin(t * 15 + 2.1F);
        return s.nudge(0.7F * hard * Mth.sin(t * 31), hard * Math.max(0, a) * 1.6F, hard * Math.max(0, b) * 1.6F, 0.05F * hard * Mth.sin(t * 27));
    }

    private static float dig(float s, float at) { return Ease.window(s, at, at + 0.08F, at + 0.2F, at + 0.3F); }

    @Override public void pose(Pupils p, float t, float b) {
        Mark m = shot.mark;
        float s = t / SONG;
        if (s >= SWOOP) beast(t, s);
        Vec3 his = shield(m, s), hers = sword(m, s), sky = m.air(6, 9, -1), skull = s >= SLAM ? dragon.middle("head_rot") : sky;
        float wind = roared(s), jolt = Moves.wobble((s - BURN) * SONG) + Moves.wobble((s - 19) * SONG) + Moves.wobble((s - 20) * SONG), breathe = 0.035F * Mth.sin(t * 5);

        // How much they move where they stand: before the fire, and then against it.
        float held = 1 + 0.7F * Ease.smooth(s, BURN + 0.3F, BURN + 0.8F);

        // They hang there for a moment, but their legs do not know it.
        float paddle = 2.6F * Moves.whip(s * 1.3F) * Ease.window(s, LEAP + 0.3F, LEAP + 0.5F, SLAM - 0.1F, SLAM + 0.08F);

        // The shield.
        var he = p.ezra;
        he.put(his, m.face(90)).hold(null, SHIELD).guard(true).lookAt(skull);
        if (s < RUN) {
            float turn = Ease.smooth(s, BACK + 0.35F, BACK + 0.9F), whip = 0.4F * Ease.in(Ease.span(s, 5.45F, RUN)), raise = Ease.pop(Ease.span(s, BACK + 0.55F, BACK + 1.05F));
            he.put(his, m.face(80 - 16 * turn - 154 * whip)).guard(raise > 0.2F);
            he.gesture(Moves.mix(Moves.idle(t, 1), Moves.both(Moves.duck(0.2F), Moves.guard(0.45F)), raise)).squash(1 - 0.05F * Moves.wobble((s - BACK - 0.95F) * SONG));
            // His head is down, he looks up, and at last over his shoulder to her.
            he.look(m.face(54 - 48 * turn - 96 * whip), 17 - 15 * Ease.smooth(s, 0.5F, 1.5F) + 3 * raise);
        } else if (s < SLAM + 0.08F) {
            Stance run = Stance.sprint((s - RUN) * 3.96F + 0.6F).leftArm(0.45F, 0, 0.45F, 0.55F, 0);
            he.put(his, m.face(-90)).gesture(s < LEAP ? Stance.mix(run, SKID, 0.5F * Ease.smooth(s, LEAP - 0.22F, LEAP - 0.03F)) : Stance.track(s, new float[] {LEAP, LEAP + 0.25F, MEET, MEET + 0.08F, MEET + 0.42F, MEET + 0.62F}, SKID, RAM, RAM, BLOCKS, BLOCKS, LOOKUP).kick(paddle, -paddle));
            he.squash(Moves.spring((s - LEAP) * SONG, 3));
            if (s < MEET + 0.4F) he.lookAt(hers.add(0, 1.5, 0)); else he.look(m.face(-20), -58);
        } else if (s < ARCHER) {
            float k = thrown(s, 0);
            he.put(his, m.face(Mth.lerp(Ease.smooth(k), -90, 90)));
            he.gesture(k < 1 ? Stance.track(k, new float[] {0, 0.25F, 0.7F, 1}, LOOKUP, BLOWN, BLOWN, SKID) : Stance.mix(Stance.track(s, new float[] {DOWN, DOWN + 0.6F, ARCHER}, SKID, SKID, WALL), SKID, 0.55F * wind));
            if (k < 1) he.turn(-28 * Moves.arc(k), 0, 0, 0.8F);
            he.squash(1 - 0.24F * Moves.wobble((s - DOWN) * SONG));
        } else if (s < BEHIND) {
            he.gesture(Stance.track(s, new float[] {OFF - 0.08F, OFF + 0.08F, OFF + 0.2F, STRIKE}, STEPSTONE, HEAVE, HEAVE, WALL)).squash(1 - 0.16F * Ease.window(s, STEP - 0.03F, STEP + 0.04F, OFF - 0.04F, OFF + 0.03F));
            if (s < OFF) he.look(m.face(90), -12); else he.lookAt(hers.add(0, 0.8, 0));
        } else {
            Stance still = Stance.track(s, new float[] {BEHIND, BEHIND + 0.3F, BEHIND + 0.45F, BREATH, BREATH + 0.8F, STILL, BURN, BURN + 0.12F}, WALL, WALL, HOLD, HOLD, SKID, SKID, HOLD, BURNING);
            he.gesture(shuffle(still.live(t, held), t, s < BURN ? 0.9F * (dig(s, 16) + dig(s, 16.5F)) : 1)).squash(1 + 0.4F * breathe * (s < BURN ? 1 : 0) - 0.1F * Moves.wobble((s - BEHIND - 0.42F) * SONG) - 0.1F * jolt).tilt(-6 * jolt, 0);
        }

        // The sword.
        var she = her = p.devi;
        she.put(hers, m.face(90)).hold(SWORD, null).guard(false).lookAt(skull);
        if (s < RUN) {
            she.gesture(Stance.track(s, new float[] {SHINE - 0.6F, SHINE - 0.1F, SHINE + 0.45F, SHINE + 0.75F}, READY, RAISED, RAISED, READY)).squash(1 + breathe).lookAt(his.add(0, 1.5, 0));
        } else if (s < SLAM + 0.08F) {
            // The blade trails behind her, low.
            Stance run = Stance.sprint((s - RUN) * 4.76F).rightArm(-0.85F, 0.55F, 0, 0.12F, 0);
            she.gesture(s < LEAP ? Stance.mix(run, CROUCH, 0.7F * Ease.smooth(s, LEAP - 0.22F, LEAP - 0.03F)) : Stance.track(s, new float[] {LEAP, LEAP + 0.28F, MEET - 0.2F, MEET, MEET + 0.42F, MEET + 0.64F}, CROUCH, OVERHEAD, OVERHEAD, CHOP, CHOP, STARTLED).kick(-paddle, paddle));
            she.squash(Moves.spring((s - LEAP) * SONG, 3));
            if (s < MEET + 0.42F) she.lookAt(his.add(0, 1.4, 0)); else she.look(m.face(70), -58);
        } else if (s < ARCHER) {
            float k = thrown(s, 0.15F);
            she.gesture(k < 1 ? Stance.track(k, new float[] {0, 0.16F, 0.32F, 0.72F, 1}, STARTLED, BLOWN, TUCKED, TUCKED, THREE) : Stance.track(s, new float[] {DOWN + 0.7F, ARCHER + 0.2F}, THREE, READY));
            if (k < 1) she.turn(-360 * Ease.smooth(k, 0.05F, 0.92F), 0, 0, 0.9F);
            she.squash(1 - 0.24F * Moves.wobble((s - DOWN - 0.15F) * SONG));
        } else if (s < LANDS) {
            float up = Ease.span(s, OFF, STRIKE), back = Ease.span(s, STRIKE + 0.2F, LANDS - 0.05F);
            Stance run = Stance.sprint((s - OPENING) * 9 + 1).rightArm(-0.7F, 0.5F, 0, 0.2F, 0);
            she.gesture(s < OPENING - 0.01F ? READY : s < STEP ? Stance.mix(run, CROUCH, Ease.smooth(s, STEP - 0.12F, STEP)) : Stance.track(s, new float[] {STEP, OFF, OFF + 0.14F, STRIKE - 0.16F, STRIKE - 0.02F, STRIKE + 0.24F, STRIKE + 0.4F, LANDS - 0.16F, LANDS}, CROUCH, CROUCH, WOUND, WOUND, CUT, CUT, TUCKED, TUCKED, THREE));
            // Once over the head on the way up, and the whole turn goes into the blow. Then backwards and down.
            if (s >= OFF && s < STRIKE) she.turn(360 * Ease.smooth(up, 0.08F, 0.86F), 0, 0, 0.9F);
            else if (s >= STRIKE) she.turn(-360 * Ease.smooth(back), 0, 0, 0.9F);
            if (s >= OFF && s < STRIKE) she.squash(1.08F);
        } else {
            Stance still = Stance.track(s, new float[] {LANDS, LANDS + 0.2F, BREATH, BREATH + 0.75F, STILL, BURN + 0.05F, BURN + 0.32F}, THREE, THREE, BRACED, LEANING, LEANING, BRACED, SHOVE_SWORD);
            she.gesture(shuffle(still.live(t + 0.5F, held), t + 0.4F, 0.9F * (dig(s, 16.15F) + dig(s, 16.65F)) + Ease.smooth(s, BURN, BURN + 0.4F))).squash(1 - 0.24F * Moves.wobble((s - LANDS) * SONG) + breathe * (s < BURN ? 1 : 0) - 0.06F * jolt).tilt(-5 * jolt, 0);
        }

        // The bow.
        if (s < ARCHER || s >= FLY && s < BEHIND) return;
        var archer = p.chong;
        archer.put(bow(m, s), m.face(90)).hold(BOW, null).lookAt(s < FLY ? nose : skull);
        if (s < FLY) {
            float pull = Ease.smooth(s, ARCHER + 0.12F, LOOSE - 0.12F);
            archer.bow(s < LOOSE ? Math.max(0.01F, pull) : 0).gesture(Stance.track(s, new float[] {ARCHER + 0.1F, LOOSE - 0.12F, LOOSE, LOOSE + 0.04F}, KNEE, DRAWN, DRAWN, LET).live(t * 1.5F, 0.6F * (1 - Ease.span(s, LOOSE - 0.08F, LOOSE))));
            archer.tilt(-9 * (1 - Ease.smooth(s, ARCHER, ARCHER + 0.45F)), 0).squash(1 - 0.05F * Moves.wobble((s - LOOSE) * SONG));
        } else {
            float pull = Ease.smooth(s, BEHIND + 0.6F, 16.5F) * (1 - Ease.smooth(s, BURN + 0.05F, BURN + 0.12F));
            Stance still = Stance.track(s, new float[] {BEHIND + 0.6F, 16.5F, BURN + 0.08F, BURN + 0.38F}, KNEE, DRAWN, DRAWN, SHOVE);
            archer.bow(pull).gesture(shuffle(still.live(t + 1.1F, 0.7F * held), t + 0.9F, Ease.smooth(s, BURN + 0.1F, BURN + 0.5F)));
            archer.tilt(-12 * (1 - Ease.smooth(s, BEHIND, BEHIND + 0.55F)) - 5 * jolt, 0).squash(1 + breathe * (s < BURN ? 1 : 0) - 0.05F * jolt);
        }
    }

    // ---- everything else in the picture ----

    @Override public void draw(WorldDraw w, float t, float b) {
        Mark m = shot.mark;
        field.haze(46, 270, air(t / SONG));
        field.land(w, m.face(0));
        ruins(w, t);
        float s = t / SONG, ground = (float) m.along(0, 0).y;
        Vec3 his = shield(m, s), hers = sword(m, s);
        if (her != null) her.trail(w, t, s >= STRIKE - 0.5F && s < BEHIND ? 0xFFE2A0 : 0xBFF6FF, 0.8F);
        for (Vec3 at : new Vec3[] {his, hers}) lit(w, at, (s >= LEAP && s < DOWN + 0.15F) || (s >= OPENING && s < LANDS) ? Math.max(0, at.y - ground) : 0);
        if (s >= ARCHER && s < FLY || s >= BEHIND) lit(w, bow(m, s), 0);

        if (s < RUN) {
            Fx.drift(w, t * 2.4F, 90, 0xFFD9A8);
            float shine = (s - SHINE + 0.05F) * SONG;
            Bits.glint(w, hers.add(0, 2.35, 0), 2.6F * Moves.arc(Ease.span(shine, 0, 0.55F)), 0xFFFFFF, 1);
        }
        for (int i = 0; i < 14; i++) {
            // Feet that run, on both sides.
            float at = RUN + 0.05F + 0.18F * i;
            if (at > LEAP) break;
            Bits.dust(w, shield(m, at), 0.7F, (s - at) * SONG / 0.6F, 6, 70 + i, 0xE4DAC4);
            Bits.dust(w, sword(m, at), 0.7F, (s - at) * SONG / 0.6F, 6, 80 + i, 0xE4DAC4);
        }
        // A shadow with wings that comes from the right and grows.
        float dark = Ease.smooth(s, LEAP - 0.4F, LEAP + 0.6F) * (1 - Ease.smooth(s, SLAM + 0.1F, SLAM + 0.5F));
        if (dark > 0) {
            float size = 1.6F + 1.6F * Ease.smooth(s, LEAP - 0.4F, SLAM), x = Mth.lerp(Ease.smooth(s, LEAP - 0.4F, LEAP + 0.8F), 13, 1.5F) + 3 * Ease.smooth(s, SLAM - 0.7F, SLAM), flap = 0.8F + 0.2F * Mth.sin(t * 13);
            for (int i = -3; i <= 3; i++) Fx.shadow(w, m.along(x + 0.35 * Math.abs(i) * size, i * size * flap), size * (1.35F - 0.22F * Math.abs(i)), 0.5F * dark);
            Fx.shadow(w, m.along(x - 1.5 * size, 0), size, 0.45F * dark);
            Fx.shadow(w, m.along(x + 1.8 * size, 0), size, 0.45F * dark);
        }
        if (s < SWOOP) return;

        dragon.draw(w, Bits.light(w, m.air(1.5, 2, 0)), s >= HIT && s < HIT + 0.2F || s >= STRIKE + 0.07F && s < STRIKE + 0.26F);
        Vec3 skull = dragon.middle("head_rot"), body = dragon.middle("torso"), mouth = dragon.middle("jaw");
        if (s >= SLAM) {
            Fx.shadow(w, new Vec3(body.x, ground, body.z), 4, 0.5F);
            Fx.shadow(w, new Vec3(skull.x, ground, skull.z), 1.8F, 0.35F);
        }

        // It lands: the ground jumps up around it.
        float slam = (s - SLAM) * SONG;
        Vec3 crater = m.along(5.6, -0.4);
        if (slam > 0 && slam < 1.3F) for (int i = 0; i < 30; i++) {
            float a = i * 2.39996F, r = 1.6F + 4.2F * Ease.noise(i, 5), k = Ease.span(slam, 0.035F * r, 0.035F * r + 0.55F + 0.35F * Ease.noise(i, 6));
            if (k <= 0 || k >= 1) continue;
            Vec3 at = m.on(5.6 + Mth.cos(a) * r, -0.4 + Mth.sin(a) * r * 0.9);
            BlockPos under = BlockPos.containing(at.x, at.y - 0.4, at.z);
            float size = 0.45F + 0.4F * Ease.noise(i, 7);
            ground(w, under, at.add(0, (1 + 1.6F * Ease.noise(i, 8)) * Moves.arc(k) - 0.35, 0), size, slam * 260 * (Ease.noise(i, 9) - 0.5F), slam * 200 * (Ease.noise(i, 10) - 0.3F));
        }
        Bits.dust(w, crater, 6.5F, slam / 1.5F, 60, 7, 0xE4DAC4);
        Bits.dust(w, m.along(1.5, 0.8), 3, slam / 1.1F, 26, 8, 0xE4DAC4);
        Fx.ring(w, crater.add(0, 0.05, 0), 9, slam / 0.8F, 0xFFEFD0);
        Fx.glow(w, crater.add(0, 0.6, 0), 5, 0xFFF0D0, slam < 0 ? 0 : 0.8F * (1 - Ease.span(slam, 0, 0.18F)));
        // Heels in the ground.
        for (int i = 0; i < 6; i++) {
            float at = DOWN + 0.11F * i;
            Bits.dust(w, shield(m, at), 0.9F, (s - at) * SONG / 0.7F, 8, 50 + i, 0xE4DAC4);
            Bits.dust(w, sword(m, at + 0.15F), 0.9F, (s - at - 0.15F) * SONG / 0.7F, 8, 60 + i, 0xE4DAC4);
            // His knee.
            float slip = ARCHER + 0.09F * i;
            if (s < FLY) Bits.dust(w, bow(m, slip), 0.8F, (s - slip) * SONG / 0.6F, 9, 90 + i, 0xE4DAC4);
        }

        float roar = (s - ROAR) * SONG;
        Vec3 out = mouth.subtract(skull).normalize();
        if (s < BEHIND) for (int i = 0; i < 3; i++) {
            Fx.ring(w, mouth, 4.5F, (roar - 0.16F * i) / 0.5F, 0xFFD9A0);
            Bits.sparks(w, mouth.add(out.scale(0.4)), roar - 0.16F * i, 2, 20, 30 + i, 0xFFA040);
        }
        arrow(w, t, s, ground);
        // Her blade on his shield.
        Vec3 edge = m.along(-0.1, 0.25).add(0, 2.95, 0);
        float clash = (s - MEET) * SONG;
        Fx.glow(w, edge, 2.2F, 0xFFF6DC, clash < 0 ? 0 : 1 - Ease.span(clash, 0, 0.12F));
        Bits.sparks(w, edge, clash, 2, 50, 71, 0xFFE9A0);
        Bits.sparks(w, edge, clash - 0.05F, 1.2F, 24, 72, 0xFF9A40);
        Fx.ring(w, edge, 2.4F, clash / 0.4F, 0xFFF0D0);
        // Up from the shield, and across its head.
        float off = (s - OFF) * SONG, cut = (s - STRIKE) * SONG;
        if (s < BEHIND) {
            Bits.dust(w, m.along(-2.9, 0.1), 1.6F, off / 0.7F, 22, 45, 0xE4DAC4);
            Fx.ring(w, m.along(-2.02, 0.12).add(0, 1.24, 0), 1.8F, off / 0.4F, 0xFFF0D0);
            Bits.sparks(w, this.skull, cut, 2.6F, 60, 6, 0xFFE9A0);
            Bits.sparks(w, this.skull, cut - 0.03F, 1.4F, 30, 9, 0xFF7A30);
            if (cut >= 0.05F) Fx.glow(w, this.skull, 2.4F, 0xFFF4D0, 0.85F * (1 - Ease.span(cut, 0.05F, 0.18F)));
            Fx.ring(w, this.skull, 3.2F, cut / 0.45F, 0xFFE9B0);
        }
        Bits.dust(w, m.along(-4, 1.35), 1.3F, (s - LANDS) * SONG / 0.7F, 16, 46, 0xE4DAC4);
        for (int i = 0; i < 4; i++) { float at = BEHIND + 0.02F + 0.11F * i; Bits.dust(w, bow(m, at), 0.8F, (s - at) * SONG / 0.6F, 8, 47 + i, 0xE4DAC4); }

        // It breathes in, and what is loose flies to it.
        float in = Ease.smooth(s, BREATH, BURN - 0.1F), burn = (s - BURN) * SONG;
        if (s >= BREATH && burn < 0) {
            Bits.inhale(w, mouth, m.along(-2, 0), (s - BREATH) * SONG, 1 - Ease.smooth(s, STILL - 0.35F, STILL));
            // A little before its body, so that the body does not hide it.
            Vec3 throat = dragon.middle("neck");
            Fx.glow(w, throat.add(w.cam().subtract(throat).normalize().scale(1.3)), 0.4F + 1.9F * in, 0xFF6A18, 0.75F * in);
            Vec3 open = mouth.add(w.cam().subtract(mouth).normalize().scale(0.9));
            Fx.glow(w, open, 0.5F + 2.1F * in * in, 0xFF8A28, 0.95F * in);
            Fx.glow(w, open, 0.25F + 0.9F * in * in, 0xFFF0B0, 0.9F * in * in);
        }
        if (burn < 0) return;
        Vec3 plate = his.add(m.air(0.5, 1, 0).subtract(m.air(0, 0, 0)));
        float flood = Ease.smooth(s, FLOOD - 0.3F, ALL), hot = 0.85F + 0.15F * Mth.sin(t * 37), hit = Moves.wobble((s - 19) * SONG) + Moves.wobble((s - 20) * SONG);
        Bits.blast(w, mouth, plate, burn, 1 + 0.12F * hit + 0.5F * flood, flood);
        Fx.glow(w, mouth, 2.4F, 0xFFB040, 0.9F * hot);
        Fx.glow(w, plate, 2.6F + 0.6F * hit + 3 * flood, 0xFF7A18, 0.55F * hot * Ease.smooth(burn, 0.1F, 0.3F));
        Fx.glow(w, plate, 1 + 0.5F * hit, 0xFFE8B0, 0.6F * hot * Ease.smooth(burn, 0.1F, 0.3F));
        for (int i = 0; i < 9; i++) Bits.sparks(w, plate, burn - 0.15F - i * 0.33F, 1.7F, 18, 20 + i, 0xFFD070);
        // Their heels plough towards the camera.
        for (int i = 0; i < 10; i++) {
            float at = i < 3 ? BURN + 0.05F + 0.1F * i : i < 6 ? 19 + 0.08F * (i - 3) : 20 + 0.08F * (i - 6), k = (s - at) * SONG;
            for (int j = -1; j <= 1; j++) if (k > 0 && k < 0.7F) {
                Vec3 foot = j == 0 ? shield(m, at) : j < 0 ? sword(m, at) : bow(m, at);
                float n = Ease.noise(i, j + 3), q = Ease.noise(j + 9, i);
                Vec3 fly2 = foot.add(m.air(-0.25 - (1.4 + 1.6 * n) * k, 0.1 + (2.2 + q) * k - 6 * k * k, (n - 0.5) * 1.4 * k).subtract(m.air(0, 0, 0)));
                ground(w, BlockPos.containing(foot.x, foot.y - 0.4, foot.z), fly2, 0.13F + 0.1F * q, k * 500 * n, k * 600 * q);
            }
        }
    }

    /** The arrow: its point glows while the bow is drawn, then it is the only thing one looks at, until it is in the dragon's face. */
    private void arrow(WorldDraw w, float t, float s, float ground) {
        Mark m = shot.mark;
        Vec3 from = loosed(m), way = nose.subtract(from).normalize();
        if (s >= ARCHER && s < LOOSE) {
            float k = Ease.smooth(s, ARCHER + 0.2F, LOOSE);
            Fx.glow(w, from, 0.25F + 0.45F * k, 0xFFB040, 0.8F * k);
            Fx.glow(w, from, 0.1F + 0.16F * k, 0xFFF6D8, k);
            for (int i = 0; i < 14; i++) {
                // Light that gathers at the point.
                float a = Mth.frac(t * 2.3F + i / 14F), n = i * 2.4F;
                Fx.glow(w, from.add(m.air(0.2 * Mth.sin(n * 3), Mth.sin(n) * 0.8 * (1 - a), Mth.cos(n) * 0.8 * (1 - a)).subtract(m.air(0, 0, 0))), 0.05F, 0xFFD080, k * a);
            }
        }
        if (s < LOOSE || s >= BEHIND) return;
        float k = flown(s), dt = (s - LOOSE) * SONG, hit = (s - HIT) * SONG;
        Vec3 up = new Vec3(0, 1, 0), side = way.cross(up).normalize(), high = side.cross(way);
        if (s < FLY) Fx.ring(w, from, 0.9F, dt / 0.2F, 0xFFE9B0);
        if (hit < 0) {
            Vec3 at = from.lerp(nose, k);
            double far = at.distanceTo(from);
            Bits.item(w, ARROW, at.subtract(way.scale(0.3)), 0.6F + 0.3F * Ease.smooth(s, LOOSE, FLY) + 0.35F * Ease.smooth(k, 0.55F, 1), View.at(at, nose, 0).yaw() + 90, -45 - View.at(at, nose, 0).pitch(), 0, 0xF000F0);
            Fx.glow(w, at, 0.4F + 0.04F * Mth.sin(t * 60), 0xFF9A30, 0.6F);
            Fx.glow(w, at, 0.13F, 0xFFF8E0, 0.9F);
            // Two ribbons of light that wind around its way.
            for (int j = 0; j < 2; j++) for (int i = 0; i < 26; i++) {
                double a = 0.11 * i, b = a + 0.11;
                if (b > far) break;
                Vec3 p = wind(at, way, side, high, a, far, j), q = wind(at, way, side, high, b, far, j);
                float pa = 0.75F * (1 - i / 26F), pb = 0.75F * (1 - (i + 1) / 26F);
                Fx.sheet(w, j == 0 ? 0xFFC860 : 0xFF7A28, p.add(high.scale(0.035)), pa, q.add(high.scale(0.035)), pb, q.subtract(high.scale(0.035)), pb, p.subtract(high.scale(0.035)), pa);
            }
            for (int i = 1; i < 16; i++) if (0.13 * i < far) Fx.glow(w, at.subtract(way.scale(0.13 * i)), 0.13F * (1 - i / 20F), 0xFFE2A0, 0.6F * (1 - i / 16F));
            // The air streaks past.
            float rush = Ease.smooth(k, 0.05F, 0.4F);
            for (int i = 0; i < 46; i++) {
                float n = Ease.noise(i, 21), a = i * 2.39996F, r = 0.7F + 2.2F * Ease.noise(i, 22);
                Vec3 p = from.lerp(nose, n * 1.05).add(side.scale(Mth.cos(a) * r)).add(high.scale(Mth.sin(a) * r)), q = p.add(way.scale(0.5 + 1.3 * rush));
                if (p.y < ground) continue;
                Fx.sheet(w, 0xFFF4DC, p.add(high.scale(0.01)), 0, q.add(high.scale(0.01)), 0.5F * rush, q.subtract(high.scale(0.01)), 0.5F * rush, p.subtract(high.scale(0.01)), 0);
            }
            return;
        }
        // It bursts in the dragon's face.
        if (s >= OPENING + 0.4F) return;
        // The arrow stays in it, wherever the head goes.
        Vec3 nose = this.nose.add(dragon.middle("head_rot").subtract(face)), front = nose.subtract(way.scale(0.35));
        Bits.item(w, ARROW, nose.subtract(way.scale(0.42)), 1.25F, View.at(from, this.nose, 0).yaw() + 90, -45 - View.at(from, this.nose, 0).pitch() + 5 * Mth.sin(hit * 70) * (float) Math.exp(-7 * hit), 0, 0xF000F0);
        Fx.glow(w, front, 1.7F, 0xFFF6E0, 1 - Ease.span(hit, 0, 0.06F));
        Fx.glow(w, front, 1.9F, 0xFF8A28, 0.55F * (1 - Ease.span(hit, 0.03F, 0.4F)));
        for (int i = 0; i < 3; i++) Fx.burst(w, front, 1.6F + 0.7F * i, (hit - 0.03F * i) / 0.45F, 26, i == 1 ? 0xFFE9A0 : 0xFFA040);
        Bits.sparks(w, front, hit, 2.8F, 70, 5, 0xFFE9A0);
        Bits.sparks(w, front, hit - 0.04F, 1.7F, 40, 8, 0xFF6A20);
        Bits.dust(w, front, 1.2F, (hit - 0.1F) / 0.8F, 16, 11, 0x6A5A50);
    }

    /** A place on the ribbon j, so far behind the point of the arrow. */
    private static Vec3 wind(Vec3 at, Vec3 way, Vec3 side, Vec3 high, double back, double far, int j) {
        double a = (far - back) * 5.5 + j * Math.PI, r = 0.03 + 0.05 * back;
        return at.subtract(way.scale(back)).add(side.scale(Math.cos(a) * r)).add(high.scale(Math.sin(a) * r));
    }

    /** What still moves at the castle: two torn flags, embers, and the birds, until the dragon comes. */
    private void ruins(WorldDraw w, float t) {
        Mark m = shot.mark;
        float s = t / SONG;
        if (w.solid()) for (int x : new int[] {-27, -5}) {
            Vec3 c = m.air(x, Moor.HILL + 16, Moor.WALL + 6.4).subtract(w.cam());
            var p = w.pose();
            p.pushPose();
            p.translate(c.x, c.y, c.z);
            p.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-m.face(0)));
            Bits.cloth(p, w.buffers(), false, 4.4F, 9, t * 0.7F + x, 0.12F + 0.06F * Mth.sin(t * 1.3F + x), Bits.light(w, m.air(0, 3, 0)));
            p.popPose();
        }
        int[][] embers = {{-14, 7, -72}, {22, 6, -46}, {-48, 5, -44}, {56, 5, 12}, {-60, 24, -26}};
        for (int[] e : embers) Fx.glow(w, m.air(e[0], e[1], e[2]), 5 + Mth.sin(t * 7 + e[0]), 0xFF7A28, 0.22F + 0.2F * dusk(s) + 0.05F * Mth.sin(t * 11 + e[1]));
        float off = (s - SLAM - 0.15F) * SONG;
        if (off > 0) for (int i = 0; i < 2; i++) Air.birds(w, t, m.air(-14 + 34 * i - (6 + 5 * i) * off, Moor.HILL + 24 + 5 * off, -62 + 7 * off), m.air(-7, 5, 7).subtract(m.air(0, 0, 0)), 15, 1.2F, 0x1E2028, 0.9F);
    }

    /** A piece of the ground, somewhere else. */
    private void ground(WorldDraw w, BlockPos from, Vec3 at, float size, float turn, float tip) {
        Bits.block(w, (Ease.noise(from.getX(), from.getZ()) < 0.6F ? Blocks.DIRT : Blocks.COARSE_DIRT).defaultBlockState(), at, size, size, turn, tip, Bits.light(w, at));
    }

    // ---- what one hears ----

    private static SoundEvent own(String name) { return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(MOD, "entity.dragon." + name)); }

    @Override public void sounds(Cues c) {
        Mark m = shot.mark;
        Cues at = (s, what) -> c.at(s * SONG / BEAT, what);
        at.at(0, () -> sound(SoundEvents.BREEZE_IDLE_AIR, m.air(4, 2, 0), 0.5F, 0.8F));
        at.at(1.4F, () -> sound(SoundEvents.BREEZE_IDLE_AIR, m.air(6, 2, 2), 0.6F, 0.6F));
        at.at(SHINE - 0.3F, () -> { sound(SoundEvents.ARMOR_EQUIP_IRON.value(), m.air(4, 1.5, 1), 1.5F, 0.8F); sound(SoundEvents.TRIDENT_RETURN, m.air(4, 1.5, 1), 1.7F, 0.7F); });
        at.at(BACK + 0.8F, () -> { sound(SoundEvents.ARMOR_EQUIP_IRON.value(), m.air(6, 1, 0.5), 0.8F, 0.9F); sound(SoundEvents.SHIELD_BLOCK, m.air(6, 1, 0.5), 0.7F, 0.35F); });
        at.at(5.6F, () -> sound(SoundEvents.PLAYER_ATTACK_SWEEP, m.air(6, 1, 0.5), 0.7F, 0.5F));
        for (int i = 0; i < 9; i++) { float s = RUN + 0.05F + 0.27F * i; at.at(s, () -> { sound(SoundEvents.GRASS_STEP, m.air(4, 0, 4), 1.1F, 0.5F); sound(SoundEvents.GRASS_STEP, m.air(-4, 0, 4), 0.95F, 0.5F); }); }
        at.at(LEAP, () -> sound(SoundEvents.BREEZE_JUMP, m.air(0, 1, 5), 1.1F, 0.6F));
        at.at(LEAP + 0.25F, () -> sound(own("wing"), m.air(4, 7, 3), 0.7F, 1));
        at.at(MEET, () -> { sound(SoundEvents.SHIELD_BLOCK, m.air(0, 3, 3), 1.1F, 1.2F); sound(SoundEvents.ANVIL_LAND, m.air(0, 3, 3), 1.9F, 0.35F); sound(SoundEvents.PLAYER_ATTACK_SWEEP, m.air(0, 3, 3), 1.2F, 0.8F); });
        at.at(LEAP + 1.2F, () -> sound(own("wing"), m.air(3, 6, 4), 0.8F, 1.2F));
        at.at(SLAM, () -> { sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, m.air(2, 0, 5), 0.7F, 1.2F); sound(SoundEvents.GENERIC_EXPLODE.value(), m.air(3, 0, 4), 0.6F, 0.7F); });
        at.at(DOWN, () -> { thud(m.air(-2.7, 0, 4)); sound(SoundEvents.GRAVEL_STEP, m.air(-3, 0, 5), 0.7F, 0.9F); });
        at.at(ROAR - 0.1F, () -> sound(own("roar"), m.air(2, 4, 5), 0.95F, 1.3F));
        at.at(ARCHER, () -> { sound(SoundEvents.GRAVEL_STEP, m.air(-9, 0, 1), 0.7F, 1.2F); sound(SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), m.air(-8.5, 1.2, 1), 0.9F, 0.8F); });
        at.at(LOOSE, () -> { sound(SoundEvents.ARROW_SHOOT, m.air(-8.5, 1.2, 1.5), 0.8F, 1.3F); sound(SoundEvents.TRIDENT_THROW.value(), m.air(-8.5, 1.2, 1.5), 1.2F, 0.9F); });
        at.at(FLY + 0.15F, () -> sound(SoundEvents.TRIDENT_RIPTIDE_2.value(), nose, 1.3F, 0.7F));
        at.at(HIT, () -> { sound(SoundEvents.ARROW_HIT, nose, 0.9F, 1.2F); sound(SoundEvents.GENERIC_EXPLODE.value(), nose, 1.3F, 0.7F); sound(own("hit"), nose, 1, 1.1F); });
        at.at(STEP, () -> sound(SoundEvents.SHIELD_BLOCK, m.air(-3, 1, 0), 0.8F, 1));
        at.at(OFF, () -> { sound(SoundEvents.BREEZE_JUMP, m.air(-3, 1, 0), 1, 0.9F); sound(SoundEvents.PLAYER_ATTACK_SWEEP, m.air(-3, 1, 0), 0.8F, 0.6F); });
        at.at(STRIKE - 0.08F, () -> sound(SoundEvents.PLAYER_ATTACK_SWEEP, skull, 0.9F, 1.3F));
        at.at(STRIKE, () -> { sound(SoundEvents.PLAYER_ATTACK_CRIT, skull, 0.8F, 1.4F); sound(SoundEvents.ANVIL_LAND, skull, 1.7F, 0.35F); sound(own("hit"), skull, 0.9F, 1.1F); });
        at.at(LANDS, () -> thud(m.air(-4, 0, 1)));
        at.at(LANDS + 0.2F, () -> sound(SoundEvents.SHIELD_BLOCK, m.air(-4, 1, 0), 0.7F, 0.8F));
        at.at(BREATH, () -> { sound(SoundEvents.BREEZE_INHALE, m.air(-3, 2, 0), 0.5F, 1.2F); sound(SoundEvents.WARDEN_SONIC_CHARGE, m.air(-2, 2, 0), 0.7F, 0.6F); });
        at.at(15.9F, () -> sound(SoundEvents.CROSSBOW_LOADING_MIDDLE.value(), m.air(-5, 1.5, 0.5), 0.8F, 0.7F));
        at.at(STILL + 0.1F, () -> sound(SoundEvents.WARDEN_HEARTBEAT, m.air(-6, 1, 0), 0.8F, 1.3F));
        at.at(STILL + 0.55F, () -> sound(SoundEvents.WARDEN_HEARTBEAT, m.air(-6, 1, 0), 0.8F, 1.3F));
        at.at(BURN, () -> { sound(own("firelayer"), m.air(-4, 2, 0), 0.9F, 1.3F); sound(own("roar"), m.air(0, 2, 0), 1.2F, 0.8F); sound(SoundEvents.FIRECHARGE_USE, m.air(-5, 1, 0), 0.6F, 1.2F); });
        for (float s : new float[] {18.6F, 19.3F, 20.2F, 20.9F}) at.at(s, () -> sound(SoundEvents.BLAZE_SHOOT, m.air(-5, 1, 0), 0.5F, 0.7F));
        for (float s : new float[] {19, 20}) at.at(s, () -> sound(SoundEvents.SHIELD_BLOCK, m.air(-5, 1, 0), 0.6F, 1.1F));
        at.at(FLOOD, () -> sound(SoundEvents.FIRECHARGE_USE, m.air(-6, 1, 0), 0.45F, 1.4F));
    }
}
