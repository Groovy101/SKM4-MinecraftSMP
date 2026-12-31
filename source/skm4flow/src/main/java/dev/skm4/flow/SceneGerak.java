package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

/** Dropped off by a Gerak scooter that brakes much too late; the upgrade is a Gerak limousine that takes very long to pass, with everything that belongs to it. */
final class SceneGerak extends Scene {
    private final boolean big;
    /** One pixel of the world. */
    private static final float P = 1 / 16F;

    SceneGerak(boolean big) {
        super(big ? "redcarpet" : "gerak", big ? 106 : 66, big ? 40 : 24);
        this.big = big;
        out = big ? new Star() : new Pillion();
    }

    private final Scene out;

    @Override Scene exit() { return out; }

    // ---- the ride: when -----------------------------------------------------------------------------

    /** The brake, the moment the hands let go, both feet on the ground, the fifth star, off again, the helmet goes with it. */
    private static final int BRAKE = 12, STILL = 20, FLY = 19, FEET = 30, STAR = 34, FIFTH = 47, OFF = 51, SNATCH = 57;

    // ---- the carpet: when ---------------------------------------------------------------------------

    private static final int PARKED = 30, ROLLS = 33, ROLLED = 42, DOOR = 44, SHOE = 53, SLIDE = 61, UP = 69, STOP = 88, POSE = 91, AGAIN = 96, THROW = 101, LAND = 106, LEAVES = LAND + 12;

    private static final int GREEN = 0x00A650, DEEP = 0x008740, WHITE = 0xF6F6F2, DARK = 0x2A2E37, BLACK = 0x16181D, CHROME = 0xCFD5DA, RED = 0xB3202A, SKIN = 0xDFAA7E, WARM = 0xF2D9A6, GLASS = 0x232B38;

    /** The numbers of 48 pieces that fly. Always the same ones. */
    private static final float[][] BITS = new float[48][6];
    static {
        RandomSource r = RandomSource.create(77);
        for (float[] b : BITS) for (int j = 0; j < 6; j++) b[j] = r.nextFloat();
    }

    @Override float far() { return big ? 5 : 4.4F; }

    @Override float wide() { return big ? 8 : 6; }

    @Override int stay() { return big ? 34 : 24; }

    // ---- small helpers ------------------------------------------------------------------------------

    private static SoundEvent own(String id) { return SoundEvent.createVariableRangeEvent(ResourceLocation.parse("skm4core:" + id)); }

    /** A box in pixels. */
    private static void b(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) {
        Parts.box(ps, vc, tex, x0 * P, y0 * P, z0 * P, x1 * P, y1 * P, z1 * P, light, rgb);
    }

    private static void b(PoseStack ps, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) { b(ps, vc, Tex.PLAIN, x0, y0, z0, x1, y1, z1, light, rgb); }

    /** A round thing out of three boxes, lying along x: seen from the side it is a circle of pixels. */
    private static void round(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float x1, float r, float step, int light, int rgb) {
        b(ps, vc, tex, x0, -r, -r + 2 * step, x1, r, r - 2 * step, light, rgb);
        b(ps, vc, tex, x0, -r + step, -r + step, x1, r - step, r - step, light, rgb);
        b(ps, vc, tex, x0, -r + 2 * step, -r, x1, r - 2 * step, r, light, rgb);
    }

    /** What comes in from outside begins at the wall, and nothing goes through it. */
    private static void walls(PoseStack ps, Room room) {
        Cut.keep(ps, 1, 0, 0, -room.right());
        Cut.keep(ps, -1, 0, 0, -room.left());
        if (room.back() < Room.WIDE - 0.1F) Cut.keep(ps, 0, 0, 1, -room.back());
    }

    /** How the people here are held, set anew for each of them. */
    private static final Skin.Stance ST = new Skin.Stance();

    private static Skin.Stance hold(float lift, float rightSwing, float leftOut, float leftSwing, float rightLeg, float leftLeg, float headYaw, float headPitch) {
        ST.lift = lift; ST.rightSwing = rightSwing; ST.leftOut = leftOut; ST.leftSwing = leftSwing; ST.rightLeg = rightLeg; ST.leftLeg = leftLeg; ST.headYaw = headYaw; ST.headPitch = headPitch;
        ST.headTilt = 0;
        return ST;
    }

    /** From the feet of a person to a joint of theirs, in the pixels of a player. */
    private static void joint(PoseStack ps, float x, float y, float out, float swing) {
        ps.translate(x * P, y * P, 0);
        if (out != 0) ps.mulPose(Axis.ZP.rotationDegrees(out));
        if (swing != 0) ps.mulPose(Axis.XP.rotationDegrees(swing));
    }

    /** Somebody made like a player: six solid blocks. The pose stands at the feet and looks along z. */
    private static void man(PoseStack ps, VertexConsumer vc, Skin.Stance st, int light, int skin, int top, int sleeves, int legs) {
        ps.scale(0.9375F, 0.9375F, 0.9375F);
        b(ps, vc, -4, 12, -2, 4, 24, 2, light, top);
        for (int side = -1; side <= 1; side += 2) {
            ps.pushPose();
            joint(ps, side * 6, 22, side < 0 ? -st.lift : st.leftOut, side < 0 ? st.rightSwing : st.leftSwing);
            b(ps, vc, -2, -10, -2, 2, 2, 2, light, sleeves);
            ps.popPose();
            ps.pushPose();
            joint(ps, side * 2, 12, 0, side < 0 ? st.rightLeg : st.leftLeg);
            b(ps, vc, -2, -12, -2, 2, 0, 2, light, legs);
            ps.popPose();
        }
        ps.pushPose();
        neck(ps, st);
        b(ps, vc, -4, 0, -4, 4, 8, 4, light, skin);
        ps.popPose();
    }

    private static void neck(PoseStack ps, Skin.Stance st) {
        ps.translate(0, 24 * P, 0);
        ps.mulPose(Axis.YP.rotationDegrees(st.headYaw));
        ps.mulPose(Axis.XP.rotationDegrees(st.headPitch));
        ps.mulPose(Axis.ZP.rotationDegrees(st.headTilt));
    }

    /** Two dark pixels with a white one beside each, on the front of a head. */
    private static void face(PoseStack ps, VertexConsumer vc, int light, int iris) {
        for (int side = -1; side <= 1; side += 2) {
            b(ps, vc, side < 0 ? -3 : 2, 3, 4, side < 0 ? -2 : 3, 4, 4.1F, light, 0xFFFFFF);
            b(ps, vc, side < 0 ? -2 : 1, 3, 4, side < 0 ? -1 : 2, 4, 4.1F, light, iris);
        }
    }

    /** An open helmet round a head of eight pixels that begins at the origin. */
    private static void helmet(PoseStack ps, VertexConsumer vc, int light, boolean visor) {
        b(ps, vc, Tex.CONCRETE, -5, 5.5F, -5, 5, 10, 5, light, GREEN);
        b(ps, vc, Tex.CONCRETE, -5, 1, -5, 5, 5.5F, 1, light, GREEN);
        b(ps, vc, -1, 1.5F, -5.4F, 1, 10.4F, 5.4F, light, WHITE);
        if (visor) b(ps, vc, Tex.CONCRETE, -4.4F, 2.5F, 1, 4.4F, 5.5F, 5, light, GLASS); else b(ps, vc, -4, 5, 5, 4, 6, 7, light, DEEP);
    }

    // ================================================================================================
    //  The scooter
    // ================================================================================================

    /** The lane behind the spot where it drives. */
    private static final float LANE = -0.8F;

    /** The size of the scooter: all of it, or less where the room is low or narrow. */
    private static float small(Room room) { return Math.min(Room.fit(room.up(), 3.6F, 0.72F), Room.fit(room.left() + room.right(), 4.4F, 0.72F)); }

    private static float halt(Room room) { return -Math.min(1.9F, room.right() * 0.55F); }

    private static float rideX(float t, Room room) {
        float halt = halt(room), from = -Math.min(room.right(), Room.WIDE) - (room.right() < Room.WIDE - 0.1F ? 2 : 0.6F), way = Math.min(2.3F, (halt - from) * 0.4F), k = part(t, BRAKE, STILL);
        if (t < BRAKE) return Mth.lerp(t / BRAKE, from, halt - way);
        float go = Math.max(0, t - OFF);
        return halt - way * (1 - k) * (1 - k) + 0.052F * go * go;
    }

    /** Where there is room it comes from far behind in a bow, so that one sees it early. */
    private static float bow(Room room) { return room.back() < 5 ? 0 : Math.min(5.5F, room.back() - 1.5F); }

    private static final int STRAIGHT = 15;

    private static float rideZ(float t, Room room) { float k = 1 - part(t, 0, STRAIGHT); return LANE - bow(room) * k * k; }

    /** The way it looks, 90 is straight along x. */
    private static float heading(float t, Room room) {
        float ahead = rideX(1, room) - rideX(0, room), side = 2 * bow(room) * (1 - part(t, 0, STRAIGHT)) / STRAIGHT;
        return 90 - (float) Mth.atan2(side, ahead) * Mth.RAD_TO_DEG;
    }

    /** Degrees: the back wheel comes up and crashes down again; below 0 it is the front wheel. */
    private static float nose(float t) {
        if (t < OFF - 4) return t < 23 ? 31 * Flow.out(part(t, BRAKE + 1, 20)) : 31 * (1 - part(t, 23, 27) * part(t, 23, 27)) + hop(t, 27, 31, 6) + hop(t, 31, 34, 2);
        return 5 * during(t, OFF - 4, OFF + 1, 2) - 30 * Flow.pop(part(t, OFF, OFF + 5)) * (1 - 0.35F * ease(t, SNATCH, SNATCH + 9));
    }

    /** From the pose of the scene to the scooter: it looks along z there, x to its left. */
    private static void ride(PoseStack ps, float t, Room room) {
        float s = small(room), nose = nose(t), at = (nose > 0 ? 11 : -11) * P;
        ps.translate(rideX(t, room), 0, rideZ(t, room));
        ps.scale(s, s, s);
        ps.mulPose(Axis.YP.rotationDegrees(heading(t, room)));
        // It swerves until it brakes, and slides a little with the tail.
        float swerve = 1 - part(t, BRAKE, STILL);
        ps.mulPose(Axis.YP.rotationDegrees(3 * Mth.sin(t * 0.9F) * swerve + 13 * during(t, BRAKE, 28, 5)));
        ps.mulPose(Axis.ZP.rotationDegrees(6 * Mth.sin(t * 0.9F + 1) * swerve));
        ps.translate(0, 0, at);
        ps.mulPose(Axis.XP.rotationDegrees(nose));
        ps.translate(0, 0, -at);
    }

    /** Where a place on the scooter is, in blocks in front of its middle, or up. z, y: in pixels of the scooter. */
    private static float aboard(float t, Room room, float z, float y, boolean up) {
        float s = small(room), a = nose(t) * Mth.DEG_TO_RAD, at = (a > 0 ? 11 : -11) * P;
        z = z * P - at;
        y *= P;
        return up ? s * (y * Mth.cos(a) - z * Mth.sin(a)) : s * (at + z * Mth.cos(a) + y * Mth.sin(a));
    }

    /** A wobble that begins within half a tick, not from one picture to the next. */
    private static float blow(float t, float at, float speed, float calm) { return wobble(t, at, speed, calm) * part(t, at, at + 0.6F); }

    private void passenger(float t, Room room, Doll d) {
        d.pivot = 0.7F;
        if (t < FEET) {
            float whip = part(t, BRAKE + 1, FLY - 2), k = part(t, FLY, FEET), wind = 1 - whip, top = room.up() - 0.98F, reach = 1.2F, on = Math.min(t, FLY);
            // Holds on to the shoulders of the driver and hangs in the wind like a flag. Then the scooter stops and the rest does not: onto the back of the driver, up, and over.
            float flag = 101 + 6 * Mth.sin(t * 1.5F), a = flag * Mth.DEG_TO_RAD, w = whip * whip, lands = blow(t, FLY - 2, 1.5F, 0.5F) * (1 - k);
            float x = Mth.lerp(w, aboard(on, room, -5, 23, false) - reach * Mth.sin(a), aboard(on, room, -11, 24, false)), y = Mth.lerp(w, aboard(on, room, -5, 23, true) - reach * Mth.cos(a), aboard(on, room, -11, 24, true));
            y = Math.min(y, top);
            float from = Mth.lerp(w, flag, 42 + nose(on) * 0.6F);
            // Once round in the air. Under a low ceiling flat over the driver instead.
            boolean low = room.up() < 3.9F;
            d.pitch = low ? Mth.lerp(ease(k, 0, 0.3F), from, 86) * (1 - ease(k, 0.5F, 1)) : from + (360 - from) * (0.75F * k + 0.25F * k * k);
            float look = heading(on, room), rad = look * Mth.DEG_TO_RAD;
            d.yaw = look * (1 - ease(k, 0.25F, 1));
            d.x = (rideX(on, room) + x * Mth.sin(rad)) * (float) Math.pow(1 - k, 1.7);
            d.z = (rideZ(on, room) + x * Mth.cos(rad)) * (1 - ease(k, 0, 0.7F));
            d.y = Mth.lerp(k, y, 0.7F) + 4 * k * (1 - k) * Math.min(1.7F, Math.max(0, top - y)) - 0.7F;
            float open = ease(k, 0, 0.35F), pike = (low ? -12 : 78) * Mth.sin(Math.min(1, k * 1.15F) * Mth.PI);
            d.st.rightSwing = d.st.leftSwing = (-178 + 52 * w) * (1 - open);
            d.st.lift = 105 * open + 24 * open * Mth.sin(t * 2.2F);
            d.st.leftOut = 105 * open - 24 * open * Mth.sin(t * 2.2F + 1);
            d.st.rightLeg = 24 * Mth.sin(t * 1.7F) * (1 - 0.6F * open) * wind - pike - 30 * w * (1 - open);
            d.st.leftLeg = -24 * Mth.sin(t * 1.7F + 0.5F) * (1 - 0.6F * open) * wind - pike - 30 * w * (1 - open);
            d.st.rightApart = d.st.leftApart = 9 + 14 * open;
            d.st.headPitch = -52 * (1 - open) * (1 - 0.6F * w);
            d.st.headYaw = -38 * (1 - open);
            d.squash(0.3F * Math.max(0, lands));
            d.sy += 0.12F * wind * part(t, 0, 4) + 0.12F * Mth.sin(k * Mth.PI);
            return;
        }
        // Both feet, too much way on, and arms like a windmill.
        float hit = blow(t, FEET, 1.3F, 0.5F), calm = 1 - ease(t, FEET + 5, FEET + 14), age = t - FEET, last = 1 - part(t, before - 4, before - 1);
        d.pitch = (17 * Mth.sin(age * 0.52F)) * calm;
        d.roll = 7 * Mth.sin(age * 0.8F) * calm;
        d.st.lift = (95 + 55 * Mth.sin(age * 1.15F)) * calm;
        d.st.leftOut = (95 - 55 * Mth.sin(age * 1.15F)) * calm;
        d.st.headPitch = 12 * hit;
        d.squash(0.24F * hit);
        // Looks over: what, stars? Fine. The arm goes out and taps the last one.
        float look = during(t, FEET + 9, SNATCH + 1, 4), tap = during(t, FIFTH - 4, FIFTH + 6, 3), snap = wobble(t, FIFTH, 1.4F, 0.5F);
        d.st.headYaw = -62 * look * last;
        d.st.headPitch += -14 * look + 8 * snap * tap;
        d.st.lift += 112 * tap + 16 * snap * tap;
        d.yaw = -16 * during(t, FIFTH - 5, SNATCH, 4);
        // The helmet is pulled off, and the head goes with it as far as it can.
        float pull = during(t, SNATCH - 1, SNATCH + 2, 1.5F), back = blow(t, SNATCH + 1.5F, 1.25F, 0.36F) * last;
        d.roll += -15 * pull + 9 * back;
        d.st.headTilt = -16 * pull + 13 * back;
        d.sy += 0.13F * pull - 0.08F * back;
        d.st.leftOut += 40 * pull;
        if (t >= before - 0.01F) d.rest();
    }

    /** The scooter, with who drives it. */
    private void scooter(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        ps.pushPose();
        walls(ps, s.room);
        ride(ps, t, s.room);
        // The front wheel stands still in the brake.
        bike(ps, vc, s, (rideX(t, s.room) - halt(s.room)) / (3.5F * P * small(s.room)), t > BRAKE + 1 && t < OFF, t > BRAKE && t < 30);
        driver(ps, vc, s);
        ps.popPose();
        Cut.off();
    }

