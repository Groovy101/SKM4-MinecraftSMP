package dev.skm4.intro.client.scene.life;

import dev.skm4.intro.client.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Two with sword and shield, through a long lens that slowly goes round them. He strikes twice, she jumps right over him, and then there is a tap on his head. */
public final class Sparring extends Part {
    private static final ItemStack IRON = new ItemStack(Items.IRON_SWORD), GOLD = new ItemStack(Items.GOLDEN_SWORD), SHIELD = new ItemStack(Items.SHIELD), SHIELD2 = new ItemStack(Items.SHIELD);
    private static final float ONE = 1.5F, TWO = 2.5F, UP = 3.25F, DOWN = 4.75F, BONK = 6;
    /** She lets go of the shield as she leaps, it is only in the way up there. */
    private static final float LOSE = UP + 0.12F;

    @Override public void prepare(Set set, Stage.Spot spot) {
        super.prepare(set, spot);
        shot = Shot.find(set.stage, spot, 320, 180, LENGTH, (m, t) -> {
            float k = Ease.glide(t / LENGTH), a = (-13 + 27 * k) * Mth.DEG_TO_RAD, far = 9 - 1.3F * k;
            return new Shot.Frame(m.air(Mth.sin(a) * far, 1.15 + 0.25 * k, Mth.cos(a) * far), m.air(-0.15 + 0.1 * k, 1.35, 0), 31);
        }, new Vec3(-1.5, 1.6, 0), new Vec3(1.5, 1.6, 0), new Vec3(0, 3, 0), new Vec3(-1.6, 0.5, 0), new Vec3(1.5, 0.5, 0));
    }

    /** Where he is: right in the picture. */
    private static float his(float b) {
        float x = -1.75F + 0.25F * Ease.smooth(b, 0, 1);
        x += 0.95F * Ease.out(Ease.span(b, ONE - 0.3F, ONE)) - 0.35F * Ease.smooth(b, ONE + 0.1F, TWO - 0.4F);
        x += 0.75F * Ease.out(Ease.span(b, TWO - 0.25F, TWO));
        // The third blow meets nothing, and he stumbles after it.
        return x + 0.75F * Ease.out(Ease.span(b, 3.9F, 4.6F));
    }

    private static float hers(float b) {
        float x = 1.45F + 0.1F * Mth.sin(b * 2);
        x += 0.35F * Ease.out(Ease.span(b, ONE, ONE + 0.5F)) + 0.3F * Ease.out(Ease.span(b, TWO, TWO + 0.4F));
        x = Mth.lerp(Ease.span(b, UP, DOWN), x, -1.35F);
        return x + 0.72F * Ease.smooth(b, BONK - 1, BONK - 0.3F) - 0.55F * Ease.out(Ease.span(b, BONK + 0.3F, BONK + 1));
    }

