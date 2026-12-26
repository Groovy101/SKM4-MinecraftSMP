package dev.skm4.intro.client.scene.life;

import dev.skm4.intro.client.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.phys.Vec3;

/** Five friends dance as if nobody were watching. When the music takes a breath they jump, fall on their backs in the grass and do nothing at all. The cat finds the best place, and they become very small in a big land. */
public final class Friends extends Part {
    private static final float JUMP = 3, FLAT = 4.25F, CAT = 5, UP = 6.1F;
    /** Where they lie, by the hour of a clock seen from above; the first one is closest to the camera, on the left. */
    private static final float[] RAY = {-36, 36, 108, 180, 252};
    private static final float FEET = 2.6F;
    /** Its length in beats of the song. */
    public static final float ALL = 8;
    /** They have lain there for a moment, and then the camera leaves them alone. far: how high it can go. */
    private static final float LEAVE = 7;
    private float far;
    private Cat cat;

    @Override public float length() { return ALL * Film.BAR / 3; }

    @Override public void prepare(Set set, Stage.Spot spot) {
        super.prepare(set, spot);
        shot = Shot.find(set.stage, spot, 40, 180, LENGTH, (m, t) -> {
            float b = t / BEAT, k = Ease.glide(Math.min(1, t / LENGTH)), up = Ease.smooth(b, 3, 7.3F);
            float turn = (-10 + 22 * k) * Mth.DEG_TO_RAD, far = 6.7F - 2.8F * up;
            // While they dance they are a little to the right, so that the words are not on somebody's feet.
            double aside = -0.95 * (1 - Ease.smooth(b, JUMP, FLAT + 0.5F));
            return new Shot.Frame(m.air(Mth.sin(turn) * far, 1.65 + 0.3 * k + 4.1 * up, Mth.cos(turn) * far), m.air(aside, 1.5 - 1.3 * up, 0.1), 46 + 4 * up);
        }, new Vec3(-1.6, 1.5, 0.6), new Vec3(1.6, 1.5, 0.6), new Vec3(0, 1.7, -1), new Vec3(0, 0.6, 0.6));
        // Up between the trees, as far as the sky is free.
        Vec3 from = shot.at(LENGTH).pos();
        for (float y = 58; y > 12 && far == 0; y -= 6) if (set.stage.sees(from, from.add(0, y, 0))) far = y;
    }

    @Override public void enter() {
        cat = set.cast.extra(EntityType.CAT);
        set.level.registryAccess().registryOrThrow(Registries.CAT_VARIANT).getHolder(CatVariant.CALICO).ifPresent(cat::setVariant);
    }

    @Override public void away() { Warp.away(cat); }