    /** The scooter alone, in its own pose. turn: how far its wheels are turned, stuck: the front one is not, red: the brake light. */
    private static void bike(PoseStack ps, VertexConsumer vc, Set s, float turn, boolean stuck, boolean red) {
        int l = s.light, glow = Parts.lit(l, 15);
        for (int end = -1; end <= 1; end += 2) {
            ps.pushPose();
            ps.translate(0, 3.5F * P, end * 11 * P);
            ps.mulPose(Axis.XP.rotation(end > 0 && stuck ? 0.4F : turn));
            round(ps, vc, Tex.CONCRETE, -1, 1, 3.5F, 1, l, 0x1C1E22);
            b(ps, vc, Tex.IRON, -1.3F, -0.5F, -2.5F, 1.3F, 0.5F, 2.5F, l, 0xFFFFFF);
            b(ps, vc, Tex.IRON, -1.25F, -2.5F, -0.5F, 1.25F, 2.5F, 0.5F, l, 0xFFFFFF);
            ps.popPose();
        }
        b(ps, vc, Tex.CONCRETE, -3, 5, -15, 3, 11, -2, l, GREEN);
        b(ps, vc, -3.4F, 5, -13, 3.4F, 7, -4, l, WHITE);
        b(ps, vc, Tex.CONCRETE, -3, 11, -8, 3, 13, 0, l, DARK);
        b(ps, vc, Tex.CONCRETE, -3, 3, -5, 3, 5, 8, l, DARK);
        b(ps, vc, Tex.CONCRETE, -4, 4, 7, 4, 15, 9, l, GREEN);
        b(ps, vc, -1, 5, 9, 1, 13, 9.4F, l, WHITE);
        b(ps, vc, Tex.CONCRETE, -2, 7, 9, 2, 8, 15, l, GREEN);
        b(ps, vc, Tex.CONCRETE, -7, 15, 6, 7, 17, 8, l, DARK);
        b(ps, vc, -2, 14, 8, 2, 18, 10, glow, 0xFFF2B8);
        b(ps, vc, Tex.IRON, -7, 18, 6.5F, -5, 20, 7.5F, l, 0xFFFFFF);
        b(ps, vc, Tex.IRON, 5, 18, 6.5F, 7, 20, 7.5F, l, 0xFFFFFF);
        b(ps, vc, -2, 8, -16, 2, 10, -15, glow, red ? 0xFF4A3A : 0xB0242A);
        b(ps, vc, -5, 4, -16, -3, 6, -7, l, 0x7C848B);
        // The box for deliveries, with our roof on it.
        b(ps, vc, Tex.CONCRETE, -5, 12, -18, 5, 20, -8, l, GREEN);
        b(ps, vc, Tex.CONCRETE, -5.5F, 20, -18.5F, 5.5F, 21, -7.5F, l, DEEP);
        if (!s.few) for (int side = -1; side <= 1; side += 2) {
            float a = side < 0 ? -5.4F : 5, b = side < 0 ? -5 : 5.4F;
            b(ps, vc, a, 17, -14, b, 18, -12, l, WHITE);
            b(ps, vc, a, 16, -15, b, 17, -11, l, WHITE);
            b(ps, vc, a, 15, -16, b, 16, -14, l, WHITE);
            b(ps, vc, a, 15, -12, b, 16, -10, l, WHITE);
        }
    }

    private void driver(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, bonk = wobble(t, BRAKE + 4, 1.4F, 0.4F), sees = during(t, FLY, OFF, 5), counts = during(t, STAR - 2, FIFTH - 4, 3), begs = during(t, FIFTH - 5, FIFTH + 1, 2), joy = during(t, FIFTH + 1, OFF, 1.5F), grabs = during(t, OFF, SNATCH + 1, 3), waves = ease(t, SNATCH + 1, SNATCH + 5);
        ps.translate(0, 13 * P - 12 * P * 0.9375F + 0.09F * Math.abs(Mth.sin((t - FIFTH) * 1.1F)) * joy, -4 * P);
        float lean = 8 - 10 * during(t, BRAKE, FLY + 2, 3) + 7 * begs;
        ps.translate(0, 12 * P, 0);
        ps.mulPose(Axis.XP.rotationDegrees(lean));
        ps.translate(0, -12 * P, 0);
        // The right hand counts the stars, folds, cheers, and later reaches out to the side for the helmet.
        float arm = 150 * counts + 8 * Mth.sin(t * 1.25F) * counts + 165 * joy + 104 * grabs + (150 + 18 * Mth.sin(t * 0.9F)) * waves;
        hold(arm, -62 * (1 - Flow.clamp(counts + joy + grabs + waves)) - 40 * begs, 165 * joy, -62 * (1 - joy) - 40 * begs, -45 - lean, -45 - lean, -74 * sees * (1 - 0.3F * grabs), -26 * during(t, FLY, FEET + 1, 3) - 12 * counts + 14 * bonk);
        rider(ps, vc, s.light, bonk);
        if (t >= SNATCH) {
            ps.pushPose();
            joint(ps, -6, 22, -ST.lift, ST.rightSwing);
            ps.translate(0, -17 * P, 0);
            ps.mulPose(Axis.XP.rotationDegrees(180 + 50 * Mth.sin((t - SNATCH) * 0.7F)));
            ps.translate(0, -6 * P, 0);
            helmet(ps, vc, s.light, false);
            ps.popPose();
        }
    }

    /** Whoever drives, held like ST. bonk: the helmet jumps. */
    private static void rider(PoseStack ps, VertexConsumer vc, int light, float bonk) {
        man(ps, vc, ST, light, SKIN, GREEN, GREEN, DARK);
        // White stripe over the jacket.
        b(ps, vc, -4.3F, 17, -2.3F, 4.3F, 19, 2.3F, light, WHITE);
        ps.pushPose();
        neck(ps, ST);
        ps.translate(0, 0.1F * Math.max(0, bonk), 0);
        helmet(ps, vc, light, true);
        ps.popPose();
    }

    /** The helmet on the head of the figure: at the landing it slips over the nose. */
    private void lent(PoseStack ps, VertexConsumer vc, Set s) {
        if (s.t < SNATCH) worn(ps, vc, s, ease(s.t, FEET, FEET + 1.5F) * (1 - Flow.pop(part(s.t, FEET + 9, FEET + 13))));
    }

    /** slip: how far it hangs over the nose. */
    private static void worn(PoseStack ps, VertexConsumer vc, Set s, float slip) {
        if (s.doll.gone) return;
        ps.pushPose();
        walls(ps, s.room);
        s.doll.limb(ps, Skin.Limb.HEAD);
        ps.scale(0.95F, 0.95F, 0.95F);
        ps.translate(0, -1.2F * P * slip, 0);
        ps.mulPose(Axis.XP.rotationDegrees(24 * slip));
        helmet(ps, vc, s.light, false);
        Cut.off();
        ps.popPose();
    }

    /** Turned to whoever looks, as far as that goes. */
    private static float facing(Set s, float x, float z) { return s.flat ? Mth.clamp((float) Mth.atan2(s.eye.x, s.eye.z), -1, 1) : Mth.clamp((float) Mth.atan2(s.eye.x - x, s.eye.z - z), -1, 1); }

    private static void star(PoseStack ps, VertexConsumer vc, int light, int rgb) {
        b(ps, vc, -0.5F, 1, -0.5F, 0.5F, 2.5F, 0.5F, light, rgb);
        b(ps, vc, -2.5F, 0, -0.5F, 2.5F, 1, 0.5F, light, rgb);
        b(ps, vc, -1.5F, -1, -0.5F, 1.5F, 0, 0.5F, light, rgb);
        b(ps, vc, -1.5F, -2, -0.5F, -0.5F, -1, 0.5F, light, rgb);
        b(ps, vc, 0.5F, -2, -0.5F, 1.5F, -1, 0.5F, light, rgb);
    }

    /** Four stars come by themselves. For the fifth one somebody has to be asked. */
    private void stars(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, k = small(s.room), x = halt(s.room) - 3 * P, y = 39 * P * k + 0.03F * Mth.sin(t * 0.5F);
        if (t < STAR || t > OFF + 16) return;
        ps.pushPose();
        ps.translate(x, y, LANE);
        float turned = facing(s, x, LANE);
        ps.mulPose(Axis.YP.rotation(turned));
        ps.scale(k, k, k);
        Parts.airy = true;
        for (int i = 0; i < 5; i++) {
            float at = i < 4 ? STAR + 2.5F * i : FIFTH, in = Flow.pop(part(t, at, at + 3)), fly = Flow.in(part(t, OFF + 1 + 0.9F * (4 - i), OFF + 10 + 1.2F * (4 - i))), size = in * (1 - 0.5F * fly);
            // They all fly after whoever has earned them.
            float goes = (rideX(t, s.room) - x) * fly;
            if (fly >= 1 || x + goes > s.room.left() - 0.2F) continue;
            ps.pushPose();
            ps.translate(goes * Mth.cos(turned) / k, 0.35F * Mth.sin(fly * Mth.PI) - 0.45F * fly, goes * Mth.sin(turned) / k);
            ps.translate((i - 2) * 6 * P * (1 - fly), (i == 2 ? 2 : i % 2 == 1 ? 1 : 0) * P + 0.12F * during(t, FIFTH + i * 0.4F, FIFTH + 4 + i * 0.4F, 1.5F), 0);
            if (i == 4 && t < FIFTH) {
                // Still empty, and it asks for it.
                float g = Flow.pop(part(t, STAR + 9, STAR + 11)) * (0.75F + 0.12F * Mth.sin(t * 1.6F));
                ps.scale(g, g, g);
                if (g > 0.02F) star(ps, vc, s.light, 0x5D646B);
            } else if (size > 0.02F) {
                if (fly > 0) ps.mulPose(Axis.YP.rotation(fly * 9));
                if (i == 4) size *= 1 + 0.7F * (1 - part(t, FIFTH + 1, FIFTH + 4));
                ps.scale(size, size, size);
                star(ps, vc, Parts.BRIGHT, t < at + 1.5F ? 0xFFF6C0 : 0xFFC62E);
            }
            ps.popPose();
        }
        Parts.airy = false;
        ps.popPose();
    }

    /** Light in which things from outside come in and go out again, at the edge of the room. x: where; k: how much of it. */
    private static void curtain(PoseStack ps, VertexConsumer vc, Set s, float x, float z0, float z1, float high, float k) {
        if (k <= 0.02F) return;
        Parts.airy = true;
        int n = s.few ? 4 : 8;
        for (int i = 0; i < n; i++) {
            float[] r = BITS[(i + (int) (s.t / 2) * 5) % BITS.length];
            float z = Mth.lerp((i + 0.5F) / n, z0, z1), y = high * r[1] * 0.7F, h = Math.round((3 + 9 * r[2]) * k) * P, in = x < 0 ? 1 : -1;
            Parts.box(ps, vc, x + in * 0.01F, y, z - P / 2, x + in * (0.01F + P), Math.min(high, y + h), z + P / 2, Parts.BRIGHT, r[3] < 0.5F ? 0xFFD45A : 0xFFF0B0);
        }
        Parts.airy = false;
    }

    /** How much of the light at the edge there is, on the side where it comes in, and where it goes out. */
    private float opens(float t, boolean in, Room room) {
        if (!big) return in ? during(t, 0, room.right() < 5 ? STILL : 12, 4) : during(t, OFF + 2, before + 10, 4);
        return in ? during(t, 1, PARKED, 5) : during(t, LEAVES + 2, before + after, 6);
    }

    // ================================================================================================
    //  The limousine
    // ================================================================================================

    /** Car, carpet and people have one size: where there is no room all of it is a toy, only the figure is not. */
    private static float toy(Room room) { return Math.min(Math.min(Room.fit(room.back(), 3.6F, 0.45F), Room.fit(room.sides(), 2.7F, 0.45F)), Room.fit(room.up(), 2.2F, 0.45F)); }

    /** With a wall right behind the spot even the toy has to come forwards, or one would see nothing of it. In blocks. */
    private static float nearer(Room room) { float k = toy(room); return Mth.clamp(2.95F * k - room.back(), 0, 1.2F * k); }

    /** From the pose of the scene to the one of the car, the carpet and the people. */
    private static void set(PoseStack ps, Room room) {
        float k = toy(room);
        ps.translate(0, 0, nearer(room));
        ps.scale(k, k, k);
    }

    /** The near side of the car, in pixels behind the spot. */
    private static final float SIDE = -32;

    /** How far the car is from its place. */
    private static float carX(float t) {
        float k = part(t, 2, PARKED), go = Math.max(0, t - LEAVES);
        return -15.5F * (1 - k) * (1 - k) * (0.55F + 0.45F * (1 - k)) + 0.021F * go * go;
    }

    /** How strong photographer i flashes in this moment, 0 to 1. */
    private static float flash(float[][] all, int i, float t) {
        float most = 0;
        for (float[] f : all) if ((f[1] == i || f[1] < 0) && t >= f[0] && t < f[0] + 2.6F) most = Math.max(most, 1 - (t - f[0]) / 2.6F);
        return most;
    }

    /** All of them together: what falls on the car, the carpet and the figure. */
    private static float flashes(float[][] all, float t) {
        float sum = 0;
        for (float[] f : all) if (t >= f[0] && t < f[0] + 2.6F) sum += (f[1] < 0 ? 1.6F : 0.4F) * (1 - (t - f[0]) / 2.6F);
        return Math.min(1, sum);
    }

    /** The great ones only. */
    private static float everybody(float[][] all, float t) {
        float most = 0;
        for (float[] f : all) if (f[1] < 0 && t >= f[0] && t < f[0] + 3) most = Math.max(most, 1 - (t - f[0]) / 3);
        return most;
    }

    /** When, and who; below 0 it is everybody. First here and there, then faster and faster, then four ticks of quiet. */
    private static final float[][] FLASHES;
    static {
        java.util.List<float[]> all = new java.util.ArrayList<>();
        all.add(new float[] {39, 3});
        all.add(new float[] {46, 0});
        all.add(new float[] {49, 4});
        all.add(new float[] {SHOE, -1});
        all.add(new float[] {SHOE + 4, 2});
        all.add(new float[] {SHOE + 6, 5});
        int n = 0;
        for (float t = SLIDE + 2; t < THROW - 0.5F; t += t < UP ? 3 : t < STOP ? 2 : 0.8F) all.add(new float[] {t, (n++ * 5 + n / 6) % 6});
        all.add(new float[] {POSE + 1, -1});
        all.add(new float[] {AGAIN + 1, -1});
        all.add(new float[] {LAND, -1});
        FLASHES = all.toArray(float[][]::new);
    }

    // ---- the star of it -----------------------------------------------------------------------------

    /** Where the figure walks, in blocks of the set. */
    private static float walk(float t) { return -1.28F * (1 - ease(t, UP - 1, STOP)); }

    private void famous(float t, Room room, Doll d) {
        float k = toy(room), lit = flashes(FLASHES, t);
        d.gone = t < DOOR - 1;
        // Out of a toy the figure comes as a toy, and pops up to its size when all of it is outside.
        float grown = k + (1 - k) * Flow.pop(part(t, SLIDE + 4, SLIDE + 8));
        if (t < UP) {
            float out = ease(t, SLIDE, SLIDE + 5), rise = Flow.pop(part(t, SLIDE + 3.5F, UP)), tap = Flow.in(part(t, SHOE - 3, SHOE)), jolt = wobble(t, SHOE, 1.5F, 0.6F);
            // Leans back in the seat, and one leg comes down on the carpet out of a high swing. Then the hips go first and the head comes last, under the door frame.
            float hipZ = Mth.lerp(out, -2.12F - 0.35F * (1 - tap), -1.28F), hipY = Mth.lerp(rise, Mth.lerp(out, 0.5F, 0.6F), 0.7F), pitch = -52 * (1 - rise) + 5 * jolt;
            d.pivot = 0.7F * grown;
            d.sx = d.sy = d.sz = grown;
            d.z = hipZ * k + nearer(room);
            d.pitch = pitch;
            float foot = Mth.lerp(ease(t, UP - 3, UP), -1.62F, hipZ), angle = Mth.lerp(tap, 142, (float) Mth.atan2(foot - hipZ, hipY - 0.03F) * Mth.RAD_TO_DEG);
            // Neither foot goes into the ground.
            hipY = Math.max(hipY, 0.7F * Math.max(Mth.cos(angle * Mth.DEG_TO_RAD), Mth.cos(angle * out * Mth.DEG_TO_RAD) * Mth.cos(76 * (1 - out) * Mth.DEG_TO_RAD)) * part(t, SLIDE, SLIDE + 1));
            d.y = hipY * grown - d.pivot;
            d.st.rightLeg = -angle - pitch;
            d.st.leftLeg = -angle * out - pitch - 70 * (1 - out);
            d.st.leftApart = 76 * (1 - out);
            d.st.lift = 78 * (1 - out) + 34 * Mth.sin(out * Mth.PI) + 14 * (1 - rise) * out;
            d.st.leftOut = 78 * (1 - out) + 34 * Mth.sin(out * Mth.PI) + 14 * (1 - rise) * out;
            d.st.headPitch = 34 * (1 - rise);
            d.st.headYaw = 24 * Mth.sin((t - SHOE) * 0.35F) * part(t, SHOE, SHOE + 2) * (1 - out);
            // One sees the shoe. The rest is a shape in the light of the car.
            int dim = Parts.mix(0x4A3A30, 0xFFFFFF, Flow.clamp(out * 1.4F + 0.5F * lit));
            d.motion = (c, p) -> { if (c.limb != Skin.Limb.RIGHT_LEG) p.tint = dim; };
            d.glow = 0.3F * everybody(FLASHES, t);
            return;
        }
        float length = 1.28F * k - nearer(room);
        int steps = steps(length, 3);
        float s = steps * ease(t, UP - 1, STOP), beat = Mth.PI * s, first = during(t, UP + 1, UP + 10, 3), second = during(t, UP + 10, STOP + 1, 3);
        d.pitch = -5 * during(t, UP, STOP, 4);
        d.z = -walk(d, s, steps, length, 4);
        d.y += 0.03F * (1 - part(t, STOP, LAND - 1));
        d.st.rightSwing = 20 * Mth.sin(beat - 0.4F);
        d.st.leftSwing = -20 * Mth.sin(beat - 0.4F);
        // Waves to one side, then to the other, always from the shoulder.
        d.st.lift = (138 + 22 * Mth.sin(t * 1.25F)) * first + 5 * second;
        d.st.leftOut = (138 + 22 * Mth.sin(t * 1.25F)) * second + 5 * first;
        d.st.headYaw = -36 * first + 36 * second;
        d.st.headTilt = -6 * first + 6 * second;
        // Two poses, each one a hit.
        float low = during(t, STOP, POSE + 1, 1.5F), a = Flow.pop(part(t, POSE, POSE + 4)) * (1 - ease(t, AGAIN - 1, AGAIN + 1)), b = Flow.pop(part(t, AGAIN, AGAIN + 3)) * (1 - ease(t, THROW - 3, THROW - 1));
        d.yaw += 20 * a - 24 * b;
        d.pitch += -9 * a - 6 * b + 9 * low;
        d.roll += -7 * a + 8 * b;
        d.st.lift += 142 * a + 24 * b;
        d.st.rightSwing += 26 * b;
        d.st.leftOut += 30 * a + 88 * b;
        d.st.leftSwing += 24 * a;
        d.st.rightApart += 5 * a + 17 * b;
        d.st.leftApart += 17 * a + 5 * b;
        d.st.headYaw += -22 * a + 26 * b;
        d.st.headPitch += -14 * a - 4 * b;
        d.st.headTilt += 5 * a - 6 * b;
        d.squash(0.13F * low - 0.05F * (wobble(t, POSE + 1, 1.3F, 0.4F) + wobble(t, AGAIN + 1, 1.3F, 0.4F)) * (1 - part(t, THROW - 3, THROW)));
        // The glasses come off and fly to the people.
        float take = during(t, THROW - 3.5F, THROW + 0.5F, 2), fling = during(t, THROW, LAND - 0.5F, 1.8F);
        d.st.rightSwing += -146 * take;
        d.st.lift += 14 * take + 128 * fling;
        d.st.headYaw += -30 * fling;
        d.roll += 6 * fling;
        d.yaw += -14 * fling;
        d.glow = 0.3F * everybody(FLASHES, t) + 0.08F * lit;
        d.sx *= grown; d.sy *= grown; d.sz *= grown;
        if (t >= before - 0.01F) d.rest();
    }

