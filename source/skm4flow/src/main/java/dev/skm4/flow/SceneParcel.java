package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Out of a parcel that landed upside down. The upgrade: a shipping container slams down on that parcel, and somebody important walks out of it. All props are built in pixels, 16 to a block.
 */
final class SceneParcel extends Scene {
    private final boolean big;
    /** The parcel: comes down, two bumps from inside, the flaps burst, the figure jumps out and lands. */
    private static final int DOWN = 15, BUMP = 20, BUMP2 = 24, BURST = 29, CROUCH = 41, JUMP = 44, FEET = 53;
    /** The container: the small parcel lies there, the crane brings it, lets go, it hits the ground. */
    private static final int LAID = 11, COMES = 7, HANGS = 17, TURNS = 20, SLIPS = 29, SLAM = 33;
    /** The bars of the doors, the doors, the walk, the thing over the shoulder and where it ends, the doors again, the crane again. */
    private static final int BARS = 38, OPENS = 45, WALK = 62, STOP = 88, THROWS = 92, CRASH = 98, SHUTS = 98, SHUT = 104, HOIST = 110, AWAY = 128;
    /** In a small room the doors are too small: they burst, somebody is stuck in them, comes free, and lands. */
    private static final int BREAKS = 56, FREE = 83, LANDS = 91, BONK = 96;

    SceneParcel(boolean big) {
        super(big ? "container" : "parcel", big ? 104 : 62, big ? 40 : 30);
        this.big = big;
        out = big ? new Shipped() : new Posted();
    }

    private final Scene out;

    @Override Scene exit() { return out; }

    private static final float PX = 1 / 16F;
    /** How large a pixel of what is drawn right now is, in blocks. Set at the beginning of everything that is not of the usual size, and back again after it. */
    private static float unit = PX;
    private static final Tex CARD = Tex.POWDER;
    private static final int PALE = 0xC99B66, SHADE = 0xA87C4E, TAPE = 0xE8D9B0, ORANGE = 0xFF7A1A, WHITE = 0xF4F1E8, RED = 0xD8342A, NUT = 0xF4EFE0;
    private static final int STEEL = 0xC2402E, RIB = 0xA83426, EDGE = 0x8A281C, CAST = 0x7C808C, BAR = 0xD6DAE2, INSIDE = 0x8A4A40, DARK = 0x2B2D33, CASH = 0x4FA36A, BLACK = 0x08080C;
    private static final Tex SHEET = Tex.IRON;

    /** The numbers of 40 pieces that fly, 0 to 1. Always the same ones. */
    private static final float[][] BITS = new float[40][6];
    static {
        RandomSource r = RandomSource.create(77);
        for (int i = 0; i < BITS.length; i++) {
            BITS[i][0] = (i * 0.381966F + r.nextFloat() * 0.06F) % 1 * Mth.TWO_PI;
            for (int j = 1; j < 6; j++) BITS[i][j] = r.nextFloat();
        }
    }

    /** For letters on a wall: turns what Parts.write puts on the ground so that it is read from the front, from the right or from the left of the thing. */
    private static final Quaternionf FRONT = wall(-1, 0, 0, 0, 0, 1), RIGHT = wall(0, 0, -1, -1, 0, 0), LEFT = wall(0, 0, 1, 1, 0, 0);

    private static Quaternionf wall(float ax, float ay, float az, float bx, float by, float bz) {
        return new Quaternionf().setFromNormalized(new Matrix3f(ax, ay, az, bx, by, bz, 0, 1, 0));
    }

    /** The lamp in the container lights up the place when the doors open. */
    @Override float lamp(float t, Room room, org.joml.Vector3f at) { return super.lamp(t, room, at) * (!big ? 1 : 0.7F + 0.6F * ease(t, OPENS, OPENS + 8)); }

    @Override float far() { return big ? 4.8F : 3.9F; }

    @Override float wide() { return big ? 7 : 4.5F; }

    @Override int stay() { return big ? 34 : 24; }

    // ---- how much room there is ---------------------------------------------------------------------

    /**
     * What the container does with its room. k: its size, 1 or half. len: its length in pixels. turn: how far it is turned in the end, in degrees, so that one reads the side.
     * side: the same while it hangs. doorZ: where the doors are. hang: how high it hangs. top: from where it comes. wide: how far the doors can open, in degrees. grand: there is a walk, otherwise somebody is stuck.
     */
    private record Plan(float k, float len, float turn, float side, float doorZ, float hang, float top, float wide, boolean grand) {
        static Plan of(Room r) {
            boolean grand = r.up() > 3.1F && r.back() > 4.4F && r.sides() > 1.7F;
            float k = grand ? 1 : 0.5F, z = grand ? -1.2F : -0.44F, len = Mth.clamp((int) ((r.back() + z - (grand ? 0.45F : 0.08F)) / k * 16), 24, 80), half = len * PX * k / 2;
            // The camera mostly stands a little to the right of the figure, so the doors look a little that way.
            float turn = -(float) Math.toDegrees(Math.asin(Mth.clamp((r.left() - 0.15F - 1.25F * k) / (2 * half), 0, 0.12F)));
            return new Plan(k, len, turn, r.sides() > half + 0.35F ? 80 : turn, z, r.roofed() ? Math.max(0.2F, Math.min(2.4F, r.up() - 2.5F * k - 0.35F)) : 2.4F, r.roofed() ? r.up() + 0.1F : 13, r.sides() > 2.35F * k ? 160 : 105, grand);
        }

        /** The middle of the container on the ground. */
        float x() { return -Mth.sin(turn * Mth.DEG_TO_RAD) * len * PX * k / 2; }
        float z() { return doorZ - Mth.cos(turn * Mth.DEG_TO_RAD) * len * PX * k / 2; }
    }

    // ---- the figure -------------------------------------------------------------------------------

    @Override void figure(float t, Room room, Doll d) {
        if (!big) tumbles(t, room, d);
        else if (Plan.of(room).grand()) boss(t, Plan.of(room), d);
        else stuck(t, d);
        if (t >= before - 0.01F) d.rest();
    }

    /** Head down in the box, two legs in the air; then out, over, and on both feet. */
    private static void tumbles(float t, Room room, Doll d) {
        d.gone = t < BURST;
        d.pivot = 0.9375F;
        if (t < JUMP) {
            float out = Flow.pop(part(t, BURST, BURST + 4)), low = ease(t, CROUCH, JUMP - 0.5F), kick = during(t, BURST + 3, CROUCH + 1, 3);
            d.y = -1.05F * (1 - out) - 0.42F * low;
            d.roll = 180 + 5 * Mth.sin(t * 0.785F) * kick;
            d.st.rightLeg = 34 * Mth.sin(t * 0.785F) * kick;
            d.st.leftLeg = -d.st.rightLeg;
            d.st.rightApart = d.st.leftApart = (30 * out + 6 * hit(t, BURST + 2, 1.4F, 0.3F)) * (1 - 0.8F * low);
            // It is tight in there, and whoever is inside tilts with the box.
            d.sx = 0.8F;
            float a = rocks(t) * Mth.DEG_TO_RAD;
            d.roll += rocks(t);
            d.x = -(d.y + d.pivot) * Mth.sin(a);
            d.y = (d.y + d.pivot) * Mth.cos(a) - d.pivot;
            return;
        }
        float k = part(t, JUMP, FEET), up = Mth.clamp(room.up() - 2.15F, 0.2F, 1.15F), end = 1 - part(t, 59, 62);
        if (t < FEET) {
            // A cartwheel in the air, so that one always sees the face.
            d.roll = 180 * (1 - ease(k, 0.17F, 0.92F)) - 9 * Mth.sin(part(k, 0.7F, 1) * Mth.PI);
            d.y = -0.42F * (1 - Math.min(1, k * 4)) + hop(t, JUMP, FEET, up);
            d.st.lift = d.st.leftOut = 130 * Mth.sin(k * Mth.PI) + 60 * k * k;
            d.st.rightApart = d.st.leftApart = 22 * Mth.sin(k * Mth.PI) + 6 * (1 - part(k, 0, 0.3F));
            d.sy = 1 + 0.14F * Mth.sin(k * Mth.PI);
            d.sx = 0.8F + 0.2F * ease(k, 0.1F, 0.4F);
            return;
        }
        d.pivot = 0;
        float hit = hit(t, FEET, 1.15F, 0.42F) * end, shake = during(t, FEET + 2, 61, 2);
        d.squash(0.24F * hit);
        d.st.lift = d.st.leftOut = 60 * (1 - ease(t, FEET + 1, 60)) + 14 * hit;
        d.st.headYaw = 28 * Mth.sin((t - FEET) * 1.7F) * shake;
        d.st.headTilt = 6 * Mth.sin((t - FEET) * 1.7F + 1) * shake;
    }

    /** A wobble that does not begin in the middle of a tick with its full strength, for the figure. */
    private static float hit(float t, float at, float speed, float calm) { return wobble(t, at, speed, calm) * part(t, at, at + 0.9F); }

    /** Out of the light, slowly. Three long steps, a stop, something flies back over the shoulder, and a nod. */
    private static void boss(float t, Plan p, Doll d) {
        d.gone = t < OPENS - 1;
        float k = part(t, WALK, STOP), way = Mth.lerp(0.5F, k, k * k * (3 - 2 * k)), a = p.turn * Mth.DEG_TO_RAD, from = 1.25F;
        float x0 = -Mth.sin(a) * from, z0 = p.doorZ - Mth.cos(a) * from;
        float s = 3 * way, beat = Mth.PI * s, walks = during(t, WALK - 2, STOP + 2, 5), rest = 1 - ease(t, 99, SHUT);
        d.yaw = (float) Math.toDegrees(Mth.atan2(-x0, -z0)) * (1 - ease(t, STOP - 10, STOP));
        d.pitch = -5 * walks - 5 * hit(t, STOP, 0.9F, 0.4F) * rest;
        // The feet stay where they are put down, and the shoulders roll over them.
        float length = (float) Math.hypot(x0, z0), left = walk(d, s, 3, length, 4) / length;
        d.x += x0 * left;
        d.z = z0 * left;
        d.y += 2 * PX * (1 - Flow.smooth((d.z - p.doorZ + 0.05F) / 0.4F));
        d.squash(0.05F * hit(t, STOP, 1.2F, 0.4F) * rest);
        // The head stays level and looks into the lens.
        d.st.headPitch = 4 * walks;
        d.st.headYaw = -5 * Mth.sin(beat) * walks;
        d.st.headTilt = -0.7F * d.roll;
        d.st.leftOut = 13 * rest;
        d.st.leftSwing = -22 * Mth.sin(beat - 0.4F) * walks;
        // The arm with the thing on the shoulder: dips, throws it over the head without looking, and drops.
        float dip = during(t, STOP, THROWS, 2), flung = ease(t, THROWS - 3, THROWS + 0.5F) + 0.07F * Mth.sin(part(t, THROWS, THROWS + 3) * Mth.PI), falls = ease(t, THROWS + 1, THROWS + 7);
        d.st.rightSwing = (-68 - 2 * Mth.sin(t * 0.5F) * walks + 24 * dip) * (1 - flung) - 196 * flung * (1 - falls);
        d.st.lift = 8 * (1 - ease(t, THROWS, 101));
        // The crash behind makes no impression at all. One nod.
        d.st.headPitch += 17 * during(t, 96, 102, 3) - 9 * during(t, 100, 104, 2);
        // Black against the light until the doors, only the lamp shows a little once.
        float seen = Math.max(ease(d.z, p.doorZ - 0.5F, p.doorZ + 0.45F), 0.5F * during(t, 65, 71, 3));
        d.tint = Parts.mix(0x040406, 0xFFFFFF, seen);
        // At night the light out of the doors falls on them, until these are shut.
        d.lit = 12 * seen * (1 - ease(t, SHUTS, SHUT - 0.5F));
    }

    /** In doors that are too small: out with the upper half, stuck at the hips, pulls, looks up, pulls, and is out. */
    private static void stuck(float t, Doll d) {
        d.gone = t < BREAKS;
        d.pivot = 0.75F;
        float in = -0.44F, high = 0.62F - 0.75F;
        if (t < FREE) {
            float out = Flow.pop(part(t, BREAKS, BREAKS + 5)), works = during(t, 62, 73, 2) + during(t, 77, FREE + 1, 2), pull = Mth.sin(t * 1.25F) * works, looks = during(t, 72, 78, 2), back = ease(t, 79, FREE);
            d.pitch = 90 + 3 * pull;
            d.y = high + 0.02F * pull;
            d.z = in - 0.95F * (1 - out) + 0.06F * pull - 0.12F * back;
            d.sz = 1;
            d.sy = 1 + 0.06F * pull - 0.14F * back;
            d.yaw = 5 * Mth.sin(t * 0.62F) * works;
            d.st.lift = 100 * out + 34 * pull - 30 * looks;
            d.st.leftOut = 100 * out - 34 * pull - 30 * looks;
            // Looks up at whoever is watching, and then into the lens for a moment that is too long.
            d.st.headPitch = -84 + 14 * works - 8 * looks;
            d.st.headTilt = 14 * looks + 8 * pull;
            return;
        }
        float k = part(t, FREE, LANDS), end = 1 - part(t, 100, 104), still = 1 - part(t, FREE, FREE + 1);
        if (t < LANDS) {
            d.pitch = 90 * (1 - Flow.smooth(k * 1.1F));
            d.y = high * (1 - k) + hop(t, FREE, LANDS, 0.34F);
            d.z = in * (1 - k) + hop(t, FREE, LANDS, 0.5F) - 0.12F * still;
            d.sy = 1 + 0.22F * Mth.sin(k * Mth.PI) - 0.14F * still;
            d.st.lift = d.st.leftOut = 150 * Mth.sin(Math.min(1, k + 0.35F) * Mth.PI) + 30 * k - 33 * still;
            d.st.headPitch = -70 * (1 - k) - 7 * still;
            return;
        }
        d.pivot = 0;
        // Stands there as if that had been the plan. Then something small comes down on the head.
        float hit = hit(t, LANDS, 1.1F, 0.4F), bonk = hit(t, BONK, 1.3F, 0.5F) * end;
        d.squash(0.2F * hit * (1 - ease(t, 94, 97)) + 0.13F * bonk);
        d.st.lift = d.st.leftOut = 30 * (1 - ease(t, LANDS, 97)) + 16 * bonk;
        d.st.headTilt = 9 * bonk;
        d.st.headPitch = 12 * bonk;
    }

    @Override void cut(PoseStack ps, Set s) { if (!big && s.t < FEET) Cut.keep(ps, 0, 1, 0, 0.04F); }

    // ---- the camera -------------------------------------------------------------------------------

    @Override void camera(float t, Room room, Cam c) {
        if (!big) {
            float follow = 1 - ease(t, 2, DOWN + 2), low = during(t, DOWN - 4, FEET, 8);
            c.y = (room.roofed() ? 0.5F : 1.5F) * follow - 0.35F * low;
            c.near = 1 + 0.2F * follow - 0.08F * low - 0.08F * during(t, BURST + 1, CROUCH + 2, 4);
            c.shake = shaken(t, DOWN, 0.05F, 0.5F) + shaken(t, BURST, 0.06F, 0.4F) + shaken(t, FEET, 0.05F, 0.6F);
            return;
        }
        boolean grand = Plan.of(room).grand();
        float hangs = 1 - ease(t, SLIPS - 3, SLAM + 2), doors = during(t, SLAM - 2, STOP - 4, 10);
        if (grand) {
            c.y = 0.85F * hangs + 0.1F * doors;
            c.z = -0.8F * hangs - 1.1F * doors;
            c.x = -0.2F * hangs + 0.25F * doors;
            c.near = 1 + 0.22F * hangs - 0.06F * doors - 0.24F * during(t, STOP - 14, 109, 12);
        } else {
            c.y = 0.35F * hangs - 0.5F * during(t, SLAM - 2, LANDS, 8);
            c.near = 1 - 0.1F * hangs - 0.26F * during(t, SLAM - 8, 109, 12);
        }
        c.shake = shaken(t, SLAM, 0.24F, 0.2F) + shaken(t, LAID, 0.03F, 0.5F) + shaken(t, grand ? CRASH : BREAKS, 0.05F, 0.4F) + shaken(t, FREE, grand ? 0 : 0.06F, 0.4F) + shaken(t, SHUT, 0.07F, 0.4F);
        c.shake *= 1 - part(t, before, before + 5);
    }

