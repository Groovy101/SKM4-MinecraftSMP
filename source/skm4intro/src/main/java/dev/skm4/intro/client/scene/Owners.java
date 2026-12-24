package dev.skm4.intro.client.scene;

import dev.skm4.intro.client.*;
import dev.skm4.intro.client.scene.life.Blossom;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Mona falls out of the evening sun, Melly wants the pizza back. Four shots under a cherry tree, the low sun behind them. */
public final class Owners extends Scene {
    private static final float BAR = Film.BAR, BEAT = Moves.BEAT;
    /** Mona hits the ground, together with the music. */
    private static final float HIT = 2.61F, FALL = 1.75F;
    private static final float CLOSE = 2 * BAR, MELLY = 3 * BAR, CHASE = 4 * BAR;
    /** Melly stands still; they set off; they run into each other; the pizza comes down as two; back to back. */
    private static final float STOP = MELLY + 0.9F, GO = CHASE + 0.42F, BUMP = CHASE + 3 * BEAT, FIVE = BUMP + BEAT, POSE = FIVE + 0.62F;

    private Shot hush, hero, both, gag;
    private Actor mona, melly;
    /** Their ways around the tree, seen from the mark: x right, z towards the camera. Melly gives up behind it and comes back another way. */
    private Rail his, hers, back;
    private Stage.Spot plaza;
    private Blossom tree;
    private Air.Horizon horizon;
    private net.minecraft.world.level.block.state.BlockState ground;

    public Owners(float from, float to) { super("owners", from, to); }