    /** In the pose of a head: black, with one white pixel. */
    private static void glasses(PoseStack ps, VertexConsumer vc, int light) {
        ps.scale(0.9375F, 0.9375F, 0.9375F);
        b(ps, vc, Tex.CONCRETE, -4, 4.4F, 4.3F, 4, 5.2F, 5.3F, light, 0x101216);
        for (int side = -1; side <= 1; side += 2) {
            b(ps, vc, Tex.CONCRETE, side < 0 ? -4 : 1, 2.6F, 4.4F, side < 0 ? -1 : 4, 4.4F, 5.3F, light, 0x101216);
            b(ps, vc, Tex.CONCRETE, side < 0 ? -5.2F : 4.5F, 4.2F, 0, side < 0 ? -4.5F : 5.2F, 5, 5.3F, light, 0x101216);
        }
        b(ps, vc, -3.4F, 3.6F, 5.2F, -2.4F, 4.4F, 5.5F, Parts.BRIGHT, 0xFFFFFF);
    }

    private static final int CATCHER = 1;

    private void shades(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, k = toy(s.room);
        if (t < DOOR - 1 || t >= LAND + after) return;
        ps.pushPose();
        if (t < THROW) {
            s.doll.limb(ps, Skin.Limb.HEAD);
        } else if (t < LAND + 3) {
            float f = part(t, THROW, LAND + 3);
            person(CATCHER, t, AT);
            ps.translate(Mth.lerp(f, -0.45F, AT.x * k), Mth.lerp(f, 1.6F, (AT.y + 1.75F) * k) + 4 * f * (1 - f) * 0.7F, Mth.lerp(f, 0.3F, AT.z * k + nearer(s.room)));
            ps.mulPose(Axis.YP.rotationDegrees(-90 * f));
            ps.mulPose(Axis.ZP.rotationDegrees(-720 * f));
            float size = Mth.lerp(f, 1, k);
            ps.scale(size, size, size);
        } else {
            // And whoever has caught them wears them.
            walls(ps, s.room);
            set(ps, s.room);
            stand(ps, CATCHER, t);
            ps.scale(0.9375F, 0.9375F, 0.9375F);
            neck(ps, hold(0, 0, 0, 0, 0, 0, 0, 0));
        }
        glasses(ps, vc, s.light);
        Cut.off();
        ps.popPose();
    }

    // ---- the car ------------------------------------------------------------------------------------

    /** What the car does in a moment. x: how far it is from its place. dip, side, hum: on its springs. door, front: how far these two are open, degrees. wind: in the flags. */
    private static final class Car {
        float x, dip, side, hum, door, front, wind, lit;
        /** How far the window of the back door is up. */
        float glass = 1;
    }

    private static Car car(float t) {
        Car c = new Car();
        c.x = carX(t);
        // Softly on its springs: the nose dips, somebody gets out, a door shuts, somebody jumps in.
        c.dip = 1.5F * wobble(t, PARKED - 1, 0.62F, 0.17F) - 1.4F * during(t, LEAVES, LEAVES + 14, 4) + 0.7F * wobble(t, LAND + 3, 1.1F, 0.3F);
        c.side = 1.6F * wobble(t, SLIDE + 3, 0.8F, 0.2F) - 1.8F * wobble(t, SHOE, 1.2F, 0.3F) - 2 * wobble(t, LEAVES, 1, 0.25F);
        c.hum = 0.012F * Mth.sin(t * 0.9F) * (1 - part(t, PARKED - 6, PARKED));
        c.door = doorOpen(t);
        c.front = 78 * (Flow.pop(part(t, PARKED + 1, PARKED + 4)) * (1 - Flow.in(part(t, PARKED + 9, PARKED + 11))));
        c.wind = 1 - 0.8F * ease(t, PARKED - 6, PARKED + 4) + 0.8F * ease(t, LEAVES, LEAVES + 6);
        c.lit = flashes(FLASHES, t);
        return c;
    }

    /** From the pose of the set to the car: pixels, x forwards from the middle of the back door, y up, z 0 is its near side. */
    private static void sprung(PoseStack ps, Car c) {
        ps.translate(c.x, 0, SIDE * P);
        ps.translate(26 * P, 5 * P, -12 * P);
        ps.mulPose(Axis.ZP.rotationDegrees(-c.dip));
        ps.mulPose(Axis.XP.rotationDegrees(c.side));
        ps.translate(-26 * P, -5 * P + c.hum, 12 * P);
    }

    private static float doorOpen(float t) { return 96 * Flow.pop(part(t, DOOR, DOOR + 5)) * (1 - Flow.in(part(t, LAND + 1, LAND + 3))); }

    private static void limousine(PoseStack ps, VertexConsumer vc, Set s, Car c) {
        float turn = c.x / (5 * P), lit = c.lit;
        int l = s.light, shiny = Parts.lit(l, (int) (15 * lit)), chrome = Parts.mix(CHROME, 0xFFFFFF, lit), paint = Parts.mix(BLACK, 0x4A5060, 0.7F * lit);
        for (int i = 0; i < (s.few ? 2 : 4); i++) {
            ps.pushPose();
            ps.translate((i % 2 == 0 ? -18 : 66) * P + c.x, 5 * P, (SIDE + (i < 2 ? 0 : -21)) * P);
            ps.mulPose(Axis.YP.rotationDegrees(-90));
            ps.mulPose(Axis.XP.rotation(-turn));
            // Now x of the wheel is z of the car.
            round(ps, vc, Tex.CONCRETE, -3, 1, 5, 1, l, 0x1C1E22);
            if (i < 2) {
                round(ps, vc, Tex.CONCRETE, 0, 1.3F, 3.5F, 1, shiny, 0xF2F2EC);
                b(ps, vc, 0, -2, -2, 1.6F, 2, 2, l, 0x2A2E37);
                b(ps, vc, Tex.IRON, 0, -2.5F, -0.5F, 1.9F, 2.5F, 0.5F, shiny, chrome);
                b(ps, vc, Tex.IRON, 0, -0.5F, -2.5F, 1.8F, 0.5F, 2.5F, shiny, chrome);
            }
            ps.popPose();
        }
        ps.pushPose();
        sprung(ps, c);
        // Below: the boot, the long part, the bonnet. The back door is a real hole.
        b(ps, vc, Tex.CONCRETE, -28, 4, -24, -8, 14, 0, shiny, paint);
        b(ps, vc, Tex.CONCRETE, 8, 4, -24, 60, 14, 0, shiny, paint);
        b(ps, vc, Tex.CONCRETE, 60, 4, -24, 80, 13, 0, shiny, paint);
        b(ps, vc, Tex.IRON, -8, 4, -24, 8, 6, 0, shiny, chrome);
        b(ps, vc, -8, 6, -24, 8, 22, -21, l, 0x3A1418);
        // Above: glass and the roof, in steps.
        b(ps, vc, -20, 14, -22, -8, 22, -2, shiny, Parts.mix(GLASS, 0xDDE8FF, 0.6F * lit));
        b(ps, vc, 8, 14, -22, 50, 22, -2, shiny, Parts.mix(GLASS, 0xDDE8FF, 0.6F * lit));
        b(ps, vc, 50, 13, -22, 54, 18, -2, shiny, Parts.mix(0x3A4658, 0xDDE8FF, 0.6F * lit));
        b(ps, vc, -24, 14, -22, -20, 18, -2, shiny, Parts.mix(0x3A4658, 0xDDE8FF, 0.6F * lit));
        b(ps, vc, Tex.CONCRETE, -20, 22, -23, 50, 24, -1, shiny, paint);
        for (int x : new int[] {-9, 8, 22, 36, 49}) b(ps, vc, x, 14, -2, x + 1, 22, -1, shiny, x == 8 || x == -9 ? chrome : paint);
        // Chrome all along it, which seems to have no end.
        b(ps, vc, Tex.IRON, -28, 9, 0, -8, 10, 0.5F, shiny, chrome);
        b(ps, vc, Tex.IRON, 8, 9, 0, 80, 10, 0.5F, shiny, chrome);
        b(ps, vc, Tex.IRON, 79, 3, -25, 82, 6, 1, shiny, chrome);
        b(ps, vc, Tex.IRON, -30, 3, -25, -27, 6, 1, shiny, chrome);
        b(ps, vc, Tex.IRON, 80, 6, -17, 81, 12, -7, shiny, chrome);
        for (int z = -23; z <= -5; z += 18) {
            b(ps, vc, 80, 8, z, 81, 12, z + 4, Parts.BRIGHT, 0xFFF6D8);
            b(ps, vc, -29, 9, z, -28, 12, z + 4, Parts.lit(l, 13), 0xE0303A);
        }
        b(ps, vc, Tex.GOLD, 76, 13, -13, 78, 16, -11, shiny, 0xFFFFFF);
        // Small lamps along the inside of the windows, and light in our colour under the car: at night one sees little else of it.
        b(ps, vc, 9, 20, -2, 49, 21, -1.7F, Parts.BRIGHT, 0xFFD890);
        b(ps, vc, -19, 20, -2, -9, 21, -1.7F, Parts.BRIGHT, 0xFFD890);
        b(ps, vc, -12, 3, -2, 59, 4, -1, Parts.BRIGHT, 0x2BE07A);
        // Our sign on the roof.
        b(ps, vc, Tex.CONCRETE, 12, 24, -17, 24, 28, -7, Parts.lit(l, 12), GREEN);
        b(ps, vc, 17, 26, -7, 19, 27, -6.6F, Parts.BRIGHT, WHITE);
        b(ps, vc, 15, 25, -7, 17, 26, -6.6F, Parts.BRIGHT, WHITE);
        b(ps, vc, 19, 25, -7, 21, 26, -6.6F, Parts.BRIGHT, WHITE);
        inside(ps, vc, s, c);
        if (!s.few) flags(ps, vc, s, c.wind);
        door(ps, vc, c, shiny, chrome, paint);
        frontDoor(ps, vc, s, c.front, shiny, chrome, paint);
        ps.popPose();
    }

    /** Warm light and a red bench. */
    private static void inside(PoseStack ps, VertexConsumer vc, Set s, Car c) {
        if (c.door < 1 && c.glass >= 1) return;
        int lamp = Parts.lit(s.light, 14);
        b(ps, vc, -8, 21, -20, 8, 22, -2, Parts.BRIGHT, 0xFFF0C8);
        b(ps, vc, -8, 6, -21, 8, 10, -14, lamp, 0xC43A3A);
        b(ps, vc, -8, 10, -21, 8, 21, -19, lamp, WARM);
        b(ps, vc, -8, 6, -20, -7.6F, 21, -1, lamp, 0xD9B77E);
        b(ps, vc, 7.6F, 6, -20, 8, 21, -1, lamp, 0xD9B77E);
    }

    /** Two small flags on the bonnet that flutter while it drives. */
    private static void flags(PoseStack ps, VertexConsumer vc, Set s, float wind) {
        for (int z = -22; z <= -2; z += 20) {
            b(ps, vc, Tex.IRON, 74, 13, z - 0.5F, 75, 23, z + 0.5F, s.light, 0xFFFFFF);
            ps.pushPose();
            ps.translate(74 * P, 20 * P, z * P);
            for (int i = 0; i < 3; i++) {
                ps.mulPose(Axis.YP.rotationDegrees(22 * Mth.sin(s.t * 1.1F - i * 1.2F) * wind));
                ps.mulPose(Axis.ZP.rotationDegrees(15 * (1 - wind)));
                b(ps, vc, -2, -2, -0.3F, 0, 3, 0.3F, s.light, i == 1 ? WHITE : GREEN);
                ps.translate(-2 * P, 0, 0);
            }
            ps.popPose();
        }
    }

    private static void door(PoseStack ps, VertexConsumer vc, Car c, int shiny, int chrome, int paint) {
        ps.pushPose();
        ps.translate(8 * P, 0, 0);
        ps.mulPose(Axis.YP.rotationDegrees(c.door));
        leaf(ps, vc, -16, c.glass, shiny, chrome, paint);
        ps.popPose();
    }

    /** A door with its hinge at the origin, as wide as `end` pixels to the back. up: how much of its window is shut. */
    private static void leaf(PoseStack ps, VertexConsumer vc, float end, float up, int shiny, int chrome, int paint) {
        b(ps, vc, Tex.CONCRETE, end, 5, -1.5F, 0, 14, 0, shiny, paint);
        b(ps, vc, end, 14, -1.2F, 0, 14 + 7 * up, -0.4F, shiny, GLASS);
        b(ps, vc, Tex.CONCRETE, end, 21, -1.5F, 0, 22, 0, shiny, paint);
        b(ps, vc, Tex.IRON, end, 9, 0, 0, 10, 0.5F, shiny, chrome);
        b(ps, vc, Tex.GOLD, end + 1, 11, 0, end + 4, 12, 0.8F, shiny, 0xFFFFFF);
        b(ps, vc, end + 0.5F, 6, -2, -0.5F, 13.5F, -1.5F, shiny, 0xD9B77E);
    }

    /** The driver gets out here; there is only the dark behind it. */
    private static void frontDoor(PoseStack ps, VertexConsumer vc, Set s, float open, int shiny, int chrome, int paint) {
        if (open < 0.5F) return;
        b(ps, vc, 36, 5, 0.1F, 48, 22, 0.6F, s.light, 0x0C0D10);
        ps.pushPose();
        ps.translate(48 * P, 0, 1.2F * P);
        ps.mulPose(Axis.YP.rotationDegrees(open));
        leaf(ps, vc, -12, 1, shiny, chrome, paint);
        ps.popPose();
    }

    // ---- the one who opens the door -------------------------------------------------------------------

    private void chauffeur(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, l = LAND;
        if (t < PARKED + 2) return;
        float out = part(t, PARKED + 2, PARKED + 4), run = ease(t, PARKED + 4, DOOR - 2), leap = part(t, l + 7, LEAVES);
        float x = Mth.lerp(run, 2.65F, 1.32F), z = Mth.lerp(out, -2.2F, -1.62F) + 0.28F * run, y = hop(t, PARKED + 2, PARKED + 4, 0.25F);
        float moves = during(t, PARKED + 4, DOOR - 1, 1.5F), legs = 58 * Mth.sin(t * 2.3F) * moves;
        float slip = wobble(t, DOOR - 2, 0.9F, 0.5F), bow = Flow.pop(part(t, DOOR + 4, DOOR + 8)) * (1 - ease(t, SLIDE + 2, UP)), pulls = during(t, DOOR - 1, DOOR + 5, 1.5F), salute = during(t, UP, l + 1, 4);
        float yaw = -90 + 34 * ease(t, DOOR + 1, DOOR + 5), pitch = 14 * moves - 16 * (t > DOOR - 2 ? slip : 0) * (1 - part(t, DOOR, DOOR + 3)) + 48 * bow;
        y += 0.05F * Math.abs(Mth.sin(t * 2.3F)) * moves;
        ps.pushPose();
        // They nearly forget him. A jump onto the roof, both hands at the sign, and he hangs in the wind like the figure on the scooter.
        float wind = ease(t, LEAVES, LEAVES + 9), wave = Mth.sin(t * 1.5F), crouch = during(t, l + 3, l + 8, 2);
        if (leap > 0) {
            sprung(ps, car(t));
            pitch = 90 * Flow.out(leap) + (24 + 9 * wave) * wind - 7 * wobble(t, LEAVES, 1.2F, 0.4F);
            float a = pitch * Mth.DEG_TO_RAD;
            x = Mth.lerp(leap, x - carX(t), 12 * P - 1.18F * Mth.sin(a));
            y = Mth.lerp(leap, 0, 26 * P - 1.18F * Mth.cos(a) - 0.66F) + hop(t, l + 7, LEAVES, 0.75F);
            z = Mth.lerp(leap, z - SIDE * P, -12 * P);
            yaw = Mth.lerp(ease(t, l + 7, l + 10), -56, 90);
            legs = 24 * wave * wind + 30 * Mth.sin(leap * Mth.PI);
        }
        pitch += 24 * crouch;
        y -= 0.08F * crouch;
        ps.translate(x, y, z);
        ps.mulPose(Axis.YP.rotationDegrees(yaw));
        ps.translate(0, 0.66F, 0);
        ps.mulPose(Axis.XP.rotationDegrees(pitch));
        ps.translate(0, -0.66F, 0);
        float show = during(t, DOOR + 4, SLIDE + 6, 3);
        float up = Flow.out(leap) * 178, stays = 1 - Math.min(1, leap * 2);
        hold(12 * moves, -72 * pulls + 70 * Mth.sin(t * 2.3F) * moves - 140 * salute * stays + 40 * crouch - up, 96 * show, -70 * Mth.sin(t * 2.3F) * moves + 40 * crouch - up, legs - pitch * (leap > 0 ? 0 : 1), -legs - pitch * (leap > 0 ? 0 : 1), 30 * show, -20 * bow - 50 * Flow.out(leap));
        uniform(ps, vc, s, true);
        ps.popPose();
    }