    private static float shaken(float t, float at, float much, float calm) { return t < at ? 0 : much * (float) Math.exp(-(t - at) * calm); }

    // ---- what lies on the ground ------------------------------------------------------------------

    @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        if (!big) {
            if (s.room.roofed()) ceiling(ps, vc, s, 0.75F, 0.75F, 0, 0, 0, Flow.pop(part(t, 0, 4)) * (1 - ease(t, DOWN, DOWN + 7)));
            float high = boxHigh(t, s.room), there = 1 - ease(t, FEET, FEET + 3);
            if (there > 0.05F) Ground.shadow(ps, vc, 0, 0, 0.72F * there, 0.72F * there, high, s.light);
            else if (t < before) Ground.shadow(ps, vc, 0, 0, 0.42F, 0.42F, 0, s.light);
            return;
        }
        Plan p = Plan.of(s.room);
        float high = high(t, p);
        if (s.room.roofed()) {
            float open = Flow.pop(part(t, 0, 5)) * (1 - ease(t, SLAM + 4, SLAM + 12)) + ease(t, SHUT + 1, SHUT + 5) * (1 - ease(t, AWAY, AWAY + 6)), a = turned(t, p);
            ceiling(ps, vc, s, 1.45F * p.k, (p.len / 2 + 4) * PX * p.k, a, midX(t, p), midZ(t, p), open);
        }
        if (t < SLAM) Ground.shadow(ps, vc, spotX(p), spotZ(p), 0.6F, 0.6F, parcelHigh(t, s.room), s.light);
        if (t > COMES && t < AWAY) {
            ps.pushPose();
            ps.translate(midX(t, p), 0.004F, midZ(t, p));
            ps.mulPose(Axis.YP.rotationDegrees(turned(t, p)));
            Ground.shadow(ps, vc, 0, 0, 1.45F * p.k, (p.len / 2 + 5) * PX * p.k, Math.min(high, 5.4F), s.light);
            ps.popPose();
        }
        if (t >= SLAM) {
            broken(ps, vc, s, p, SLAM, part(t, before + 10, before + after - 2));
        }
        if (p.grand && !s.few) beam(ps, vc, s, p, ease(t, OPENS + 2, OPENS + 12) * (1 - ease(t, SHUTS, SHUT)), 1 - 0.55F * ease(t, WALK + 10, STOP), 1 - ease(t, STOP - 10, STOP));
        if (t > OPENS && t < before) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.4F, 0.4F, Math.max(0, s.doll.y), s.light);
    }

    /** Where the container hit the ground. at: when, gone: 0 to 1, the cracks are closed again. */
    private static void broken(PoseStack ps, VertexConsumer vc, Set s, Plan p, float at, float gone) {
        ps.pushPose();
        ps.translate(p.x(), 0, p.z());
        ps.mulPose(Axis.YP.rotationDegrees(p.turn));
        Ground.cracks(ps, vc, 21, s.few ? 5 : 9, 1.1F * p.k, p.len * PX * p.k / 2 + 1.7F * p.k, part(s.t, at, at + 4), 0.16F * p.k * (1 - gone), s.light, (int) (230 * (1 - gone)) << 24 | 0x1E1712);
        ps.popPose();
        // The blow runs outwards over the ground.
        float k = (s.t - at) / 9;
        if (k > 0 && k < 1 && !s.few) Parts.arc(ps, vc, (1.6F + 3 * Flow.out(k)) * p.k, 0.16F * (1 - 0.6F * k), 0, 1, 40, s.light, (int) (170 * (1 - k)) << 24 | 0xF4E6CC);
    }

    /** The light from inside falls out of the doors in steps, and in the middle of it lies a long shadow. out: 0 to 1, how far, weak: how bright, shade: how dark that shadow is. */
    private static void beam(PoseStack ps, VertexConsumer vc, Set s, Plan p, float out, float weak, float shade) {
        float n = 5;
        if (out <= 0.02F) return;
        ps.pushPose();
        ps.translate(0, Ground.OVER + 0.004F, p.doorZ);
        ps.mulPose(Axis.YP.rotationDegrees(p.turn));
        for (int i = 0; i < n; i++) {
            float z = i * 10 * PX, w = (18 + 4 * i) * PX * out;
            int a = (int) (130 * out * weak * (1 - i / n) * (1 - i / n)) << 24;
            Parts.paint(ps, vc, -w, z, w, z, w, z + 10 * PX, -w, z + 10 * PX, Parts.BRIGHT, a | 0xFFE2A0);
        }
        ps.popPose();
        float dark = out * shade;
        if (dark <= 0.02F) return;
        ps.pushPose();
        ps.translate(s.doll.x, Ground.OVER + 0.008F, s.doll.z);
        ps.mulPose(Axis.YP.rotationDegrees(p.turn));
        int c = (int) (150 * dark) << 24 | 0x0A0806;
        Parts.paint(ps, vc, -5 * PX, 0, 5 * PX, 0, 5 * PX, 1.25F, -5 * PX, 1.25F, s.light, c);
        Parts.paint(ps, vc, -8 * PX, 1.25F, 8 * PX, 1.25F, 8 * PX, 2.2F, -8 * PX, 2.2F, s.light, c);
        Parts.paint(ps, vc, -5 * PX, 2.2F, 5 * PX, 2.2F, 5 * PX, 2.9F, -5 * PX, 2.9F, s.light, c);
        ps.popPose();
    }

    /** A hole with straight sides in the ceiling, as large as what comes through it, and the sky in it. */
    private static void ceiling(PoseStack ps, VertexConsumer vc, Set s, float halfX, float halfZ, float turn, float x, float z, float open) {
        if (open <= 0.03F) return;
        ps.pushPose();
        ps.translate(x, s.room.up(), z);
        ps.scale(1, -1, 1);
        float hx = halfX * open, hz = halfZ * open, a = turn * Mth.DEG_TO_RAD;
        Ground.Rim rim = r -> Math.min(hx / Math.max(1.0e-3F, Mth.abs(Mth.sin(r - a))), hz / Math.max(1.0e-3F, Mth.abs(Mth.cos(r - a))));
        Ground.hole(ps, vc, new Vector3f(s.flat ? s.eye.x : s.eye.x - x, s.flat ? -s.eye.y : s.room.up() - s.eye.y, s.flat ? s.eye.z : s.eye.z - z), s.flat, rim, 0.9F, Parts.BRIGHT,
                (down, bottom, angle, px, pz) -> bottom ? 0xFF8FC4F2 : 0xFF000000 | Parts.mix(0x5A4634, 0xA88A64, down));
        ps.popPose();
    }

    // ---- where the big things are -------------------------------------------------------------------

    /** The parcel of the basic scene comes down on its parachute, swings, plops, and jumps when somebody bumps. */
    private static float boxHigh(float t, Room room) {
        float from = room.roofed() ? room.up() + 0.1F : 5.4F;
        if (t < DOWN) return from * (1 - part(t, 0, DOWN) * (0.75F + 0.25F * part(t, 0, DOWN)));
        return hop(t, DOWN, DOWN + 4, 0.22F) + hop(t, BUMP, BUMP + 3, 0.16F) + hop(t, BUMP2, BUMP2 + 4, 0.34F);
    }

    /** The one that the container will fall on. */
    private static float parcelHigh(float t, Room room) {
        float from = room.roofed() ? room.up() + 0.1F : 5.5F;
        return t < LAID ? from * (1 - part(t, 0, LAID) * (0.75F + 0.25F * part(t, 0, LAID))) : hop(t, LAID, LAID + 4, 0.2F) + hop(t, 21, 25, 0.3F);
    }

    private static float spotX(Plan p) { return p.x() * (p.grand ? 0.45F : 1); }
    private static float spotZ(Plan p) { return p.grand ? -2.1F : p.z(); }

    private static float midX(float t, Plan p) { return p.x() * Mth.lerp(ease(t, TURNS, SLIPS), 0.5F, 1); }
    private static float midZ(float t, Plan p) { return p.z() + (p.grand ? 0.5F : 0) * (1 - ease(t, TURNS, SLIPS)); }

    /** Shows its side, turns the doors to the front, and shows the side once more when it leaves. */
    private static float turned(float t, Plan p) { return Mth.lerp(ease(t, TURNS, SLIPS) * (1 - ease(t, HOIST, HOIST + 11)), p.side, p.turn) + 3 * Mth.sin(t * 0.3F) * during(t, COMES, SLIPS, 6); }

    /** How high the bottom of the container is. */
    private static float high(float t, Plan p) {
        if (t < SLIPS) return p.hang + (p.top - p.hang) * (1 - Flow.out(part(t, COMES, HANGS))) + 0.1F * wobble(t, HANGS, 0.8F, 0.2F) * part(t, HANGS, HANGS + 2) + 0.12F * ease(t, SLIPS - 3, SLIPS);
        if (t < SLAM) { float k = part(t, SLIPS, SLAM); return (p.hang + 0.12F) * (1 - k * k); }
        if (t < HOIST) return (hop(t, SLAM, SLAM + 5, 0.22F) + hop(t, SLAM + 5, SLAM + 8, 0.06F)) * p.k + (p.grand ? 0 : rattle(t) * 0.1F) + hop(t, SHUT, SHUT + 3, 0.05F);
        return p.top * Flow.in(part(t, HOIST, AWAY));
    }

    /** In the small room: three times somebody inside runs against the doors. */
    private static float rattle(float t) { return hop(t, 42, 45, 0.7F) + hop(t, 46, 49, 1) + hop(t, 50, 54, 1.6F); }

    /** From the pose of the scene to the container: pixels, the middle of the doors at the origin, the body towards -z. */
    private static void container(PoseStack ps, float t, Plan p) {
        float swing = during(t, COMES, SLIPS + 2, 3) * 8 * Mth.cos((t - COMES) * 0.36F) * (float) Math.exp(-(t - COMES) * 0.07F) + 5 * Mth.sin((t - HOIST) * 0.5F) * part(t, HOIST, HOIST + 5);
        float squash = 0.1F * wobble(t, SLAM, 1.25F, 0.28F) - 0.05F * during(t, HOIST - 3, HOIST + 4, 2);
        // Whoever is stuck lifts its back end with every pull, and it jumps back when they come free.
        float works = during(t, 62, 73, 2) + during(t, 77, FREE + 1, 2), tilt = p.grand ? 0 : 5 * works * (0.5F + 0.5F * Mth.sin(t * 1.25F)) - 13 * hop(t, FREE, FREE + 7, 1) + 3 * wobble(t, FREE + 7, 1.3F, 0.3F) * (t > FREE + 7 ? 1 : 0);
        placed(ps, p, midX(t, p), high(t, p), midZ(t, p), swing + 2.2F * wobble(t, SLAM + 1, 1.1F, 0.22F), turned(t, p), tilt, squash, p.grand ? 0 : rattle(t) * 0.05F);
    }

    /** x, y, z: the middle of its bottom. roll: how far it swings on its hook, turn: to which side it looks, tilt: above 0 its back end is up, below 0 its front, all in degrees. squash: as with the figure, bulge: larger on all sides. */
    private static void placed(PoseStack ps, Plan p, float x, float y, float z, float roll, float turn, float tilt, float squash, float bulge) {
        float hook = 4 * p.k, half = p.len * PX * p.k / 2;
        ps.translate(x, y, z);
        ps.translate(0, hook, 0);
        ps.mulPose(Axis.ZP.rotationDegrees(roll));
        ps.translate(0, -hook, 0);
        ps.mulPose(Axis.YP.rotationDegrees(turn));
        if (tilt != 0) {
            ps.translate(0, 0, tilt > 0 ? half : -half);
            ps.mulPose(Axis.XP.rotationDegrees(tilt));
            ps.translate(0, 0, tilt > 0 ? -half : half);
        }
        ps.scale(1 + squash * 0.5F + bulge, 1 - squash, 1 + squash * 0.5F + bulge);
        ps.translate(0, 0, half);
    }

    // ---- what one could touch -----------------------------------------------------------------------

    @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
        // What comes through the ceiling is not there yet above it.
        if (s.room.roofed()) Cut.keep(ps, 0, -1, 0, -s.room.up());
        if (big) shipment(ps, vc, s); else parcel(ps, vc, s);
        Cut.off();
    }

    /** How far the kicking legs tilt the box, in degrees. */
    private static float rocks(float t) { return 11 * Mth.sin(t * 0.785F) * during(t, BURST + 2, CROUCH + 2, 3); }

    private void parcel(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, gone = ease(t, before + 12, before + 28);
        if (gone < 1) {
            ps.pushPose();
            // On the way down it hangs on its strings and swings round the cloth.
            float swing = 17 * Mth.sin(t * 0.42F + 0.6F) * (1 - part(t, DOWN - 5, DOWN));
            ps.translate(0, boxHigh(t, s.room), 0);
            around(ps, 2.4F, swing);
            float flat = 0.3F * wobble(t, DOWN, 1.2F, 0.3F) * (1 - part(t, BUMP - 1, BUMP)) - 0.12F * hop(t, BUMP, BUMP + 3, 1) - 0.2F * hop(t, BUMP2, BUMP2 + 4, 1) + 0.26F * during(t, BURST - 3, BURST, 1.5F) + 0.22F * during(t, CROUCH, JUMP + 1, 2);
            ps.mulPose(Axis.ZP.rotationDegrees(rocks(t)));
            ps.pushPose();
            ps.scale(1 + flat * 0.5F, 1 - flat, 1 + flat * 0.5F);
            float flaps = 118 * Flow.pop(part(t, BURST, BURST + 4)) + 14 * wobble(t, BURST + 3, 1.3F, 0.25F) * part(t, BURST + 3, BURST + 4), apart = t < FEET ? 0 : bang(t, FEET, FEET + 5);
            ps.scale(1 - gone, 1 - gone, 1 - gone);
            box(ps, vc, s, boxHigh(t, s.room) + 1 < s.room.up(), flaps, apart, hop(t, BUMP - 0.5F, BUMP + 3, 1), hop(t, BUMP2 - 0.5F, BUMP2 + 4, 1.5F));
            ps.popPose();
            // The cloth lies on the lid, however high that is.
            ps.translate(0, -14 * PX * flat * part(t, DOWN, DOWN + 6), 0);
            if (t < BURST) chute(ps, vc, s, part(t, DOWN, DOWN + 6));
            ps.popPose();
        }
        // The flaps throw the cloth away.
        float k = part(t, BURST, BURST + 10);
        if (t >= BURST && t < before + 20) {
            ps.pushPose();
            ps.translate(0.5F * k, 11 * PX * (1 - k) + 2 * PX * k + hop(t, BURST, BURST + 10, 1.3F), -1.35F * k);
            ps.mulPose(Axis.YP.rotationDegrees(70 * k));
            ps.mulPose(Axis.XP.rotationDegrees(-360 * k));
            float left = 1 - ease(t, before + 4, before + 18);
            ps.scale(left, left, left);
            ps.translate(0, -11 * PX, 0);
            chute(ps, vc, s, 1);
            ps.popPose();
        }
        nuts(ps, vc, s, BURST, s.few ? 8 : 18, 0.9F, 1.1F, 0, 0, before + 8);
        nuts(ps, vc, s, FEET, s.few ? 5 : 10, 0.2F, 0.45F, 0, 0, before + 10);
        crown(ps, vc, s);
    }

    /** Down like something heavy, and a small jump. 0 to 1 and back a little. */
    private static float bang(float t, float a, float b) { return 1 - drop(t, a, b, 0.09F); }

    /** Turned round a point that is so many blocks higher. */
    private static void around(PoseStack ps, float high, float roll) {
        ps.translate(0, high, 0);
        ps.mulPose(Axis.ZP.rotationDegrees(roll));
        ps.translate(0, -high, 0);
    }

    /** Boxes in pixels. */
    private static void px(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) {
        Parts.box(ps, vc, tex, x0 * unit, y0 * unit, z0 * unit, x1 * unit, y1 * unit, z1 * unit, light, rgb);
    }

    private static void to(PoseStack ps, float x, float y, float z) { ps.translate(x * unit, y * unit, z * unit); }

    /** Letters on a wall, their middle at x, z, everything in pixels. */
    private static void write(PoseStack ps, VertexConsumer vc, String text, float x, float z, float size, int light, int rgb) { Parts.write(ps, vc, text, x * unit, z * unit, size * unit, light, 0xFF000000 | rgb); }

    /**
     * The parcel, 16 wide and 14 high, standing on its head: that is what the arrows say. flaps: degrees, 0 shut. apart: 0 to 1, its sides lie down around it.
     * left, right: somebody inside pushes against that side.
     */
    private static void box(PoseStack ps, VertexConsumer vc, Set s, boolean shown, float flaps, float apart, float left, float right) { carton(ps, vc, s, shown, true, flaps, flaps, flaps, flaps, apart, left, right); }

    /** The same with a flap for each side: front, the left of the figure, back, right. over: it stands on its head, and it is taped. */
    private static void carton(PoseStack ps, VertexConsumer vc, Set s, boolean shown, boolean over, float flap0, float flap1, float flap2, float flap3, float apart, float left, float right) {
        int l = s.light;
        px(ps, vc, CARD, -7, 0, -7, 7, 1, 7, l, SHADE);
        for (int i = 0; i < 4; i++) {
            float w = i % 2 == 0 ? 8 : 7, push = i == 1 ? left : i == 3 ? right : 0;
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(i * 90));
            to(ps, 0, 0, 8);
            // They do not all fall at once.
            if (apart > 0) ps.mulPose(Axis.XP.rotationDegrees(90 * Math.min(1.1F, apart * (1 + 0.12F * i))));
            px(ps, vc, CARD, -w, 0, -1, w, 14, 0, l, PALE);
            if (push > 0.02F) px(ps, vc, CARD, -3, 5, 0, 3, 11, 3 * push, l, PALE);
            if (over && i % 2 == 0) px(ps, vc, Tex.WOOL, -1, 9, 0, 1, 14, 0.25F, l, TAPE);
            if (i == 0) print(ps, vc, s, shown, over);
            to(ps, 0, i % 2 == 0 ? 14 : 13, -1);
            // With a wall there the flap stays up.
            float free = i == 0 ? s.room.front() : i == 1 ? s.room.left() : i == 2 ? s.room.back() : s.room.right();
            ps.mulPose(Axis.XP.rotationDegrees(Mth.lerp(Math.min(1, apart), i == 0 ? flap0 : i == 1 ? flap1 : i == 2 ? flap2 : flap3, free < 1.9F ? 8 : 90)));
            px(ps, vc, CARD, -w + 1, -1, -7, w - 1, 0, 0, l, i % 2 == 0 ? PALE : SHADE);
            if (over && i % 2 == 0) px(ps, vc, Tex.WOOL, -1, 0, -7, 1, 0.25F, 0, l, TAPE);
            ps.popPose();
        }
    }

    /** Everything on it is upside down, because it is, if over. shown: letters are not cut off at a ceiling, so they come when all of it is under it. */
    private static void print(PoseStack ps, VertexConsumer vc, Set s, boolean shown, boolean over) {
        int l = s.light;
        ps.pushPose();
        to(ps, 0, over ? 7 : 5, 0);
        if (over) ps.mulPose(Axis.ZP.rotationDegrees(180));
        px(ps, vc, Tex.SNOW, -7, 0, 0, 1, 4, 0.25F, l, 0xFFFFFF);
        px(ps, vc, Tex.CONCRETE, -7, 4, 0, 1, 6, 0.25F, l, ORANGE);
        // An arrow for the side that should be up.
        px(ps, vc, Tex.CONCRETE, 4, 0, 0, 5, 6, 0.25F, l, RED);
        px(ps, vc, Tex.CONCRETE, 3, 4, 0, 6, 5, 0.3F, l, RED);
        if (over) px(ps, vc, Tex.CONCRETE, 2, 3, 0, 7, 4, 0.3F, l, RED);
        // The right way up a full head would look like a cross, so there it has two barbs.
        else for (int i = 0; i < 2; i++) px(ps, vc, Tex.CONCRETE, 2 + 4 * i, 2, 0, 3 + 4 * i, 4, 0.3F, l, RED);
        ps.mulPose(FRONT);
        to(ps, 0, 0.35F, 0);
        if (!shown) { ps.popPose(); return; }
        if (!s.few) write(ps, vc, s.name, 3, 2, Math.min(0.25F, 7 / (s.name.length() * 4 - 1F)), l, 0x3A3A40);
        write(ps, vc, "FRAGILE", 0, -3.5F, 0.5F, l, RED);
        ps.popPose();
    }

    /** Orange and white cloth over the box: a dome in steps. sunk: 0 in the wind, 1 lies on the lid like a hat. */
    private static void chute(PoseStack ps, VertexConsumer vc, Set s, float sunk) {
        int l = s.light;
        float down = Flow.smooth(sunk), w = Math.round(Mth.lerp(down, 16 + 0.6F * Mth.sin(s.t * 0.9F) * (1 - down), 10)), rim = Math.round(Mth.lerp(down, 5, 4)), step = Math.round(Mth.lerp(down, 2, 1)), third = Math.round(w * 0.375F);
        ps.pushPose();
        to(ps, 0, Mth.lerp(down, 31, 12), 0);
        if (sunk < 0.6F) for (int i = 0; i < 4; i++) {
            float x = (i % 2 == 0 ? 7 : -7) * unit, z = (i < 2 ? 7 : -7) * unit, y = (14 - Mth.lerp(down, 31, 12)) * unit, k = (w - 1) / 7;
            line(ps, vc, new Vector3f(x, y, z), new Vector3f(x * k, 0, z * k), 0.4F * unit, l, WHITE);
        }
        for (int i = 0; i < 4; i++) {
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(i * 90));
            // The rim hangs down, in three pieces on each side.
            float out = i % 2 == 0 ? w : w - 1;
            px(ps, vc, Tex.WOOL, -out, 4 - rim, w - 1, -third, 4, w, l, ORANGE);
            px(ps, vc, Tex.WOOL, -third, 4 - rim, w - 1, third, 4, w, l, WHITE);
            px(ps, vc, Tex.WOOL, third, 4 - rim, w - 1, out, 4, w, l, ORANGE);
            ps.popPose();
        }
        for (int i = 0; i < 3; i++) {
            float a = w - 1 - Math.round(w * 0.22F) * i, y = 4 + step * i;
            px(ps, vc, Tex.WOOL, -a, y, -a, -third, y + step, a, l, ORANGE);
            px(ps, vc, Tex.WOOL, -third, y, -a, third, y + step, a, l, WHITE);
            px(ps, vc, Tex.WOOL, third, y, -a, a, y + step, a, l, ORANGE);
        }
        ps.popPose();
    }

    /** A thin straight thing between two points. */
    private static void line(PoseStack ps, VertexConsumer vc, Vector3f a, Vector3f b, float half, int light, int rgb) {
        float long_ = a.distance(b);
        if (long_ < 0.01F) return;
        ps.pushPose();
        ps.translate(a.x, a.y, a.z);
        ps.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(b).sub(a).normalize()));
        Parts.box(ps, vc, Tex.WOOL, -half, 0, -half, half, long_, half, light, rgb);
        ps.popPose();
    }

    /** Packing peanuts: up out of the box, down in a bow, one jump, and there they lie. */
    private static void nuts(PoseStack ps, VertexConsumer vc, Set s, float at, int n, float up, float wide, float x, float z, float end) {
        float age = s.t - at;
        if (age <= 0) return;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            float life = 9 + 7 * b[2], k = Math.min(1, age / life), size = 1 - ease(s.t, end + 8 * b[5], end + 8 * b[5] + 5), start = up > 0.5F ? 0.8F : 0.15F;
            if (size < 0.05F) continue;
            boolean lens = Mth.cos(b[0]) > 0.7F;
            float reach = (0.25F + wide * b[1]) * (lens ? 0.7F : 1) * k, high = start * (1 - k * k) + 4 * k * (1 - k) * up * (0.6F + 0.8F * b[3]) + hop(age, life, life + 4, 0.14F);
            ps.pushPose();
            ps.translate(x + Mth.sin(b[0]) * (0.1F + reach), high + PX * 0.6F, z + Mth.cos(b[0]) * (0.1F + reach));
            ps.mulPose(Axis.YP.rotation(b[4] * 6 + k * 4));
            ps.mulPose(Axis.XP.rotation(Mth.TWO_PI * (b[5] > 0.5F ? 2 : 1) * k));
            nut(ps, vc, s.light, size);
            ps.popPose();
        }
    }

    private static void nut(PoseStack ps, VertexConsumer vc, int light, float size) {
        ps.scale(size, size, size);
        px(ps, vc, Tex.POWDER, -1.5F, -0.5F, -0.5F, 0.5F, 0.5F, 0.5F, light, NUT);
        px(ps, vc, Tex.POWDER, 0.5F, -0.5F, -0.5F, 1.5F, 1.5F, 0.5F, light, 0xE6DFCB);
    }

    /** One of them sits on the head and is shaken off. */
    private void crown(PoseStack ps, VertexConsumer vc, Set s) {
        float off = 57.5F;
        if (s.t < JUMP + 2 || s.t > before + 14) return;
        ps.pushPose();
        if (s.t < off) {
            s.doll.limb(ps, Skin.Limb.HEAD);
            ps.translate(0, 0.47F + 2 * PX + (s.t < FEET ? 0 : hop(s.t, FEET, FEET + 3, 0.12F)), 0);
        } else {
            float k = part(s.t, off, off + 9);
            ps.translate(-0.95F * k, (1.875F + 2 * PX) * (1 - k * k) + hop(s.t, off, off + 9, 0.3F) + PX + hop(s.t, off + 9, off + 13, 0.12F), 0.4F * k);
            ps.mulPose(Axis.ZP.rotationDegrees(500 * k));
        }
        nut(ps, vc, s.light, 2 * (1 - ease(s.t, before + 8, before + 14)));
        ps.popPose();
    }

    // ---- the shipment -------------------------------------------------------------------------------

    /**
     * What is going on in the container. a, b: how far its doors are open, degrees, a is the one with the bars in front. lamp: how far the lamp swings, on: does it shine, weak: how much one sees of that on the walls.
     * back: how bright it is behind whoever stands in it. jump: of the bricks, in pixels. lean: of the guns in the rack, degrees. high: over the ground. bars: how far each of the four handles is turned, degrees.
     */
    private record Load(float a, float b, float lamp, float on, float weak, float back, float jump, float lean, float high, float... bars) {
        /** How bright a side of the inside is: the lamp swings from one to the other. side: 1 the left one of the figure. */
        float lit(float side) { return on * (0.78F + 0.32F * side * Mth.sin(lamp * Mth.DEG_TO_RAD) / 0.45F * weak); }
    }

    private static Load load(float t, Plan p) {
        float[] bars = new float[4];
        for (int i = 0; i < 4; i++) bars[i] = 90 * Flow.pop(part(t, BARS + 2 * i, BARS + 3 + 2 * i)) * (1 - ease(t, SHUT, SHUT + 4));
        return new Load(door(t, p, true), door(t, p, false), 28 * Mth.sin((t - OPENS) * 0.39F) * (1 - 0.6F * ease(t, WALK, STOP)) + 24 * wobble(t, CRASH, 0.7F, 0.12F), part(t, OPENS + 5, OPENS + 7), 1 - 0.6F * ease(t, WALK + 8, STOP),
                ease(t, OPENS, OPENS + 5) * (1 - ease(t, WALK + 10, STOP)), hop(t, SLAM, SLAM + 5, 1.5F) + hop(t, CRASH, CRASH + 5, 2), 11 + 4 * wobble(t, SLAM, 1.4F, 0.15F) + 5 * wobble(t, CRASH, 1.4F, 0.15F), high(t, p), bars);
    }

    private void shipment(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        Plan p = Plan.of(s.room);
        victim(ps, vc, s, p);
        debris(ps, vc, s, p, SLAM, 112);
        if (t < COMES || t >= AWAY) return;
        ps.pushPose();
        container(ps, t, p);
        unit = p.k * PX;
        hull(ps, vc, s, p, load(t, p));
        unit = PX;
        ps.popPose();
        crane(ps, vc, s, p);
        if (p.grand) { thing(ps, vc, s, p); glasses(ps, vc, s); }
        else bonk(ps, vc, s);
    }

    /** The parcel that is in the way. Flat under the container, and up again as if nothing had happened when that is gone. */
    private void victim(PoseStack ps, VertexConsumer vc, Set s, Plan p) {
        float t = s.t, back = Flow.pop(part(t, AWAY - 2, AWAY + 4)), gone = ease(t, before + after - 8, before + after - 1);
        if (gone >= 1) return;
        ps.pushPose();
        // It has seen what hangs over it, and shivers.
        ps.translate(spotX(p) + 0.025F * Mth.sin(t * 4.4F) * during(t, 24, SLAM, 3), parcelHigh(t, s.room) * (t < SLAM ? 1 : 0), spotZ(p));
        around(ps, 2, t < LAID ? 15 * Mth.sin(t * 0.5F + 0.8F) * (1 - part(t, LAID - 4, LAID)) : 0);
        ps.scale(1 - gone, 1 - gone, 1 - gone);
        unit = p.grand ? PX : 0.625F * PX;
        float room = high(t, p) / (15 * unit), flat = t < SLIPS ? 0.3F * wobble(t, LAID, 1.2F, 0.3F) - 0.18F * hop(t, 21, 25, 1) : t < SLAM ? Mth.clamp(1 - room, 0, 0.93F) : 0.93F * (1 - back);
        ps.pushPose();
        ps.scale(1 + 0.35F * flat, 1 - flat, 1 + 0.35F * flat);
        if (t < SLAM || t > AWAY - 3) box(ps, vc, s, parcelHigh(t, s.room) + 1 < s.room.up(), 0, 0, hop(t, 20.5F, 25, 1.3F), 0);
        if (t > SLIPS && t < SLAM) chute(ps, vc, s, 1);
        ps.popPose();
        if (t <= SLIPS) chute(ps, vc, s, part(t, LAID, LAID + 5));
        unit = PX;
        ps.popPose();
        nuts(ps, vc, s, SLAM - 1, s.few ? 5 : 16, 0.45F, 2.6F * p.k, spotX(p), spotZ(p) + (p.grand ? 0.8F : 0.4F), before + 14);
    }

    /** Pieces of the ground jump up all around, and are gone after end. */
    private static void debris(PoseStack ps, VertexConsumer vc, Set s, Plan p, float at, float end) {
        float age = s.t - at;
        if (age <= 0 || s.t > end + 18) return;
        int n = s.few ? 7 : 26;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            float life = 10 + 8 * b[2], k = Math.min(1, age / life), size = (1 + (int) (2.2F * p.k * b[3])) * PX * (1 - ease(s.t, end + 10 * b[5], end + 8 + 10 * b[5]));
            if (size < 0.005F) continue;
            float a = b[0], hx = (1.4F + 1.5F * b[1] * Flow.out(k)) * p.k, hz = (p.len * PX / 2 + 0.2F + 1.5F * b[1] * Flow.out(k)) * p.k;
            ps.pushPose();
            ps.translate(p.x(), 0, p.z());
            ps.mulPose(Axis.YP.rotationDegrees(p.turn));
            ps.translate(Mth.sin(a) * hx, 4 * k * (1 - k) * (0.6F + 1.3F * b[4]) * p.k + hop(age, life, life + 4, 0.12F) + size * 0.7F, Mth.cos(a) * hz);
            ps.mulPose(Axis.YP.rotation(b[4] * 6 + 3 * k));
            ps.mulPose(Axis.XP.rotation(Mth.TWO_PI * k));
            Parts.cube(ps, vc, Tex.HERE, size, s.light, 0xFFFFFF);
            ps.popPose();
        }
    }

    /** How far the doors are open, in degrees. first: the one that has the bars in front. */
    private static float door(float t, Plan p, boolean first) {
        float from = first ? OPENS : OPENS + 4, to = first ? OPENS + 9 : OPENS + 13, wide = first ? 158 : 150, shut = first ? SHUT - 2 : SHUT;
        if (!p.grand) { from = BREAKS - 1; to = BREAKS + 2; wide = 128; }
        wide = Math.min(wide, p.wide);
        float open = p.grand ? ease(t, from, to) * wide + 9 * wobble(t, to, 0.9F, 0.22F) * part(t, to - 0.01F, to) : wide * Flow.pop(part(t, from, to)) + 16 * wobble(t, to, 1.2F, 0.2F) * part(t, to - 0.01F, to);
        float k = part(t, SHUTS, shut);
        return open * (1 - k * k) + hop(t, shut, shut + 3, 7);
    }

    /** Walls with ribs, corners of cast iron, two doors with their bars, the name on the side. All numbers are pixels: 40 wide, 40 high. */
    private static void hull(PoseStack ps, VertexConsumer vc, Set s, Plan p, Load now) {
        int l = s.light;
        float n = p.len, a = now.a, b = now.b;
        boolean open = Math.max(a, b) > 0.5F;
        Vector3f eye = eye(ps, s);
        px(ps, vc, Tex.SPRUCE, -19, 0, -n + 1, 19, 2, -1, l, 0xFFFFFF);
        px(ps, vc, SHEET, -19, 38, -n + 1, 19, 39, -1, l, STEEL);
        px(ps, vc, SHEET, -19, 2, -n + 1, 19, 38, -n + 2, l, STEEL);
        // Four posts, eight beams, eight corners.
        for (int i = 0; i < 2; i++) {
            float x = i == 0 ? -20 : 18, z = i == 0 ? -2 : -n;
            px(ps, vc, SHEET, x, 0, -n + 3, x + 2, 2, -3, l, EDGE);
            px(ps, vc, SHEET, x, 38, -n + 3, x + 2, 40, -3, l, EDGE);
            px(ps, vc, SHEET, -17, 0, z, 17, 2, z + 2, l, EDGE);
            px(ps, vc, SHEET, -17, 38, z, 17, 40, z + 2, l, EDGE);
            for (int j = 0; j < 2; j++) {
                float pz = j == 0 ? -2 : -n;
                px(ps, vc, SHEET, x, 3, pz, x + 2, 37, pz + 2, l, EDGE);
                for (int y = 0; y < 2; y++) px(ps, vc, Tex.IRON, i == 0 ? -20.25F : 17, y == 0 ? -0.1F : 37, j == 0 ? -3 : -n - 0.25F, i == 0 ? -17 : 20.25F, y == 0 ? 3 : 40.25F, j == 0 ? 0.25F : -n + 3, l, CAST);
            }
            px(ps, vc, SHEET, i == 0 ? -19 : 18, 2, -n + 2, i == 0 ? -18 : 19, 38, -2, l, STEEL);
            // Only the long side that one sees has its ribs and its letters.
            if (i == 0 ? eye.x < (s.flat ? 0 : -19 * unit) : eye.x > (s.flat ? 0 : 19 * unit)) side(ps, vc, s, p, now.high, i == 0 ? -1 : 1);
        }
        if (!s.few && (s.flat ? eye.y > 0 : eye.y > 39 * unit)) for (float z = -5; z > -n + 4; z -= s.few ? 8 : 4) px(ps, vc, SHEET, -18, 39, z - 2, 18, 40, z, l, RIB);
        if (open) cargo(ps, vc, s, p, now);
        leaf(ps, vc, s, p, -1, a, now.bars[0], now.bars[2]);
        leaf(ps, vc, s, p, 1, b, now.bars[1], now.bars[3]);
    }

    /** Where the one who looks is, in this pose. */
    private static Vector3f eye(PoseStack ps, Set s) {
        Matrix4f back = new Matrix4f(ps.last().pose()).invert();
        return s.flat ? back.transformDirection(new Vector3f(0, 0, 1)) : back.transformPosition(new Vector3f());
    }

    private static void side(PoseStack ps, VertexConsumer vc, Set s, Plan p, float high, int x) {
        int l = s.light;
        float n = p.len, in = 19 * x, out = 20 * x;
        for (float z = -4; z > -n + 4; z -= s.few ? 8 : 4) px(ps, vc, SHEET, Math.min(in, out), 2, z - 2, Math.max(in, out), 38, z, l, RIB);
        // A smooth strip along the bottom, in the colour of the vans that bring the parcels.
        px(ps, vc, Tex.CONCRETE, Math.min(in, out * 1.0125F), 3, -n + 3, Math.max(in, out * 1.0125F), 6, -3, l, ORANGE);
        ps.pushPose();
        to(ps, 20.1F * x, 0, -n / 2);
        ps.mulPose(x < 0 ? RIGHT : LEFT);
        // Letters of whole pixels, two if there is room.
        float count = s.name.length() * 4 - 1, size = count * 2 < n - 6 ? 2 : count < n - 5 ? 1 : (n - 5) / count;
        if (s.room.roofed() && high + 32 * unit > s.room.up()) { ps.popPose(); return; }
        write(ps, vc, s.name, 0, 25, size, l, 0xFFFFFF);
        String at = n > 62 ? "SK MONA  GATE 4" : "SK MONA";
        write(ps, vc, at, 0, 13, Math.min(1, (n - 6) / (at.length() * 4 - 1F)), l, 0xF2DCCB);
        ps.popPose();
    }

    /** One door. x: on which side its hinge is, open: degrees, bar0, bar1: how far its two handles are turned. */
    private static void leaf(PoseStack ps, VertexConsumer vc, Set s, Plan p, int x, float open, float bar0, float bar1) {
        int l = s.light;
        ps.pushPose();
        to(ps, 18 * x, 0, 0);
        ps.mulPose(Axis.YP.rotationDegrees(open * x));
        ps.scale(-x, 1, 1);
        // From here on the hinge is at 0 and the door goes to 18, whichever side it is.
        px(ps, vc, SHEET, 0, 2, -1, 17.95F, 38, 0, l, STEEL);
        if (!s.few) for (int i = 0; i < 3; i++) px(ps, vc, SHEET, 1, 4 + 11 * i, 0, 17, 13 + 11 * i, 0.5F, l, RIB);
        for (int i = 0; i < 2; i++) {
            float at = 4 + 8 * i, turn = i == 0 ? bar0 : bar1;
            px(ps, vc, Tex.IRON, at, 1, 0.5F, at + 1, 39, 1.5F, l, BAR);
            if (s.few) continue;
            ps.pushPose();
            to(ps, at + 0.5F, 15 + 2 * i, 1.5F);
            ps.mulPose(Axis.ZP.rotationDegrees(-turn));
            px(ps, vc, Tex.IRON, -0.5F, -0.5F, 0, 5.5F, 0.5F, 1, l, 0xFFFFFF);
            ps.popPose();
        }
        // On the inside hangs one more.
        if (open > 20 && p.grand) {
            ps.pushPose();
            to(ps, 6, 17, -3);
            ps.mulPose(Axis.YP.rotationDegrees(90));
            gun(ps, vc, Parts.lit(l, 9), 1, false);
            to(ps, 0, 5, 7);
            if (!s.few) gun(ps, vc, Parts.lit(l, 9), 1, false);
            ps.popPose();
        }
        ps.popPose();
    }

    private static int tone(int rgb, float lit) { return Parts.mix(BLACK, rgb, lit); }

    /** Everything that is in there: 18 to each side, the way in the middle stays free. */
    private static void cargo(PoseStack ps, VertexConsumer vc, Set s, Plan p, Load now) {
        float left = p.grand ? now.lit(1) : 0.8F, right = p.grand ? now.lit(-1) : 0.8F, mid = (left + right) / 2, deep = Math.min(p.len - 3, 43);
        int ll = Parts.lit(s.light, (int) (3 + 11 * left)), lr = Parts.lit(s.light, (int) (3 + 11 * right)), lm = Parts.lit(s.light, (int) (3 + 11 * mid));
        // Behind whoever stands there it is so bright that one only sees their outline.
        float back = p.grand ? now.back : 0;
        for (int i = 0; i < 2; i++) {
            // The further in, the more of that light is on the walls.
            float z0 = i == 0 ? -deep : -22, z1 = i == 0 ? -22 : -2, warm = back * (i == 0 ? 0.75F : 0.3F);
            px(ps, vc, SHEET, 17.5F, 2, z0, 18, 38, z1, ll, Parts.mix(tone(INSIDE, left), 0xF0A050, warm));
            px(ps, vc, SHEET, -18, 2, z0, -17.5F, 38, z1, lr, Parts.mix(tone(INSIDE, right), 0xF0A050, warm));
            px(ps, vc, SHEET, -18, 37.5F, z0, 18, 38, z1, lm, Parts.mix(tone(INSIDE, mid * 0.7F), 0xF0A050, warm));
        }
        Parts.airy = back > 0.05F;
        for (int i = 0; i < (back > 0.05F ? 3 : 1); i++) px(ps, vc, back > 0.05F ? Tex.SNOW : SHEET, -18 + 4 * i, 2 + 3 * i, -deep - 0.5F, 18 - 4 * i, 38 - 3 * i, -deep + 0.25F * i, back > 0.05F ? Parts.BRIGHT : lm,
                Parts.mix(tone(INSIDE, mid), i == 0 ? 0xFFC060 : i == 1 ? 0xFFDD90 : 0xFFF8E0, back));
        Parts.airy = false;
        bricks(ps, vc, s, now.jump, ll, left);
        if (!p.grand) return;
        crate(ps, vc, -18, 2, -17, 10, 9, 13, lr, right);
        for (int i = 0; i < (s.few ? 1 : 2); i++) {
            ps.pushPose();
            to(ps, -15.5F + 4.5F * i, 12.5F, -13);
            ps.mulPose(Axis.XP.rotationDegrees(62));
            gun(ps, vc, lr, right, false);
            ps.popPose();
        }
        rack(ps, vc, s, now.lean, lr, right);
        cash(ps, vc, ll, left);
        gold(ps, vc, lm, mid);
        bulb(ps, vc, s, now);
    }

    /** White bricks on a pallet, wrapped in tape. The one on top is torn, and it runs out of it. */
    private static void bricks(PoseStack ps, VertexConsumer vc, Set s, float jump, int light, float lit) {
        int white = tone(0xFFFFFF, lit);
        px(ps, vc, Tex.OAK, 8, 3, -18, 17.5F, 4, -3, light, white);
        for (int i = 0; i < 3; i++) px(ps, vc, Tex.OAK, 8, 2, -18 + 6 * i, 17.5F, 3, -15 + 6 * i, light, tone(0xC8C8C8, lit));
        int high = s.few ? 3 : 5;
        // White things look grey in the shade of a box, so these are lit like something that shines.
        Parts.airy = true;
        for (int y = 0; y < high; y++) for (int x = 0; x < 2; x++) {
            float off = (y * 2 + x) % 3 * 0.5F, x0 = 8 + 5 * x, y0 = 4 + 3 * y + jump * y * 0.3F;
            px(ps, vc, Tex.SNOW, x0, y0, -17 + off, x0 + 4.5F, y0 + 2.75F, -4 + off, light, tone((x + y) % 2 == 0 ? 0xFFFFFF : 0xD4DCE8, lit));
            if (!s.few) px(ps, vc, Tex.WOOL, x0 + 1.75F, y0 - 0.05F, -17.1F + off, x0 + 2.75F, y0 + 2.85F, -3.9F + off, light, tone(0xB08A5A, lit));
        }
        float top = 4 + 3 * high;
        px(ps, vc, Tex.SNOW, 9, top, -14, 14, top + 3, -8, light, white);
        px(ps, vc, Tex.SNOW, 9, top, -8, 13, top + 1, -5, light, white);
        px(ps, vc, Tex.SNOW, 10, top + 1, -8, 12, top + 2, -6, light, white);
        // On the floor there is a small heap already.
        px(ps, vc, Tex.SNOW, 7, 2, -4, 13, 3, -1, light, white);
        px(ps, vc, Tex.SNOW, 8, 3, -3, 11, 4, -1, light, white);
        for (int i = 0; i < (s.few ? 0 : 5); i++) {
            float k = (s.t * 0.09F + i * 0.2F) % 1, y = Mth.lerp(k * k, top, 4), x = 9 + i % 3;
            px(ps, vc, Tex.SNOW, x, y - 0.5F, -4.2F, x + 0.8F, y + 0.5F, -3.4F, light, white);
        }
        Parts.airy = false;
    }

    /** An open one with straw in it. */
    private static void crate(PoseStack ps, VertexConsumer vc, float x, float y, float z, float w, float h, float d, int light, float lit) {
        px(ps, vc, Tex.OAK, x + 1, y, z + 1, x + w - 1, y + h - 2, z + d - 1, light, tone(0xFFFFFF, lit));
        px(ps, vc, Tex.HAY, x + 1, y + h - 2, z + 1, x + w - 1, y + h - 1, z + d - 1, light, tone(0xFFFFFF, lit));
        for (int i = 0; i < 2; i++) {
            float at = y + (h - 2) * i;
            px(ps, vc, Tex.SPRUCE, x, at, z + d - 1, x + w, at + 2, z + d, light, tone(0xFFFFFF, lit));
            px(ps, vc, Tex.SPRUCE, x + w - 1, at, z, x + w, at + 2, z + d - 1, light, tone(0xFFFFFF, lit));
            px(ps, vc, Tex.SPRUCE, x + (w - 2) * i, y + 2, z + d - 1, x + (w - 2) * i + 2, y + h - 2, z + d, light, tone(0xE0E0E0, lit));
        }
    }

    /** Five in a row lean against the wall. */
    private static void rack(PoseStack ps, VertexConsumer vc, Set s, float lean, int light, float lit) {
        px(ps, vc, Tex.DARK_OAK, -17, 17, -40, -15, 18, -19, light, tone(0xFFFFFF, lit));
        px(ps, vc, Tex.DARK_OAK, -17, 2, -40, -12, 3, -19, light, tone(0xFFFFFF, lit));
        for (int i = 0; i < (s.few ? 2 : 5); i++) {
            ps.pushPose();
            to(ps, -14, 9.5F, -21.5F - 4 * i);
            ps.mulPose(Axis.ZP.rotationDegrees(lean));
            ps.mulPose(Axis.YP.rotationDegrees(-90));
            gun(ps, vc, light, lit, false);
            ps.popPose();
        }
    }

    /** Stacks of notes, each with its white band. */
    private static void cash(PoseStack ps, VertexConsumer vc, int light, float lit) {
        px(ps, vc, Tex.OAK, 8, 2, -40, 17.5F, 5, -21, light, tone(0xFFFFFF, lit));
        for (int i = 0; i < 6; i++) {
            float x = 8 + 5 * (i % 2), z = -26 - 6 * (i / 2), h = CASH_HIGH[i];
            px(ps, vc, Tex.WOOL, x, 5, z, x + 4.5F, 5 + h, z + 5, light, tone(i % 2 == 0 ? CASH : 0x458F5C, lit));
            px(ps, vc, Tex.CONCRETE, x + 1.5F, 5, z - 0.1F, x + 2.5F, 5.1F + h, z + 5.1F, light, tone(WHITE, lit));
        }
    }

    private static final int[] CASH_HIGH = {12, 17, 18, 22, 21, 24};

    private static void gold(PoseStack ps, VertexConsumer vc, int light, float lit) {
        px(ps, vc, Tex.OAK, -6, 2, -42, 6, 8, -33, light, tone(0xFFFFFF, lit));
        for (int row = 0; row < 3; row++) for (int i = 0; i < 3 - row; i++) {
            float x = -6 + 2 * row + 4 * i;
            px(ps, vc, Tex.GOLD, x, 8 + 3 * row, -41, x + 3.5F, 10.75F + 3 * row, -34, Parts.lit(light, 13), tone(0xFFFFFF, 0.25F + 0.75F * lit));
        }
    }

    private static void bulb(PoseStack ps, VertexConsumer vc, Set s, Load now) {
        ps.pushPose();
        to(ps, 0, 37.5F, -23);
        ps.mulPose(Axis.ZP.rotationDegrees(now.lamp));
        px(ps, vc, Tex.ANVIL, -0.5F, -4, -0.5F, 0.5F, 0, 0.5F, s.light, 0xFFFFFF);
        px(ps, vc, Tex.ANVIL, -3, -6, -3, 3, -4, 3, s.light, 0xFFFFFF);
        Parts.airy = true;
        px(ps, vc, Tex.SNOW, -2, -8, -2, 2, -6, 2, Parts.BRIGHT, Parts.mix(BLACK, 0xFFF0B0, now.on));
        Parts.airy = false;
        ps.popPose();
    }

    /** A gun of six boxes that points to +y, its hand grip at the origin and its underside to -z. */
    private static void gun(PoseStack ps, VertexConsumer vc, int light, float lit, boolean gold) {
        Tex metal = gold ? Tex.GOLD : Tex.CONCRETE, stock = Tex.DARK_OAK;
        int white = tone(0xFFFFFF, lit), steel = gold ? white : tone(DARK, lit);
        px(ps, vc, metal, -1, 0, -1, 1, 7, 2, light, steel);
        px(ps, vc, metal, -0.5F, 7, 0, 0.5F, 14, 1, light, gold ? white : tone(0x43474F, lit));
        px(ps, vc, stock, -1, 7, -1, 1, 10, 0, light, white);
        px(ps, vc, stock, -1, -7, -2, 1, 0, 1, light, white);
        px(ps, vc, metal, -0.5F, 3, -5, 0.5F, 5, -1, light, gold ? tone(0xE0C060, lit) : tone(0x202227, lit));
        px(ps, vc, metal, -0.5F, 13, 1, 0.5F, 14, 2, light, steel);
    }

    /** The golden one: on the shoulder, over the shoulder, and into the shipment. */
    private void thing(PoseStack ps, VertexConsumer vc, Set s, Plan p) {
        float t = s.t;
        if (t < OPENS || t > SHUT) return;
        int light = Parts.lit(s.light, 6);
        float seen = Mth.clamp((s.doll.tint & 255) / 255F * 1.1F, 0.06F, 1);
        if (t < THROWS) {
            ps.pushPose();
            hold(ps, s.doll);
            gun(ps, vc, light, seen, true);
            ps.popPose();
            return;
        }
        // From exactly where the hand let go of it.
        float k = part(t, THROWS, CRASH);
        if (k >= 1) return;
        Doll then = new Doll();
        boss(THROWS - 0.01F, p, then);
        PoseStack hand = new PoseStack();
        hold(hand, then);
        Vector3f a = hand.last().pose().getTranslation(new Vector3f());
        ps.pushPose();
        ps.translate(Mth.lerp(k, a.x, -0.9F), Mth.lerp(k, a.y, 1.0F) + hop(t, THROWS, CRASH, 0.35F), Mth.lerp(k, a.z, p.doorZ - 0.9F));
        ps.mulPose(Axis.XP.rotationDegrees(-430 * k));
        ps.mulPose(hand.last().pose().getUnnormalizedRotation(new Quaternionf()));
        gun(ps, vc, light, 1, true);
        ps.popPose();
    }

    /** In the right hand, back over the shoulder. */
    private static void hold(PoseStack ps, Doll d) {
        d.limb(ps, Skin.Limb.RIGHT_ARM);
        ps.translate(-1 * PX, -9.5F * PX, 3.2F * PX);
        ps.mulPose(Axis.XP.rotationDegrees(10));
        ps.mulPose(Axis.YP.rotationDegrees(180));
        to(ps, 0, 5, 0);
    }

    /** Black glasses. The nod ends in a flick of the chin, and they go the way of the other thing. */
    private void glasses(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, off = 101;
        if (t < OPENS || t > before + 12) return;
        ps.pushPose();
        if (t < off) {
            s.doll.limb(ps, Skin.Limb.HEAD);
        } else {
            float k = part(t, off, off + 8), left = 1 - ease(t, before + 6, before + 12);
            ps.translate(0.5F * k, 1.41F * (1 - k * k) + hop(t, off, off + 8, 0.75F) + hop(t, off + 8, off + 11, 0.1F), -0.75F * k);
            ps.mulPose(Axis.XP.rotationDegrees(-500 * k));
            ps.scale(left, left, left);
        }
        shades(ps, vc, s.light);
        // A glint runs over them when they come into the light, and at the stop.
        for (int i = 0; i < 2; i++) glint(ps, vc, part(t, i == 0 ? 80 : STOP + 1, i == 0 ? 85 : STOP + 6));
        ps.popPose();
    }

    /** At the neck, as they sit on the head. */
    private static void shades(PoseStack ps, VertexConsumer vc, int l) {
        int black = 0x15161B;
        px(ps, vc, Tex.CONCRETE, -4.5F, 3.6F, 4.4F, 4.5F, 4.6F, 5, l, black);
        px(ps, vc, Tex.CONCRETE, -3.8F, 2, 4.4F, -0.8F, 3.6F, 4.9F, l, black);
        px(ps, vc, Tex.CONCRETE, 0.8F, 2, 4.4F, 3.8F, 3.6F, 4.9F, l, black);
        for (int i = -1; i <= 1; i += 2) px(ps, vc, Tex.CONCRETE, i * 4.4F - 0.3F, 3.6F, -0.5F, i * 4.4F + 0.3F, 4.6F, 4.4F, l, black);
    }

    private static void glint(PoseStack ps, VertexConsumer vc, float k) { if (k > 0 && k < 1) px(ps, vc, Tex.CONCRETE, -4 + 7 * k, 2.6F, 4.9F, -3 + 7 * k, 4.4F, 5.1F, Parts.BRIGHT, 0xFFFFFF); }

    /** Small room: a gold bar comes out after them, a little late, and finds the head. */
    private void bonk(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        if (t < FREE + 1 || t > before + 22) return;
        float k = part(t, FREE + 1, BONK), j = part(t, BONK, BONK + 7), left = 1 - ease(t, before + 14, before + 22);
        ps.pushPose();
        if (t < BONK) ps.translate(0.1F * k, Mth.lerp(k, 0.7F, 1.95F) + hop(t, FREE + 1, BONK, Math.min(1, s.room.up() - 2.1F)), -0.5F * (1 - k));
        else ps.translate(0.1F + 0.75F * j, 1.95F * (1 - j * j) + hop(t, BONK, BONK + 7, 0.35F) + 1.2F * PX + hop(t, BONK + 7, BONK + 11, 0.15F), 0.35F * j);
        ps.mulPose(Axis.ZP.rotationDegrees(t < BONK ? 360 * k : -360 * j));
        ps.scale(left, left, left);
        px(ps, vc, Tex.GOLD, -3, -1, -1.5F, 3, 1, 1.5F, Parts.lit(s.light, 12), 0xFFFFFF);
        px(ps, vc, Tex.GOLD, -2, 1, -1, 2, 2, 1, Parts.lit(s.light, 12), 0xFFFFFF);
        ps.popPose();
    }

    /** The hook, its cable, and four chains to the corners of the roof. They go slack when it stands and tight before it leaves. */
    private static void crane(PoseStack ps, VertexConsumer vc, Set s, Plan p) {
        float t = s.t, slack = ease(t, SLAM - 1, SLAM + 3) * (1 - ease(t, HOIST - 4, HOIST - 1)), whip = wobble(t, SLAM + 1, 0.85F, 0.1F) * slack;
        PoseStack own = new PoseStack();
        container(own, t, p);
        cables(ps, vc, s, p, own.last().pose(), slack, whip);
    }

    /** m: where the container is. slack: 0 the chains are tight, 1 they hang. whip: they still swing. */
    private static void cables(PoseStack ps, VertexConsumer vc, Set s, Plan p, Matrix4f m, float slack, float whip) {
        float k = p.k * PX, roof = s.room.roofed() ? s.room.up() + 0.5F : 16;
        Vector3f hook = m.transformPosition(new Vector3f(2 * whip, 66 - 11 * slack - 5 * Math.max(0, whip), -p.len / 2 + 4 * whip).mul(k));
        for (int i = 0; i < 4; i++) {
            Vector3f to = m.transformPosition(new Vector3f(i % 2 == 0 ? 19 : -19, 40, i < 2 ? -1 : -p.len + 1).mul(k));
            chain(ps, vc, hook, to, slack * (0.32F + 0.2F * whip * (i % 2 == 0 ? 1 : -1)) * p.k, s.light);
        }
        ps.pushPose();
        ps.translate(hook.x, hook.y, hook.z);
        px(ps, vc, Tex.ANVIL, -1.5F, -2, -1.5F, 1.5F, 1, 1.5F, s.light, 0xFFFFFF);
        px(ps, vc, Tex.CONCRETE, -4, 1, -3, 4, 7, 3, s.light, 0xF2B41E);
        px(ps, vc, Tex.CONCRETE, -4.1F, 3, -3.1F, 4.1F, 5, 3.1F, s.light, DARK);
        chain(ps, vc, new Vector3f(0, 7 * PX, 0), new Vector3f(0, roof - hook.y, 0), 0, s.light);
        ps.popPose();
    }

    /** The chain of the game between two places. sag: how far its middle hangs down, in blocks. */
    private static void chain(PoseStack ps, VertexConsumer vc, Vector3f a, Vector3f b, float sag, int light) {
        int n = sag > 0.02F ? 4 : 1;
        Vector3f from = new Vector3f(), to = new Vector3f(), up = new Vector3f(0, 1, 0);
        for (int i = 0; i < n; i++) {
            bow(a, b, sag, (float) i / n, from);
            bow(a, b, sag, (i + 1F) / n, to);
            float long_ = from.distance(to) * 16;
            if (long_ < 0.1F) continue;
            ps.pushPose();
            ps.translate(from.x, from.y, from.z);
            ps.mulPose(new Quaternionf().rotationTo(up, to.sub(from).normalize()));
            // Two flat pictures across each other, as the game does it.
            for (int j = 0; j < 2; j++) {
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(45 + 90 * j));
                ps.translate((-1.5F - 3 * j) * PX, 0, 0);
                Parts.box(ps, vc, Tex.CHAIN, 3 * j * PX, 0, 0, (3 + 3 * j) * PX, long_ * PX, 0, light, 0xFFFFFF);
                ps.popPose();
            }
            ps.popPose();
        }
    }

    private static void bow(Vector3f a, Vector3f b, float sag, float k, Vector3f to) { b.lerp(a, 1 - k, to); to.y -= 4 * k * (1 - k) * sag; }

    // ---- dust, fog -----------------------------------------------------------------------------------

    @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
        if (!big) {
            puffs(ps, vc, s, DOWN, 16, 0, 0, 0.5F, 0.5F, 0.9F, 1);
            puffs(ps, vc, s, FEET, 14, 0, 0, 0.6F, 0.6F, 0.9F, 1);
            return;
        }
        Plan p = Plan.of(s.room);
        puffs(ps, vc, s, LAID, 10, spotX(p), spotZ(p), 0.5F, 0.5F, 0.7F, 0.9F);
        puffs(ps, vc, s, SLAM, 40, p.x(), p.z(), 1.3F * p.k, p.len * PX * p.k / 2, 2.8F * p.k, 1.2F + p.k);
        blast(ps, vc, s, p, SLAM);
        puffs(ps, vc, s, SLAM + 1, 40, p.x(), p.z(), 1.2F * p.k, p.len * PX * p.k / 2, 1.5F * p.k, 1.5F + p.k);
        puffs(ps, vc, s, SHUT, 14, 0, p.doorZ, 1.2F * p.k, 0.2F, 0.8F * p.k, 1);
        if (p.grand) { fog(ps, vc, s, p, during(s.t, OPENS + 2, SHUT + 6, 9)); powder(ps, vc, s, p, CRASH, 38); }
        else powder(ps, vc, s, p, BREAKS, 26);
    }

    /** The hit itself: along the lower edges it goes off like something that explodes. */
    private static void blast(PoseStack ps, VertexConsumer vc, Set s, Plan p, float at) {
        float age = s.t - at;
        if (age <= 0 || age > 13) return;
        ps.pushPose();
        ps.translate(p.x(), 0, p.z());
        ps.mulPose(Axis.YP.rotationDegrees(p.turn));
        float halfX = 1.35F * p.k, halfZ = (p.len / 2 + 2) * PX * p.k;
        for (int i = 0; i < 14; i += s.few ? 2 : 1) {
            float[] b = BITS[i + 20];
            // Five in front, five behind, the others at the sides.
            float life = (age - 2.5F * b[1]) / (8 + 3 * b[2]), x = i < 10 ? (i % 5 - 2) / 2F * halfX : i % 2 == 0 ? halfX : -halfX, z = i < 5 ? halfZ : i < 10 ? -halfZ : (i - 11.5F) / 2 * halfZ;
            if (life <= 0 || life >= 1) continue;
            float half = (0.45F + 0.3F * b[3]) * (0.4F + 0.6F * p.k);
            puff(ps, vc, Tex.BOOM, life, x * (1 + 0.35F * life), half * 0.7F + 0.3F * life, z * (1 + 0.12F * life), half, s.light, 0xFFF3E6C8);
        }
        ps.popPose();
    }

    /** Dust that is blown outwards from the edge of something. */
    private static void puffs(PoseStack ps, VertexConsumer vc, Set s, float at, int n, float x, float z, float halfX, float halfZ, float reach, float size) {
        float age = s.t - at;
        if (age <= 0 || age > 22) return;
        for (int i = 0; i < n; i += s.few ? 2 : 1) {
            float[] b = BITS[i];
            float k = age / (10 + 10 * b[2]);
            if (k >= 1) continue;
            float out = reach * Flow.out(k) * (0.5F + 0.6F * b[1]) * (Mth.cos(b[0]) > 0.7F ? 0.6F : 1), half = (size > 1.6F ? 0.25F : 0.19F) * (0.8F + 0.4F * b[3]);
            puff(ps, vc, Tex.PUFF, k, x + Mth.sin(b[0]) * (halfX + out), half + 0.45F * size * k * b[4], z + Mth.cos(b[0]) * (halfZ + out), half, s.light, 0xFF000000 | (i % 2 == 0 ? 0xD9C9A4 : 0xEFE6CE));
        }
    }

    private static void puff(PoseStack ps, VertexConsumer vc, Tex tex, float life, float x, float y, float z, float half, int light, int argb) {
        ps.pushPose();
        ps.translate(x, y, z);
        Parts.sprite(ps, vc, tex, life, half, light, argb);
        ps.popPose();
    }

    /** Low fog that rolls out of the doors along the floor. */
    private static void fog(PoseStack ps, VertexConsumer vc, Set s, Plan p, float there) {
        if (there <= 0.02F) return;
        ps.pushPose();
        ps.translate(0, 0, p.doorZ);
        ps.mulPose(Axis.YP.rotationDegrees(p.turn));
        for (int i = 0; i < BITS.length; i += s.few ? 3 : 1) {
            float[] b = BITS[i];
            float k = (b[1] + s.t * (0.018F + 0.012F * b[2])) % 1, z = -0.8F + 3.1F * k, half = b[3] < 0.4F ? 0.25F : 0.375F;
            puff(ps, vc, Tex.PUFF, 0.1F + 0.5F * k, (b[4] - 0.5F) * (1.9F + 1.6F * k), half * 0.75F, z, half, Parts.lit(s.light, 8), (int) (120 * there * Math.min(1, 5 * k) * Math.min(1, 4 - 4 * k)) << 24 | 0xF4F8FF);
        }
        ps.popPose();
    }

    /** A white cloud bursts out of the doors. */
    private static void powder(PoseStack ps, VertexConsumer vc, Set s, Plan p, float at, int n) {
        float age = s.t - at;
        if (age <= 0 || age > 18) return;
        for (int i = 0; i < n; i += s.few ? 2 : 1) {
            float[] b = BITS[i];
            float k = age / (6 + 7 * b[2]);
            if (k >= 1) continue;
            float out = Flow.out(k), half = (b[3] < 0.5F ? 0.25F : 0.31F) * (0.5F + 0.5F * p.k), x = (b[4] - 0.5F) * (1.7F + 1.3F * out) * p.k;
            puff(ps, vc, Tex.PUFF, k, x, (0.2F + (0.2F + 1.4F * b[1]) * (1 - k * k)) * p.k, p.doorZ - 0.7F * p.k + (0.7F + 1.2F * b[5]) * out * p.k, half, Parts.lit(s.light, 8), 0xFF000000 | (i % 3 == 0 ? 0xE4E8F0 : 0xFFFFFF));
        }
    }

    // ---- light ------------------------------------------------------------------------------------

    @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
        if (!big) return;
        Plan p = Plan.of(s.room);
        float t = s.t;
        if (p.grand) warm(ps, vc, p, ease(t, OPENS + 1, OPENS + 9) * (1 - ease(t, SHUTS, SHUT)), 1 - 0.75F * ease(t, WALK + 8, STOP), unit, strength);
    }

    /** The light in the container and before its doors. out: 0 to 1, how much of it comes out. behind: is there still nobody in front of it. */
    private static void warm(PoseStack ps, VertexConsumer vc, Plan p, float out, float behind, float unit, float strength) {
        float a = p.turn * Mth.DEG_TO_RAD;
        if (out <= 0.01F) return;
        ps.pushPose();
        ps.translate(-Mth.sin(a) * 2.2F, 1.3F, p.doorZ - Mth.cos(a) * 2.2F);
        Glow.add(ps, vc, unit * 1.9F, 0xFFD48A, 0.75F * out * behind * strength);
        ps.popPose();
        ps.pushPose();
        ps.translate(0, 0, p.doorZ + 0.9F);
        Glow.pool(ps, vc, 1.9F, 0xFFC870, 0.5F * out * behind * strength);
        ps.popPose();
    }

    // ---- what one hears -----------------------------------------------------------------------------

    @Override void sound(int t, Room room, Noise.At at) {
        if (!big) { parcelSound(t, at); return; }
        boolean grand = Plan.of(room).grand();
        if (t == 0) at.play(SoundEvents.PHANTOM_FLAP, 0.5F, 1.3F);
        if (t == LAID) at.play(SoundEvents.BARREL_CLOSE, 0.8F, 1);
        if (t == COMES + 2 || t == HANGS) at.play(SoundEvents.CHAIN_PLACE, 1, t == HANGS ? 0.5F : 0.7F);
        if (t == 21) at.play(SoundEvents.WOOL_HIT, 0.7F, 1.2F);
        if (t == SLIPS) at.play(SoundEvents.CHAIN_BREAK, 1, 0.6F);
        if (t == SLAM) { at.play(SoundEvents.GENERIC_EXPLODE, 0.6F, 0.6F); at.play(SoundEvents.ANVIL_LAND, 0.7F, 0.5F); }
        if (t == SLAM + 5) at.play(SoundEvents.CHAIN_FALL, 1, 0.7F);
        if (t == SHUT - 2) at.play(SoundEvents.IRON_DOOR_CLOSE, 0.9F, 0.7F);
        if (t == SHUT) { at.play(SoundEvents.IRON_DOOR_CLOSE, 1, 0.5F); at.play(SoundEvents.ANVIL_LAND, 0.3F, 0.8F); }
        if (t == HOIST - 3) at.play(SoundEvents.CHAIN_PLACE, 1, 0.6F);
        if (t == HOIST + 1) at.play(SoundEvents.PISTON_EXTEND, 0.7F, 0.5F);
        if (t == AWAY) at.play(SoundEvents.SLIME_BLOCK_PLACE, 0.6F, 1.4F);
        if (grand) walkSound(t, at); else stuckSound(t, at);
    }

    private static void parcelSound(int t, Noise.At at) {
        if (t == 0 || t == 7) at.play(SoundEvents.PHANTOM_FLAP, 0.6F, 1.2F);
        if (t == DOWN) { at.play(SoundEvents.BARREL_CLOSE, 0.9F, 0.7F); at.play(SoundEvents.WOOL_FALL, 1, 0.8F); }
        if (t == BUMP) at.play(SoundEvents.BARREL_CLOSE, 0.5F, 1.3F);
        if (t == BUMP2) at.play(SoundEvents.BARREL_CLOSE, 0.8F, 1.1F);
        if (t == BURST) { at.play(SoundEvents.BARREL_OPEN, 1, 1.2F); at.play(SoundEvents.CHICKEN_EGG, 1, 0.8F); }
        if (t == 33 || t == 37 || t == 41) at.play(SoundEvents.WOOL_HIT, 0.6F, 1.4F);
        if (t == JUMP) at.play(SoundEvents.SLIME_JUMP, 0.9F, 1.3F);
        if (t == FEET) { at.play(SoundEvents.PLAYER_SMALL_FALL, 1, 1); at.play(SoundEvents.BAMBOO_WOOD_TRAPDOOR_CLOSE, 0.9F, 0.8F); }
        if (t == 58) at.play(SoundEvents.CHICKEN_EGG, 0.5F, 1.8F);
    }

    private static void walkSound(int t, Noise.At at) {
        if (t == BARS || t == BARS + 4) at.play(SoundEvents.IRON_TRAPDOOR_OPEN, 0.9F, t == BARS ? 0.6F : 0.7F);
        if (t == OPENS) at.play(SoundEvents.IRON_DOOR_OPEN, 1, 0.5F);
        if (t == OPENS + 4) at.play(SoundEvents.IRON_DOOR_OPEN, 0.8F, 0.6F);
        if (t == OPENS + 6) at.play(SoundEvents.COPPER_BULB_TURN_ON, 1, 0.7F);
        if (t == 53 || t == 61 || t == 69) at.play(SoundEvents.CHAIN_STEP, 0.4F, 0.7F);
        if (t == WALK + 6 || t == WALK + 13 || t == WALK + 20 || t == STOP - 1) at.play(SoundEvents.NETHERITE_BLOCK_STEP, 0.8F, 0.6F);
        if (t == THROWS) at.play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.5F, 0.8F);
        if (t == CRASH) { at.play(SoundEvents.CHAIN_BREAK, 0.8F, 0.9F); at.play(SoundEvents.POWDER_SNOW_BREAK, 1, 0.7F); }
    }

    private static void stuckSound(int t, Noise.At at) {
        if (t == 42 || t == 46 || t == 50) at.play(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.6F + (t - 42) * 0.05F, 1.1F);
        if (t == BREAKS) { at.play(SoundEvents.IRON_DOOR_OPEN, 1, 0.8F); at.play(SoundEvents.POWDER_SNOW_BREAK, 1, 0.9F); }
        if (t == 63 || t == 68 || t == 78 || t == 81) at.play(SoundEvents.SLIME_BLOCK_STEP, 0.8F, 1.1F);
        if (t == FREE) at.play(SoundEvents.CHICKEN_EGG, 1, 0.6F);
        if (t == LANDS) at.play(SoundEvents.PLAYER_SMALL_FALL, 1, 1);
        if (t == BONK) at.play(SoundEvents.ANVIL_LAND, 0.2F, 2);
    }

    // ---- the way out --------------------------------------------------------------------------------

    /** Where the open parcel lands: behind the figure, or at the side with the most room. turn: how far the figure turns to have its back to it, degrees. */
    private record Spot(float x, float z, float turn) {
        private static final float FAR = 1.2F, NEEDS = 0.55F;

        static Spot of(Room r) {
            float side = Math.max(r.left(), r.right());
            if (r.back() >= FAR + NEEDS || r.back() >= side && r.back() >= Math.min(1, r.front())) return new Spot(0, -way(r.back()), 0);
            if (side >= Math.min(1, r.front())) return r.left() >= r.right() ? new Spot(way(side), 0, -90) : new Spot(-way(side), 0, 90);
            return new Spot(0, way(r.front()), 180);
        }

        private static float way(float has) { return Mth.clamp(has - NEEDS, 0.3F, FAR); }
    }

    /** Posts themselves: an open parcel drops in, a look at it, over backwards and in, hands first. The flaps clap shut, the tape goes across, and off it goes. */
    private final class Posted extends Exit {
        /** The parcel comes and lands, the figure leaps and is in it up to the hips; three strokes with the legs, and the last one takes it all the way down. */
        private static final int FALLS = 3, HITS = 8, LEAPS = 19, IN = 27;
        private static final float STROKE = 30.5F, STROKE2 = 33.3F, STROKE3 = 36;
        /** The flaps are shut at `before`; then the tape, the breath before it goes off, and off. */
        private static final float TAPES = 43, TAPED = 45, SHOT = 48;

        Posted() { super(SceneParcel.this, 42, 26); }

        @Override float far() { return SceneParcel.this.far(); }

        @Override float wide() { return SceneParcel.this.wide(); }

        // ---- the figure

        @Override void figure(float t, Room room, Doll d) {
            Spot p = Spot.of(room);
            d.gone = t >= before - 0.1F;
            if (t < LEAPS) waits(t, p, d); else dives(t, room, p, d);
        }

        /** The thud lifts them off the ground, a look over the shoulder, up on the toes like somebody on a diving board, and down for the leap. */
        private static void waits(float t, Spot p, Doll d) {
            float looks = during(t, HITS + 0.5F, 14.5F, 2.6F), tall = during(t, 12.5F, 17, 2), low = ease(t, 15.5F, LEAPS - 0.4F), starts = during(t, HITS, HITS + 5, 2);
            // To the side where it is.
            float side = p.turn < 0 ? -1 : p.turn > 90 ? 0 : 1;
            d.yaw = p.turn * ease(t, 12, LEAPS) - 28 * looks * side;
            d.st.headYaw = 66 * looks * side;
            d.st.headPitch = 18 * looks - 12 * tall + 14 * low;
            d.y = hop(t, HITS, HITS + 4, 0.17F) + 0.04F * tall;
            d.squash(0.3F * low - 0.07F * tall);
            d.st.lift = d.st.leftOut = 40 * starts + 158 * tall;
            d.st.rightSwing = d.st.leftSwing = swung(p) * low;
        }

        /** How far the arms go back for the leap: not into the box where that is close. */
        private static float swung(Spot p) { return 58 * Mth.clamp((Math.abs(p.x) + Math.abs(p.z) - 0.55F) / 0.6F, 0.1F, 1); }

        /** Over backwards, straight down into the box, and then every stroke of the legs takes them a bit deeper. */
        private static void dives(float t, Room room, Spot p, Doll d) {
            float k = part(t, LEAPS, IN), small = Mth.clamp((room.up() - 0.95F) / 1.875F, 0.6F, 1), up = part(t, LEAPS, LEAPS + 1.5F);
            // Under a low ceiling they make themselves short for the moment on top.
            float tall = Mth.lerp(up, 0.7F, 1) + 0.14F * Mth.sin(part(k, 0.05F, 0.6F) * Mth.PI) * small - (1 - small) * (ease(k, 0.1F, 0.4F) - ease(k, 0.75F, 1));
            float high = (0.09F + HALF_TALL * small) / 0.91F, in = ease(k, 0.05F, 0.72F), deep = deep(t);
            float middle = Mth.lerp(k, HALF_TALL * 0.7F, 0.92F) + 4 * k * (1 - k) * high - 0.13F * hop(t, IN, IN + 3, 1) - deep, rock = rock(t);
            d.sx = Mth.lerp(ease(k, 0.2F, 0.75F), Mth.lerp(up, 1.18F, 1), 0.8F);
            d.sz = Mth.lerp(up, 1.18F, 1);
            d.sy = tall;
            d.pivot = HALF_TALL * tall;
            d.yaw = p.turn;
            d.pitch = -180 * ease(k, 0.02F, 0.7F);
            // Whoever is in the box leans with it.
            float lean = -middle * Mth.sin(rock * Mth.DEG_TO_RAD), a = p.turn * Mth.DEG_TO_RAD;
            d.roll = -rock;
            d.x = p.x * in + lean * Mth.cos(a);
            d.z = p.z * in - lean * Mth.sin(a);
            d.y = middle - d.pivot;
            d.st.rightSwing = d.st.leftSwing = swung(p) * (1 - part(t, LEAPS, LEAPS + 1.6F));
            d.st.lift = d.st.leftOut = 172 * ease(t, LEAPS, LEAPS + 2.5F);
            d.st.headPitch = 14 * (1 - up) - 22 * during(t, LEAPS + 1, IN, 3);
            // First they kick because it is tight in there, then they swim.
            float kick = during(t, IN - 1, STROKE - 1, 1.5F), air = Mth.sin(part(k, 0.1F, 0.95F) * Mth.PI);
            d.st.rightLeg = 40 * Mth.sin(t * 2.1F) * kick - 26 * air;
            d.st.leftLeg = -40 * Mth.sin(t * 2.1F) * kick + 10 * air;
            d.st.rightApart = d.st.leftApart = 18 * kick + 42 * (open(t, STROKE) + open(t, STROKE2) + open(t, STROKE3)) + 3;
        }

        private static final float HALF_TALL = 0.9375F;

        /** The legs open slowly and snap together. */
        private static float open(float t, float at) { return ease(t, at - 2, at - 0.5F) * (1 - part(t, at - 0.3F, at + 0.5F)); }

        /** How much deeper than up to the hips. */
        private static float deep(float t) { return 0.17F * Flow.pop(part(t, STROKE - 0.3F, STROKE + 1.4F)) + 0.17F * Flow.pop(part(t, STROKE2 - 0.3F, STROKE2 + 1.4F)) + 0.86F * ease(t, STROKE3 - 0.3F, STROKE3 + 1.7F); }

        @Override void cut(PoseStack ps, Set s) {
            // Head and arms are longer than the box is deep.
            if (s.t > LEAPS + 2) Cut.keep(ps, 0, 1, 0, 0.04F);
            if (s.room.roofed()) Cut.keep(ps, 0, -1, 0, -s.room.up());
        }

        // ---- the parcel

        /** How far the kicking legs tilt it, degrees. */
        private static float rock(float t) { return 9 * Mth.sin(t * 1.05F) * during(t, IN, STROKE, 2) + 7 * hop(t, STROKE, STROKE + 2.6F, 1) - 7 * hop(t, STROKE2, STROKE2 + 2.4F, 1); }

        private static float over(float t, Room room) {
            float from = room.roofed() ? room.up() + 0.1F : 5.6F, k = part(t, FALLS, HITS);
            if (t < HITS) return from * (1 - k * k);
            if (t < SHOT) return hop(t, HITS, HITS + 4, 0.3F) + hop(t, HITS + 4, HITS + 6.5F, 0.07F) + hop(t, IN + 0.5F, IN + 4, 0.08F);
            return 0.7F * (t - SHOT) + 0.65F * (t - SHOT) * (t - SHOT);
        }

        /** When each flap begins to fall: front, left, back, right. The last one is shut at `before`. */
        private static final float[] CLAPS = {40, 37.4F, 39.1F, 38.3F};

        private static float flap(float t, int i, Spot p, float free) {
            // The one in front lies further back, or it would hide the legs. The one next to the figure stands up until there is nobody in its way.
            boolean near = Math.abs(p.x) + Math.abs(p.z) < 1.15F && i == (p.turn == 0 ? 0 : p.turn > 90 ? 2 : p.turn > 0 ? 1 : 3);
            float open = (free < 1.1F ? 92 : near ? Mth.lerp(ease(t, LEAPS + 2, IN), 84, 152) : i == 0 ? 152 : 124) * (0.45F + 0.55F * Flow.pop(part(t, HITS, HITS + 3))) + 13 * wobble(t, HITS + 3, 1.3F, 0.25F) * part(t, HITS + 3, HITS + 4) * (1 - part(t, IN - 4, IN - 2));
            open += 12 * wobble(t, IN, 1.4F, 0.4F) * part(t, IN - 0.01F, IN) - 34 * ease(t, STROKE3, STROKE3 + 1.6F) * (1 - part(t, CLAPS[i] - 1, CLAPS[i]) * 1.3F);
            float k = part(t, CLAPS[i], CLAPS[i] + 2);
            return open * (1 - k * k) + hop(t, CLAPS[i] + 2, CLAPS[i] + 3.6F, 9);
        }

        private float squash(float t) {
            float flat = 0.3F * wobble(t, HITS, 1.2F, 0.3F) * (1 - part(t, IN - 3, IN - 1)) + 0.2F * wobble(t, IN, 1.3F, 0.4F) * part(t, IN - 0.01F, IN) + 0.12F * (hop(t, STROKE, STROKE + 2, 1) + hop(t, STROKE2, STROKE2 + 2, 1)) - 0.1F * hop(t, STROKE3 + 0.5F, STROKE3 + 3, 1);
            for (float c : CLAPS) flat += 0.07F * hop(t, c + 1.8F, c + 3.4F, 1);
            flat += 0.14F * hop(t, TAPES + 1.2F, TAPES + 3, 1);
            if (t < SHOT) return flat + ease(t, TAPED - 0.5F, SHOT - 0.8F) * (0.42F + 0.02F * Mth.sin(t * 5.3F));
            return -0.4F * (1 - part(t, SHOT + 1.5F, SHOT + 5));
        }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            Spot p = Spot.of(s.room);
            if (s.room.roofed()) Cut.keep(ps, 0, -1, 0, -s.room.up());
            float high = over(t, s.room);
            if (t > FALLS && t < SHOT + 6) {
                ps.pushPose();
                ps.translate(p.x, high, p.z);
                ps.mulPose(Axis.YP.rotationDegrees(p.turn));
                ps.mulPose(Axis.ZP.rotationDegrees(rock(t) + 16 * (1 - part(t, FALLS, HITS)) - 7 * hop(t, HITS, HITS + 4, 1)));
                ps.mulPose(Axis.YP.rotationDegrees(-p.turn));
                float flat = squash(t);
                ps.scale(1 + flat * 0.5F, 1 - flat, 1 + flat * 0.5F);
                carton(ps, vc, s, high + 1 < s.room.up(), false, flap(t, 0, p, s.room.front() - p.z), flap(t, 1, p, s.room.left() - p.x), flap(t, 2, p, s.room.back() + p.z), flap(t, 3, p, s.room.right() + p.x), 0, 0, 0);
                tape(ps, vc, s, part(t, TAPES, TAPES + 1.8F));
                ps.popPose();
            }
            nuts(ps, vc, s, HITS, s.few ? 3 : 7, 0.6F, 0.6F, p.x, p.z, before + 4);
            nuts(ps, vc, s, IN, s.few ? 7 : 16, 0.9F, 0.9F, p.x, p.z, before + 6);
            nuts(ps, vc, s, SHOT, s.few ? 3 : 8, 0.55F, 0.5F, p.x, p.z, before + 10);
            Cut.off();
            slip(ps, vc, s, p);
        }

        /** The label comes off with the speed, and sails down when everything else is gone. */
        private void slip(PoseStack ps, VertexConsumer vc, Set s, Spot p) {
            float k = part(s.t, SHOT + 1, SHOT + 13), left = 1 - ease(s.t, before + 21, before + after - 1);
            if (k <= 0 || left < 0.05F) return;
            float sways = Mth.sin(k * 9) * (1 - k), high = Math.min(2.3F, s.room.up() - 0.3F);
            ps.pushPose();
            ps.translate(p.x + 0.3F * k + 0.35F * sways, high * (1 - k) + 0.1F * Math.abs(sways) + 0.5F * PX, p.z + 0.62F * k);
            ps.mulPose(Axis.YP.rotationDegrees(24));
            ps.mulPose(Axis.ZP.rotationDegrees(-38 * Mth.cos(k * 9) * (1 - k)));
            ps.mulPose(Axis.XP.rotationDegrees(24 * (1 - k)));
            ps.scale(left, left, left);
            px(ps, vc, Tex.SNOW, -4, -0.25F, -1, 4, 0.25F, 3, s.light, 0xFFFFFF);
            px(ps, vc, Tex.CONCRETE, -4, -0.25F, -3, 4, 0.25F, -1, s.light, ORANGE);
            ps.popPose();
        }

        /** From the back edge over the lid and down the front, k: 0 to 1, behind the roll it comes from. */
        private static void tape(PoseStack ps, VertexConsumer vc, Set s, float k) {
            if (k <= 0) return;
            float z = Mth.lerp(Math.min(1, k / 0.65F), -8, 8), down = 5 * part(k, 0.65F, 1);
            px(ps, vc, Tex.WOOL, -1.5F, 9, -8.25F, 1.5F, 14.25F, -8, s.light, TAPE);
            px(ps, vc, Tex.WOOL, -1.5F, 14, -8, 1.5F, 14.25F, z, s.light, TAPE);
            if (down > 0) px(ps, vc, Tex.WOOL, -1.5F, 14.25F - down, 8, 1.5F, 14.25F, 8.25F, s.light, TAPE);
            if (k >= 1) return;
            ps.pushPose();
            to(ps, 0, down > 0 ? 14 - down : 16.25F, down > 0 ? 10.25F : z);
            ps.mulPose(Axis.XP.rotationDegrees(520 * k));
            px(ps, vc, Tex.WOOL, -1.5F, -2, -2, 1.5F, 2, 2, s.light, TAPE);
            px(ps, vc, CARD, -2, -1, -1, 2, 1, 1, s.light, SHADE);
            ps.popPose();
        }

        // ---- the rest

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, high = over(t, s.room);
            Spot p = Spot.of(s.room);
            if (s.room.roofed()) ceiling(ps, vc, s, 0.75F, 0.75F, 0, p.x, p.z, Flow.pop(part(t, 0, 3)) * (1 - ease(t, HITS, HITS + 6)) + Flow.pop(part(t, TAPED - 1, TAPED + 2)) * (1 - ease(t, SHOT + 4, SHOT + 11)));
            if (t > FALLS - 1 && t < SHOT + 6) Ground.shadow(ps, vc, p.x, p.z, 0.72F, 0.72F, high, s.light);
            if (t < IN) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.42F * (1 - part(t, IN - 2, IN)), 0.42F * (1 - part(t, IN - 2, IN)), Math.max(0, s.doll.y), s.light);
            float k = (t - SHOT) / 8;
            if (k <= 0 || k >= 1 || s.few) return;
            ps.pushPose();
            ps.translate(p.x, 0, p.z);
            Parts.arc(ps, vc, 0.5F + 1.5F * Flow.out(k), 0.1F * (1 - 0.6F * k), 0, 1, 40, s.light, (int) (170 * (1 - k)) << 24 | 0xF4E6CC);
            ps.popPose();
        }

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            Spot p = Spot.of(s.room);
            float t = s.t;
            puffs(ps, vc, s, HITS, 14, p.x, p.z, 0.5F, 0.5F, 0.8F, 1);
            puffs(ps, vc, s, before - 0.2F, 8, p.x, p.z, 0.45F, 0.45F, 0.35F, 2.2F);
            puffs(ps, vc, s, SHOT, 22, p.x, p.z, 0.3F, 0.3F, 1.3F, 1);
            // Little clouds stay where it has been.
            for (int i = 0; i < 12; i += s.few ? 2 : 1) {
                float when = SHOT + 0.35F * i, k = (t - when) / 11, y = over(when, s.room) + 0.1F;
                if (k > 0 && k < 1 && y < s.room.up() - 0.2F) puff(ps, vc, Tex.PUFF, k, p.x + 0.3F * (BITS[i][1] - 0.5F), y, p.z + 0.3F * (BITS[i][2] - 0.5F), 0.2F + 0.1F * BITS[i][3], s.light, 0xFFF6F2E8);
            }
        }

        @Override void camera(float t, Room room, Cam c) {
            Spot p = Spot.of(room);
            float there = ease(t, 10, IN), up = during(t, LEAPS - 1, IN + 1, 4), low = during(t, IN - 2, SHOT, 6), after = ease(t, SHOT - 1, SHOT + 6);
            c.x = 0.5F * p.x * there;
            c.z = 0.5F * p.z * there;
            c.y = 0.25F * up - 0.35F * low + (room.roofed() ? 0.2F : 0.9F) * after;
            c.near = 1 + 0.05F * up - 0.2F * low + 0.14F * after;
            c.shake = shaken(t, HITS, 0.05F, 0.5F) + shaken(t, IN, 0.05F, 0.5F) + shaken(t, before, 0.03F, 0.6F) + shaken(t, SHOT, 0.08F, 0.4F);
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == FALLS) at.play(SoundEvents.PHANTOM_FLAP, 0.4F, 1.5F);
            if (t == HITS) { at.play(SoundEvents.BARREL_CLOSE, 0.9F, 0.8F); at.play(SoundEvents.WOOL_FALL, 1, 0.8F); }
            if (t == LEAPS) at.play(SoundEvents.SLIME_JUMP, 0.9F, 1.2F);
            if (t == IN) { at.play(SoundEvents.BARREL_OPEN, 1, 1.1F); at.play(SoundEvents.CHICKEN_EGG, 1, 0.7F); }
            if (t == 30 || t == 33) at.play(SoundEvents.WOOL_HIT, 0.8F, t == 30 ? 1.1F : 1.3F);
            if (t == 36) at.play(SoundEvents.CHICKEN_EGG, 0.9F, 1.5F);
            if (t >= 39 && t <= 42) at.play(SoundEvents.BAMBOO_WOOD_TRAPDOOR_CLOSE, 0.8F, 0.8F + 0.12F * (t - 39));
            if (t == 43) at.play(SoundEvents.WOOL_BREAK, 0.8F, 1.8F);
            if (t == 45) at.play(SoundEvents.HONEY_BLOCK_PLACE, 0.9F, 1.4F);
            if (t == SHOT) { at.play(SoundEvents.SLIME_JUMP, 1, 0.7F); at.play(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.8F, 1.2F); }
        }
    }

    /** Leaves like a boss: the container slams down behind them, they do not even blink, walk in, one nod in the dark, and it is hoisted away. Where it is too small for that they are stuffed in. */
    private final class Shipped extends Exit {
        /** It falls and hits, the glasses land on the nose, the turn, the walk, the turn to the lens, the nod. */
        private static final int DROPS = 2, HITS = 8, NOSE = 15, GOES = 20, THERE = 36, NODS = 43;
        /** The doors begin to close, are shut at `before`; the chains are tight, it lifts and shows its side, and is off. */
        private static final int CLOSES = 46, LIFTS = 55, OFF = 63, OUT = 74;
        /** In a small room: head first, stuck, and each door hits once. */
        private static final int DIVES = 20, STUCK = 25, KICK = 34, KICK2 = 40;

        Shipped() { super(SceneParcel.this, 52, 28); }

        /** Until the name on its side has been read. */
        @Override int last() { return 15; }

        @Override float far() { return SceneParcel.this.far(); }

        @Override float wide() { return SceneParcel.this.wide(); }

        // ---- the figure

        @Override void figure(float t, Room room, Doll d) {
            Plan p = Plan.of(room);
            if (p.grand) strolls(t, p, d); else squeezes(t, room, d);
            d.gone = t >= before - 0.1F;
        }

        /** Three steps into the light and one nod out of it. */
        private static void strolls(float t, Plan p, Doll d) {
            // The blow lifts them off the ground, stiff as they are. That is all.
            d.y = hop(t, HITS, HITS + 3.5F, 0.09F);
            d.st.headPitch = 13 * hit(t, NOSE, 1.1F, 0.4F) + 27 * during(t, NODS, NODS + 6, 2.6F);
            float a = p.turn * Mth.DEG_TO_RAD, x1 = -Mth.sin(a), z1 = p.doorZ - Mth.cos(a), length = (float) Math.hypot(x1, z1), heading = (float) Math.toDegrees(Math.atan2(Math.abs(x1), z1)) - 360;
            float turns = ease(t, GOES - 5, GOES + 0.5F), back = ease(t, THERE - 1, NODS - 1), k = part(t, GOES, THERE), way = Mth.lerp(0.5F, k, k * k * (3 - 2 * k)), s = 3 * way, beat = Mth.PI * s, walks = during(t, GOES - 1, THERE + 2, 4);
            d.st.headYaw = 46 * during(t, GOES - 6, GOES + 2, 3.5F) - 40 * during(t, THERE - 2, NODS - 1, 3.5F);
            d.yaw = heading * turns * (1 - back);
            d.pitch = -5 * walks;
            float was = d.y, turned = d.yaw * Mth.DEG_TO_RAD, gone = 1 - walk(d, s, 3, length, 4) / length, hip = d.x;
            // The hip goes to the left of the figure, wherever that is.
            d.x = x1 * gone + hip * Mth.cos(turned);
            d.z = z1 * gone - hip * Mth.sin(turned);
            d.y += was + 2 * PX * (1 - Flow.smooth((d.z - p.doorZ + 0.05F) / 0.4F));
            d.st.headPitch += 4 * walks;
            d.st.headTilt = -0.7F * d.roll;
            d.st.lift = d.st.leftOut = 9 * ease(t, 1, 6);
            d.st.leftSwing = -22 * Mth.sin(beat - 0.4F) * walks;
            // The right hand gets the golden one out of the crate and puts it on the shoulder.
            float takes = during(t, THERE - 1, THERE + 4, 2.5F), holds = ease(t, THERE + 2, THERE + 6);
            d.st.rightSwing = 20 * Mth.sin(beat - 0.4F) * walks - 50 * takes * (1 - holds) - 68 * holds;
            d.st.lift += 20 * takes * (1 - holds);
            float seen = Math.max(ease(d.z, p.doorZ - 0.5F, p.doorZ + 0.45F), 0.35F * during(t, NODS - 4, NODS, 2));
            d.tint = Parts.mix(0x040406, 0xFFFFFF, seen);
        }

        /** A look at the small thing, a look into the lens, a hop back for the run-up, and head first into it, as far as it goes. The rest is done by the doors. */
        private static void squeezes(float t, Room room, Doll d) {
            float back = Mth.clamp(room.front() - 0.5F, 0.3F, 0.7F);
            d.pivot = 0.75F;
            if (t < DIVES) {
                float looks = during(t, HITS + 1, 15, 2.6F), shrugs = during(t, 13, 18, 2), low = ease(t, 16.5F, DIVES - 0.3F);
                d.pivot = 0;
                d.yaw = -28 * looks - 180 * ease(t, 14.5F, DIVES);
                d.st.headYaw = 66 * looks;
                d.st.headPitch = 26 * looks;
                d.st.headTilt = 13 * shrugs;
                d.y = hop(t, HITS, HITS + 3.5F, 0.12F) + hop(t, 14.5F, 18.5F, 0.16F);
                d.z = back * ease(t, 14.5F, 18.5F);
                d.squash(0.26F * low);
                d.st.lift = d.st.leftOut = 46 * shrugs + 24 * during(t, HITS, HITS + 5, 2);
                d.st.rightSwing = d.st.leftSwing = 50 * low;
                return;
            }
            float k = part(t, DIVES, STUCK), up = part(t, DIVES, DIVES + 1.5F), works = during(t, STUCK, CLOSES + 1, 2), kick = Mth.sin(t * 1.5F) * works, hits = hop(t, KICK, KICK + 3, 1) + hop(t, KICK2, KICK2 + 3, 1);
            float in = 0.3F * Flow.pop(part(t, KICK, KICK + 1.8F)) + 0.3F * Flow.pop(part(t, KICK2, KICK2 + 1.8F)) + 0.4F * ease(t, CLOSES - 2, CLOSES + 2.5F);
            d.yaw = -180 + 5 * Mth.sin(t * 0.8F) * works;
            d.pitch = 90 * ease(k, 0, 0.55F) + 4 * kick;
            d.sy = Mth.lerp(up, 0.74F, 1) + 0.12F * Mth.sin(k * Mth.PI) - 0.2F * hits;
            d.sx = d.sz = Mth.lerp(up, 1.156F, 1);
            d.y = -0.13F * k + hop(t, DIVES, STUCK, 0.2F) + 0.02F * kick;
            // First level, then in, or the head would go through the roof of it.
            d.z = Mth.lerp(k * k * k, back, -0.44F) - in;
            d.st.lift = d.st.leftOut = 168 * ease(k, 0.1F, 0.6F);
            d.st.rightSwing = d.st.leftSwing = 50 * (1 - up);
            d.st.rightLeg = 40 * Mth.sin(t * 1.5F) * works - 20 * hits;
            d.st.leftLeg = -40 * Mth.sin(t * 1.5F) * works - 20 * hits;
            d.st.rightApart = d.st.leftApart = 8 * works + 16 * hits;
        }

        @Override void cut(PoseStack ps, Set s) {
            Plan p = Plan.of(s.room);
            // The small one is not as long as whoever is in it.
            if (!p.grand && s.t > DIVES + 1) Cut.keep(ps, 0, 0, 1, p.doorZ - (p.len - 2) * PX * p.k);
        }

        // ---- the container

        private float over(float t, Plan p) {
            float k = part(t, DROPS, HITS), low = Math.min(p.hang, 0.9F);
            if (t < HITS) return p.top * (1 - k * k);
            if (t < LIFTS) return (hop(t, HITS, HITS + 5, 0.22F) + hop(t, HITS + 5, HITS + 8, 0.06F)) * p.k + hop(t, before, before + 2.5F, 0.06F);
            return low * Flow.pop(part(t, LIFTS, LIFTS + 6)) + (p.top - low) * Flow.in(part(t, OFF, OUT));
        }

        /** 0: its doors look to the front, 1: one reads its side. */
        private static float shows(float t) { return ease(t, LIFTS, LIFTS + 6); }

        private float midX(float t, Plan p) { return p.x() * Mth.lerp(shows(t), 1, 0.5F); }

        private float midZ(float t, Plan p) { return p.z() + (p.grand ? 0.5F : 0) * shows(t); }

        private float faces(float t, Plan p) { return Mth.lerp(shows(t), p.turn, p.side) + 7 * Mth.sin((t - LIFTS - 5) * 0.45F) * (float) Math.exp(-(t - LIFTS - 5) * 0.12F) * part(t, LIFTS + 4, LIFTS + 7); }

        private void puts(PoseStack ps, float t, Plan p) {
            float squash = 0.1F * wobble(t, HITS, 1.25F, 0.28F) + 0.05F * wobble(t, before, 1.4F, 0.5F) - 0.06F * during(t, LIFTS - 2, LIFTS + 4, 2);
            float roll = 5 * (1 - part(t, DROPS, HITS)) + 2.2F * wobble(t, HITS + 1, 1.1F, 0.22F) + 4 * Mth.sin((t - LIFTS) * 0.5F) * part(t, LIFTS, LIFTS + 5);
            float tilt = p.grand ? 0 : 4 * Mth.sin(t * 1.5F) * during(t, STUCK, CLOSES, 2) - 11 * hop(t, KICK, KICK + 4, 1) - 11 * hop(t, KICK2, KICK2 + 4, 1);
            placed(ps, p, midX(t, p), over(t, p), midZ(t, p), roll, faces(t, p), tilt, squash, 0);
        }

        /** The doors swing while it is still in the air. In the small room each of them hits the legs once before both are shut. */
        private float opened(float t, Plan p, boolean first) {
            float to = first ? HITS + 3 : HITS + 5, wide = Math.min(p.grand ? first ? 158 : 150 : 128, p.wide), k = part(t, CLOSES, first ? before - 1.5F : before), hit = first ? KICK : KICK2;
            float open = wide * (0.12F + 0.88F * ease(t, DROPS, to)) + 10 * wobble(t, to, 0.9F, 0.22F) * part(t, to - 0.01F, to);
            if (!p.grand) open *= 1 - 0.62F * ease(t, hit - 2, hit) * (1 - ease(t, hit + 0.5F, hit + 4));
            return open * (1 - k * k) + hop(t, first ? before - 1.5F : before, first ? before + 1 : before + 2, 6);
        }

        private Load inside(float t, Plan p) {
            float[] bars = new float[4];
            for (int i = 0; i < 4; i++) bars[i] = 90 * (1 - Flow.pop(part(t, before + 0.3F + 0.5F * i, before + 1.8F + 0.5F * i)));
            float lamp = 30 * Mth.sin((t - HITS) * 0.42F) * part(t, HITS, HITS + 2);
            return new Load(opened(t, p, true), opened(t, p, false), lamp, 1, 1, 1, hop(t, HITS, HITS + 5, 1.5F), 11 + 4 * wobble(t, HITS, 1.4F, 0.15F), over(t, p), bars);
        }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            Plan p = Plan.of(s.room);
            if (s.room.roofed()) Cut.keep(ps, 0, -1, 0, -s.room.up());
            debris(ps, vc, s, p, HITS, before + 2);
            if (t >= DROPS && t < OUT) {
                PoseStack own = new PoseStack();
                puts(own, t, p);
                ps.pushPose();
                puts(ps, t, p);
                unit = p.k * PX;
                hull(ps, vc, s, p, inside(t, p));
                unit = PX;
                ps.popPose();
                float slack = ease(t, HITS - 1, HITS + 3) * (1 - ease(t, before, LIFTS - 1));
                cables(ps, vc, s, p, own.last().pose(), slack, wobble(t, HITS + 1, 0.85F, 0.1F) * slack);
            }
            if (p.grand && !s.doll.gone) { golden(ps, vc, s, p); worn(ps, vc, s, p); }
            Cut.off();
        }

        /** It lies on the crate until somebody takes it. */
        private void golden(PoseStack ps, VertexConsumer vc, Set s, Plan p) {
            float t = s.t, k = ease(t, THERE + 1, THERE + 4);
            if (t < DROPS + 1) return;
            PoseStack lies = new PoseStack(), held = new PoseStack();
            puts(lies, t, p);
            to(lies, -12.5F, 13, -11);
            lies.mulPose(Axis.YP.rotationDegrees(-14));
            lies.mulPose(Axis.XP.rotationDegrees(84));
            hold(held, s.doll);
            Matrix4f a = lies.last().pose(), b = held.last().pose();
            Vector3f at = a.getTranslation(new Vector3f()).lerp(b.getTranslation(new Vector3f()), k);
            ps.pushPose();
            ps.translate(at.x, at.y + 0.25F * Mth.sin(k * Mth.PI), at.z);
            ps.mulPose(a.getUnnormalizedRotation(new Quaternionf()).slerp(b.getUnnormalizedRotation(new Quaternionf()), k));
            gun(ps, vc, Parts.lit(s.light, 9), Mth.lerp(k, 1, 0.8F), true);
            ps.popPose();
        }

        /** The black glasses come flying out of the doors, over the head, and land where they belong. */
        private void worn(PoseStack ps, VertexConsumer vc, Set s, Plan p) {
            float t = s.t, k = part(t, HITS + 1, NOSE);
            if (k <= 0) return;
            ps.pushPose();
            if (k < 1) {
                ps.translate(0.1F * (1 - k), Mth.lerp(k, 0.9F, 1.41F) + hop(t, HITS + 1, NOSE, 1.05F), (p.doorZ - 0.6F) * (1 - k));
                ps.mulPose(Axis.XP.rotationDegrees(-720 * (1 - k)));
            } else {
                s.doll.limb(ps, Skin.Limb.HEAD);
                to(ps, 0, 1.2F * hop(t, NOSE, NOSE + 3, 1), 0);
            }
            shades(ps, vc, s.light);
            glint(ps, vc, part(t, NOSE + 0.5F, NOSE + 5));
            glint(ps, vc, part(t, NODS + 2.5F, NODS + 6.5F));
            ps.popPose();
        }

        // ---- the rest

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, high = over(t, Plan.of(s.room));
            Plan p = Plan.of(s.room);
            if (s.room.roofed()) ceiling(ps, vc, s, 1.45F * p.k, (p.len / 2 + 4) * PX * p.k, faces(t, p), midX(t, p), midZ(t, p), Flow.pop(part(t, 0, 3)) * (1 - ease(t, HITS + 4, HITS + 12)) + Flow.pop(part(t, LIFTS, LIFTS + 5)) * (1 - ease(t, OUT - 1, OUT + 5)));
            if (t > DROPS && t < OUT) {
                ps.pushPose();
                ps.translate(midX(t, p), 0.004F, midZ(t, p));
                ps.mulPose(Axis.YP.rotationDegrees(faces(t, p)));
                Ground.shadow(ps, vc, 0, 0, 1.45F * p.k, (p.len / 2 + 5) * PX * p.k, Math.min(high, 5.4F), s.light);
                ps.popPose();
            }
            if (t >= HITS) broken(ps, vc, s, p, HITS, part(t, before + 12, before + after - 1));
            if (p.grand && !s.few) beam(ps, vc, s, p, shining(t), 1, ease(t, GOES, THERE));
            if (!s.doll.gone) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.4F, 0.4F, Math.max(0, s.doll.y), s.light);
        }

        /** How much light comes out of the doors. */
        private float shining(float t) { return ease(t, HITS - 1, HITS + 6) * (1 - ease(t, CLOSES, before)); }

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            Plan p = Plan.of(s.room);
            puffs(ps, vc, s, HITS, 40, p.x(), p.z(), 1.3F * p.k, p.len * PX * p.k / 2, 2.8F * p.k, 1.2F + p.k);
            blast(ps, vc, s, p, HITS);
            puffs(ps, vc, s, HITS + 1, 40, p.x(), p.z(), 1.2F * p.k, p.len * PX * p.k / 2, 1.5F * p.k, 1.5F + p.k);
            puffs(ps, vc, s, before - 0.2F, 16, 0, p.doorZ, 1.2F * p.k, 0.2F, 0.8F * p.k, 1);
            puffs(ps, vc, s, LIFTS, 22, p.x(), p.z(), 1.2F * p.k, p.len * PX * p.k / 2, 1.2F * p.k, 1);
            if (p.grand) fog(ps, vc, s, p, during(s.t, HITS, before + 5, 7));
        }

        @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
            Plan p = Plan.of(s.room);
            if (p.grand) warm(ps, vc, p, shining(s.t), 1 - 0.3F * ease(s.t, THERE - 6, THERE), unit, strength);
        }

        @Override void camera(float t, Room room, Cam c) {
            boolean grand = Plan.of(room).grand();
            float in = ease(t, GOES, THERE + 2) * (1 - ease(t, before - 1, LIFTS + 4)), away = ease(t, before - 1, LIFTS + 5), off = ease(t, OFF, OUT);
            if (grand) {
                c.y = 0.2F * in + 0.75F * away + 0.8F * off;
                c.z = -1.5F * in - 1.6F * away;
                c.x = 0.1F * in;
                c.near = 1 + 0.08F * during(t, DROPS + 1, GOES, 5) - 0.3F * in + 0.2F * away;
            } else {
                c.y = -0.5F * during(t, HITS - 2, before + 3, 8) - 0.05F * away;
                c.z = -0.4F * in - 0.5F * away;
                c.near = 1 - 0.29F * ease(t, HITS, HITS + 12) + 0.03F * away;
            }
            c.shake = shaken(t, HITS, 0.22F, 0.25F) + shaken(t, before, 0.07F, 0.4F) + (grand ? 0 : shaken(t, KICK, 0.05F, 0.5F) + shaken(t, KICK2, 0.06F, 0.5F));
        }

        @Override void sound(int t, Room room, Noise.At at) {
            boolean grand = Plan.of(room).grand();
            if (t == DROPS) at.play(SoundEvents.CHAIN_BREAK, 0.8F, 0.6F);
            if (t == HITS) { at.play(SoundEvents.GENERIC_EXPLODE, 0.6F, 0.6F); at.play(SoundEvents.ANVIL_LAND, 0.7F, 0.5F); }
            if (t == HITS + 3) at.play(SoundEvents.IRON_DOOR_OPEN, 0.9F, 0.5F);
            if (t == HITS + 5) at.play(SoundEvents.CHAIN_FALL, 0.8F, 0.7F);
            if (t == before - 2) at.play(SoundEvents.IRON_DOOR_CLOSE, 0.9F, 0.7F);
            if (t == before) { at.play(SoundEvents.IRON_DOOR_CLOSE, 1, 0.5F); at.play(SoundEvents.ANVIL_LAND, 0.3F, 0.8F); }
            if (t == before + 2) at.play(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.9F, 0.7F);
            if (t == LIFTS - 1) at.play(SoundEvents.CHAIN_PLACE, 1, 0.6F);
            if (t == LIFTS + 1) at.play(SoundEvents.PISTON_EXTEND, 0.7F, 0.5F);
            if (grand) {
                if (t == NOSE) at.play(SoundEvents.ARMOR_EQUIP_CHAIN, 0.8F, 1.6F);
                if (t == GOES + 4 || t == GOES + 9 || t == GOES + 13 || t == THERE - 1) at.play(SoundEvents.NETHERITE_BLOCK_STEP, 0.8F, 0.6F);
                if (t == THERE + 3) at.play(SoundEvents.ARMOR_EQUIP_GOLD, 1, 0.8F);
                return;
            }
            if (t == DIVES) at.play(SoundEvents.SLIME_JUMP, 0.8F, 1.2F);
            if (t == STUCK) at.play(SoundEvents.SLIME_BLOCK_STEP, 0.9F, 0.9F);
            if (t == KICK || t == KICK2) { at.play(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.9F, 1.1F); at.play(SoundEvents.CHICKEN_EGG, 0.8F, t == KICK ? 0.9F : 1.1F); }
        }
    }

    // ---- the picture in the shop ----------------------------------------------------------------------

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {
        float a = Math.max(0, t);
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(16));
        ps.mulPose(Axis.YP.rotationDegrees(big ? 26 : -28));
        if (big) chest(ps, vc, a); else legs(ps, vc, a);
        ps.popPose();
    }

    /** The box with two legs that stick out of it. */
    private static void legs(PoseStack ps, VertexConsumer vc, float t) {
        int l = Parts.BRIGHT;
        ps.scale(0.56F, 0.56F, 0.56F);
        to(ps, 0, -14, 0);
        px(ps, vc, CARD, -8, 0, -7, 8, 12, 7, l, PALE);
        px(ps, vc, Tex.WOOL, -1, 6, 7, 1, 12, 7.25F, l, TAPE);
        px(ps, vc, Tex.CONCRETE, -7, 3, 7, -2, 6, 7.25F, l, WHITE);
        px(ps, vc, Tex.CONCRETE, -7, 6, 7, -2, 8, 7.25F, l, ORANGE);
        px(ps, vc, Tex.CONCRETE, 4, 2, 7, 5, 10, 7.25F, l, RED);
        px(ps, vc, Tex.CONCRETE, 2, 5, 7, 7, 6, 7.3F, l, RED);
        px(ps, vc, Tex.CONCRETE, 3, 4, 7, 6, 5, 7.3F, l, RED);
        for (int i = -1; i <= 1; i += 2) {
            ps.pushPose();
            to(ps, 8 * i, 12, 0);
            ps.mulPose(Axis.ZP.rotationDegrees(-28 * i));
            px(ps, vc, CARD, i < 0 ? -6 : 0, -1, -7, i < 0 ? 0 : 6, 0, 7, l, SHADE);
            ps.popPose();
            ps.pushPose();
            to(ps, 2.6F * i, 11, 0);
            ps.mulPose(Axis.ZP.rotationDegrees(-17 * i));
            ps.mulPose(Axis.XP.rotationDegrees(16 * i * Mth.sin(t * 0.5F)));
            px(ps, vc, Tex.WOOL, -2, 0, -2, 2, 11, 2, l, 0x3F62B8);
            px(ps, vc, Tex.WOOL, -2.25F, 11, -2.25F, 2.25F, 15, 2.25F, l, 0x5A5F6E);
            ps.popPose();
        }
    }

    /** The container with its doors open, and what shines out of it. */
    private static void chest(PoseStack ps, VertexConsumer vc, float t) {
        int l = Parts.BRIGHT;
        ps.scale(0.5F, 0.5F, 0.5F);
        to(ps, 0, -10, 6);
        px(ps, vc, SHEET, -8, 0, -20, 8, 2, 0, l, EDGE);
        px(ps, vc, SHEET, -8, 16, -20, 8, 18, 0, l, EDGE);
        px(ps, vc, SHEET, -8, 2, -20, -7, 16, 0, l, STEEL);
        px(ps, vc, SHEET, 7, 2, -20, 8, 16, 0, l, STEEL);
        for (int i = 0; i < 4; i++) px(ps, vc, SHEET, -9, 2, -18 + 5 * i, -8, 16, -16 + 5 * i, l, RIB);
        Parts.airy = true;
        px(ps, vc, Tex.GLOWSTONE, -7, 2, -12, 7, 16, -11, l, Parts.mix(0xE8E8E8, 0xFFFFFF, 0.5F + 0.5F * Mth.sin(t * 0.3F)));
        Parts.airy = false;
        for (int i = 0; i < 3; i++) px(ps, vc, Tex.GOLD, i == 2 ? -4 : -6 + 4 * i, i == 2 ? 5 : 2, -5, i == 2 ? -0.5F : -2.5F + 4 * i, i == 2 ? 8 : 5, -1, l, 0xFFFFFF);
        px(ps, vc, Tex.WOOL, 3, 2, -5, 7, 9, -1, l, CASH);
        px(ps, vc, Tex.CONCRETE, 4, 2, -5.1F, 5, 9.1F, -0.9F, l, WHITE);
        for (int i = -1; i <= 1; i += 2) {
            ps.pushPose();
            to(ps, 8 * i, 0, 0);
            ps.mulPose(Axis.YP.rotationDegrees((118 + 4 * Mth.sin(t * 0.2F)) * i));
            px(ps, vc, SHEET, i < 0 ? 0 : -8, 1, -1, i < 0 ? 8 : 0, 17, 0, l, STEEL);
            px(ps, vc, Tex.IRON, i < 0 ? 3 : -4, 1, 0, i < 0 ? 4 : -3, 17, 1, l, BAR);
            ps.popPose();
        }
    }
}