    @Override protected void prepare() {
        plaza = place(set.stage);
        horizon = new Air.Horizon(set.stage);
        // The sun goes down in the west, so the camera looks there, with the sun left of the middle.
        float east = 290;
        hush = Shot.find(set.stage, plaza, east, 180, CLOSE, (m, t) -> {
            float k = Ease.glide(t / CLOSE);
            return new Shot.Frame(m.air(-1.6 + 0.9 * k, 0.55 + 0.05 * k, 7.2 - 2.3 * k), m.air(0.1, 1.9 - 0.45 * k, 0), 44);
        }, new Vec3(0, 1.7, 0), new Vec3(0, 0.4, 0), new Vec3(0, 5, 0), new Vec3(-0.95, 1.7, 0), new Vec3(0.95, 1.7, 0));
        float side = hush.mark.yaw();
        hero = Shot.find(set.stage, plaza, side, 60, BAR, (m, t) -> {
            float k = Ease.glide(t / BAR);
            return new Shot.Frame(m.air(0.95 - 0.3 * k, 0.72 + 0.1 * k, 3.7 - 0.5 * k), m.air(0.64 - 0.06 * k, 1.36, 0), 40);
        }, new Vec3(0, 1.7, 0), new Vec3(0, 0.9, 0));
        both = Shot.find(set.stage, plaza, side, 60, BAR, (m, t) -> {
            float k = Ease.glide(t / BAR);
            return new Shot.Frame(m.air(-0.5 + 0.9 * k, 1.0 + 0.1 * k, 5.2 - 0.5 * k), m.air(0.5 + 0.1 * k, 1.3, 0), 44);
        }, new Vec3(-0.95, 1.7, 0), new Vec3(0.95, 1.7, 0), new Vec3(2.6, 1, 0));
        gag = Shot.find(set.stage, plaza, side, 60, length - CHASE, (m, t) -> {
            float k = Ease.glide(t / (length - CHASE)), b = Ease.smooth(t + CHASE, BUMP - 0.3F, POSE);
            // Turns a little after them, comes back for the end and keeps moving in.
            float look = 1.5F * Ease.window(t + CHASE, GO - 0.2F, GO + 0.6F, BUMP - 0.45F, BUMP + 0.1F);
            return new Shot.Frame(m.air(0.35 - 0.35 * k, 1.25 - 0.35 * b, 5.0 - 0.8 * k - 0.35 * b), m.air(look, 1.35 + 0.12 * b, 0), 48 - 3 * b);
        }, new Vec3(-0.6, 1.7, 0), new Vec3(0.6, 1.7, 0), new Vec3(2.6, 1.3, -0.4), new Vec3(4, 1.3, -2));
        his = Rail.through(new Vec3(-0.95, 0, 0), new Vec3(-0.1, 0, -1.2), new Vec3(1.2, 0, -2.9), new Vec3(2.6, 0, -3.5), new Vec3(4.0, 0, -2.5), new Vec3(3.7, 0, -0.9), new Vec3(2.0, 0, 0.1), new Vec3(0.55, 0, 0.05));
        hers = Rail.through(new Vec3(0.95, 0, 0), new Vec3(0.3, 0, -0.9), new Vec3(0.9, 0, -2.3), new Vec3(1.9, 0, -3.3));
        back = Rail.through(new Vec3(1.9, 0, -3.3), new Vec3(0.6, 0, -2.5), new Vec3(-0.45, 0, -1.2), new Vec3(-0.5, 0, 0.05));
        tree = new Blossom(hush.mark, 2.6, -2, -3.8, -3.1);
        var under = plaza.deck() ? net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState() : set.level.getBlockState(net.minecraft.core.BlockPos.containing(plaza.at().add(0, -0.5, 0)));
        ground = under.isAir() ? net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState() : under;

        Vec3 at = plaza.at();
        cue(HIT - FALL, () -> { Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 0.7F); Score.sound(SoundEvents.CHERRY_LEAVES_BREAK, at, 0.8F, 0.5F); });
        cue(HIT - 1.2F, () -> { Score.sound(SoundEvents.FIREWORK_ROCKET_LAUNCH, at.add(0, 12, 0), 0.55F, 0.7F); Score.sound(SoundEvents.PARROT_FLY, at, 1, 0.8F); });
        cue(HIT, () -> { Score.sound(SoundEvents.MACE_SMASH_GROUND_HEAVY, at, 0.9F, 1); Score.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 1.4F, 0.35F); });
        cue(CLOSE + 0.35F, () -> Score.sound(SoundEvents.ITEM_PICKUP, at, 0.8F, 0.8F));
        cue(MELLY, () -> Score.sound(SoundEvents.PLAYER_ATTACK_SWEEP, at, 0.7F, 0.8F));
        cue(MELLY + 0.25F, () -> Score.sound(SoundEvents.SAND_BREAK, at, 0.8F, 0.8F));
        cue(MELLY + 2 * BEAT, () -> Score.sound(SoundEvents.CAT_HISS, at, 1.3F, 0.35F));
        for (int i = 0; i < 9; i++) { float t = GO + 0.08F + i * 0.13F; cue(t, () -> Score.sound(SoundEvents.GRASS_STEP, on(hisWay(t)), 1.3F, 0.8F)); }
        cue(BUMP, () -> { Score.sound(SoundEvents.SLIME_BLOCK_HIT, at, 0.8F, 1); Score.sound(SoundEvents.PLAYER_SMALL_FALL, at, 0.8F, 0.8F); });
        cue(FIVE, () -> { Score.sound(SoundEvents.PLAYER_ATTACK_CRIT, at, 1.2F, 0.9F); Score.sound(SoundEvents.PLAYER_LEVELUP, at, 1.3F, 0.4F); });
        cue(POSE + 0.05F, () -> Score.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F, 0.9F));
    }

    /** The plaza if one can see the evening sky from there. In a wood or a dip it gets a floor above the trees. */
    private static Stage.Spot place(Stage st) {
        Stage.Spot s = Mark.free(st, st.plaza);
        if (!s.deck() && open(st, s.at())) return s;
        Stage.Spot d = s.deck() ? s : Mark.free(st, new Stage.Spot(s.at(), 6, true, s.floor()));
        int up = 0;
        while (up < 14 && !open(st, d.at().add(0, up, 0))) up += 2;
        // A mountain in the west is not worth a climb.
        return new Stage.Spot(d.at().add(0, up < 14 ? up : 0, 0), 6, true, d.floor());
    }

    private static boolean open(Stage st, Vec3 at) {
        for (int b = 160; b <= 240; b += 10) if (Air.skyline(st, at.add(0, 1.6, 0), b) > 7) return false;
        return true;
    }

    /** Where Mona is on the way down, seen from the mark: out of the sun, slower and slower to the eye because it comes straight at the camera. */
    private Vec3 fall(float dt) {
        float k = Math.max(0, -dt / FALL);
        return hush.mark.air(-10 * k * k, 0, -80 * Math.pow(k, 1.6)).add(0, hush.mark.on(0, 0).y - plaza.at().y + 34 * k, 0);
    }

    @Override protected void enter() {
        mona = set.cast.actor("mona", true);
        melly = set.cast.actor("melly", true);
    }

    private Shot shot(float t) { return t < CLOSE ? hush : t < MELLY ? hero : t < CHASE ? both : gag; }
    private float begun(float t) { return t < CLOSE ? 0 : t < MELLY ? CLOSE : t < CHASE ? MELLY : CHASE; }

    @Override protected View camera(float t) {
        View v = shot(t).at(t - begun(t)).breathe(t, 0.9F);
        // The ground trembles under him, and once more when they run into each other.
        float dt = t - HIT, shake = dt > 0 ? (float) Math.exp(-3.8 * dt) : 0;
        float a = shake * 2.6F * Mth.sin(dt * 47) + 0.5F * Moves.wobble(t - BUMP), b = shake * 1.3F * Mth.sin(dt * 39 + 1);
        // Looks up at what is coming, and down with it.
        float up = 7 * Ease.window(t, 0.2F, HIT - 1.0F, HIT - 0.7F, HIT + 0.02F);
        return new View(v.pos(), v.yaw() + b, v.pitch() + a - up, v.roll() + b * 0.8F, v.fov());
    }

    private Vec3 on(Vec3 p) { return gag.mark.along(p.x, p.z); }

    /** Off quickly, evenly round the tree. */
    private Vec3 hisWay(float t) { return his.at(round(t)); }
    private static float round(float t) { float k = Ease.span(t, GO, BUMP); return 0.5F * k + 0.5F * Mth.sin(k * Mth.HALF_PI); }

    private static final float TURN = BUMP - 0.62F;
    private Vec3 herWay(float t) { return t < TURN ? hers.at(Ease.smooth(t, GO + 0.1F, TURN + 0.1F) / Ease.smooth(TURN, GO + 0.1F, TURN + 0.1F)) : back.at(Ease.glide(Ease.span(t, TURN, BUMP))); }

    @Override protected void pose(float t) {
        if (t < HIT - FALL * 0.75F) mona.away();
        else if (t < CLOSE) arrive(t);
        else if (t < MELLY) greet(t);
        else if (t < CHASE) meet(t);
        else chase(t);
        if (t < MELLY) melly.away();
    }

    private void arrive(float t) {
        Mark m = hush.mark;
        float dt = t - HIT, up = Ease.span(dt, 1.0F, 1.45F);
        mona.put(dt < 0 ? fall(dt) : m.on(0, 0), m.face(dt < 0 ? 500 * -dt / FALL - 14 : -14 + 6 * Ease.smooth(up)));
        // Rows with his arms like somebody who has not planned this, but lands like somebody who has.
        var standing = Moves.both(Moves.idle(t, 0), Moves.hips());
        mona.gesture(dt < 0 ? Moves.fall(t) : up < 1 && up > 0 ? Moves.mix(Moves.land(1), standing, Ease.pop(up)) : up > 0 ? standing : Moves.land(1));
        mona.squash(dt < 0 ? 1.28F : up > 0 ? 1 + 0.14F * Mth.sin(up * Mth.PI) - 0.06F * Moves.wobble(dt - 1.45F) : 1 - 0.45F * Moves.wobble(dt));
        // First down at the ground, then slowly up into the camera.
        float lift = Ease.pop(Ease.span(dt, 0.55F, 0.95F));
        Vec3 eye = hush.at(t).pos();
        float yaw = Mark.towards(mona.position(), eye);
        // Shakes the dust out of his ears.
        float shake = Ease.window(dt, 0.95F, 1.05F, 1.35F, 1.5F) * Mth.sin(dt * 32) * 16;
        mona.look(Mth.rotLerp(lift, mona.yBodyRot, yaw) + shake, dt < 0 ? 25 : Mth.lerp(lift, 48, up > 0 ? -9 + 3 * up : -22 + 13 * Ease.smooth(up)));
    }

    private void greet(float t) {
        Mark m = hero.mark;
        float dt = t - CLOSE, out = Ease.pop(Ease.span(dt, 0.35F, 0.7F)), wave = Ease.smooth(dt, 0.85F, 1.15F);
        mona.put(m.on(0, 0), m.face(6));
        var stand = Moves.idle(t, 0);
        // Behind the back - and there it is.
        var hidden = Moves.both(stand, Moves.mix(Moves.hips(), Moves.hide(), Ease.smooth(dt, 0, 0.3F)));
        var shown = Moves.both(stand, Moves.show(1.0F));
        var waving = Moves.both(shown, Moves.waveLeft(t));
        mona.gesture(dt < 0.35F ? hidden : wave == 0 ? Moves.mix(hidden, shown, out) : Moves.mix(shown, waving, Ease.pop(wave)));
        mona.carry(Bits.pizza(Ease.pop(Ease.span(dt, 0.3F, 0.55F))), null);
        mona.squash(1 - 0.06F * Ease.window(dt, 0.1F, 0.3F, 0.32F, 0.42F) + 0.05F * Moves.arc(Ease.span(dt, 0.35F, 0.7F)) + 0.012F * Mth.sin(dt * 11) * wave);
        Vec3 eye = hero.at(dt).pos();
        mona.lookAt(eye);
        // A glance at the pizza first, he is proud of it.
        float glance = Ease.window(dt, 0.35F, 0.5F, 0.75F, 0.95F);
        mona.look(mona.getYHeadRot() + 24 * glance, mona.getXRot() + 22 * glance);
    }

    private void meet(float t) {
        Mark m = both.mark;
        float dt = t - MELLY, slide = Ease.clamp(dt / (STOP - MELLY)), brake = 1 - (1 - slide) * (1 - slide) * (1 - slide), seen = Ease.smooth(dt, 0.35F, 0.6F), hide = Ease.smooth(dt, 1.75F, 2.05F);
        Vec3 eye = both.at(dt).pos();
        float x = Mth.lerp(brake, 6.5F, 0.95F) + 0.12F * Moves.wobble(t - STOP);
        // Turns twice while sliding in, leaning back against it.
        float around = 720 * (1 - Ease.out(slide)), settle = Moves.wobble(t - STOP);
        melly.put(m.along(x, 0).lerp(m.on(x, 0), slide), m.face(-28));
        var stand = Moves.both(Moves.idle(t, 5), Moves.hips());
        var ask = Moves.both(Moves.both(Moves.idle(t, 5), Moves.hips()), Moves.point(true));
        float pointing = Ease.pop(Ease.span(dt, 1.15F, 1.4F));
        melly.gesture(slide < 1 ? Moves.both(Moves.rest(), Moves.mix(Moves.cheer(t), Moves.shrug(1), slide)) : pointing == 0 ? Moves.mix(Moves.both(Moves.rest(), Moves.shrug(1)), stand, Ease.pop(Ease.span(t, STOP, STOP + 0.25F))) : Moves.mix(stand, ask, pointing));
        melly.turn(0, slide < 1 ? 20 * (1 - slide * slide) : -9 * settle, around, 0);
        melly.squash(1 - 0.05F * (1 - slide) + 0.09F * settle);
        if (slide < 0.8F) melly.lookAt(eye); else melly.lookAt(m.air(-0.95, 1.55, 1.1));

        // He munches, jumps when something orange shoots past, and lets the pizza vanish.
        float fright = Ease.span(dt, 0.32F, 0.72F), hop = 0.42F * Moves.arc(fright);
        mona.put(m.on(-0.95, 0).add(0, hop, 0), m.face(18 + 22 * seen));
        var stay = Moves.idle(t, 0);
        var eating = Moves.both(stay, Moves.eat(t));
        var shocked = Moves.both(stay, Moves.mix(Moves.show(1.0F), Moves.cheer(t), 0.55F));
        var calm = Moves.both(stay, Moves.show(1.0F));
        var hiding = Moves.both(stay, Moves.hide());
        mona.gesture(fright == 0 ? eating : dt < 0.8F ? Moves.mix(eating, shocked, Ease.smooth(fright * 3)) : hide == 0 ? Moves.mix(shocked, calm, Ease.pop(Ease.span(dt, 0.8F, 1.1F))) : Moves.mix(calm, hiding, Ease.pop(hide)));
        mona.carry(dt < 0.8F ? Bits.pizzaSide(1) : Bits.pizza(1), null);
        mona.squash(Moves.spring(dt - 0.32F, 0.4F));
        mona.lookAt(m.air(0.95, 1.6, 1.1));
        if (fright == 0) mona.look(m.face(8), 3);
        // Looks anywhere but at Melly.
        if (hide > 0) mona.look(Mth.rotLerp(hide, mona.getYHeadRot(), m.face(-28)), Mth.lerp(hide, mona.getXRot(), -24));
    }

    private void chase(float t) {
        Mark m = gag.mark;
        float bump = t - BUMP, five = t - FIVE, pose = Ease.smooth(t, POSE - 0.45F, POSE);
        if (t < BUMP) {
            // He tiptoes for a moment, then he is gone.
            float ready = Ease.window(t, GO - 0.4F, GO - 0.1F, GO - 0.06F, GO + 0.02F);
            Vec3 at = hisWay(t), next = hisWay(t + 0.04F);
            boolean off = t > GO;
            float along = his.length * round(t);
            mona.put(on(at), off ? Mark.towards(on(at), on(next)) : m.face(18 + 125 * Ease.smooth(t, GO - 0.3F, GO)));
            var hidden = Moves.both(Moves.idle(t, 0), Moves.hide());
            mona.gesture(off ? Moves.both(Moves.run(along), Moves.raise()) : hidden);
            mona.carry(off ? Bits.pizzaUp(1) : Bits.pizza(1), null);
            mona.tilt(off ? 12 - 8 * Ease.smooth(t, BUMP - 0.2F, BUMP) : -14 * ready, off ? -9 : 0);
            mona.squash(1 - 0.16F * ready + (off ? 0.08F * (1 - Ease.span(t, GO, GO + 0.3F)) : 0));
            // Whistles; and when he comes round the tree he looks back over his shoulder instead of ahead.
            if (!off) mona.look(m.face(-28 + 10 * Mth.sin(t * 9)), -24);
            else mona.look(mona.yBodyRot - 70 * Ease.window(t, BUMP - 0.6F, BUMP - 0.4F, BUMP - 0.1F, BUMP + 0.1F), -4);

            float ready2 = Ease.window(t, GO - 0.1F, GO + 0.12F, GO + 0.16F, GO + 0.22F);
            Vec3 h = herWay(t), later = herWay(t + 0.04F);
            boolean on = t > GO + 0.12F;
            // Where she goes, and the quick turn behind the tree.
            Vec3 in = on(herWay(TURN - 0.05F)), end = on(herWay(TURN - 0.01F));
            float around = Ease.smooth(t, TURN - 0.02F, TURN + 0.14F), ahead = on && t < TURN - 0.05F ? Mark.towards(on(h), on(later)) : Mark.towards(in, end);
            melly.put(on(h), !on ? m.face(-28 - 152 * Ease.smooth(t, GO - 0.1F, GO + 0.12F)) : t < TURN - 0.02F ? ahead : Mth.rotLerp(around, ahead, Mark.towards(on(h), on(back.at(Ease.glide(Ease.span(t, TURN, BUMP)) + 0.05F)))));
            float path = t < TURN ? hers.length * Ease.smooth(t, GO + 0.1F, TURN + 0.1F) : hers.length + back.length * Ease.glide(Ease.span(t, TURN, BUMP));
            // Both hands out for the pizza.
            melly.gesture(on ? Moves.both(Moves.run(path), Moves.mix(Moves.cheer(t), Moves.fish(0.3F), 0.8F)) : Moves.both(Moves.idle(t, 5), Moves.mix(Moves.hips(), Moves.shrug(1), Ease.smooth(t, CHASE, CHASE + 0.35F))));
            melly.tilt(on ? 14 : -12 * ready2, 0);
            melly.squash(1 - 0.13F * ready2);
            if (!on) melly.lookAt(on(at).add(0, 1.5, 0));
            return;
        }
        // Thrown back by each other, looking up after the pizza; then a leap, a slap of hands; then back to back.
        float back = Ease.out(Ease.span(bump, 0, 0.3F)), dizzy = Moves.wobble(bump), jump = Ease.span(t, FIVE - 0.3F, FIVE + 0.3F), hop = 0.5F * Moves.arc(jump);
        float gap = 0.52F + 0.4F * back - 0.2F * Ease.smooth(t, FIVE - 0.4F, FIVE) - 0.3F * pose;
        Vec3 eye = gag.at(t - CHASE).pos(), slice = m.air(0, flight(t), 0.1);
        for (int i = 0; i < 2; i++) {
            Actor who = i == 0 ? mona : melly;
            // Mona is on the right now.
            int side = i == 0 ? 1 : -1;
            who.put(m.on(side * gap, 0).add(0, hop, 0), m.face(-side * Mth.lerp(pose, 64, -36)));
            var stand = Moves.idle(t, i * 5);
            var hit = Moves.both(stand, Moves.shrug(1.1F));
            // The hands further from the camera slap, the nearer ones catch, so that no arm is in front of a face. Back to back it is the other way round.
            var catching = i == 0 ? Moves.both(stand, Moves.both(Moves.highFive(), Moves.showLeft(0.6F))) : Moves.both(stand, Moves.both(Moves.highFiveLeft(), Moves.show(0.6F)));
            var proud = i == 0 ? Moves.both(stand, Moves.raiseLeft()) : Moves.both(stand, Moves.raise());
            who.gesture(pose > 0 ? Moves.mix(catching, proud, pose < 1 ? Ease.pop(pose) : 1) : Moves.mix(hit, catching, Ease.smooth(t, FIVE - 0.45F, FIVE - 0.08F)));
            who.squash(bump < FIVE - 0.3F - BUMP - 0.25F ? 1 - 0.3F * dizzy : Moves.spring(t - (FIVE - 0.3F), 0.6F));
            who.tilt(-16 * Math.max(0, dizzy) - 5 * pose, 0);
            if (t > FIVE) { var half = pose > 0.5F ? Bits.pizzaUp(1) : Bits.pizzaSide(1); who.carry(i == 0 ? null : half, i == 0 ? half : null); }
            if (t < FIVE - 0.1F) who.lookAt(slice); else if (pose == 0) who.lookAt(m.air(-side * gap, 1.6 + hop, 0.9));
            else { float yaw = Mark.towards(who.position(), eye); who.look(Mth.rotLerp(pose, m.face(-side * 64), yaw), -3 * pose); }
        }
    }

    /** The middle of the thrown pizza over the ground. */
    private static float flight(float t) { float k = Ease.span(t, BUMP, FIVE); return 1.5F + 0.55F * k + 0.95F * Moves.arc(k); }

    @Override protected void draw(WorldDraw w, float t) {
        Vec3 sun = Look.sun(set.level), foot = hush.mark.on(0, 0);
        if (w.solid()) {
            Bits.sky(w, 0xEE9040, 0xD8707C, 0x4654A8, 0.93F);
            Air.glow(w, sun, 24, 0xFF8A34, 0.22F);
            Air.glow(w, sun, 7, 0xFFE0A0, 0.6F);
            horizon.draw(w);
        } else {
            horizon.edge(w);
            Air.rays(w, t, sun, plaza.at().add(sun.scale(22)), 22, 0xFFB868, 0.045F);
        }
        Deck.draw(w, plaza);
        tree.draw(w, t, Moves.wobble(t - HIT) + 0.5F * Moves.wobble(t - BUMP));
        Mark m = shot(t).mark;
        float dt = t - HIT;
        if (t > HIT) lit(w, mona, sun);
        if (t >= MELLY) lit(w, melly, sun);
        if (t < CLOSE) {
            // First only a glint in the evening sky, then somebody with a tail of light, and a shadow that closes in on the ground.
            if (dt < 0 && dt > -FALL) {
                float k = -dt / FALL, come = Ease.smooth(dt, -FALL, -FALL + 0.35F);
                Vec3 at = fall(dt).add(0, 0.9, 0);
                Bits.glint(w, at, (1.2F + 9 * k) * (0.8F + 0.2F * Mth.sin(t * 21)), 0xFFE9B8, come * (0.35F + 0.65F * k));
                Fx.glow(w, at, 1.3F + 3.5F * k, Look.GOLD, 0.55F * come);
                for (int i = 1; i < 16; i++) if (dt - i * 0.022F > -FALL) Fx.glow(w, fall(dt - i * 0.022F).add(0, 0.9, 0), (1.0F + 3 * k) * (1 - i / 20F), i < 5 ? 0xFFE0A0 : Look.GOLD, 0.34F * come * (1 - i / 16F));
                for (int i = 0; i < 26; i++) {
                    float late = 0.02F + 0.35F * Ease.noise(i, 41);
                    if (dt - late > -FALL) Air.petal(w, fall(dt - late).add(Ease.noise(i, 42) * 1.6 - 0.8, 0.4 + Ease.noise(i, 43) * 1.4 - late, Ease.noise(i, 44) * 1.6 - 0.8), t * 9 + i, 0.13, i % 3 == 0 ? 0xFFF0D0 : 0xFFB7CC, 1 - late * 2.4F);
                }
                Bits.shadow(w, foot, new Vec3(0, 1, 0), 0, 0.5F + 2.4F * k, 0.75F * (1 - k) * come);
            }
            // The birds have noticed it first.
            for (int i = 0; i < 7; i++) {
                float up = t - 0.75F - i * 0.08F, left = -2.2F - 0.9F * (i % 4), rise = 1.1F + 0.45F * (i % 3);
                if (up > 0) Air.birds(w, t + i, tree.crown.add(hush.mark.air(-2 + left * up, -0.8 + 0.2 * i + rise * up, -1 + 0.4 * i - 1.5 * up).subtract(plaza.at())), hush.mark.air(left, rise, -1.5).subtract(plaza.at()), 1, 0.3F, 0x3A2C34, 1);
            }
            Fx.whirl(w, foot, 1.9F, dt < 0 ? 0.24F * Ease.span(t, 0.1F, HIT) + 0.24F * Ease.in(Ease.span(dt, -0.35F, 0)) : 0.5F + 0.5F * Ease.span(dt, 0, 1.2F), 0xFFC0D4);
            // Splinters of the ground.
            if (dt > 0 && dt < 1.1F) for (int i = 0; i < 16; i++) {
                float a = i * 2.4F, n = Ease.noise(i, 51), far = (1.6F + 2.6F * n) * dt, high = (3.4F + 2.4F * Ease.noise(i, 52)) * dt - 6.5F * dt * dt;
                if (high > -0.05F) Bits.block(w, ground, foot.add(Mth.cos(a) * (0.5 + far), high, Mth.sin(a) * (0.5 + far)), 0.12F + 0.1F * n, 0.12F + 0.1F * n, dt * 500 * (n + 0.3F), dt * 700 * n, Bits.light(w, foot.add(0, 1, 0)));
            }
            Bits.dust(w, foot, 4.0F, dt / 1.6F, 54, 1, 0xF0DDBC);
            Bits.dust(w, foot, 2.2F, (dt - 0.05F) / 1.9F, 22, 2, 0xD6C8AA);
            Bits.sparks(w, foot.add(0, 0.2, 0), dt, 2, 30, 3, 0xFFD070);
            if (dt > 0) {
                Fx.ring(w, foot.add(0, 0.05, 0), 5.5F, Ease.out(dt / 0.9F), Look.GOLD);
                Fx.ring(w, foot.add(0, 0.05, 0), 3.2F, Ease.out((dt - 0.12F) / 0.9F), Look.CREAM);
                if (dt < 1.7F) Fx.burst(w, foot.add(0, 0.6, 0), 5, dt / 1.7F, 70, Look.GOLD);
                Fx.burst(w, tree.crown, 4.2F, dt / 1.75F, 90, 0xFFB7CC);
            }
        } else if (t < CHASE && t >= MELLY) {
            float slide = t - MELLY;
            for (int i = 0; i < 6; i++) { float at = i * 0.11F; Bits.dust(w, m.along(Mth.lerp(1 - (float) Math.pow(1 - at / 0.9F, 3), 6.5F, 0.95F), 0.1), 1.1F, (slide - at) / 0.8F, 8, 20 + i, 0xE2D6BC); }
            float k = (slide - 0.55F) / 1.3F;
            if (k > 0 && k < 1) Fx.burst(w, m.air(0.95, 0.8, 0), 3, k, 34, 0xFF8A1E);
        } else if (t >= CHASE) {
            for (int i = 0; i < 11; i++) { float at = GO + i * 0.13F; if (at < BUMP) Bits.dust(w, on(hisWay(at)), 0.9F, (t - at) / 0.8F, 6, 40 + i, 0xE2D6BC); }
            Bits.dust(w, m.on(0, 0), 1.8F, (t - BUMP) / 0.9F, 18, 60, 0xE2D6BC);
            Bits.sparks(w, m.air(0, 1.4, 0.3), t - BUMP, 1, 16, 9, 0xFFE0A0);
            if (t > BUMP && t < FIVE) {
                // It turns over and over, and near the top there are suddenly two of it.
                float k = Ease.span(t, BUMP, FIVE), apart = 0.62F * Ease.smooth(k, 0.45F, 1);
                Vec3 at = m.air(0, flight(t), 0.1);
                Bits.pizza(w, at.add(m.air(-apart, 0, 0).subtract(m.air(0, 0, 0))), 0.72F, m.yaw(), 540 * k, 30 * Mth.sin(k * 9));
                if (k > 0.45F) Bits.pizza(w, at.add(m.air(apart, 0, 0).subtract(m.air(0, 0, 0))), 0.72F * Ease.pop(Ease.span(k, 0.45F, 0.6F)), m.yaw(), -540 * k, -30 * Mth.sin(k * 9));
                Bits.sparks(w, m.air(0, flight(BUMP + 0.45F * (FIVE - BUMP)), 0.1), t - BUMP - 0.45F * (FIVE - BUMP), 0.9F, 14, 12, Look.GOLD);
            }
            float five = t - FIVE;
            Bits.sparks(w, m.air(0, 2.3, 0), five, 1.4F, 26, 14, 0xFFE9B0);
            if (five > 0 && five < 1.5F) {
                Fx.burst(w, m.air(0, 2.4, 0), 4, five / 1.5F, 60, Look.GOLD);
                Fx.ring(w, m.on(0, 0).add(0, 0.05, 0), 4, Ease.out((five - 0.3F) / 0.9F), Look.GOLD);
            }
            Bits.dust(w, m.on(0, 0), 1.6F, (five - 0.3F) / 0.9F, 14, 61, 0xE2D6BC);
        }
        // A last sparkle on both slices.
        if (t > POSE) for (int i = -1; i <= 1; i += 2) Bits.glint(w, m.air(i * 0.6, 1.98, 0.3), 0.8F, 0xFFF0C8, Ease.window(t, POSE, POSE + 0.12F, POSE + 0.2F, POSE + 0.75F));
        Fx.drift(w, t, 60, 0xFFC4D2);
    }

    private static void lit(WorldDraw w, Actor who, Vec3 sun) {
        Vec3 p = who.position();
        Bits.shadow(w, p, sun, 1.7F, 0.42F, 0.55F);
        Bits.rim(w, p, 0xFFC070, 0.4F);
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Component role = Component.translatable("skm4intro.owners.role"), a = Component.translatable("skm4intro.owners.mona"), b = Component.translatable("skm4intro.owners.melly");
        Titles.card(g, a, role, t, HIT + 0.75F, MELLY - 0.1F, true, width, height);
        Titles.speech(g, a, Component.translatable("skm4intro.owners.mona.says"), t, CLOSE + 0.5F, MELLY - 0.05F, width, height);
        Titles.card(g, b, role, t, STOP - 0.25F, CHASE + 0.1F, true, width, height);
        Titles.speech(g, b, Component.translatable("skm4intro.owners.melly.says"), t, STOP + 0.2F, CHASE + 0.55F, width, height);
    }

    /** The sun stands a little over the hills and goes down slowly. */
    private static final float EARLY = 36000 - Air.when(12), LATE = 36000 - Air.when(6);
    @Override protected float sun(float t) { return Mth.lerp(t / length, EARLY, LATE); }

    @Override protected Look.Grade grade(float t) {
        float far = (float) camera(t).pos().distanceTo(plaza.at().add(0, 1.3, 0)), flash = t < HIT ? 0 : (float) Math.exp(-7 * (t - HIT));
        return new Look.Grade(0.45F, 1.1F + 0.3F * flash, 0.34F, 0.5F, 0, 0, far, t < CLOSE ? 0.4F : t < MELLY ? 0.85F : 0.55F);
    }
}