    /** The driver of the limousine, held like ST. capped: with the cap on. */
    private static void uniform(PoseStack ps, VertexConsumer vc, Set s, boolean capped) {
        man(ps, vc, ST, s.light, SKIN, 0x1E2128, 0x1E2128, 0x1E2128);
        b(ps, vc, -1.5F, 15, 2, 1.5F, 24, 2.3F, s.light, WHITE);
        b(ps, vc, Tex.CONCRETE, -0.5F, 17, 2.3F, 0.5F, 23, 2.6F, s.light, 0x101216);
        for (int side = -1; side <= 1; side += 2) {
            ps.pushPose();
            joint(ps, side * 6, 22, side < 0 ? -ST.lift : ST.leftOut, side < 0 ? ST.rightSwing : ST.leftSwing);
            b(ps, vc, -2.2F, -10.2F, -2.2F, 2.2F, -7, 2.2F, s.light, WHITE);
            ps.popPose();
        }
        neck(ps, ST);
        if (capped) cap(ps, vc, s.light); else b(ps, vc, -4.2F, 6, -4.2F, 4.2F, 8.2F, 4.2F, s.light, 0x3A281C);
        b(ps, vc, -2, 1.5F, 4, 2, 2.5F, 4.6F, s.light, 0x3A281C);
        face(ps, vc, s.light, 0x3A281C);
    }

    /** In the pose of a head. */
    private static void cap(PoseStack ps, VertexConsumer vc, int light) {
        b(ps, vc, -4.4F, 6, -4.4F, 4.4F, 9, 4.4F, light, 0x16181D);
        b(ps, vc, Tex.CONCRETE, -4.4F, 6, 4.4F, 4.4F, 7, 7, light, 0x101216);
        b(ps, vc, Tex.GOLD, -1, 7, 4.4F, 1, 8.6F, 4.8F, light, 0xFFFFFF);
    }

    // ---- the carpet ---------------------------------------------------------------------------------

    private static final float LONG = 52;

    /** How much of the carpet lies there, in pixels from the car. */
    private static float unrolled(float t) {
        if (t < LAND) return LONG * Flow.out(part(t, ROLLS, ROLLED));
        // Back again: up to the toes of the star, over the head, and on behind.
        return LONG - 13 * ease(t, LAND + 5, OVER) - 16 * part(t, OVER, OVER + 6) - 23 * Flow.in(part(t, OVER + 6, PACKED));
    }

    /** The roll jumps over the figure; and it is all rolled up. */
    private static final int OVER = LAND + 10, PACKED = LAND + 19;

    private void carpet(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, lies = unrolled(t), lit = flashes(FLASHES, t);
        int l = Parts.lit(s.light, (int) (15 * lit)), red = Parts.mix(RED, 0xFF8A80, 0.5F * lit), n = s.few ? 4 : 13;
        float age = t - ROLLED;
        for (int i = 0; i < n; i++) {
            float a = i * LONG / n, b = Math.min(lies, a + LONG / n);
            if (b <= a) break;
            // The blow at its end runs back through it as a wave.
            float at = age * 5 - (LONG - a), wave = age > 0 && age < 14 ? 2.4F * (float) Math.exp(-at * at / 60) * (1 - age / 14) : 0;
            b(ps, vc, Tex.GOLD, -9, 0, SIDE + a, 9, 0.4F + wave, SIDE + b, l, 0xFFFFFF);
            b(ps, vc, Tex.WOOL, -8, 0.1F, SIDE + a, 8, 0.55F + wave, SIDE + b, l, red);
        }
        // The roll: thinner and thinner on its way out, and the other way round on its way back.
        if (t < ROLLS) return;
        float left = 1 - lies / LONG, r = 1 + 3.2F * Mth.sqrt(left), z = SIDE + lies + r * 0.6F, y = r, x = 0, spin = lies / 3.2F;
        if (t > PACKED) {
            // After the car and up onto its back.
            float f = part(t, PACKED, PACKED + 7);
            x = f * (carX(t) - 24 * P) / P;
            y = r + 48 * f * (1 - f) + 14 * f + 3 * Math.abs(Mth.sin((t - PACKED - 7) * 0.7F)) * part(t, PACKED + 7, PACKED + 8);
            z -= 12 * f;
            spin += f * 9;
        } else if (t > ROLLED + 9 && t < LAND + 5) return;
        else if (t > LAND) y += hop(t, OVER, OVER + 6, 36 / toy(s.room)) + hop(t, OVER + 6, OVER + 9, 3);
        else if (t > ROLLED) { float f = part(t, ROLLED, ROLLED + 9); y += 9 * Math.abs(Mth.sin(f * Mth.PI * 2)) * (1 - f) * (1 - f); r *= 1 - 0.7F * f; }
        bundle(ps, vc, s, x, y, z, r, spin);
    }

    /** What is not rolled out yet, in pixels. */
    private static void bundle(PoseStack ps, VertexConsumer vc, Set s, float x, float y, float z, float r, float spin) {
        ps.pushPose();
        ps.translate(x * P, y * P, z * P);
        ps.mulPose(Axis.XP.rotation(spin));
        // It gets thicker by half pixels, and its steps are as large as those of a wheel.
        float thick = Math.max(1, Math.round(r * 2) / 2F), step = thick < 3 ? thick / 4 : 1;
        round(ps, vc, Tex.GOLD, -9, 9, thick, step, s.light, 0xFFFFFF);
        round(ps, vc, Tex.WOOL, -8, 8, thick + 0.3F, step, s.light, RED);
        ps.popPose();
    }

    private static final float[] POST = {-15, -3, 9};

    private static float post(int i, int side, float t) { float at = (i == 0 ? PARKED + 1 : SLIDE + 1.5F * i) + (side > 0 ? 0.8F : 0), off = LAND + 5 + 1.2F * (2 - i) + (side > 0 ? 0.6F : 0); return Flow.pop(part(t, at, at + 4)) * (1 - Flow.in(part(t, off, off + 3))); }