    @Override public void pose(Pupils p, float t, float b) {
        Mark m = shot.mark;
        // Both dance on their toes, a little round each other.
        float ready = 1 - Ease.smooth(b, 0.7F, 1.2F), z = 0.55F * Mth.sin(b * 1.4F + 0.4F) * ready;
        float hop = Math.abs(Mth.sin(b * Mth.PI)) * 0.09F;
        float dizzy = Ease.smooth(b, BONK, BONK + 0.4F), dt = (b - BONK) * BEAT;

        float x = his(b), hit1 = (b - ONE) * BEAT, hit2 = (b - TWO) * BEAT, hit3 = (b - 3.95F) * BEAT;
        // He notices too late, turns round when it has hit him.
        float around = Ease.pop(Ease.span(b, BONK + 0.45F, BONK + 1.2F));
        var he = p.ezra.put(m.along(x, z).add(0, b < 1.1F ? hop : 0, 0), m.face(90 - 128 * around)).hold(IRON, SHIELD);
        float cut = b < 2 ? Moves.blow(hit1) : b < 3.3F ? Moves.blow(hit2) : Moves.blow(hit3);
        float tipsy = dizzy * (1 - Ease.smooth(b, BONK + 1.4F, 8.4F));
        var walk = Moves.walk(x, 1.1F * Math.min(1, 4 * Math.abs(his(b + 0.05F) - his(b - 0.05F))));
        he.gesture(Moves.mix(Moves.both(Moves.both(Moves.both(Moves.idle(t * 2, 0), walk), b < 2 ? Moves.thrust(cut) : Moves.slash(cut)), Moves.guard(b < 1.2F ? 0.8F : 0.2F)),
                Moves.both(Moves.idle(t, 0), Moves.wave(t * 0.7F)), Ease.smooth(b, BONK + 0.8F, BONK + 1.5F)));
        he.squash(1 - 0.42F * Moves.wobble(dt) - 0.05F * Math.max(0, cut));
        he.tilt((b < 3 ? 9 * (cut < 0 ? 1 : -cut) : 14 * Moves.arc(Ease.span(b, 3.8F, 5.2F))), tipsy * 9 * Mth.sin(b * 5));
        if (b < 3.2F) he.lookAt(m.air(hers(b), 1.45, z * -1));
        else if (b < 4) he.lookAt(her(m, b).add(0, 1, 0));
        else if (b < BONK) he.look(m.face(90 + 55 * Mth.sin((b - 4.2F) * 3.1F)), -4);
        else he.look(m.face(90 - 140 * around + 18 * tipsy * Mth.sin(b * 5)), 10 - 16 * around);

        float leap = Ease.clamp((b - UP) / (DOWN - UP)), air = (b - UP) * BEAT, long_ = (DOWN - UP) * BEAT;
        // Halfway over his head she turns round, so she lands looking at his back.
        var she = p.devi.put(her(m, b).add(0, b < 1.1F ? hop * 0.8F : 0, 0), m.face(b < DOWN ? -90 : 90)).hold(GOLD, b < LOSE ? SHIELD2 : null);
        float block = Math.max(Ease.window(b, 0.8F, 1.3F, 2.8F, 3.1F), 0.5F * (1 - Ease.smooth(b, 0.8F, 1.3F)));
        float tap = Moves.blow(dt);
        she.guard(b > ONE - 0.7F && b < TWO + 0.4F);
        boolean flying = b > UP && b < DOWN;
        var stand = Moves.both(Moves.both(Moves.idle(t * 2, 3), Moves.walk(hers(b), b > DOWN && b < BONK ? 0.7F : 0)), b < LOSE ? Moves.both(Moves.guard(block), Moves.slash(tap)) : Moves.slash(tap));
        var won = Moves.both(Moves.idle(t, 3), Moves.raise());
        she.gesture(flying ? Moves.mix(stand, Moves.tuck(1), Ease.window(leap, 0.05F, 0.3F, 0.7F, 0.97F)) : Moves.mix(stand, won, Ease.pop(Ease.span(b, BONK + 0.9F, BONK + 1.5F))));
        if (flying) she.turn(360 * Ease.smooth(leap, 0.08F, 0.92F), 0, 180 * Ease.smooth(leap, 0.45F, 1), 0.95F);
        else she.tilt(-7 * Math.max(0, Moves.wobble(hit1)) - 13 * Math.max(0, Moves.wobble(hit2)), 0);
        she.squash(b > 3 && b < 5.6F ? Moves.spring(air, long_) : 1 - 0.1F * Moves.wobble(hit1) - 0.2F * Moves.wobble(hit2));
        if (b < 3) she.lookAt(m.air(his(b), 1.5, z));
        else if (b > BONK + 0.8F) she.look(m.face(-15), -3);
        else if (!flying) she.lookAt(m.air(his(b), 1.5, 0));
    }

    private Vec3 her(Mark m, float b) {
        float k = Ease.clamp((b - UP) / (DOWN - UP)), ready = 1 - Ease.smooth(b, 0.7F, 1.2F);
        return m.along(hers(b), -0.55F * Mth.sin(b * 1.4F + 0.4F) * ready).add(0, 1.95 * Moves.arc(k), 0);
    }