    @Override public void pose(Pupils p, float t, float b) {
        Mark m = shot.mark;
        Actor[] five = {p.chong, p.farah, p.ezra, p.balqis, p.devi};
        int[] style = {2, 0, 3, 1, 0};
        // Everybody lies at the same height, else some would sink into a step of the ground.
        double floor = -1000;
        for (float a : RAY) for (float r : new float[] {0.6F, 1.6F, 2.3F}) floor = Math.max(floor, m.on(Mth.sin(a * Mth.DEG_TO_RAD) * r, Mth.cos(a * Mth.DEG_TO_RAD) * r).y);
        for (int i = 0; i < 5; i++) {
            float late = i * 0.05F, up = JUMP + late, down = FLAT + late * 2, k = Ease.span(b, up, down), a = RAY[i] * Mth.DEG_TO_RAD, dt = (b - down) * BEAT;
            float r = Mth.lerp(k, 1.75F, FEET), x = Mth.sin(a) * r, z = Mth.cos(a) * r * (k < 1 ? Mth.lerp(k, 0.85F, 1) : 1);
            // While they dance nobody hides behind somebody else.
            x += (1 - k) * (i == 2 ? 0.45F : i == 4 ? -0.85F : 0);
            Vec3 dancing = m.on(x, z), at = new Vec3(dancing.x, Mth.lerp(k, dancing.y, floor + 0.02), dancing.z);
            // She turns once around herself in a jump.
            float hop = i == 1 && b < up ? 0.55F * Moves.arc(Ease.span(b, 1.45F, 2.35F)) : 0;
            if (b > up) hop = 0.95F * Moves.arc(k);
            // In the air they turn so that they fall towards the middle, heads together.
            float dance = m.face(-RAY[i] * 0.22F + (style[i] == 0 ? 0 : 10 * Mth.sin(i * 2.1F))), lying = m.face(RAY[i]), turn = Ease.smooth(k * 1.15F);
            if (i == 1 && b < up) dance += 360 * Ease.smooth(b, 1.4F, 2.4F);
            Actor who = five[i].put(at.add(0, hop, 0), Mth.rotLerp(turn, dance, lying)).hold(null, null);
            float flop = Ease.smooth(k, 0.45F, 1);
            // The feet swing up once more when the back hits the grass.
            float wag = Math.max(0, Moves.wobble(dt - 0.09F));
            var rest = i == 1 ? Moves.both(Moves.lie(t, i), Moves.wave(t * 0.8F)) : i == 0 && b > UP ? Moves.mix(Moves.lie(t, i), Moves.both(Moves.lie(t, i), Moves.cheer(t * 0.4F)), 0.35F * Moves.wobble((b - UP) * BEAT)) : Moves.lie(t, i);
            var air = Moves.fall(t * 0.6F + i);
            who.gesture(b < up ? Moves.mix(i == 1 ? Moves.leaps(Moves.dance(t, style[i]), (b - 1.45F) * BEAT, 0.9F * BEAT, 0) : Moves.dance(t + (i == 3 ? BEAT : 0), style[i]), Moves.leap((b - up) * BEAT, 9), Ease.smooth((b - up) * BEAT, -0.36F, -0.2F)) : b < down ? Moves.mix(Moves.leap((b - up) * BEAT, 9), air, flop)
                    : Moves.mix(air, rest, Ease.pop(Ease.span(b, down, down + 0.9F))));
            // Lying, the squash goes through the back, so it is only a small hop.
            who.turn(-90 * flop - 9 * wag, 0, 0, 0);
            if (b < down) who.squash(b < up ? 1 : 1 + 0.1F * (1 - k)); else who.squash(1 + 0.05F * Moves.wobble(dt));
            if (b >= down) who.setPos(who.position().add(0, 0.12 + 0.18 * Math.max(0, Moves.wobble(dt - 0.12F)), 0));
            who.xo = who.xOld = who.getX(); who.yo = who.yOld = who.getY(); who.zo = who.zOld = who.getZ();
            if (b < up) who.look(who.yBodyRot, style[i] == 2 ? 10 : -4);
            else who.look(who.yBodyRot + (b > CAT && i < 2 ? (i == 0 ? -20 : 25) * Ease.smooth(b, CAT, CAT + 0.7F) : 10 * Mth.sin(t + i)), b > CAT && i < 2 ? 22 * Ease.smooth(b, CAT, CAT + 0.7F) : -5);
        }

        // The cat strolls in from the right and makes itself comfortable on the first one's belly.
        float a = RAY[0] * Mth.DEG_TO_RAD;
        Vec3 belly = m.air(Mth.sin(a) * 1.5, 0, Mth.cos(a) * 1.5), gate = m.air(2.9, 0, 3.5), edge = m.air(Mth.sin(a) * 1.5 + 0.95, 0, Mth.cos(a) * 1.5 + 0.7);
        belly = new Vec3(belly.x, floor + 0.42, belly.z);
        gate = new Vec3(gate.x, m.along(2.9, 3.5).y, gate.z);
        edge = new Vec3(edge.x, floor, edge.z);
        float way = Ease.span(b, 3.6F, UP - 0.7F), leap = Ease.span(b, UP - 0.7F, UP);
        Vec3 at = b < UP - 0.7F ? gate.lerp(edge, way) : edge.lerp(belly, leap).add(0, 0.45 * Moves.arc(leap), 0);
        cat.setInSittingPose(b > UP + 0.25F);
        float yaw = b < UP - 0.7F ? Mark.towards(gate, edge) : Mark.towards(edge, belly), turn = Ease.smooth(b, UP + 0.1F, UP + 0.6F);
        Cast.put(cat, at, Mth.rotLerp(turn, yaw, m.face(8)), 0, way * 11, b < UP ? 0.9F * (1 - leap) : 0);
        cat.setXRot(-24 * turn);
        cat.xRotO = cat.getXRot();
        Warp.of(cat).reset().squash(b < UP - 0.7F ? 1 : Moves.spring((b - UP + 0.7F) * BEAT, 0.7F * BEAT));
    }

    @Override public void draw(WorldDraw w, float t, float b) {
        super.draw(w, t, b);
        Mark m = shot.mark;
        for (int i = 0; i < 5; i++) {
            float a = RAY[i] * Mth.DEG_TO_RAD, down = FLAT + i * 0.1F;
            Bits.dust(w, m.on(Mth.sin(a) * 1.4, Mth.cos(a) * 1.4), 1.5F, (b - down) * BEAT / 1.0F, 14, i, 0xDDE2C0);
        }
        float k = (b - FLAT) * BEAT / 1.8F;
        if (k > 0 && k < 1) Fx.burst(w, m.air(0, 0.4, 0), 4.5F, k, 60, 0xFFB7C8);
        Fx.drift(w, t, 60, 0xFFC4D2);
    }

    /** Up with them when they jump. */
    @Override public View camera(float t) {
        View v = super.camera(t);
        float up = Ease.span(t / BEAT, LEAVE, ALL * Film.BAR / 3 / BEAT);
        if (up > 0) { up = up * up * (2 - up); return View.at(v.pos().add(0, far * up, 0), shot.mark.air(0, 0.2, 0.1), Mth.lerp(up, v.fov(), 64)); }
        return new View(v.pos(), v.yaw(), v.pitch() - 6 * Ease.window(t / BEAT, 2.6F, 3.4F, 3.6F, 4.3F), v.roll(), v.fov());
    }

    @Override public float sun(float t) { return 7600 + t * 18; }
    @Override public Look.Grade grade(float t) { return Look.PLAIN.warmth(0.3F).bloom(0.45F); }

    @Override public void sounds(Cues c) {
        for (int i = 0; i < 5; i++) c.at(FLAT + i * 0.1F, () -> thud(shot.mark.air(0, 0, 0)));
        c.at(JUMP, () -> sound(SoundEvents.PLAYER_ATTACK_SWEEP, shot.mark.air(0, 1, 0), 1.4F, 0.3F));
        c.at(UP + 0.2F, () -> sound(SoundEvents.CAT_PURREOW, shot.mark.air(0, 1, 0), 1.1F, 0.9F));
    }
}