    /** Golden posts with a red rope, that pop out of the ground: the first ones for the car, the others only when the star comes, or they would stand in front of the shoe. */
    private void posts(PoseStack ps, VertexConsumer vc, Set s) {
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 3; i++) {
            float up = post(i, side, s.t), x = side * 17;
            if (up < 0.02F) continue;
            float sink = -16 * (1 - up);
            ps.pushPose();
            ps.translate(x * P, 0, POST[i] * P);
            Cut.keep(ps, 0, 1, 0, 0);
            ps.translate(0, sink * P, 0);
            b(ps, vc, Tex.GOLD, -2, 0, -2, 2, 1, 2, s.light, 0xFFFFFF);
            b(ps, vc, Tex.GOLD, -1, 1, -1, 1, 13, 1, s.light, 0xFFFFFF);
            b(ps, vc, -1.5F, 13, -1.5F, 1.5F, 16, 1.5F, s.light, 0xFFD76A);
            ps.popPose();
            Cut.off();
            float next = i < 2 ? Math.min(up, post(i + 1, side, s.t)) : 0;
            if (next < 0.7F || s.few) continue;
            float sway = 0.8F * Mth.sin(s.t * 0.6F + i + side);
            for (int j = 0; j < 5; j++) {
                float z = POST[i] + 1 + j * 2.8F, low = j == 0 || j == 4 ? 12 : j == 2 ? 9 : 10;
                b(ps, vc, x - 0.7F + (j == 2 ? sway : sway * 0.5F), low - 1 - 16 * (1 - Math.min(1, next)), z, x + 0.7F + (j == 2 ? sway : sway * 0.5F), low + 0.6F - 16 * (1 - Math.min(1, next)), z + 2.8F, s.light, 0xC8202C);
            }
        }
    }

    // ---- the photographers ----------------------------------------------------------------------------

    /** Place, size, how wide, when they come, and how much they jump. */
    private static final float[][] CROWD = {{-1.85F, -0.85F, 1, 1, 27, 0.1F}, {-2.35F, -0.2F, 0.8F, 1, 30, 0.42F}, {-2.75F, -1.15F, 1, 1.2F, 33, 0.06F}, {1.9F, -0.7F, 1, 1, 28, 0.12F}, {2.7F, -0.35F, 1, 1.15F, 31, 0.06F}, {2.5F, -1.25F, 0.8F, 1, 34, 0.38F}};
    private static final int[][] CLOTHES = {{0x3D6FB4, 0x2A2E37, 0x3A281C}, {0xE07A2A, 0x3B4047, 0xE8C24A}, {0x7A4A9A, 0x5A4634, 0x1E1612}, {0xD9D2C0, 0x2F4A6E, 0x8A3A22}, {0x2E8C8C, 0x2A2E37, 0x2A2018}, {0xC23A5A, 0x4A4E58, 0x5A3A22}};
    private static final Vector3f AT = new Vector3f();

    /** Everybody runs after the car in the end; the last one is late. */
    private static float leaves(int i) { return LEAVES + (i < 3 ? 1.5F * i - 1 : i == 4 ? 8 : 1.5F * i); }

    private static Vector3f person(int i, float t, Vector3f to) {
        float[] c = CROWD[i];
        float side = Math.signum(c[0]), in = Flow.out(part(t, c[4], c[4] + 8)), run = Math.max(0, t - leaves(i));
        float x = c[0] + side * 5 * (1 - in), z = c[1], y = 0;
        if (t < LEAVES) {
            float wild = during(t, SHOE, LAND, 4);
            y = c[5] * Math.abs(Mth.sin(t * 0.33F + i * 1.7F)) * wild;
            for (int at : new int[] {SHOE, POSE + 1, LAND}) y += hop(t, at + 0.3F * i, at + 5 + 0.3F * i, 0.16F);
            if (i == CATCHER) y += hop(t, LAND - 2, LAND + 8, 0.75F);
            x += 0.05F * Mth.sin(t * 0.5F + i * 2) * wild;
        }
        x += 0.0195F * run * run;
        // Behind the figure, not through it.
        z = Mth.lerp(Flow.smooth(run / 7), z, side < 0 ? -1.05F - 0.1F * i : z - 0.3F);
        return to.set(x, y, z);
    }

    /** From the pose of the set to the feet of a photographer, turned to where they look. */
    private static void stand(PoseStack ps, int i, float t) {
        float[] c = CROWD[i];
        person(i, t, AT);
        float target = t < UP ? -1.7F : walk(t), look = (float) Mth.atan2(-AT.x, target - AT.z) * Mth.RAD_TO_DEG, run = Flow.smooth((t - leaves(i)) / 4), comes = 1 - part(t, c[4] + 5, c[4] + 8);
        ps.translate(AT.x, AT.y, AT.z);
        ps.mulPose(Axis.YP.rotationDegrees(Mth.lerp(Math.max(run, 0), Mth.lerp(comes, look, c[0] < 0 ? 90 : -90), 90)));
        float push = during(t, SHOE, LAND, 4);
        ps.mulPose(Axis.ZP.rotationDegrees(7 * Mth.sin(t * 0.45F + i * 2.1F) * push));
        ps.mulPose(Axis.XP.rotationDegrees(16 * Math.max(run, comes) - 20 * wobble(t, c[4] + 7, 0.9F, 0.5F) * (1 - run) + 15 * push));
        float fat = c[3] * c[2];
        ps.scale(fat, c[2], fat);
    }

    private void crowd(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        for (int i = 0; i < CROWD.length; i++) {
            if (s.few && (i % 3 == 2 || i == 4) || t < CROWD[i][4]) continue;
            float runs = Math.max(during(t, CROWD[i][4], CROWD[i][4] + 8, 2), part(t, leaves(i), leaves(i) + 2)), legs = 55 * Mth.sin(t * 2.1F + i) * runs;
            ps.pushPose();
            stand(ps, i, t);
            snapper(ps, vc, s, i, runs, legs, flash(FLASHES, i, t), i == CATCHER && t > LAND - 1 && t < LEAVES);
            ps.popPose();
        }
    }

    /** A photographer, from the feet. */
    private static void snapper(PoseStack ps, VertexConsumer vc, Set s, int i, float runs, float legs, float flash, boolean catches) {
        int[] c = CLOTHES[i];
        // Both hands at the camera; while running it is held up high.
        float up = catches ? 172 : 112 + 26 * runs;
        hold(-10, -up, -10, -up, legs, -legs, 0, 6 * flash);
        man(ps, vc, ST, s.light, SKIN, c[0], c[0], c[1]);
        b(ps, vc, -4.4F, 30.5F, -4.4F, 4.4F, 33.4F, i == 3 ? 7 : 4.4F, s.light, c[2]);
        ps.translate(0, (catches ? 14 : 26.5F + 5 * runs + 0.8F * flash) * P, (catches ? 3 : 8) * P);
        b(ps, vc, Tex.CONCRETE, -3.5F, -2, -1.5F, 3.5F, 3, 1.5F, s.light, 0x1C1E22);
        b(ps, vc, -1.5F, -1, 1.5F, 1.5F, 2, 4.5F, s.light, 0x3B4047);
        b(ps, vc, -2, 3, -1, 2, 5, 1, flash > 0 ? Parts.BRIGHT : s.light, flash > 0 ? 0xFFFFFF : CHROME);
        if (flash > 0.1F) {
            // A star of white pixels for two ticks, that grows and shrinks by whole ones.
            ps.translate(0, 4 * P, 1.5F * P);
            float far = 2 + Math.round(5 * flash), near = far > 4 ? 2 : 1;
            Parts.airy = true;
            b(ps, vc, -far, -0.5F, -0.5F, far, 0.5F, 0.5F, Parts.BRIGHT, 0xFFFFFF);
            b(ps, vc, -0.5F, -far, -0.5F, 0.5F, far, 0.5F, Parts.BRIGHT, 0xFFFFFF);
            b(ps, vc, -near - 0.5F, -1.5F, -1, near + 0.5F, 1.5F, 1, Parts.BRIGHT, 0xFFFFFF);
            b(ps, vc, -1.5F, -near - 0.5F, -1.2F, 1.5F, near + 0.5F, 1.2F, Parts.BRIGHT, 0xFFFFFF);
            Parts.airy = false;
        }
    }

    /** Small golden papers over the pose. */
    private void confetti(PoseStack ps, VertexConsumer vc, Set s) {
        if (s.t < POSE || s.t > LAND + 14) return;
        int n = s.few ? 16 : 48;
        for (int i = 0; i < n; i++) {
            float[] r = BITS[i];
            float age = s.t - POSE - 5 * r[0] - (i % 2 == 0 ? 0 : 4), side = i % 4 < 2 ? -1 : 1;
            if (age <= 0) continue;
            float up = Flow.out(age / 7), x = side * (0.95F - (0.2F + 1.1F * r[1]) * up), y = 0.9F + (1.1F + 0.9F * r[2]) * up - 0.055F * Math.max(0, age - 5) * (0.7F + 0.5F * r[3]), z = -0.7F + 1.6F * r[4] + 0.12F * Mth.sin(age * 0.4F + i);
            y = Math.min(y, s.room.up() - 0.1F);
            float gone = part(s.t, LAND + 4 + 5 * r[5], LAND + 8 + 5 * r[5]);
            if (gone >= 1) continue;
            ps.pushPose();
            ps.translate(x, Math.max(0.05F, y), z);
            ps.mulPose(Axis.YP.rotation(r[5] * 6 + age * 0.15F));
            if (y > 0.05F) ps.mulPose(Axis.XP.rotation(age * (0.4F + 0.3F * r[3])));
            float h = P * 0.6F * (1 - gone);
            Parts.flat(ps.last(), vc, Parts.WHITE, h, h, Parts.lit(s.light, 11), 0xFF000000 | (i % 5 == 0 ? 0xFFFFFF : i % 5 == 1 ? 0xE0303A : i % 3 == 0 ? 0xFFE27A : 0xFFC62E));
            ps.popPose();
        }
    }

    // ================================================================================================
    //  Both
    // ================================================================================================

    @Override void figure(float t, Room room, Doll d) { if (big) famous(t, room, d); else passenger(t, room, d); }

    @Override void cut(PoseStack ps, Set s) { if (!big && s.t < FEET) walls(ps, s.room); }

    @Override void camera(float t, Room room, Cam c) {
        if (!big) {
            // Goes a little with it, up with the flight, and down with the feet.
            c.x = 0.72F * Mth.clamp(rideX(t, room), Math.max(-4.6F, -room.right() * 0.5F), halt(room)) * (1 - ease(t, FLY - 1, FEET + 1)) - 0.45F * during(t, FEET + 2, SNATCH, 6);
            c.y = 0.55F * during(t, BRAKE + 2, FEET, 5) + 0.2F * during(t, FEET + 2, OFF + 4, 5);
            c.near = 1 + 0.24F * (1 - ease(t, BRAKE, FEET));
            c.shake = 0.05F * (float) Math.exp(-Math.max(0, t - 27) * 0.5F) * (t >= 27 ? 1 : 0) + 0.07F * (t >= FEET ? (float) Math.exp(-(t - FEET) * 0.45F) : 0) * (1 - part(t, SNATCH, before));
            return;
        }
        float k = toy(room), shoe = during(t, DOOR + 1, SLIDE + 6, 7), wide = during(t, 0, DOOR, 9);
        float star = during(t, SLIDE - 1, LAND + 6, 7);
        c.x = (0.55F * wide) * k;
        c.y = -0.1F * wide - 0.72F * shoe - 0.12F * star;
        c.z = (-1.2F * wide - 1.5F * shoe) * k + walk(t) * k * star + nearer(room) * shoe;
        c.near = 1 + 0.12F * wide - 0.46F * shoe - 0.23F * star;
        c.shake = 0.04F * wobbleOff(t, SHOE) + 0.03F * wobbleOff(t, POSE + 1);
    }

    private static float wobbleOff(float t, float at) { return t < at ? 0 : (float) Math.exp(-(t - at) * 0.5F) * (1 - part(t, at + 8, at + 12)); }

    /** Rubber on the ground, darker towards its end. a: how much of it is left. */
    private static void skid(PoseStack ps, VertexConsumer vc, Set s, float from, float to, float halt, float a) {
        ps.pushPose();
        ps.translate(0, Ground.OVER, 0);
        int faint = (int) (110 * a) << 24 | 0x1A1C20, strong = (int) (190 * a) << 24 | 0x1A1C20;
        Ground.pixels(ps, vc, Tex.PLAIN, from, LANE - 0.22F, to, LANE + 0.22F, s.light, (px, pz) -> Math.abs(pz - LANE - 0.09F * Mth.sin((px - halt) * 3.2F)) > 1.1F * P ? 0 : px < from + 0.5F * (to - from) ? faint : strong);
        ps.popPose();
    }

    @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        if (!big) {
            float x = rideX(t, s.room), k = small(s.room), halt = halt(s.room);
            if (x > -s.room.right() && x < s.room.left()) {
                float z = rideZ(t, s.room), a = heading(t, s.room) * Mth.DEG_TO_RAD;
                for (int i = -1; i <= (s.few ? -1 : 1); i += 2) Ground.shadow(ps, vc, x + 0.45F * i * k * Mth.sin(a), z + 0.45F * i * k * Mth.cos(a), 0.55F * k, 0.36F * k, 0, s.light);
            }
            if (t < before && s.doll.x > -s.room.right()) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.4F, 0.4F, Math.max(0, s.doll.y), s.light);
            // Where the front wheel stood still.
            float from = Math.max(rideX(BRAKE + 1, s.room), -s.room.right()), to = Math.min(halt, x) + 11 * P * k, a = 1 - ease(t, before, before + after - 2);
            if (t > BRAKE + 1 && a > 0) {
                skid(ps, vc, s, from, to, halt, a);
            }
            return;
        }
        float k = toy(s.room), x = carX(t);
        ps.pushPose();
        set(ps, s.room);
        for (int i = 0; i < 4; i += s.few ? 2 : 1) { float at = x - 0.9F + 1.6F * i; if (at * k > -s.room.right() + 0.9F * k && at * k < s.room.left() - 0.9F * k) Ground.shadow(ps, vc, at, -2.75F, 1.1F, 0.9F, 0, s.light); }
        if (!s.few) for (int i = 0; i < CROWD.length; i++) if (t > CROWD[i][4] + 3) { person(i, t, AT); if (Math.abs(AT.x) < 5 && AT.x * k > -s.room.right() && AT.x * k < s.room.left()) Ground.shadow(ps, vc, AT.x, AT.z, 0.3F, 0.3F, AT.y, s.light); }
        ps.popPose();
    }

    @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
        float in = opens(s.t, true, s.room), out = opens(s.t, false, s.room);
        if (!big) {
            float k = small(s.room);
            scooter(ps, vc, s);
            lent(ps, vc, s);
            stars(ps, vc, s);
            curtain(ps, vc, s, -s.room.right(), LANE - bow(s.room) * 0.88F - 0.5F, LANE - bow(s.room) * 0.88F + 0.5F, 2.1F * k, in);
            curtain(ps, vc, s, s.room.left(), LANE - 0.5F, LANE + 0.5F, 2.1F * k, out);
            return;
        }
        float k = toy(s.room);
        ps.pushPose();
        walls(ps, s.room);
        set(ps, s.room);
        limousine(ps, vc, s, car(s.t));
        carpet(ps, vc, s);
        crowd(ps, vc, s);
        chauffeur(ps, vc, s);
        Cut.off();
        posts(ps, vc, s);
        ps.popPose();
        shades(ps, vc, s);
        confetti(ps, vc, s);
        float z = nearer(s.room);
        curtain(ps, vc, s, -s.room.right(), z - 3.6F * k, z - 1.9F * k, 1.6F * k, in);
        curtain(ps, vc, s, s.room.left(), z - 3.6F * k, z - 0.8F * k, 1.6F * k, out);
    }

    /** A small cloud of the game. life: 0 to 1. */
    private static void puff(PoseStack ps, VertexConsumer vc, float x, float y, float z, float half, float life, int light, int argb) {
        ps.pushPose();
        ps.translate(x, y, z);
        Parts.sprite(ps, vc, Tex.PUFF, life, half, light, argb);
        ps.popPose();
    }

    @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
        if (big) return;
        float t = s.t, k = small(s.room), halt = halt(s.room);
        int n = s.few ? 9 : 26;
        // From the front wheel while it brakes.
        for (int i = 0; i < n; i++) {
            float[] r = BITS[i];
            float when = BRAKE + 1 + 9 * i / (float) n, age = t - when, life = 9 + 6 * r[1];
            if (age <= 0 || age >= life) continue;
            float f = age / life, x = rideX(when, s.room) + 11 * P * k;
            if (x < -s.room.right() + 0.1F) continue;
            puff(ps, vc, x + 0.5F * f * r[0], 0.08F + 0.5F * f * r[2], LANE + (r[3] - 0.35F) * 0.9F * f, (0.13F + 0.13F * Flow.out(f * 2)) * (0.7F + 0.6F * r[4]), f, s.light, 0xF0000000 | (i % 2 == 0 ? 0xE4E4E0 : 0xCFCFCB));
        }
        // From the exhaust, all the way: puff, puff, puff.
        for (int i = 0; i < 12; i++) {
            float[] r = BITS[i + 20];
            float when = i < 6 ? 1 + 2 * i : OFF - 1 + 1.6F * (i - 6), age = t - when;
            if (age <= 0 || age >= 10) continue;
            float f = age / 10, x = rideX(when, s.room) - 17 * P * k;
            if (x < -s.room.right() + 0.1F || x > s.room.left() - 0.1F) continue;
            puff(ps, vc, x - 0.3F * f, 0.3F * k + 0.5F * f, rideZ(when, s.room) + 0.2F * k + 0.1F * (r[0] - 0.5F), (0.12F + 0.1F * f) * (i >= 6 ? 1.4F : 1), f, s.light, 0xF0B9BFC4);
        }
        // Dust where the back wheel and the two feet come down.
        for (int j = 0; j < 2; j++) {
            float at = j == 0 ? 27 : FEET, age = t - at, cx = j == 0 ? halt - 11 * P * k : 0, cz = j == 0 ? LANE : 0;
            if (age <= 0 || age >= 9) continue;
            for (int i = 0; i < (s.few ? 5 : 10); i++) {
                float a = i / (s.few ? 5F : 10F) * Mth.TWO_PI, f = age / 9, reach = 0.2F + (0.45F + 0.35F * BITS[i][2]) * Flow.out(f);
                puff(ps, vc, cx + Mth.sin(a) * reach, 0.06F + 0.1F * f, cz + Mth.cos(a) * reach, 0.22F, f, s.light, 0xF0D9C7A0);
            }
        }
    }

    /** The glow of both curtains. y, z0, z1: where they are. */
    private static void ends(PoseStack ps, VertexConsumer vc, Set s, float half, float y, float z0, float z1, float in, float out) {
        for (int side = 0; side < 2; side++) {
            ps.pushPose();
            ps.translate(side == 0 ? -s.room.right() : s.room.left(), y, side == 0 ? z0 : z1);
            Glow.add(ps, vc, half, 0xFFC84A, 0.7F * (side == 0 ? in : out));
            ps.popPose();
        }
    }

    @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
        float t = s.t, k = big ? toy(s.room) : small(s.room), lane = big ? nearer(s.room) - 2.7F * k : LANE, come = big ? lane : lane - bow(s.room) * 0.88F;
        ends(ps, vc, s, unit * 1.5F * k, 0.7F * k, come, lane, opens(t, true, s.room) * strength, opens(t, false, s.room) * strength);
        if (!big) {
            float x = rideX(t, s.room);
            if (x > -s.room.right() - 0.4F && x < s.room.left()) {
                ps.pushPose();
                ride(ps, t, s.room);
                ps.translate(0, 16 * P, 11 * P);
                Glow.add(ps, vc, unit * 0.5F * k, 0xFFF0B0, 0.7F * strength);
                ps.popPose();
            }
            float ding = t < FIFTH ? 0 : (float) Math.exp(-(t - FIFTH) * 0.4F);
            ps.pushPose();
            ps.translate(halt(s.room) - 3 * P + 0.75F * k, 39 * P * k, LANE + 0.1F);
            Glow.add(ps, vc, unit * (0.5F + 0.6F * (1 - ding)), 0xFFD24A, 0.9F * ding * strength);
            ps.popPose();
            return;
        }
        ps.pushPose();
        set(ps, s.room);
        lamps(ps, vc, s, unit * k, strength, k, car(t));
        for (int i = 0; i < CROWD.length; i++) {
            float f = flash(FLASHES, i, t);
            if (f <= 0) continue;
            ps.pushPose();
            stand(ps, i, t);
            flare(ps, vc, unit * k, f, strength);
            ps.popPose();
        }
        ps.translate(0, 0.02F, -0.9F);
        Glow.pool(ps, vc, 2, 0xF0F4FF, 0.55F * flashes(FLASHES, t) * strength);
        ps.popPose();
    }

    /** The light of one flash, in the pose of who makes it. */
    private static void flare(PoseStack ps, VertexConsumer vc, float unit, float f, float strength) {
        ps.translate(0, 31 * P, 11 * P);
        Glow.add(ps, vc, unit * (0.5F + 0.5F * f), 0xFFFFFF, f * strength);
        Glow.add(ps, vc, unit * 1.5F, unit * 0.09F, 0xDCE8FF, 0.9F * f * strength);
    }

    /** Headlights, the light under the car, and the lamp behind the open door. k: how large the set is. */
    private static void lamps(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength, float k, Car c) {
        float front = c.x + 82 * P;
        if (front * k > -s.room.right() && front * k < s.room.left()) for (int z = -21; z <= -3; z += 18) {
            ps.pushPose();
            ps.translate(front, 10 * P, (SIDE + z) * P);
            Glow.add(ps, vc, unit * 0.6F, 0xFFF0C8, 0.8F * strength);
            ps.popPose();
        }
        for (int i = 0; i < (s.few ? 2 : 4); i++) {
            float at = c.x - 0.4F + 1.35F * i;
            if (at * k < -s.room.right() + 0.9F * k || at * k > s.room.left() - 0.9F * k) continue;
            ps.pushPose();
            ps.translate(at, 0, SIDE * P - 0.05F);
            Glow.pool(ps, vc, 1, 0x1FD070, 0.42F * strength);
            ps.popPose();
        }
        float lamp = Flow.clamp(c.door / 90);
        ps.pushPose();
        ps.translate(c.x, 0.95F, -2.1F);
        Glow.add(ps, vc, unit * 1.1F, 0xFFD48A, 0.4F * lamp * strength);
        ps.popPose();
    }

    @Override void sound(int t, Room room, Noise.At at) {
        if (big) loud(t, at); else quick(t, at);
    }

    private static void quick(int t, Noise.At at) {
        if (t == 1) at.play(own("vehicle_engine"), 0.5F, 1.6F);
        if (t == 4 || t == 7) at.play(own("van_horn"), 0.5F, 1.8F);
        if (t == BRAKE) at.play(own("vehicle_brake"), 0.8F, 1.7F);
        if (t == BRAKE + 4) at.play(SoundEvents.BAMBOO_WOOD_HIT, 0.9F, 1.4F);
        if (t == FLY) at.play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 0.8F);
        if (t == 27) at.play(SoundEvents.CHAIN_PLACE, 0.8F, 0.8F);
        if (t == FEET) { at.play(SoundEvents.PLAYER_BIG_FALL, 0.7F, 1.2F); at.play(SoundEvents.SLIME_BLOCK_FALL, 0.6F, 1.2F); }
        for (int i = 0; i < 4; i++) if (t == Math.round(STAR + 2.5F * i)) at.play(SoundEvents.NOTE_BLOCK_BELL, 0.6F, 1 + 0.14F * i);
        if (t == FIFTH) { at.play(SoundEvents.NOTE_BLOCK_BELL, 0.9F, 1.78F); at.play(SoundEvents.PLAYER_LEVELUP, 0.3F, 1.7F); }
        if (t == OFF) at.play(own("vehicle_engine"), 0.8F, 1.8F);
        if (t == SNATCH) at.play(SoundEvents.CHICKEN_EGG, 1, 0.8F);
        if (t == SNATCH + 5) at.play(own("van_horn"), 0.5F, 1.8F);
    }

    private static void loud(int t, Noise.At at) {
        if (t == 1) at.play(own("vehicle_engine"), 0.5F, 0.75F);
        if (t == 4 || t == 7) at.play(own("van_horn"), 0.5F, 1.8F);
        if (t == PARKED - 3) at.play(own("vehicle_brake"), 0.3F, 0.8F);
        if (t == PARKED + 2) at.play(SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.5F, 0.8F);
        if (t == ROLLS || t == ROLLS + 4 || t == ROLLS + 7) at.play(SoundEvents.WOOL_PLACE, 0.8F, 0.9F + 0.05F * (t - ROLLS));
        if (t == ROLLED) at.play(SoundEvents.WOOL_FALL, 1, 0.8F);
        if (t == PARKED + 1 || t == SLIDE + 2 || t == SLIDE + 4) at.play(SoundEvents.CHAIN_PLACE, 0.5F, t < SHOE ? 1.1F : t == SLIDE + 2 ? 1.3F : 1.5F);
        if (t == DOOR) at.play(SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.9F, 0.7F);
        if (t == SHOE) at.play(SoundEvents.NETHER_WOOD_STEP, 1, 1.4F);
        if (t == SLIDE + 5) at.play(SoundEvents.ARMOR_EQUIP_LEATHER, 0.9F, 0.9F);
        for (int i = 1; i < 5; i++) if (t == UP - 1 + i * (STOP - UP + 1) / 4) at.play(SoundEvents.WOOL_STEP, 0.8F, 1);
        if (t == POSE || t == AGAIN) at.play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.4F, 1.4F);
        if (t == POSE + 1) at.play(SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.7F, 1.2F);
        if (t == THROW) at.play(SoundEvents.PLAYER_ATTACK_NODAMAGE, 0.6F, 1.5F);
        if (t == LAND + 2) at.play(SoundEvents.WOODEN_TRAPDOOR_CLOSE, 0.9F, 0.6F);
        if (t == LEAVES) at.play(own("vehicle_engine"), 0.7F, 1.1F);
        if (t == LAND + 7) at.play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.4F, 1.3F);
        if (t == OVER) at.play(SoundEvents.SLIME_JUMP, 0.6F, 1.3F);
        if (t == OVER + 6) at.play(SoundEvents.WOOL_FALL, 0.9F, 1);
        if (t == PACKED + 7) at.play(SoundEvents.WOOL_FALL, 0.8F, 0.9F);
        // Every flash is a click; close together only each second one.
        int n = 0;
        for (float[] f : FLASHES) if (Math.round(f[0]) == t && n++ == 0 && (f[1] < 0 || t < STOP || t % 2 == 0)) at.play(SoundEvents.SPYGLASS_USE, f[1] < 0 ? 1 : 0.5F, f[1] < 0 ? 1.3F : 1.6F + 0.06F * f[1]);
    }

    // ================================================================================================
    //  The way out
    // ================================================================================================

    /** Where a place in this pose is, seen from the pose it began with. x, y, z: in pixels. */
    private static Vector3f spot(PoseStack ps, float x, float y, float z) { return ps.last().pose().transformPosition(new Vector3f(x * P, y * P, z * P)); }

    /**
     * An arm out, and the scooter is there, and brakes much too late again. This time it is the spare helmet that does not stop: off its box, up, and onto the head that waits for it.
     * A jump onto the box, and off on the back wheel, with the passenger behind it like a flag.
     */
    private final class Pillion extends Exit {
        /** The brake, the helmet flies, it stands, the back wheel comes down, the helmet too; the jump, the seat, and off. The fifth star is late as always. */
        private static final int BRAKE = 9, KICK = 12, STILL = 15, SLAM = 17, BONK = 20, JUMP = 22, SIT = 27, OFF = 31, FIFTH = 46, STRAIGHT = 10;

        Pillion() { super(SceneGerak.this, 43, 26); }

        @Override float far() { return SceneGerak.this.far(); }

        @Override float wide() { return SceneGerak.this.wide(); }

        // ---- the ride ---------------------------------------------------------------------------------

        /** It stops with the box right behind the figure. */
        private static float stop(Room room) { return Math.min(0.8F, room.left() - 0.95F) * small(room); }

        private static float from(Room room) { return -Math.min(room.right(), Room.WIDE) - (room.right() < Room.WIDE - 0.1F ? 2 : 0.6F); }

        private static float x(float t, Room room) {
            float stop = stop(room), way = Math.min(2.6F, (stop - from(room)) * 0.4F), k = 1 - part(t, BRAKE, STILL), go = Math.max(0, t - OFF);
            return t < BRAKE ? Mth.lerp(t / BRAKE, from(room), stop - way) : stop - way * k * k + 0.085F * go * go;
        }

        /** Where there is room it leaves in a bow, past whoever looks. */
        private static float bend(Room room) { return room.front() > 5 && room.left() > 5 ? 0.022F : 0; }

        private static float z(float t, Room room) {
            float k = 1 - part(t, 0, STRAIGHT), on = t < OFF ? 0 : x(t, room) - stop(room);
            return LANE - bow(room) * k * k + bend(room) * on * on;
        }

        private static float heads(float t, Room room) {
            if (t >= OFF) return 90 - (float) Mth.atan2(2 * bend(room) * (x(t, room) - stop(room)), 1) * Mth.RAD_TO_DEG;
            return 90 - (float) Mth.atan2(2 * bow(room) * (1 - part(t, 0, STRAIGHT)) / STRAIGHT, x(1, room) - x(0, room)) * Mth.RAD_TO_DEG;
        }

        /** As for the entrance: above 0 the back wheel is up, below 0 the front wheel. */
        private static float tips(float t) {
            float down = part(t, STILL, SLAM);
            float brake = t < STILL ? 33 * Flow.out(part(t, BRAKE + 1, STILL - 1)) : 33 * (1 - down * down) + hop(t, SLAM, SLAM + 3.5F, 7) + hop(t, SLAM + 3.5F, SLAM + 6, 2);
            return brake - 7 * blow(t, SIT, 1.1F, 0.4F) * (1 - part(t, OFF - 3, OFF - 1)) + 6 * during(t, OFF - 3.5F, OFF + 0.5F, 2) - 36 * Flow.pop(part(t, OFF, OFF + 5)) * (1 - 0.4F * ease(t, OFF + 6, OFF + 12));
        }

        /** The springs: somebody sits down. */
        private static float sag(float t) { return 0.15F * blow(t, SIT, 1.2F, 0.35F) * (1 - part(t, OFF + 2, OFF + 5)) + 0.07F * during(t, OFF - 3, OFF + 1, 2) + 0.05F * blow(t, SLAM, 1.4F, 0.6F); }

        private static void place(PoseStack ps, float t, Room room) {
            float k = small(room), nose = tips(t), sag = sag(t), at = (nose > 0 ? 11 : -11) * P, swerve = 1 - part(t, BRAKE, STILL), rev = during(t, OFF - 3, OFF + 1, 1);
            ps.translate(x(t, room) + 0.012F * Mth.sin(t * 5.3F) * rev, 0, z(t, room));
            ps.scale(k * (1 + 0.5F * sag), k * (1 - sag), k * (1 + 0.5F * sag));
            ps.mulPose(Axis.YP.rotationDegrees(heads(t, room) + 4 * Mth.sin(t * 0.9F) * swerve + 13 * during(t, BRAKE, SLAM + 3, 4)));
            ps.mulPose(Axis.ZP.rotationDegrees(6 * Mth.sin(t * 0.9F + 1) * swerve + 3 * Mth.sin(t * 1.3F) * ease(t, OFF + 3, OFF + 8)));
            ps.translate(0, 0, at);
            ps.mulPose(Axis.XP.rotationDegrees(nose));
            ps.translate(0, 0, -at);
        }

        private static PoseStack placed(float t, Room room) { PoseStack ps = new PoseStack(); place(ps, t, room); return ps; }

        // ---- who leaves -------------------------------------------------------------------------------

        @Override void figure(float t, Room room, Doll d) {
            if (t < JUMP) { waits(t, d); return; }
            float k = part(t, JUMP, SIT), slip = ease(t, OFF, OFF + 2.5F), hang = ease(t, OFF + 1.8F, OFF + 5.8F), hit = blow(t, SIT, 1.25F, 0.42F) * (1 - slip);
            PoseStack on = placed(Math.max(t, SIT), room);
            Vector3f seat = spot(on, 0, 21, -13), hold = spot(on, 0, 23, -5);
            seat.y += 0.12F;
            float look = heads(t, room), dirX = Mth.sin(look * Mth.DEG_TO_RAD), dirZ = Mth.cos(look * Mth.DEG_TO_RAD);
            // Hangs on to the shoulders of the driver, and the rest hangs in the wind.
            float flag = 101 + 6 * Mth.sin(t * 1.5F), a = flag * Mth.DEG_TO_RAD, reach = 1.2F, top = room.up() - 1.46F;
            float x = Mth.lerp(hang, seat.x - 0.32F * slip * dirX, hold.x - reach * Mth.sin(a) * dirX), z = Mth.lerp(hang, seat.z - 0.32F * slip * dirZ, hold.z - reach * Mth.sin(a) * dirZ);
            float y = Mth.lerp(hang, seat.y + 0.1F * slip, Math.min(room.up() - 0.3F, hold.y - reach * Mth.cos(a)));
            // Thrown up out of the seat before the wind has all of it.
            y += Math.min(0.4F, Math.max(0, room.up() - y - 1.3F)) * Mth.sin(hang * Mth.PI);
            // Under a low ceiling the head has to go down.
            float duck = (float) Math.acos(Mth.clamp((room.up() - seat.y - 0.05F) / 1.27F, 0.3F, 1)) * Mth.RAD_TO_DEG;
            float turn = ease(k, 0, 0.8F), arc = 4 * k * (1 - k) * Mth.clamp(top - 0.5F * (0.7F + seat.y), 0, 0.6F), up = Mth.sin(k * Mth.PI), sits = ease(k, 0.45F, 1);
            d.pivot = 0.7F;
            d.x = x * k;
            d.z = z * ease(k, 0, 0.9F);
            d.y = Mth.lerp(k, 0.7F, y) + arc - 0.7F;
            d.yaw = look * turn;
            d.pitch = Mth.lerp(hang, (tips(t) * 0.8F + duck) * sits - 14 * slip + 22 * up, flag);
            // Over the box and over the shoulders of the driver, and down on both sides.
            float kick = 26 * Mth.sin(t * 1.7F) * hang, flail = slip * (1 - hang);
            d.st.rightLeg = -(80 * sits + 84 * up * (1 - 0.7F * sits)) * (1 - hang) + kick;
            d.st.leftLeg = -(80 * sits + 84 * up * (1 - 0.7F * sits)) * (1 - hang) - kick;
            d.st.rightApart = d.st.leftApart = Mth.lerp(hang, 38 * ease(k, 0.2F, 0.7F) + 26 * up, 10);
            d.st.lift = 14 * sits + 120 * up * (1 - sits) + 62 * flail + 30 * Math.max(0, hit);
            d.st.leftOut = 14 * sits + 120 * up * (1 - sits) + 48 * flail + 30 * Math.max(0, hit);
            d.st.rightSwing = d.st.leftSwing = Mth.lerp(hang, -58 * sits - 100 * slip, -178);
            d.st.headPitch = Mth.lerp(hang, 14 * hit - 24 * slip - duck * sits, -52);
            d.st.headYaw = -30 * hang;
            d.squash(0.3F * hit - 0.14F * up);
            d.gone = t >= before - 0.01F || d.x - 0.95F > room.left();
        }

        /** Sticks out an arm, is nearly blown over, and gets a helmet. */
        private void waits(float t, Doll d) {
            float hail = Flow.pop(part(t, 2, 6)) * (1 - ease(t, BRAKE, BRAKE + 3)), blown = during(t, BRAKE - 0.5F, STILL + 1, 3), hit = blow(t, BONK, 1.3F, 0.45F), low = ease(t, JUMP - 2, JUMP - 0.3F), up = during(t, KICK, BONK + 0.5F, 2.5F);
            d.st.lift = (100 + 9 * Mth.sin(t * 1.7F)) * hail + 34 * blown + 30 * Math.max(0, hit);
            d.st.leftOut = 12 * hail + 88 * blown + 30 * Math.max(0, hit);
            d.st.rightSwing = -52 * blown + 52 * low;
            d.st.leftSwing = 52 * low;
            d.st.headYaw = -52 * ease(t, 1, 4) * (1 - ease(t, BRAKE, KICK)) + 40 * blown * (1 - up);
            d.st.headPitch = -46 * up + 20 * hit;
            d.st.headTilt = 6 * hail;
            // Leans out to look; then the wind of it goes by.
            d.roll = 6 * hail - 13 * blown + 4 * during(t, STILL, BONK, 3);
            d.squash(-0.05F * hail + 0.27F * hit * (1 - low) + 0.22F * low);
        }

        @Override void cut(PoseStack ps, Set s) { if (s.t > SIT) walls(ps, s.room); }

        // ---- scooter, driver, helmet --------------------------------------------------------------------

        private void driver(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, bonk = blow(t, SLAM, 1.4F, 0.4F) + blow(t, SIT, 1.4F, 0.4F), sees = during(t, KICK - 1, OFF - 3, 3), follows = during(t, KICK, BONK + 1, 3), thumb = during(t, BONK - 1, SIT, 3), low = during(t, OFF - 4, OFF + 1, 2), off = ease(t, OFF, OFF + 3), joy = ease(t, OFF + 4, OFF + 7);
            ps.translate(0, 13 * P - 12 * P * 0.9375F + hop(t, SIT, SIT + 4, 0.12F), -4 * P);
            float lean = 8 - 14 * during(t, BRAKE, STILL + 2, 3) + 14 * low + 10 * off;
            ps.translate(0, 12 * P, 0);
            ps.mulPose(Axis.XP.rotationDegrees(lean));
            ps.translate(0, -12 * P, 0);
            // Over the shoulder with the thumb: up there. Later the same arm is up for joy.
            hold(62 * thumb + 160 * joy + 14 * Mth.sin(t * 1.1F) * joy, Mth.lerp(thumb, -62, 40 + 14 * Mth.sin(t * 1.9F)) * (1 - joy) - 8 * low, 0, -62 - 8 * low, -45 - lean, -45 - lean, -74 * sees, -34 * follows + 14 * bonk);
            rider(ps, vc, s.light, bonk);
        }

        /** The helmet rides on the box, flies, and is worn. */
        private void spare(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            if (t >= BONK) { worn(ps, vc, s, ease(t, BONK, BONK + 1) * (1 - Flow.pop(part(t, SIT, SIT + 3)))); return; }
            ps.pushPose();
            walls(ps, s.room);
            if (t < KICK) {
                place(ps, t, s.room);
                ps.translate(0, 20 * P + 0.05F * Math.abs(Mth.sin(t * 1.9F)), -13 * P);
            } else {
                float f = part(t, KICK, BONK), k = Mth.lerp(f, small(s.room), 0.89F);
                Vector3f a = spot(placed(KICK, s.room), 0, 20, -13);
                PoseStack at = new PoseStack();
                s.doll.limb(at, Skin.Limb.HEAD);
                Vector3f b = spot(at, 0, 0, 0);
                ps.translate(Mth.lerp(f, a.x, b.x), Mth.lerp(f, a.y, b.y) + 4 * f * (1 - f) * Mth.clamp(s.room.up() - 0.75F - 0.5F * (a.y + b.y), 0, 1.35F), Mth.lerp(f, a.z, b.z));
                ps.mulPose(Axis.YP.rotationDegrees(103 * (1 - f)));
                ps.translate(0, 5 * P * k, 0);
                ps.mulPose(Axis.XP.rotationDegrees(33 + 327 * f + 360 * f));
                ps.translate(0, -5 * P * k, 0);
                ps.scale(k, k, k);
            }
            helmet(ps, vc, s.light, false);
            Cut.off();
            ps.popPose();
        }

        /** Out of the cloud that is left: five stars, and the last one has to fall down first. */
        private void stars(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, k = small(s.room), x = Math.min(stop(s.room), 0.5F), y = Math.min(1.6F, s.room.up() - 0.6F) + 0.03F * Mth.sin(t * 0.5F);
            if (t < before - 4) return;
            ps.pushPose();
            ps.translate(x, y, LANE);
            float turned = facing(s, x, LANE);
            ps.mulPose(Axis.YP.rotation(turned));
            ps.scale(k, k, k);
            Parts.airy = true;
            for (int i = 0; i < 5; i++) {
                float at = star(i), falls = i < 4 ? 0 : 1 - part(t, FIFTH - 3, FIFTH), fly = Flow.in(part(t, FIFTH + 6 + 1.1F * (4 - i), FIFTH + 14 + 1.1F * (4 - i))), size = (i < 4 ? Flow.pop(part(t, at, at + 3)) : part(t, FIFTH - 3, FIFTH - 2)) * (1 - 0.5F * fly);
                float goes = 8 * fly;
                if (fly >= 1 || size < 0.02F || x + goes > s.room.left() - 0.2F) continue;
                ps.pushPose();
                ps.translate(goes * Mth.cos(turned) / k, 0.35F * Mth.sin(fly * Mth.PI) - 0.45F * fly, goes * Mth.sin(turned) / k);
                // The last one knocks the others about.
                ps.translate((i - 2) * 6 * P * (1 - fly), (i == 2 ? 2 : i % 2 == 1 ? 1 : 0) * P - (i < 4 ? 0.7F * (1 - Flow.out(part(t, at, at + 4))) : 0) + (1 - (1 - falls) * (1 - falls)) * Math.min(1.1F, (s.room.up() - y - 0.2F) / k) + 0.16F * during(t, FIFTH + (4 - i) * 0.5F, FIFTH + 4 + (4 - i) * 0.5F, 1.5F) * (i < 4 ? 1 : 0), 0);
                if (fly > 0) ps.mulPose(Axis.YP.rotation(fly * 9));
                if (i == 4) { ps.mulPose(Axis.ZP.rotationDegrees(150 * falls)); size *= 1 + 0.7F * blow(t, FIFTH, 1.3F, 0.5F); }
                ps.scale(size, size, size);
                SceneGerak.star(ps, vc, Parts.BRIGHT, t < at + 1.5F ? 0xFFF6C0 : 0xFFC62E);
                ps.popPose();
            }
            Parts.airy = false;
            ps.popPose();
        }

        private static float star(int i) { return i < 4 ? 39 + 1.3F * i : FIFTH; }

        private float comes(float t, Room room) { return during(t, 0, room.right() < 5 ? STILL : 9, 3); }

        private float goes(float t) { return during(t, OFF + 1, before + 5, 4); }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, k = small(s.room), in = LANE - bow(s.room) * 0.88F, on = s.room.left() - stop(s.room), out = LANE + bend(s.room) * on * on;
            ps.pushPose();
            walls(ps, s.room);
            place(ps, t, s.room);
            bike(ps, vc, s, (x(t, s.room) - stop(s.room)) / (3.5F * P * k) + 3 * Math.max(0, t - OFF + 3) * (1 - part(t, OFF + 3, OFF + 6)), t > BRAKE + 1 && t < OFF, t > BRAKE && t < SLAM + 4);
            driver(ps, vc, s);
            ps.popPose();
            Cut.off();
            spare(ps, vc, s);
            stars(ps, vc, s);
            curtain(ps, vc, s, -s.room.right(), in - 0.5F, in + 0.5F, 2.1F * k, comes(t, s.room));
            curtain(ps, vc, s, s.room.left(), out - 0.6F, out + 0.6F, 2.1F * k, goes(t));
        }

        // ---- what lies on the ground, smoke and light -----------------------------------------------------

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, x = x(t, s.room), k = small(s.room), stop = stop(s.room), left = 1 - ease(t, before + 6, before + after - 2);
            if (x > -s.room.right() && x < s.room.left()) {
                float z = z(t, s.room), a = heads(t, s.room) * Mth.DEG_TO_RAD;
                for (int i = -1; i <= (s.few ? -1 : 1); i += 2) Ground.shadow(ps, vc, x + 0.45F * i * k * Mth.sin(a), z + 0.45F * i * k * Mth.cos(a), 0.55F * k, 0.36F * k, 0, s.light);
            }
            if (!s.doll.gone && s.doll.x < s.room.left()) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.4F, 0.4F, Math.max(0, s.doll.y), s.light);
            if (left <= 0) return;
            // Where the front wheel stood still, and where the back wheel did not.
            float from = Math.max(x(BRAKE + 1, s.room), -s.room.right()), to = Math.min(stop, x) + 11 * P * k;
            if (t > BRAKE + 1) skid(ps, vc, s, from, to, stop, left);
        }

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, k = small(s.room), stop = stop(s.room), back = stop - 11 * P * k;
            int n = s.few ? 8 : 22;
            for (int i = 0; i < n; i++) {
                float[] r = BITS[i];
                float when = BRAKE + 1 + 6 * i / (float) n, f = (t - when) / (8 + 5 * r[1]), x = x(when, s.room) + 11 * P * k;
                if (f <= 0 || f >= 1 || x < -s.room.right() + 0.1F) continue;
                puff(ps, vc, x + 0.5F * f * r[0], 0.08F + 0.5F * f * r[2], LANE + (r[3] - 0.35F) * 0.9F * f, (0.13F + 0.13F * Flow.out(f * 2)) * (0.7F + 0.6F * r[4]), f, s.light, 0xF0000000 | (i % 2 == 0 ? 0xE4E4E0 : 0xCFCFCB));
            }
            // Puff, puff, puff on its way in.
            for (int i = 0; i < 5; i++) {
                float when = 1 + 1.7F * i, f = (t - when) / 9, x = x(when, s.room) - 17 * P * k;
                if (f > 0 && f < 1 && x > -s.room.right() + 0.1F) puff(ps, vc, x - 0.3F * f, 0.3F * k + 0.5F * f, z(when, s.room) + 0.2F * k, 0.12F + 0.1F * f, f, s.light, 0xF0B9BFC4);
            }
            // The back wheel spins before it grips, and all of that stays here.
            int m = s.few ? 12 : 36;
            for (int i = 0; i < m; i++) {
                float[] r = BITS[i];
                float when = OFF - 2.5F + 6 * i / (float) m, f = (t - when) / (13 + 9 * r[1]), grown = Flow.out(f * 2.2F), x = back + 0.4F * part(when, OFF, OFF + 4) - (0.2F + 1.1F * r[0]) * grown + 0.25F;
                if (f <= 0 || f >= 1) continue;
                puff(ps, vc, Math.max(x, -s.room.right() + 0.15F), 0.12F + (0.15F + 0.85F * r[2]) * grown, LANE + (r[3] - 0.5F) * 1.1F * grown, (0.16F + 0.2F * grown) * (0.7F + 0.6F * r[4]), f, s.light, 0xF0000000 | (i % 3 == 0 ? 0xB4B8BC : 0xE4E4E0));
            }
            for (int i = 0; i < 6; i++) {
                float when = OFF + 3 + 1.1F * i, f = (t - when) / 9, x = x(when, s.room) - 17 * P * k;
                if (f > 0 && f < 1 && x < s.room.left() - 0.1F) puff(ps, vc, x, 0.35F * k + 0.5F * f, z(when, s.room), 0.18F + 0.14F * f, f, s.light, 0xF0B9BFC4);
            }
            // Dust where the back wheel comes down and where the feet leave.
            for (int j = 0; j < 2; j++) {
                float f = (t - (j == 0 ? SLAM : JUMP)) / 9;
                if (f <= 0 || f >= 1) continue;
                for (int i = 0; i < (s.few ? 5 : 9); i++) {
                    float a = i / (s.few ? 5F : 9F) * Mth.TWO_PI, reach = 0.2F + (0.4F + 0.3F * BITS[i][2]) * Flow.out(f);
                    puff(ps, vc, (j == 0 ? back : 0) + Mth.sin(a) * reach, 0.06F + 0.1F * f, (j == 0 ? LANE : 0) + Mth.cos(a) * reach, 0.2F, f, s.light, 0xF0D9C7A0);
                }
            }
        }

        @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
            float t = s.t, k = small(s.room), x = x(t, s.room), on = s.room.left() - stop(s.room);
            ends(ps, vc, s, unit * 1.5F * k, 0.7F * k, LANE - bow(s.room) * 0.88F, LANE + bend(s.room) * on * on, comes(t, s.room) * strength, goes(t) * strength);
            if (x > -s.room.right() - 0.4F && x < s.room.left()) {
                ps.pushPose();
                place(ps, t, s.room);
                ps.translate(0, 16 * P, 11 * P);
                Glow.add(ps, vc, unit * 0.5F * k, 0xFFF0B0, 0.7F * strength);
                ps.popPose();
            }
            if (t < FIFTH) return;
            float ding = (float) Math.exp(-(t - FIFTH) * 0.4F);
            ps.pushPose();
            ps.translate(Math.min(stop(s.room), 0.5F) + 0.75F * k, Math.min(1.6F, s.room.up() - 0.6F), LANE + 0.1F);
            Glow.add(ps, vc, unit * (0.5F + 0.6F * (1 - ding)), 0xFFD24A, 0.9F * ding * strength);
            ps.popPose();
        }

        @Override void camera(float t, Room room, Cam c) {
            float wide = Math.min(1, room.sides() / 3);
            c.x = (-0.4F * during(t, 2, BRAKE + 4, 5) + 0.4F * ease(t, BRAKE, STILL + 3) + 0.5F * during(t, OFF, before, 5) - 0.15F * ease(t, before - 4, before + 2)) * wide;
            c.y = 0.3F * during(t, KICK - 1, SIT + 2, 5) + 0.1F * ease(t, OFF, OFF + 6);
            // In the end closer, to the stars.
            c.near = 1 + 0.1F * during(t, 2, KICK, 5) - 0.1F * during(t, BONK - 2, OFF, 5) - 0.2F * ease(t, before - 4, before + 4);
            c.shake = 0.05F * wobbleOff(t, SLAM) + 0.06F * wobbleOff(t, SIT) + 0.07F * wobbleOff(t, OFF);
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == 1) at.play(own("vehicle_engine"), 0.6F, 1.7F);
            if (t == 4 || t == 6) at.play(own("van_horn"), 0.5F, 1.8F);
            if (t == BRAKE) at.play(own("vehicle_brake"), 0.8F, 1.7F);
            if (t == KICK) at.play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 1.3F);
            if (t == SLAM) at.play(SoundEvents.CHAIN_PLACE, 0.8F, 0.8F);
            if (t == BONK) at.play(SoundEvents.BAMBOO_WOOD_HIT, 1, 1.3F);
            if (t == JUMP) at.play(SoundEvents.SLIME_JUMP_SMALL, 0.7F, 1.2F);
            if (t == SIT) { at.play(SoundEvents.SLIME_BLOCK_FALL, 0.8F, 1.2F); at.play(SoundEvents.CHAIN_PLACE, 0.6F, 1.2F); }
            if (t == OFF - 3) at.play(own("vehicle_engine"), 0.7F, 1.3F);
            if (t == OFF) { at.play(own("vehicle_engine"), 0.9F, 1.9F); at.play(own("vehicle_brake"), 0.5F, 2); }
            for (int i = 0; i < 4; i++) if (t == Math.round(star(i))) at.play(SoundEvents.NOTE_BLOCK_BELL, 0.6F, 1 + 0.14F * i);
            if (t == FIFTH) { at.play(SoundEvents.NOTE_BLOCK_BELL, 0.9F, 1.78F); at.play(SoundEvents.PLAYER_LEVELUP, 0.3F, 1.7F); }
            if (t == FIFTH + 4) at.play(own("van_horn"), 0.25F, 1.8F);
        }
    }

    /**
     * A star leaves. The car, the carpet, a last wave; a turn in the air while the carpet rolls through under the feet, the walk to the door, and the seat. The door has shut on the
     * carpet, so all of it goes along, with the chauffeur who stands on it.
     */
    private final class Star extends Exit {
        /** The car stands, the carpet rolls and lies there, the jump over it, the walk, the seat, the door shut, the arm, and off. */
        private static final int PARK = 14, ROLL = 13, ROLLED = 19, HOP = 15, TURNED = 21, DOOR = 20, SEAT = 34, PLOP = 39, SLAM = 45, LEAVE = 48, YANK = 50, THROWN = 7, WORN = 12;
        /** In pixels: a little further than the spot. */
        private static final float LENGTH = 40;

        Star() { super(SceneGerak.this, 55, 26); }

        @Override float far() { return SceneGerak.this.far(); }

        @Override float wide() { return SceneGerak.this.wide(); }

        /** When, and who; below 0 everybody. */
        private static final float[][] SNAPS;
        static {
            java.util.List<float[]> all = new java.util.ArrayList<>(java.util.List.of(new float[] {6, 0}, new float[] {9, 2}, new float[] {11, 0}, new float[] {13.5F, 3}, new float[] {17, 2}, new float[] {TURNED, -1}));
            int n = 0;
            for (float t = TURNED + 3; t < SEAT + 2; t += 1.5F) all.add(new float[] {t, (n++ * 3 + n / 4) % 4});
            all.add(new float[] {PLOP + 1, -1});
            all.add(new float[] {SLAM + 1, 1});
            all.add(new float[] {LEAVE + 1, -1});
            all.add(new float[] {LEAVE + 3, 2});
            all.add(new float[] {LEAVE + 4.5F, -1});
            all.add(new float[] {LEAVE + 8, -1});
            SNAPS = all.toArray(float[][]::new);
        }

        // ---- the car ----------------------------------------------------------------------------------

        private static float drives(float t) {
            float k = 1 - part(t, 0, PARK), go = Math.max(0, t - LEAVE);
            return -15.5F * k * k * (0.55F + 0.45F * k) + 0.045F * go * go;
        }

        private static Car driven(float t) {
            Car c = new Car();
            c.x = drives(t);
            c.dip = 1.7F * blow(t, PARK - 1, 0.7F, 0.2F) * (1 - part(t, LEAVE - 4, LEAVE)) - 1.7F * during(t, LEAVE, LEAVE + 14, 4);
            c.side = 3 * blow(t, PLOP, 0.9F, 0.22F) - 2 * blow(t, SLAM, 1.1F, 0.28F);
            c.hum = 0.012F * Mth.sin(t * 0.9F) * (1 - during(t, PARK - 6, LEAVE, 5));
            c.door = 96 * Flow.pop(part(t, DOOR, DOOR + 4)) * (1 - Flow.in(part(t, SLAM - 2.5F, SLAM)));
            c.front = 78 * Flow.pop(part(t, PARK - 1, PARK + 1.5F)) * (1 - Flow.in(part(t, PARK + 4, PARK + 6)));
            c.wind = 1 - 0.8F * during(t, PARK - 5, LEAVE + 6, 6);
            c.lit = flashes(SNAPS, t);
            c.glass = 1 - ease(t, SLAM, SLAM + 1.5F) * (1 - ease(t, LEAVE + 6, LEAVE + 9));
            return c;
        }

        // ---- who leaves -----------------------------------------------------------------------------------

        @Override void figure(float t, Room room, Doll d) {
            float k = toy(room), length = 1.3F * k - nearer(room), all = everybody(SNAPS, t);
            d.gone = t >= before - 0.01F;
            d.glow = 0.3F * all + 0.08F * flashes(SNAPS, t);
            if (t < TURNED) { waves(t, room, d); return; }
            if (t >= SEAT) { sits(t, room, d, length, k); return; }
            int steps = steps(length, 3);
            float s = steps * ease(t, TURNED, SEAT), beat = Mth.PI * s, back = during(t, TURNED + 3, SEAT - 1, 3), hit = blow(t, TURNED, 1.3F, 0.5F) * (1 - part(t, SEAT - 4, SEAT));
            d.pitch = -5 * during(t, TURNED, SEAT, 4);
            d.yaw = 180;
            d.z = walk(d, s, steps, length, 4) - length;
            // It leans to its own side, and that is the other one from here.
            d.x = -d.x;
            d.y += 0.03F;
            d.st.rightSwing = 24 * Mth.sin(beat - 0.4F) * (1 - back);
            d.st.leftSwing = -24 * Mth.sin(beat - 0.4F);
            // Once more over the shoulder.
            d.st.lift = (140 + 20 * Mth.sin(t * 1.3F)) * back + 8;
            d.st.leftOut = 8;
            d.st.headYaw = -62 * back;
            d.st.headTilt = -5 * back;
            d.squash(0.22F * hit);
        }

        /** Waves, gets the glasses, and jumps over the carpet that comes rolling. */
        private void waves(float t, Room room, Doll d) {
            float wave = Flow.pop(part(t, 2, 5.5F)) * (1 - ease(t, HOP - 3, HOP)), k = part(t, HOP, TURNED), low = during(t, HOP - 2.5F, HOP + 1, 2), nod = blow(t, WORN, 1.2F, 0.4F) * (1 - part(t, HOP, HOP + 3)), air = Mth.sin(k * Mth.PI);
            d.st.lift = (140 + 24 * Mth.sin(t * 1.25F)) * wave + 128 * air + 8 * k;
            d.st.leftOut = 26 * wave + 128 * air + 8 * k;
            d.st.leftSwing = d.st.rightSwing = 46 * low;
            d.st.headTilt = 7 * Mth.sin(t * 0.62F) * wave;
            d.st.headPitch = -7 * wave + 16 * nod;
            d.st.rightApart = d.st.leftApart = 24 * air;
            d.roll = 3 * Mth.sin(t * 0.62F) * wave;
            d.yaw = 180 * Flow.smooth(k);
            d.y = 4 * k * (1 - k) * Mth.clamp(room.up() - 2.2F, 0.12F, 0.46F) + 0.03F * k;
            d.squash(0.2F * low + 0.07F * nod - 0.08F * air);
        }

        /** Round once more, down onto the bench with the hips first, the legs after them; and then there is only an arm. */
        private void sits(float t, Room room, Doll d, float length, float k) {
            float turn = ease(t, SEAT, SEAT + 3), in = ease(t, SEAT + 1.8F, PLOP), back = ease(t, SEAT + 1.8F, PLOP - 0.8F), hit = blow(t, PLOP, 1.2F, 0.4F), legs = ease(t, PLOP + 1.5F, PLOP + 5), shut = ease(t, SLAM + 0.2F, SLAM + 1.6F), size = Mth.lerp(ease(t, SEAT, PLOP - 1), 1, k);
            float arm = Flow.pop(part(t, SLAM + 1, SLAM + 3.5F)), away = ease(t, before - 1.8F, before - 0.3F), wave = Mth.sin((t - SLAM) * 1.5F);
            float pitch = -57 * back * (1 - shut), hipY = Mth.lerp(in, 0.73F * size, 0.52F * k) + hop(t, SEAT, SEAT + 3.6F, Mth.clamp(room.up() - 2.1F, 0, 0.24F));
            d.squash(0.16F * hit * (1 - legs));
            d.sx *= size; d.sy *= size; d.sz *= size;
            d.pivot = 0.7F * size;
            d.x = (drives(t) - 0.3F * shut) * k;
            d.y = hipY - d.pivot;
            d.z = Mth.lerp(in, -length, nearer(room) - (2.42F + 0.6F * away - 0.12F * arm) * k);
            d.yaw = 180 + 180 * turn + 90 * legs;
            d.pitch = pitch;
            float up = 84 * back + 34 * Mth.sin(legs * Mth.PI);
            d.st.rightLeg = -up - pitch + 9 * hit;
            d.st.leftLeg = -up - pitch - 9 * hit;
            d.st.rightApart = d.st.leftApart = 14 * back * (1 - legs);
            d.st.lift = 8 + 86 * Mth.sin(in * Mth.PI) + 40 * Math.max(0, hit) + 26 * back * (1 - shut) + (112 + 34 * wave) * arm;
            d.st.leftOut = 8 + 86 * Mth.sin(in * Mth.PI) + 40 * Math.max(0, hit) + 26 * back * (1 - shut);
            d.st.headPitch = 36 * back * (1 - shut);
            // The face stays with the people as long as it can.
            d.st.headYaw = -58 * legs;
            // Behind the door there is no room for the rest.
            if (t > SLAM) d.motion = (c, p) -> { if (c.limb != Skin.Limb.RIGHT_ARM) p.size = 0; };
        }

        /** In the hand out of the window: a white cloth, as on every platform. */
        private void cloth(PoseStack ps, VertexConsumer vc, Set s) {
            if (s.t < SLAM + 1.5F || s.doll.gone) return;
            ps.pushPose();
            s.doll.limb(ps, Skin.Limb.RIGHT_ARM);
            ps.translate(0, -0.62F, 0);
            for (int i = 0; i < 3; i++) {
                ps.mulPose(Axis.ZP.rotationDegrees(46 * Mth.cos((s.t - SLAM) * 1.5F - 0.9F * i)));
                b(ps, vc, Tex.WOOL, -0.5F, -3, -2.5F, 0.5F, 0, 2.5F, s.light, 0xFFFFFF);
                ps.translate(0, -3 * P, 0);
            }
            ps.popPose();
        }

        /** One of the photographers wears them, and gives them back. */
        private void shades(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, k = toy(s.room);
            if (t < CREW[1][4] || t >= SLAM) return;
            ps.pushPose();
            if (t >= WORN) s.doll.limb(ps, Skin.Limb.HEAD);
            else if (t >= THROWN) {
                float f = part(t, THROWN, WORN);
                PoseStack at = new PoseStack();
                s.doll.limb(at, Skin.Limb.HEAD);
                Vector3f b = spot(at, 0, 0, 0), a = snaps(1, THROWN, new Vector3f());
                ps.translate(Mth.lerp(f, a.x * k, b.x), Mth.lerp(f, (a.y + 1.3F) * k, b.y) + 4 * f * (1 - f) * Mth.clamp(s.room.up() - 1.9F, 0, 0.7F), Mth.lerp(f, a.z * k + nearer(s.room), b.z));
                ps.mulPose(Axis.YP.rotationDegrees(80 * (1 - f)));
                ps.translate(0, 0.22F, 0);
                ps.mulPose(Axis.ZP.rotationDegrees(720 * f));
                ps.translate(0, -0.22F, 0);
                float size = Mth.lerp(f, k * CREW[1][2], 1);
                ps.scale(size, size, size);
            } else {
                walls(ps, s.room);
                set(ps, s.room);
                poses(ps, 1, t);
                ps.scale(0.9375F, 0.9375F, 0.9375F);
                neck(ps, hold(0, 0, 0, 0, 0, 0, 0, 0));
            }
            glasses(ps, vc, s.light);
            Cut.off();
            ps.popPose();
        }

        // ---- the carpet -----------------------------------------------------------------------------------

        private static final int PIECES = 10;
        private static final float PIECE = LENGTH * P / PIECES, TICK = 0.25F;
        /** The carpet while it is dragged: x and z of its joints, for every quarter of a tick. Each joint only follows the one before it, so it swings round behind the car. */
        private static final float[][] TRAIN = new float[4 * 34][2 * PIECES + 2];
        static {
            for (int i = 0; i <= PIECES; i++) TRAIN[0][2 * i + 1] = SIDE * P + i * PIECE;
            for (int n = 1; n < TRAIN.length; n++) {
                float[] a = TRAIN[n] = TRAIN[n - 1].clone();
                a[0] = drives(LEAVE + n * TICK);
                for (int i = 1; i <= PIECES; i++) {
                    float dx = a[2 * i] - a[2 * i - 2], dz = a[2 * i + 1] - a[2 * i - 1], l = Mth.sqrt(dx * dx + dz * dz);
                    if (l <= PIECE) continue;
                    a[2 * i] = a[2 * i - 2] + dx / l * PIECE;
                    a[2 * i + 1] = a[2 * i - 1] + dz / l * PIECE;
                }
            }
        }

        private static float train(float t, int j) {
            float n = Mth.clamp((t - LEAVE) / TICK, 0, TRAIN.length - 1.01F);
            return Mth.lerp(n - (int) n, TRAIN[(int) n][j], TRAIN[(int) n + 1][j]);
        }

        private void carpet(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, lit = flashes(SNAPS, t), k = part(t, ROLL, ROLLED), lies = LENGTH * (1 - (1 - k) * (1 - k)), age = t - ROLLED;
            if (t < ROLL) return;
            int l = Parts.lit(s.light, (int) (15 * lit)), red = Parts.mix(RED, 0xFF8A80, 0.5F * lit);
            float one = LENGTH / PIECES, pull = ease(t, LEAVE, LEAVE + 3);
            for (int i = 0; i < PIECES; i++) {
                float a = i * one, b = Math.min(lies, a + one), at = age * 5 - (LENGTH - a), wave = age > 0 && age < 14 ? 2.4F * (float) Math.exp(-at * at / 60) * (1 - age / 14) : 0;
                if (b <= a) break;
                // Dragged along it beats like a tail.
                wave += pull * (0.6F + 0.16F * i) * Math.max(0, Mth.sin(i * 1.1F - t * 1.9F));
                ps.pushPose();
                if (t > LEAVE) {
                    float x = train(t, 2 * i), z = train(t, 2 * i + 1);
                    ps.translate(x, 0, z);
                    ps.mulPose(Axis.YP.rotation((float) Mth.atan2(train(t, 2 * i + 2) - x, train(t, 2 * i + 3) - z)));
                } else ps.translate(0, 0, (SIDE + a) * P);
                b(ps, vc, Tex.GOLD, -9, 0, 0, 9, 0.4F + wave, b - a, l, 0xFFFFFF);
                b(ps, vc, Tex.WOOL, -8, 0.1F, 0, 8, 0.55F + wave, b - a, l, red);
                ps.popPose();
            }
            if (age > 9) return;
            float f = part(t, ROLLED, ROLLED + 9), r = (1 + 2.8F * Mth.sqrt(1 - lies / LENGTH)) * (1 - 0.7F * f);
            bundle(ps, vc, s, 0, r + 9 * Math.abs(Mth.sin(f * Mth.PI * 2)) * (1 - f) * (1 - f), SIDE + lies + r * 0.6F, r, lies / 3.2F);
        }

        // ---- the people -----------------------------------------------------------------------------------

        /** Out of the front door, round to the back door, a bow, shut; and then he stands on the carpet. */
        private void chauffeur(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            if (t < PARK) return;
            float out = part(t, PARK, PARK + 2), run = ease(t, PARK + 2, DOOR), push = ease(t, SLAM - 3.5F, SLAM), front = ease(t, SLAM, SLAM + 3), moves = during(t, PARK + 2, DOOR + 0.5F, 1.5F) + during(t, SLAM - 3.5F, SLAM + 2, 1.5F);
            float x = Mth.lerp(run, 2.65F, 1.32F) - 0.87F * push + 0.08F * front, z = Mth.lerp(out, -2.2F, -1.62F) + 0.28F * run + 0.05F * push, y = hop(t, PARK, PARK + 2, 0.25F) + 0.05F * Math.abs(Mth.sin(t * 2.3F)) * moves;
            float legs = 55 * Mth.sin(t * 2.3F) * moves, bow = Flow.pop(part(t, DOOR + 5, DOOR + 9)) * (1 - ease(t, PLOP - 1, PLOP + 2)), pulls = during(t, DOOR - 1, DOOR + 4, 1.5F), pushes = during(t, SLAM - 3.5F, SLAM + 1.5F, 1.5F), salute = during(t, SLAM + 1.5F, YANK + 1, 2), show = during(t, DOOR + 4, PLOP, 3);
            float yaw = -90 + 34 * during(t, DOOR + 1, SLAM - 3, 4) + 90 * front, pitch = 12 * moves + 46 * bow;
            // The carpet goes, and he does not.
            float fall = ease(t, YANK, YANK + 3.5F), flail = Mth.sin(t * 1.9F);
            if (fall > 0) {
                // It runs away under him, until he sits near its end.
                float at = 3 + 3.4F * ease(t, YANK, YANK + 6), k = ease(t, YANK, YANK + 2);
                int j = (int) at;
                x = Mth.lerp(k, x, Mth.lerp(at - j, train(t, 2 * j), train(t, 2 * j + 2)));
                z = Mth.lerp(k, z, Mth.lerp(at - j, train(t, 2 * j + 1), train(t, 2 * j + 3)));
                y += hop(t, YANK, YANK + 5, 0.55F) - 0.52F * fall + 0.1F * Math.abs(Mth.sin((t - YANK) * 1.1F)) * ease(t, YANK + 5, YANK + 6);
                yaw += 70 * fall;
                pitch = -62 * fall + 8 * flail * fall;
            }
            ps.pushPose();
            ps.translate(x, y, z);
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            ps.translate(0, 0.66F, 0);
            ps.mulPose(Axis.XP.rotationDegrees(pitch));
            ps.translate(0, -0.66F, 0);
            float stands = 1 - fall;
            hold((12 * moves + 20 * salute) * stands + (120 + 30 * flail) * fall, (-72 * pulls - 82 * pushes + 60 * Mth.sin(t * 2.3F) * (moves - pushes) - 140 * salute) * stands, 96 * show + (120 - 30 * flail) * fall, (-82 * pushes - 60 * Mth.sin(t * 2.3F) * (moves - pushes)) * stands,
                    (legs - pitch) * stands - (62 + 16 * flail) * fall, (-legs - pitch) * stands - (62 - 16 * flail) * fall, 30 * show, -20 * bow + 30 * fall);
            uniform(ps, vc, s, t < YANK);
            ps.popPose();
        }

        /** His cap stays where he was, has a look, and falls down too. */
        private void left(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, f = part(t, YANK + 3, YANK + 8), size = 1 - ease(t, before + after - 8, before + after - 2);
            if (t < YANK || size <= 0) return;
            float y = Mth.lerp(f * f, 26.5F * P, 0) + 0.5F * ease(t, YANK, YANK + 2) * (1 - f * f) + hop(t, YANK + 8, YANK + 11.5F, 0.3F) + hop(t, YANK + 11.5F, YANK + 13.5F, 0.08F);
            ps.pushPose();
            ps.translate(0.05F, y, -1.29F);
            ps.mulPose(Axis.YP.rotationDegrees(300 * part(t, YANK, YANK + 13)));
            ps.mulPose(Axis.XP.rotationDegrees(360 * f + 14 * Mth.sin(t * 1.4F) * (1 - f)));
            ps.scale(0.9375F * size, 0.9375F * size, 0.9375F * size);
            ps.translate(0, -6 * P, 0);
            cap(ps, vc, s.light);
            ps.popPose();
        }

        /** Place, size, when they come, how much they jump, and what they wear. */
        private static final float[][] CREW = {{-2.15F, -1.3F, 1, 0.1F, 1, 0}, {-2.65F, -0.55F, 0.8F, 0.42F, 2, 1}, {2.45F, -0.95F, 1, 0.12F, 3, 3}, {2.8F, -0.25F, 0.8F, 0.38F, 5, 5}};

        /** They run after the car in the end. */
        private static float follows(int i) { return 57 + 1.5F * i; }

        private static Vector3f snaps(int i, float t, Vector3f to) {
            float[] c = CREW[i];
            float side = Math.signum(c[0]), in = Flow.out(part(t, c[4], c[4] + 6)), run = Math.max(0, t - follows(i)), wild = during(t, TURNED - 2, follows(i), 4);
            float y = c[3] * Math.abs(Mth.sin(t * 0.4F + i * 1.7F)) * wild + hop(t, TURNED, TURNED + 5, 0.16F) + hop(t, LEAVE + 1, LEAVE + 6, 0.2F);
            if (i == 1) y += hop(t, THROWN - 2, THROWN + 3, 0.3F);
            // Those on the right have to jump out of the way of the carpet.
            return to.set(c[0] + side * 5 * (1 - in) + 0.05F * Mth.sin(t * 0.5F + i * 2) * wild + (side > 0 ? 1.3F * ease(t, LEAVE + 1, LEAVE + 6) : 0) + 0.034F * run * run, y, Mth.lerp(Flow.smooth(run / 7), c[1], side < 0 ? -1.05F - 0.1F * i : c[1] - 0.3F));
        }

        /** From the pose of the set to the feet of a photographer, turned to where they look. */
        private void poses(PoseStack ps, int i, float t) {
            float[] c = CREW[i];
            snaps(i, t, AT);
            float comes = 1 - part(t, c[4] + 3, c[4] + 6), run = Flow.smooth((t - follows(i)) / 4), far = -1.9F * ease(t, TURNED, PLOP), look = (float) Mth.atan2(Math.min(3, drives(Math.max(t, LEAVE))) - AT.x, far - AT.z) * Mth.RAD_TO_DEG, push = during(t, TURNED, follows(i), 4);
            ps.translate(AT.x, AT.y, AT.z);
            ps.mulPose(Axis.YP.rotationDegrees(Mth.lerp(run, Mth.lerp(comes, look, c[0] < 0 ? 90 : -90), 90)));
            ps.mulPose(Axis.ZP.rotationDegrees(7 * Mth.sin(t * 0.45F + i * 2.1F) * push));
            ps.mulPose(Axis.XP.rotationDegrees(16 * Math.max(run, comes) - 20 * blow(t, c[4] + 5, 0.9F, 0.5F) * (1 - run) + 12 * push * (1 - run)));
            ps.scale(c[2], c[2], c[2]);
        }

        private void crew(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            for (int i = 0; i < CREW.length; i++) {
                float comes = CREW[i][4];
                if (s.few && i == 3 || t < comes) continue;
                float runs = Math.max(during(t, comes, comes + 6, 2), part(t, follows(i), follows(i) + 2)), legs = 55 * Mth.sin(t * 2.1F + i) * runs;
                ps.pushPose();
                poses(ps, i, t);
                snapper(ps, vc, s, (int) CREW[i][5], runs, legs, flash(SNAPS, i, t), false);
                ps.popPose();
            }
        }

        // ---- all of it -------------------------------------------------------------------------------------

        private float comes(float t) { return during(t, 0, PARK, 3); }

        private float goes(float t) { return during(t, LEAVE + 4, before + after, 6); }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float k = toy(s.room), z = nearer(s.room);
            ps.pushPose();
            walls(ps, s.room);
            set(ps, s.room);
            limousine(ps, vc, s, driven(s.t));
            carpet(ps, vc, s);
            crew(ps, vc, s);
            chauffeur(ps, vc, s);
            left(ps, vc, s);
            Cut.off();
            ps.popPose();
            shades(ps, vc, s);
            cloth(ps, vc, s);
            curtain(ps, vc, s, -s.room.right(), z - 3.6F * k, z - 1.9F * k, 1.6F * k, comes(s.t));
            curtain(ps, vc, s, s.room.left(), z - 3.6F * k, z - 0.8F * k, 1.6F * k, goes(s.t));
        }

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, k = toy(s.room), x = drives(t);
            if (t < PLOP) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.4F, 0.4F, Math.max(0, s.doll.y), s.light);
            ps.pushPose();
            set(ps, s.room);
            for (int i = 0; i < 4; i += s.few ? 2 : 1) { float at = x - 0.9F + 1.6F * i; if (at * k > -s.room.right() + 0.9F * k && at * k < s.room.left() - 0.9F * k) Ground.shadow(ps, vc, at, -2.75F, 1.1F, 0.9F, 0, s.light); }
            if (!s.few) for (int i = 0; i < CREW.length; i++) if (t > CREW[i][4] + 2) { snaps(i, t, AT); if (Math.abs(AT.x) < 5 && AT.x * k > -s.room.right() && AT.x * k < s.room.left()) Ground.shadow(ps, vc, AT.x, AT.z, 0.3F, 0.3F, AT.y, s.light); }
            ps.popPose();
        }

        @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
            float t = s.t, k = toy(s.room), lane = nearer(s.room) - 2.7F * k;
            ends(ps, vc, s, unit * 1.5F * k, 0.7F * k, lane, lane, comes(t) * strength, goes(t) * strength);
            ps.pushPose();
            set(ps, s.room);
            lamps(ps, vc, s, unit * k, strength, k, driven(t));
            for (int i = 0; i < CREW.length; i++) {
                float f = flash(SNAPS, i, t);
                if (f <= 0 || s.few && i == 3) continue;
                snaps(i, t, AT);
                if (AT.x * k > s.room.left() || AT.x * k < -s.room.right()) continue;
                ps.pushPose();
                poses(ps, i, t);
                flare(ps, vc, unit * k, f, strength);
                ps.popPose();
            }
            ps.translate(0, 0.02F, -0.9F);
            Glow.pool(ps, vc, 2, 0xF0F4FF, 0.55F * flashes(SNAPS, t) * strength);
            ps.popPose();
        }

        @Override void camera(float t, Room room, Cam c) {
            float k = toy(room), wide = during(t, 1, HOP + 2, 7), goes = ease(t, TURNED, PLOP), off = ease(t, SLAM - 1, LEAVE + 5);
            c.x = (0.35F * wide + 0.5F * off) * k;
            // Where all of it is a toy: down to it.
            c.y = -0.06F * wide - 0.12F * goes * (1 - off) - 0.75F * (1 - k) * goes;
            c.z = (-0.5F * wide - 1.35F * goes + 0.4F * off) * k + nearer(room) * goes;
            c.near = 1 + 0.1F * wide - (0.2F + 0.18F * (1 - k)) * goes * (1 - off) + 0.05F * off - 0.45F * (1 - k) * off;
            c.shake = 0.03F * wobbleOff(t, TURNED) + 0.03F * wobbleOff(t, PLOP) + 0.04F * wobbleOff(t, SLAM);
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == 1) at.play(own("vehicle_engine"), 0.5F, 0.85F);
            if (t == PARK - 3) at.play(own("vehicle_brake"), 0.3F, 0.8F);
            if (t == WORN) at.play(SoundEvents.ARMOR_EQUIP_LEATHER, 0.7F, 1.5F);
            if (t == ROLL || t == ROLL + 3) at.play(SoundEvents.WOOL_PLACE, 0.8F, 0.9F + 0.05F * (t - ROLL));
            if (t == HOP) at.play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.4F, 1.4F);
            if (t == ROLLED) at.play(SoundEvents.WOOL_FALL, 1, 0.8F);
            if (t == DOOR) at.play(SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.9F, 0.7F);
            if (t == TURNED) at.play(SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.6F, 1.3F);
            for (int i = 0; i < 3; i++) if (t == TURNED + 4 + 3 * i) at.play(SoundEvents.WOOL_STEP, 0.8F, 1);
            if (t == PLOP) at.play(SoundEvents.WOOL_FALL, 1, 0.7F);
            if (t == SLAM) at.play(SoundEvents.WOODEN_TRAPDOOR_CLOSE, 1, 0.6F);
            if (t == LEAVE) at.play(own("vehicle_engine"), 0.8F, 1.1F);
            if (t == YANK) at.play(SoundEvents.SLIME_JUMP, 0.7F, 1.4F);
            if (t == YANK + 5) at.play(SoundEvents.WOOL_FALL, 1, 0.9F);
            if (t == YANK + 8) at.play(SoundEvents.ARMOR_EQUIP_LEATHER, 0.9F, 0.8F);
            if (t == before + 4) at.play(own("van_horn"), 0.4F, 1.8F);
            int n = 0;
            for (float[] f : SNAPS) if (Math.round(f[0]) == t && n++ == 0) at.play(SoundEvents.SPYGLASS_USE, f[1] < 0 ? 1 : 0.5F, f[1] < 0 ? 1.3F : 1.6F + 0.06F * f[1]);
        }
    }

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {
        int l = Parts.BRIGHT;
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(12));
        if (big) {
            // The carpet between its posts, and a flash over it.
            ps.mulPose(Axis.XP.rotationDegrees(18));
            ps.mulPose(Axis.YP.rotationDegrees(-32));
            ps.scale(0.5F, 0.5F, 0.5F);
            ps.translate(0, -0.42F, 0);
            b(ps, vc, Tex.GOLD, -7, 0, -13, 7, 1, 13, l, 0xFFFFFF);
            b(ps, vc, Tex.WOOL, -6, 0.2F, -13.2F, 6, 1.5F, 13.2F, l, 0xE0303A);
            for (int side = -1; side <= 1; side += 2) for (int z = -10; z <= 10; z += 20) {
                b(ps, vc, Tex.GOLD, side * 10 - 1.5F, 0, z - 1.5F, side * 10 + 1.5F, 13, z + 1.5F, l, 0xFFFFFF);
                b(ps, vc, Tex.GOLD, side * 10 - 2.5F, 12, z - 2.5F, side * 10 + 2.5F, 16, z + 2.5F, l, 0xFFF0B0);
                if (z < 0) for (int q = 0; q < 3; q++) b(ps, vc, Tex.WOOL, side * 10 - 1, q == 1 ? 7 : 9, -8.5F + 5.7F * q, side * 10 + 1, q == 1 ? 9 : 11, -2.8F + 5.7F * q, l, 0xE0303A);
            }
            float pop = t < 0 ? 1 : 0.6F + 0.4F * Math.max(0, Mth.cos(t * 0.6F));
            ps.translate(0, 15 * P, 0);
            Parts.airy = true;
            b(ps, vc, -6 * pop, -1, -1, 6 * pop, 1, 1, l, 0xFFFFFF);
            b(ps, vc, -1, -6 * pop, -1, 1, 6 * pop, 1, l, 0xFFFFFF);
            b(ps, vc, -2.2F, -2.2F, -1.4F, 2.2F, 2.2F, 1.4F, l, 0xFFFFFF);
            Parts.airy = false;
        } else {
            ps.mulPose(Axis.YP.rotationDegrees(62));
            ps.scale(0.47F, 0.47F, 0.47F);
            ps.translate(0, -0.62F, 0.16F);
            for (int end = -1; end <= 1; end += 2) { ps.pushPose(); ps.translate(0, 3.5F * P, end * 10 * P); round(ps, vc, Tex.CONCRETE, -1.5F, 1.5F, 3.5F, 1, l, 0x23262E); b(ps, vc, -1.9F, -1, -1, 1.9F, 1, 1, l, 0xFFFFFF); ps.popPose(); }
            b(ps, vc, Tex.CONCRETE, -3, 5, -13, 3, 11, -2, l, 0x16B862);
            b(ps, vc, Tex.CONCRETE, -3, 11, -9, 3, 13, 0, l, DARK);
            b(ps, vc, -3, 4, -4, 3, 6, 8, l, 0x3B4047);
            b(ps, vc, Tex.CONCRETE, -4, 4, 6, 4, 16, 9, l, 0x16B862);
            b(ps, vc, Tex.CONCRETE, -7, 16, 6, 7, 18, 8, l, DARK);
            b(ps, vc, -2, 13, 9, 2, 17, 11, l, 0xFFE27A);
            b(ps, vc, Tex.CONCRETE, -5, 12, -18, 5, 21, -9, l, GREEN);
            b(ps, vc, -5.4F, 15, -16, 5.4F, 17, -11, l, WHITE);
        }
        ps.popPose();
    }
}