    @Override public void draw(WorldDraw w, float t, float b) {
        super.draw(w, t, b);
        Mark m = shot.mark;
        lit(w, m.along(his(b), 0), 0);
        lit(w, her(m, b), her(m, b).y - m.along(hers(b), 0).y);
        Vec3 one = m.air(0.85, 1.2, 0.35), two = m.air(1.35, 1.45, 0.3), head = m.air(his(BONK), 1.95, 0.1);
        Bits.sparks(w, one, (b - ONE) * BEAT, 1, 18, 1, 0xFFD060);
        Bits.sparks(w, two, (b - TWO) * BEAT, 1.5F, 28, 2, 0xFFB840);
        Bits.sparks(w, head, (b - BONK) * BEAT, 0.9F, 14, 5, 0xFFF0A0);
        Bits.dust(w, m.on(his(ONE), 0), 0.9F, (b - ONE) * BEAT / 0.7F, 8, 1, 0xE4DAC4);
        Bits.dust(w, m.on(hers(TWO) + 0.2, 0), 1.2F, (b - TWO) * BEAT / 0.8F, 10, 2, 0xE4DAC4);
        Bits.dust(w, m.on(hers(UP), 0), 1.3F, (b - UP) * BEAT / 0.8F, 12, 3, 0xE4DAC4);
        Bits.dust(w, m.on(-1.35, 0), 1.7F, (b - DOWN) * BEAT / 0.9F, 16, 4, 0xE4DAC4);
        float fly = (b - LOSE) * BEAT;
        if (fly > 0) {
            // It falls, bounces once and lies flat.
            float down = 0.52F, hop = fly < down ? 0 : 0.35F * Moves.arc((fly - down) / 0.32F), on = Math.min(fly, down + 0.32F);
            Vec3 at = m.along(hers(UP) + 0.4 + 1.25 * on, -0.5);
            at = at.add(0, 0.12 + (fly < down ? 1.0 + 1.6 * fly - (1.0 + 1.6 * down) / (down * down) * fly * fly : 0) + hop, 0);
            Bits.item(w, SHIELD2, at, 1, m.face(20) + 200 * on, 0, -90 * Ease.smooth(fly, 0, down) + 360 * Ease.smooth(fly, 0, down), Bits.light(w, at));
            Bits.dust(w, m.on(hers(UP) + 1.1, -0.5), 0.9F, (fly - down) / 0.7F, 8, 6, 0xE4DAC4);
        }
        // Stars that go round his head.
        float k = Ease.window(b, BONK + 0.1F, BONK + 0.5F, 7.6F, 8.2F);
        if (k > 0.05F) for (int i = 0; i < 4; i++) {
            float a = b * 3.4F + i * Mth.TWO_PI / 4;
            Vec3 at = m.along(his(b) + Mth.cos(a) * 0.48, Mth.sin(a) * 0.48).add(0, 2.12 + 0.05 * Mth.sin(b * 6 + i), 0);
            Bits.block(w, Blocks.GOLD_BLOCK.defaultBlockState(), at, 0.1F * k, 0.1F * k, b * 200, 40, 0xF000F0);
        }
    }

    @Override public View camera(float t) {
        View v = super.camera(t);
        // The heavy blow shakes the long lens a little, and it follows her upwards.
        float a = Moves.wobble(t - TWO * BEAT) * 0.35F - 4.2F * Mth.sin(Mth.PI * Ease.smooth(t / BEAT, UP - 0.3F, DOWN + 0.5F));
        return new View(v.pos(), v.yaw() + a * 0.1F, v.pitch() + a, v.roll(), v.fov());
    }

    @Override public float sun(float t) { return 3600 + t * 18; }
    @Override public Look.Grade grade(float t) { return Look.PLAIN.warmth(0.3F).focus(9.5F, 0.6F); }

    @Override public void sounds(Cues c) {
        Mark m = shot.mark;
        c.at(ONE - 0.15F, () -> sound(SoundEvents.PLAYER_ATTACK_SWEEP, m.air(0, 1, 0), 1.2F, 0.6F));
        c.at(ONE, () -> sound(SoundEvents.SHIELD_BLOCK, m.air(1, 1, 0), 1.1F, 0.8F));
        c.at(TWO, () -> { sound(SoundEvents.SHIELD_BLOCK, m.air(1, 1, 0), 0.85F, 1); sound(SoundEvents.ANVIL_LAND, m.air(1, 1, 0), 1.9F, 0.15F); });
        c.at(UP, () -> sound(SoundEvents.BREEZE_JUMP, m.air(1, 0, 0), 1.3F, 0.5F));
        c.at(3.95F, () -> sound(SoundEvents.PLAYER_ATTACK_SWEEP, m.air(0, 1, 0), 0.9F, 0.7F));
        c.at(LOSE + 0.94F, () -> sound(SoundEvents.SHIELD_BLOCK, m.air(2, 0, 0), 0.6F, 0.5F));
        c.at(DOWN, () -> thud(m.air(-1, 0, 0)));
        c.at(BONK, () -> { sound(SoundEvents.WOOD_HIT, m.air(0, 2, 0), 0.7F, 1); sound(SoundEvents.NOTE_BLOCK_BELL.value(), m.air(0, 2, 0), 1.6F, 0.5F); });
    }
}
