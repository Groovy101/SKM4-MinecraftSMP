package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Digs itself out of the ground like a mole; the upgrade climbs out of a burning pit and does not even look back. */
final class SceneCrawl extends Scene {
    private final boolean big;

    /** The first hand breaks through and pats the ground three times, the second one slaps down, the head pops up. */
    private static final int BURST = 9, PAT = 16, SECOND = 25, SLAP = 28, HEAD = 31;
    /** Ducks, shoots out, lands, shakes itself. */
    private static final int DUCK = 42, HEAVE = 46, LAND = 54, SHAKE = 56, SHOOK = 64;

    /** The same hand looks out, pulls back, the ground cracks, breaks and falls in. */
    private static final int POKE = 4, BACK = 11, CRACK = 15, BREAK = 23;
    /** Two hands on the rim, the head, the push, the foot on the ground, standing. */
    private static final int GRAB = 39, GRAB2 = 44, PEER = 46, PUSH = 54, FOOT = 64, STOOD = 72;
    /** Three heavy steps, the pit shuts, and a last flame is trodden out. */
    private static final int STEP = 77, STEP2 = 83, CLOSE = 87, SLAM = 91, LICK = 93;

    SceneCrawl(boolean big) {
        super(big ? "hellgate" : "crawl", big ? 103 : 68, big ? 36 : 28);
        this.big = big;
        out = big ? new Embrace() : new Plunge();
    }

    private final Scene out;

    @Override Scene exit() { return out; }

    private static final int HOT = 0xFF6A1A;
    /** Where the hole of the mole is. */
    private static final float DUG = -0.95F;
    /** From the feet to the shoulder and to the hip, and how long an arm is. A leg is as long as the hip is high. */
    private static final float SHOULDER = 1.29F, HIP = 0.7F, ARM = 0.59F, PIXEL = 0.9375F / 16;

    /** The numbers of 48 pieces: direction, reach, height, size, spin, and one more. Always the same ones. */
    private static final float[][] BITS = new float[48][6];
    static {
        RandomSource r = RandomSource.create(23);
        for (int i = 0; i < BITS.length; i++) {
            BITS[i][0] = (i + r.nextFloat() * 0.8F) / BITS.length * Mth.TWO_PI * 5;
            for (int j = 1; j < 6; j++) BITS[i][j] = r.nextFloat();
        }
    }

    @Override float far() { return big ? 4.8F : 4; }

    @Override float wide() { return big ? 5.5F : 4; }

    @Override int stay() { return big ? 32 : 26; }

    /** After a hit: 1 and quickly less. */
    private static float after(float t, float at, float calm) { return t < at ? 0 : (float) Math.exp(-(t - at) * calm); }

    // ---- the pit ----------------------------------------------------------------------------------

    /** The rim of the pit that is next to the camera. Where there is a wall behind, everything moves closer together. */
    private static float front(Room room) { return rear(room) * 0.27F; }

    private static float rear(Room room) { return -Math.min(room.back() + 0.2F, 4.2F); }

    private static float middle(Room room) { return (front(room) + rear(room)) / 2; }

    /** It breaks open in three goes, and shuts like a mouth. */
    private static float open(float t) {
        return t >= SLAM ? 0 : 0.4F * Flow.pop(part(t, BREAK, BREAK + 3)) + 0.3F * Flow.pop(part(t, BREAK + 4, BREAK + 7)) + 0.3F * Flow.pop(part(t, BREAK + 7, BREAK + 11));
    }

    private static float shut(float t) { float k = part(t, SLAM - 4, SLAM); return 1 - k * k * k; }

    private static Ground.Rim rim(float t, Room room) {
        float a = Math.min(1.55F, room.sides() + 0.1F) * open(t) * (0.8F + 0.2F * shut(t)), b = (front(room) - rear(room)) / 2 * open(t) * shut(t);
        if (a < 0.02F || b < 0.02F) return x -> 0;
        Ground.Rim rough = Ground.jagged(1, 0.13F, 5);
        return x -> { float p = Mth.sin(x) / a, q = Mth.cos(x) / b; return rough.at(x) / Mth.sqrt(p * p + q * q); };
    }

    // ---- the figure -------------------------------------------------------------------------------

    @Override void figure(float t, Room room, Doll d) { if (big) climb(t, room, d); else dig(t, d); }

    /** Turns an arm sideways to a place beside the figure; gives how many pixels it has to come out of the shoulder for that. */
    private static float aside(Doll d, boolean left, float x, float y) {
        float dx = x - 0.4F, dy = y - d.y - SHOULDER * d.sy - 0.02F, lift = (float) Math.toDegrees(Mth.atan2(dx, -dy));
        if (left) d.st.leftOut = lift; else d.st.lift = lift;
        return (Mth.sqrt(dx * dx + dy * dy) - ARM) / PIXEL;
    }

    /** The same for a place in front of the figure. */
    private static float ahead(Doll d, boolean left, float y, float z) {
        float p = d.pitch * Mth.DEG_TO_RAD, dy = y - d.y - SHOULDER * Mth.cos(p), dz = z - d.z - SHOULDER * Mth.sin(p), swing = -(float) Math.toDegrees(Mth.atan2(dz, -dy)) - d.pitch;
        if (left) d.st.leftSwing = swing; else d.st.rightSwing = swing;
        return (Mth.sqrt(dy * dy + dz * dz) - ARM) / PIXEL;
    }

    /** Arms that come out of the shoulder, and a head that is drawn in, by so many pixels: under the ground nobody sees it. */
    private record Held(float right, float left, float head, Skin.Motion colour) implements Skin.Motion {
        float out(Skin.Limb l) { return l == Skin.Limb.RIGHT_ARM ? right : l == Skin.Limb.LEFT_ARM ? left : l == Skin.Limb.HEAD ? head : 0; }

        @Override public void place(Skin.Cell c, Skin.Pose p) {
            p.dy = out(c.limb);
            colour.place(c, p);
        }
    }

    /** Which of the small cubes still have earth on them. */
    private static int dirty(Skin.Cell c, float t, int rgb) {
        return c.r1 < 0.42F && t < SHAKE + 1 + c.r2 * 7 ? Parts.mix(rgb, c.r3 < 0.5F ? 0x7A5230 : 0x94683E, 0.85F) : rgb;
    }

    private void dig(float t, Doll d) {
        d.gone = t < BURST - 1;
        float tuck = 8.2F * (1 - Flow.pop(part(t, HEAD, HEAD + 4))), right = 0, left = 0;
        d.z = t < HEAVE ? DUG : 0;
        if (t < HEAVE) {
            float out = Flow.pop(part(t, HEAD - 1, HEAD + 4)), duck = ease(t, DUCK, HEAVE - 1);
            d.y = -1.74F + 0.68F * out - 0.5F * duck + 0.05F * wobble(t, SLAP, 1.6F, 0.4F);
            // Straight up like a rocket, feels about in the air, and then for the ground.
            float up = Flow.pop(part(t, BURST - 1, BURST + 3)), over = ease(t, PAT - 3, PAT), pat = t < PAT || t > PAT + 6 ? 0 : Mth.sin((t - PAT) % 3 / 3 * Mth.PI);
            float x = Mth.lerp(over, 0.46F + 0.24F * Mth.sin((t - BURST) * 1.9F) * part(t, BURST + 1, BURST + 2), 0.98F), y = Mth.lerp(over, -0.35F + 1.24F * up, 0.27F) + 0.2F * Mth.sin(over * Mth.PI) + 0.36F * pat;
            right = aside(d, false, x, y);
            float second = Flow.pop(part(t, SECOND - 1, SECOND + 1)), slap = part(t, SECOND + 1, SLAP);
            left = aside(d, true, Mth.lerp(slap, 0.42F, 0.98F), Mth.lerp(slap * slap, -0.35F + 1.24F * second, 0.27F));
            d.st.headYaw = 52 * during(t, HEAD + 3, HEAD + 7.5F, 2) - 56 * during(t, HEAD + 6.5F, DUCK + 1, 2);
            d.st.headTilt = 0.18F * d.st.headYaw;
            d.st.headPitch = 16 * duck - 6 * out * (1 - duck);
        } else if (t < LAND) {
            // One push, much too strong.
            float k = part(t, HEAVE, LAND), rise = 1 - part(t, HEAVE + 1, HEAVE + 6);
            d.y = -1.56F * (1 - k) * (1 - k) + 4 * k * (1 - k) * 0.95F;
            d.z = DUG * (1 - ease(t, HEAVE + 2, LAND));
            d.sy = 1 + 0.2F * rise * part(t, HEAVE, HEAVE + 1);
            d.sx = d.sz = 1 - 0.08F * rise;
            float arms = part(t, HEAVE, HEAVE + 2.5F);
            d.st.lift = d.st.leftOut = 100 - 72 * arms + 70 * during(t, HEAVE + 3, LAND + 2, 3);
            d.st.rightApart = d.st.leftApart = 24 * during(t, HEAVE + 3, LAND + 1, 3);
            d.st.headPitch = -12 * arms;
        } else {
            float hit = wobble(t, LAND, 1.3F, 0.5F), end = 1 - part(t, before - 4, before), wild = during(t, SHAKE - 1, SHOOK, 3), turn = Mth.sin((t - SHAKE) * 2.5F);
            d.squash((0.2F * hit + 0.07F * wild) * end);
            // Like a wet dog: the body one way, the head still the other.
            d.yaw = 30 * wild * turn;
            d.pitch = 13 * wild;
            d.roll = 6 * wild * Mth.sin((t - SHAKE) * 2.5F + 1);
            d.st.headYaw = -44 * wild * Mth.sin((t - SHAKE) * 2.5F - 0.9F);
            d.st.headTilt = 16 * wild * Mth.cos((t - SHAKE) * 2.5F);
            d.st.lift = 46 * wild * (0.8F + 0.4F * turn) + 40 * Math.max(0, hit) * end;
            d.st.leftOut = 46 * wild * (0.8F - 0.4F * turn) + 40 * Math.max(0, hit) * end;
            d.st.headPitch = -9 * during(t, SHOOK - 1, before, 2);
        }
        d.motion = new Held(right, left, tuck, (c, p) -> p.tint = dirty(c, t, p.tint));
    }

    /** Between key moments {t, a, b, c}, soft at each. */
    private static float key(float t, int what, float[][] keys) {
        for (int i = 1; i < keys.length; i++) if (t < keys[i][0]) return Mth.lerp(ease(t, keys[i - 1][0], keys[i][0]), keys[i - 1][what], keys[i][what]);
        return keys[keys.length - 1][what];
    }

    /** t, how high the shoulders are, how far they are in front of the rim, and how far the figure leans. */
    private static final float[][] SHOULDERS = {{GRAB - 4, -0.95F, -0.3F, 0}, {GRAB, -0.7F, -0.26F, 4}, {GRAB2, -0.62F, -0.26F, 4}, {PEER + 6, -0.1F, -0.24F, 6}, {PUSH, -0.16F, -0.25F, 6}, {PUSH + 6, 0.42F, -0.1F, 34}, {FOOT, 0.86F, 0, 31}};
    /** The hip is so far behind the foot that is put over the rim, and the leg leans as much. */
    private static final float LUNGE = 0.606F, LUNGED = 60;

    private void climb(float t, Room room, Doll d) {
        if (t < BREAK) { poke(t, room, d); return; }
        float rim = front(room), place = rim + 0.3F, hand = rim + 0.24F, right = 0, left = 0;
        d.gone = t < GRAB - 4;
        if (t < FOOT) {
            float lean = key(t, 3, SHOULDERS), p = lean * Mth.DEG_TO_RAD, strain = during(t, PUSH, FOOT, 3) * Mth.sin(t * 2.3F);
            d.pitch = lean;
            d.y = key(t, 1, SHOULDERS) - SHOULDER * Mth.cos(p) - 0.05F * after(t, GRAB2, 0.5F) * (t < PEER ? 1 : 0);
            d.z = rim + key(t, 2, SHOULDERS) - SHOULDER * Mth.sin(p);
            // The hand comes from high above and hits the ground.
            float fall = part(t, GRAB - 3, GRAB), fall2 = part(t, GRAB2 - 3, GRAB2);
            right = ahead(d, false, 0.1F + 0.75F * (1 - fall * fall) - 1.7F * (1 - ease(t, GRAB - 5, GRAB - 2)), hand - 0.16F * (1 - fall));
            left = ahead(d, true, 0.1F + 0.75F * (1 - fall2 * fall2) - 1.7F * (1 - ease(t, GRAB2 - 5, GRAB2 - 2)), hand - 0.16F * (1 - fall2));
            d.roll = 5 * during(t, GRAB, PEER + 2, 4) + 2 * strain;
            d.st.headPitch = -lean * 0.8F + 22 * (1 - ease(t, PEER, PEER + 6)) - 6 * during(t, PEER + 2, PUSH + 2, 3) + 18 * during(t, PUSH + 1, FOOT + 1, 4);
            d.st.headTilt = 9 * during(t, PEER + 4, PUSH + 2, 3) + 3 * strain;
            // The leg goes round the outside, because it cannot bend.
            float over = ease(t, FOOT - 6, FOOT);
            d.st.rightLeg = -(LUNGED + lean) * over;
            d.st.rightApart = 44 * Mth.sin(over * Mth.PI);
        } else {
            // Over the foot that is on the ground, and then the three steps. The feet stay where they are put.
            float up = ease(t, FOOT + 1, STOOD), half = place * 0.5F;
            float walk = 0.42F * ease(t, STEP - 4, STEP + 1) + 0.5F * ease(t, STEP2 - 5, STEP2 + 1) + 0.08F * ease(t, CLOSE - 4, CLOSE);
            float hip = place * (1 - walk) - LUNGE * Mth.sin((1 - up) * Mth.HALF_PI);
            float r = Mth.lerp(ease(t, STEP - 5, STEP), place, half) - half * ease(t, CLOSE - 4, CLOSE), l = Mth.lerp(ease(t, STEP2 - 5, STEP2), place, 0);
            float a = leg(r - hip), b = leg(l - hip);
            d.pitch = 31 * (1 - ease(t, FOOT + 1, STOOD + 1)) + 7 * during(t, STOOD - 2, CLOSE + 3, 4);
            float lean = d.pitch * Mth.DEG_TO_RAD;
            d.y = HIP * Mth.cos(up < 1 ? a : Math.min(Math.abs(a), Math.abs(b))) - HIP * Mth.cos(lean);
            d.z = hip - HIP * Mth.sin(lean);
            d.st.rightLeg = -a * Mth.RAD_TO_DEG - d.pitch;
            // The other leg is pulled out of the pit round the outside.
            d.st.leftLeg = Mth.lerp(ease(t, STOOD - 3, STOOD), 24 * Mth.sin(up * Mth.PI), -b * Mth.RAD_TO_DEG - d.pitch);
            d.st.leftApart = 34 * Mth.sin(up * Mth.PI);
            // Heavy: over to the leg that stands.
            float swing = during(t, STEP - 5, STEP, 2.5F), swing2 = during(t, STEP2 - 5, STEP2, 2.5F);
            d.roll = -5 * swing + 5 * swing2;
            float push = 1 - ease(t, FOOT, FOOT + 6);
            right = ahead(d, false, 0.1F, hand) * push;
            left = ahead(d, true, 0.1F, hand) * push;
            d.st.rightSwing = d.st.rightSwing * push + (1 - push) * (18 * swing - 16 * swing2);
            d.st.leftSwing = d.st.leftSwing * push + (1 - push) * (-18 * swing + 16 * swing2);
            d.st.lift = d.st.leftOut = 13 * during(t, FOOT + 3, before - 1, 6);
            d.st.headPitch = -d.pitch * 0.5F + 16 * during(t, FOOT - 1, STOOD + 2, 4) * part(t, FOOT, FOOT + 1);
            // Loosens the neck while everything roars behind.
            d.st.headTilt = 17 * during(t, CLOSE - 1, CLOSE + 4, 2) - 15 * during(t, CLOSE + 2, LICK, 2);
            // One foot up, and down on the last flame. The eyes stay in front.
            float foot = ease(t, LICK + 2.5F, LICK + 5.5F) * (1 - Flow.in(part(t, LICK + 6, LICK + 8)));
            d.st.rightLeg -= 34 * foot;
            d.roll -= 4 * foot;
            d.st.leftOut += 10 * foot;
            float calm = 1 - part(t, before - 1.5F, before), hit = wobble(t, SLAM, 1.6F, 0.6F), stomp = 0.9F * after(t, LICK + 8, 0.7F) + after(t, STEP, 0.7F) + after(t, STEP2, 0.7F) + 0.5F * after(t, CLOSE, 0.8F);
            d.squash((0.05F * stomp + 0.04F * hit) * calm);
        }
        float heat = 1 - ease(t, STOOD, SLAM), burnt = 1 - ease(t, FOOT, SLAM);
        // Dark, because all the light is behind it; what comes from below is laid over it in hell().
        d.tint = Parts.mix(0xFFFFFF, 0x9A6044, 0.85F * heat);
        // At night it is still the brightest thing around.
        d.lit = 12 * heat + 5 * during(t, STEP2 - 4, SLAM, 3) * (1 - heat);
        d.motion = new Held(right, left, 0, (c, p) -> {
            boolean arm = c.limb == Skin.Limb.RIGHT_ARM || c.limb == Skin.Limb.LEFT_ARM;
            // The arms are coal, and some of it still glows.
            float coal = arm ? burnt * Flow.clamp((c.y - 0.5F + 3 * c.r1) / 4) : burnt * (c.r1 < 0.3F ? 0.6F : 0.12F);
            p.tint = Parts.mix(p.tint, 0x2A1C1A, coal);
            if (arm && burnt > 0.05F && c.r2 < 0.2F) { p.tint = Parts.mix(p.tint, 0xFF7A20, burnt); p.glow = 0.3F * burnt * (0.7F + 0.3F * Mth.sin(t * 0.5F + c.r3 * 9)); }
        });
        if (t >= before - 0.01F) d.rest();
    }

    /** Which way a leg points so that its foot is this far in front of the hip. */
    private static float leg(float ahead) { return (float) Math.asin(Mth.clamp(ahead / HIP, -0.95F, 0.95F)); }

    /** It begins like the other one: a hand, two pats. Then it thinks better of it. */
    private void poke(float t, Room room, Doll d) {
        d.gone = t < POKE - 1 || t > BACK + 3;
        d.z = middle(room);
        d.y = -1.74F;
        float up = Flow.pop(part(t, POKE - 1, POKE + 2)) * (1 - Flow.in(part(t, BACK, BACK + 3))), over = ease(t, POKE + 1, POKE + 3.5F) * (1 - ease(t, BACK - 1, BACK + 1));
        float pat = t > POKE + 3.5F && t < BACK - 1 ? Mth.sin((t - POKE - 3.5F) % 1.75F / 1.75F * Mth.PI) : 0;
        float r = aside(d, false, Mth.lerp(over, 0.42F, 0.9F), Mth.lerp(over, -0.4F + 1.24F * up, 0.18F) + 0.32F * pat);
        d.motion = new Held(r, 0, 8.2F, (c, p) -> p.tint = Parts.mix(p.tint, 0x3A2A26, 0.75F));
    }

    @Override void cut(PoseStack ps, Set s) { if (s.t < (big ? STOOD : LAND)) Cut.keep(ps, 0, 1, 0, 0); }

    // ---- the camera -------------------------------------------------------------------------------

    @Override void camera(float t, Room room, Cam c) {
        if (!big) {
            float low = 1 - ease(t, HEAVE - 1, LAND - 2);
            c.y = -0.68F * low;
            c.z = DUG * 0.7F * low;
            c.near = 1 - 0.38F * low + 0.06F * during(t, HEAD - 2, HEAVE, 6);
            c.shake = 0.02F * during(t, 0, BURST + 1, 5) + 0.05F * after(t, BURST, 0.4F) + 0.03F * after(t, SLAP, 0.6F) + 0.08F * after(t, LAND, 0.45F);
            c.shake *= 1 - part(t, before, before + 5);
            return;
        }
        float mid = middle(room), look = 1 - ease(t, GRAB - 3, GRAB + 6), climb = ease(t, GRAB - 3, GRAB + 6) * (1 - ease(t, FOOT + 2, STEP + 2)), start = 1 - ease(t, CRACK - 1, BREAK + 2), end = during(t, SLAM + 1, before + 6, 5);
        c.z = mid * 0.6F * look + (front(room) + 0.1F) * climb;
        // High enough to look into it, then down to whoever comes out.
        c.y = (1.2F - 1.7F * start) * look - 0.5F * climb - 0.25F * end;
        // A step back when the light comes, to see how high it goes.
        float back = during(t, BREAK - 1, GRAB + 1, 6);
        c.y += 0.55F * back;
        c.near = 1 - 0.12F * look - 0.27F * start - 0.34F * climb - 0.24F * end + 0.42F * back;
        c.shake = 0.015F * during(t, 0, CRACK, 4) + 0.1F * after(t, CRACK, 0.35F) + 0.035F * part(t, CRACK + 3, BREAK) * (t < BREAK ? 1 : 0) + 0.16F * after(t, BREAK, 0.2F) + 0.1F * after(t, BREAK + 7, 0.25F)
                + 0.05F * after(t, GRAB, 0.5F) + 0.05F * after(t, GRAB2, 0.5F) + 0.06F * after(t, FOOT, 0.5F) + 0.06F * after(t, STEP, 0.5F) + 0.06F * after(t, STEP2, 0.5F) + 0.24F * after(t, SLAM, 0.24F) + 0.05F * after(t, LICK + 8, 0.5F);
        c.shake *= 1 - part(t, before, before + 5);
    }

    // ---- the ground -------------------------------------------------------------------------------

    @Override void ground(PoseStack ps, VertexConsumer vc, Set s) { if (big) pit(ps, vc, s); else burrow(ps, vc, s); }

    /** How far the hole of the mole is open. */
    private static float dug(float t) {
        return (0.42F * Flow.pop(part(t, BURST - 1, BURST + 2)) + 0.2F * Flow.pop(part(t, SECOND - 1, SECOND + 2)) + 0.24F * Flow.pop(part(t, HEAD - 1, HEAD + 2)) + 0.14F * Flow.pop(part(t, HEAVE, HEAVE + 2))) * (1 - ease(t, LAND - 1, LAND + 6));
    }

    private static Vector3f eye(Set s, float z) { return new Vector3f(s.eye.x, s.eye.y, s.flat ? s.eye.z : s.eye.z - z); }

    private void burrow(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, open = dug(t), fade = 1 - ease(t, before + 8, before + after - 2);
        ps.pushPose();
        ps.translate(0, 0, DUG);
        Ground.cracks(ps, vc, 3, 7, 0.3F, 1.25F, part(t, 1, 8), 0.09F, s.light, (int) (200 * fade) << 24 | 0x2E1D10);
        shaft(ps, vc, s, DUG, open);
        ps.popPose();
        if (t >= HEAVE + 3 && t < before) Ground.shadow(ps, vc, 0, s.doll.z, 0.34F, 0.3F, Math.max(0, s.doll.y), s.light);
    }

    /** A hole in the earth, as wide as whoever comes through needs it. z: where the pose is already. */
    private static void shaft(PoseStack ps, VertexConsumer vc, Set s, float z, float open) {
        if (open > 0.03F) Ground.hole(ps, vc, eye(s, z), s.flat, Ground.jagged(0.6F * open, 0.1F, 9), 1.25F, s.light, (down, bottom, a, x, zz) -> 0xFF000000 | Parts.mix(0xE0E0E0, 0x3A3230, down * 1.2F), Tex.COARSE_DIRT, Tex.HERE, Tex.DIRT, Tex.DIRT, Tex.COARSE_DIRT);
    }

    private void pit(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, mid = middle(s.room), size = Math.min(1, (front(s.room) - rear(s.room)) / 3 + 0.25F), gone = part(t, before + 12, before + after - 3), grown = Flow.out(part(t, CRACK, CRACK + 7));
        float hot = (1 - ease(t, SLAM + 6, before + 18)) * (0.85F + 0.15F * Mth.sin(t * 0.6F));
        ps.pushPose();
        ps.translate(0, 0, mid);
        if (t < CRACK) Ground.cracks(ps, vc, 3, 7, 0.25F, 1, part(t, 1, 6), 0.09F, s.light, 0xC82E1D18);
        veins(ps, vc, s, 3.4F * size, grown, hot, gone);
        Ground.Rim rim = rim(t, s.room);
        if (rim.at(0) > 0.02F) hellhole(ps, vc, s, mid, rim, deep(t));
        ps.popPose();
        // Where a foot has been it goes on glowing.
        float place = front(s.room) + 0.3F;
        print(ps, vc, s, -0.125F, place, FOOT);
        print(ps, vc, s, 0.125F, place, STOOD - 1);
        print(ps, vc, s, -0.125F, place / 2, STEP);
        print(ps, vc, s, 0.125F, 0, STEP2);
        print(ps, vc, s, -0.125F, 0, CLOSE);
        if (t >= STOOD && t < before) Ground.shadow(ps, vc, 0, s.doll.z, 0.36F, 0.3F, 0, s.light);
        if (t > SLAM && t < SLAM + 10) {
            ps.pushPose();
            ps.translate(0, Ground.OVER + 0.006F, mid);
            float k = part(t, SLAM, SLAM + 10);
            Ground.ring(ps, vc, 0.5F + 3.4F * Flow.out(k), 0.2F, 0, 1, s.light, (int) (150 * (1 - k)) << 24 | 0xFFDDB0);
            ps.popPose();
        }
    }

    /** Dark at the edges, and inside runs the lava. It cools from the ends. hot, gone: 0 to 1. */
    private static void veins(PoseStack ps, VertexConsumer vc, Set s, float reach, float grown, float hot, float gone) {
        Ground.cracks(ps, vc, 11, s.few ? 7 : 10, 0.1F, reach, grown, 0.3F, s.light, (at, side, x, z) -> (int) (245 * (1 - gone)) << 24 | (side > 0.6F ? 0x2A1A16 : 0x3A221C));
        if (hot <= 0.01F) return;
        ps.translate(0, 0.004F, 0);
        Ground.cracks(ps, vc, 11, s.few ? 7 : 10, 0.1F, reach, grown, 0.14F, Parts.BRIGHT, (at, side, x, z) -> {
            float h = hot - 0.5F * at * (1 - hot);
            return h < 0.12F || at > 0.8F ? 0 : 0xFF000000 | (h < 0.4F ? 0x8A2408 : at < 0.35F * hot + 0.1F ? 0xFFC23A : at < 0.75F * hot ? 0xFF8A1E : 0xE8500E);
        });
        ps.translate(0, -0.004F, 0);
    }

    /** The pit with the lava at its bottom. z: where the pose is already. */
    private static void hellhole(PoseStack ps, VertexConsumer vc, Set s, float z, Ground.Rim rim, float deep) {
        Ground.hole(ps, vc, eye(s, z), s.flat, rim, deep, Parts.BRIGHT, (down, bottom, a, x, zz) -> 0xFF000000 | (bottom ? 0xFFFFFF : Parts.mix(0xA89088, 0xFFC088, down * 1.2F)),
                Tex.LAVA, Tex.HERE, Tex.STONE, Tex.NETHERRACK, Tex.NETHERRACK, Tex.MAGMA);
    }

    /** How far down the lava is: it comes up when the ground breaks, sinks, and comes up again before it is shut in. */
    private static float deep(float t) { return 1.45F - 0.95F * during(t, BREAK, GRAB + 2, 9) - 0.6F * during(t, STEP2 - 5, SLAM + 4, 6); }

    private void print(PoseStack ps, VertexConsumer vc, Set s, float x, float z, int at) {
        float age = s.t - at, fade = 1 - ease(s.t, before + 6 + (at - FOOT) * 0.3F, before + 22 + (at - FOOT) * 0.3F);
        if (age < 0 || fade <= 0) return;
        ps.pushPose();
        ps.translate(x, Ground.OVER + 0.004F + (at - FOOT) * 0.0002F, z);
        int cold = Parts.mix(0xFFFFFF, 0x6A4A40, part(age, 8, 36)), edge = (int) (230 * fade) << 24 | 0x2A1A16;
        Ground.pixels(ps, vc, Tex.MAGMA, -0.19F, -0.19F, 0.19F, 0.19F, Parts.lit(s.light, (int) (15 - 10 * part(age, 8, 36))), (px, pz) -> Math.abs(px) < 0.125F && Math.abs(pz) < 0.125F ? (int) (255 * fade) << 24 | cold : Ground.grain(px + x, pz) < 0.5F ? edge : 0);
        ps.popPose();
    }

    // ---- what flies -------------------------------------------------------------------------------

    /** One pixel. */
    private static final float P = 0.0625F;
    private static final Tex[] EARTH = {Tex.DIRT, Tex.HERE, Tex.COARSE_DIRT, Tex.DIRT}, ROCK = {Tex.STONE, Tex.HERE, Tex.NETHERRACK, Tex.MAGMA, Tex.HERE};

    @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
        if (big) {
            float mid = middle(s.room), front = front(s.room);
            mound(ps, vc, s, mid, 0.75F, part(s.t, BREAK, BREAK + 3));
            slabs(ps, vc, s);
            fire(ps, vc, s);
            scar(ps, vc, s);
            lick(ps, vc, s);
            burst(ps, vc, s, POKE, 8, 0, mid, 0.6F, 0.7F, false);
            burst(ps, vc, s, BREAK, 24, 0, mid, 1.3F, 1.7F, true);
            burst(ps, vc, s, SLAM, 26, 0, mid, 1.5F, 1.4F, true);
            sparks(ps, vc, s, BREAK, mid);
            sparks(ps, vc, s, SLAM, mid);
            burst(ps, vc, s, GRAB, 5, -0.29F, front + 0.4F, 0.4F, 0.35F, true);
            burst(ps, vc, s, GRAB2, 5, 0.29F, front + 0.4F, 0.4F, 0.35F, true);
            burst(ps, vc, s, FOOT, 6, -0.12F, front + 0.4F, 0.5F, 0.3F, true);
            burst(ps, vc, s, STEP, 6, -0.12F, front / 2, 0.5F, 0.3F, true);
            burst(ps, vc, s, STEP2, 6, 0.12F, 0, 0.5F, 0.3F, true);
            return;
        }
        float t = s.t;
        mound(ps, vc, s, DUG, 1, 0.3F * ease(t, LAND, LAND + 7) + 0.7F * ease(t, before + 10, before + after - 3));
        burst(ps, vc, s, BURST, 14, -0.1F, DUG, 0.8F, 1, false);
        for (int i = 0; i < 3; i++) burst(ps, vc, s, PAT + 3 * i, 4, -0.95F, DUG, 0.3F, 0.4F, false);
        burst(ps, vc, s, SECOND, 9, 0.2F, DUG, 0.7F, 0.8F, false);
        burst(ps, vc, s, SLAP, 6, 0.95F, DUG, 0.4F, 0.5F, false);
        burst(ps, vc, s, HEAD, 12, 0, DUG, 0.8F, 0.8F, false);
        burst(ps, vc, s, HEAVE, 20, 0, DUG, 1, 1.4F, false);
        shaken(ps, vc, s);
        flower(ps, vc, s);
    }

    /** Crumbs that are thrown out in a bow from one place, jump once, lie there straight like blocks and sink away. */
    private static void burst(PoseStack ps, VertexConsumer vc, Set s, int at, int n, float x, float z, float reach, float high, boolean rock) {
        float age = s.t - at;
        if (age <= 0 || age > 30) return;
        for (int i = 0; i < n; i += s.few ? 2 : 1) {
            float[] b = BITS[(i + at) % BITS.length];
            float life = 7 + 6 * b[2] * (0.5F + 0.5F * high), k = Math.min(1, age / life), size = P * (b[3] < 0.4F ? 0.5F : b[3] < 0.8F || high < 0.6F ? (b[4] < 0.5F ? 0.5F : 1) : high < 1.5F ? 1.5F : 2), sink = ease(age, 15 + 6 * b[5], 22 + 8 * b[5]);
            if (sink >= 1) continue;
            float a = i * Mth.TWO_PI / n + b[1], far = reach * (0.35F + 0.9F * b[1]) * k, up = 4 * k * (1 - k) * high * (0.5F + 0.7F * b[2]) + hop(age, life, life + 4, 0.08F);
            // Not into the lens.
            if (Mth.cos(a) > 0.7F) far *= 0.7F;
            ps.pushPose();
            ps.translate(x + Mth.sin(a) * far, up + size - 2.1F * size * sink, z + Mth.cos(a) * far);
            ps.mulPose(Axis.YP.rotation((1 - k) * (b[4] * 6 + 3)));
            ps.mulPose(Axis.XP.rotation((1 - (1 - k) * (1 - k)) * Mth.TWO_PI));
            Tex tex = (rock ? ROCK : EARTH)[i % (rock ? ROCK : EARTH).length];
            Parts.cube(ps, vc, tex, size, tex == Tex.MAGMA ? Parts.lit(s.light, 15 - (int) Math.min(10, age * 0.5F)) : s.light, 0xFFFFFF);
            ps.popPose();
        }
    }

    /** Fire that is pressed out of the ground by a hit, up and to all sides. */
    private static void sparks(PoseStack ps, VertexConsumer vc, Set s, int at, float mid) {
        float age = s.t - at;
        if (age <= 0 || age > 16) return;
        for (int i = 0; i < (s.few ? 10 : 28); i++) {
            float[] b = BITS[i];
            float k = age / (8 + 8 * b[2]), y = 0.1F + 4 * k * (1 - k) * (0.5F + 1.7F * b[3]);
            if (k >= 1 || y > s.room.up()) continue;
            ps.pushPose();
            ps.translate(1.2F * (b[1] - 0.5F) + Mth.sin(b[0]) * 1.9F * Flow.out(k * 0.8F), y, mid + Mth.cos(b[0]) * 1.3F * Flow.out(k * 0.8F));
            Parts.sprite(ps, vc, i % 2 == 0 ? Tex.FLAME : Tex.EMBER, 0, (0.1F + 0.1F * b[4]) * (1 - k * k), Parts.BRIGHT, 0xFFFFFFFF);
            ps.popPose();
        }
    }

    private static final int[] HITS = {BURST, PAT, PAT + 3, PAT + 6, SECOND, SLAP, HEAD, HEAVE, LAND}, BUMPS = {POKE, BACK, CRACK, CRACK + 6};

    /** The heap: closed as long as nobody has come through, then a ring that every push makes wider. All of it blocks of earth with what grew on top. gone: how far it has sunk in. */
    private void mound(PoseStack ps, VertexConsumer vc, Set s, float z, float size, float gone) {
        float t = s.t, up = Flow.pop(part(t, 1, 8));
        if (up <= 0.02F || gone >= 1) return;
        float open = big ? 0.5F * Flow.pop(part(t, POKE - 1, POKE + 2)) * (1 - 0.8F * ease(t, BACK + 1, BACK + 4)) : Math.min(1, dug(Math.min(t, LAND - 1.5F)) * 1.05F), shut = big ? 0 : ease(t, LAND - 1, LAND + 6);
        float tremble = 0.018F * during(t, 0, big ? CRACK : BURST + 2, 3) + (big ? 0.03F * part(t, CRACK, BREAK) : 0);
        clods(ps, vc, s, z, size, gone, up, open, shut, tremble, big ? BUMPS : HITS);
    }

    /** up: how far they have come out of the ground, open: 0 a heap to 1 a ring, shut: how far they have slid back together after that, hits: when something makes them jump. */
    private static void clods(PoseStack ps, VertexConsumer vc, Set s, float z, float size, float gone, float up, float open, float shut, float tremble, int[] hits) {
        float t = s.t;
        int n = s.few ? 10 : 18;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            boolean inner = i % 3 == 2;
            float a = i * Mth.TWO_PI / n + 0.25F * b[1], shutR = inner ? 0.12F : 0.34F + 0.1F * b[2], openR = (inner ? 0.68F : 0.78F) + 0.14F * b[2], r = Mth.lerp(open * (1 - 0.8F * shut), shutR, openR) * size;
            // In front it is lower, or it would hide the best part.
            boolean front = Mth.cos(a) > 0.45F;
            float w = P * (b[3] < 0.5F ? 2 : 3), h = P * (front ? 2 : inner ? 5 : b[4] < 0.5F ? 3 : 4), lift = 0;
            // Every hit makes them jump, each one in its own way.
            for (int at : hits) lift += hop(t, at, at + 4 + 3 * b[5], 0.05F + 0.16F * b[4]);
            ps.pushPose();
            ps.translate(Mth.sin(a) * r + tremble * Mth.sin(t * 2.7F + i), lift - h * (1 - up) - (h + P) * gone + (inner ? 2 * P * (1 - open) : 0) + 0.0007F * i + tremble * Mth.sin(t * 3.3F + i * 2), z + Mth.cos(a) * r * 0.88F);
            ps.mulPose(Axis.XP.rotation(lift * 2.4F * (b[2] - 0.5F)));
            ps.mulPose(Axis.ZP.rotation(lift * 2.4F * (b[5] - 0.5F)));
            Parts.box(ps, vc, i % 4 == 0 ? Tex.COARSE_DIRT : Tex.DIRT, -w, -P, -w, w, h - P, w, s.light, 0xFFFFFF);
            Parts.box(ps, vc, i % 3 == 1 ? Tex.DIRT : Tex.HERE, -w, h - P, -w, w, h, w, s.light, 0xFFFFFF);
            ps.popPose();
        }
    }

    /** What flies off when it shakes itself. */
    private void shaken(PoseStack ps, VertexConsumer vc, Set s) {
        for (int i = 0; i < BITS.length; i += s.few ? 3 : 1) {
            float[] b = BITS[i];
            float age = s.t - SHAKE - 7 * i / (float) BITS.length, life = 7 + 5 * b[2], k = age / life;
            if (k <= 0 || k >= 1.8F) continue;
            float a = Mth.sin(i * 2.1F) > 0 ? 0.4F + 1.5F * b[1] : -0.4F - 1.5F * b[1], j = Math.min(1, k), far = 0.28F + (0.7F + 0.8F * b[3]) * Flow.out(j * 0.9F), size = P * (b[4] < 0.7F ? 0.5F : 1), sink = part(k, 1.3F, 1.8F);
            ps.pushPose();
            ps.translate(Mth.sin(a) * far, (0.5F + 1.2F * b[5]) * (1 - j * j) + 0.9F * j * (1 - j) + size - 2.1F * size * sink, Mth.cos(a) * far * 0.7F);
            ps.mulPose(Axis.YP.rotation(5 * (1 - j)));
            ps.mulPose(Axis.XP.rotation(5 * (1 - j)));
            Parts.cube(ps, vc, EARTH[i % 4], size, s.light, 0xFFFFFF);
            ps.popPose();
        }
    }

    /** A piece of the lawn comes up on top of the head, with its flower. The shaking throws it off, and it lands upright beside the hole. */
    private void flower(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, off = SHAKE + 3, down = off + 9, sway;
        if (t < HEAD - 1 || t > before + after - 1) return;
        ps.pushPose();
        if (t < off) {
            s.doll.limb(ps, Skin.Limb.HEAD);
            float late = wobble(t, HEAD + 2, 1.2F, 0.25F) + 0.8F * wobble(t, LAND, 1.3F, 0.4F);
            ps.translate(0, 0.5F - 8.2F * PIXEL * (1 - Flow.pop(part(t, HEAD, HEAD + 4))) + 0.12F * hop(t, LAND, LAND + 3, 1), 0);
            sway = 24 * late + 14 * Mth.sin(t * 0.9F) * during(t, HEAD + 2, DUCK, 3);
        } else {
            float k = part(t, off, down), left = 1 - ease(t, before + after - 9, before + after - 1), hit = t < down ? 0 : 0.3F * wobble(t, down, 1.3F, 0.4F);
            ps.translate(0.72F * k, Mth.lerp(k, 1.85F, 0) + 4 * k * (1 - k) * 0.9F - 0.62F * (1 - left), (DUG + 0.6F) * k);
            ps.mulPose(Axis.ZP.rotationDegrees(-360 * Flow.smooth(k)));
            ps.scale(1 + 0.5F * hit, 1 - hit, 1 + 0.5F * hit);
            sway = 34 * wobble(t, down, 1.1F, 0.2F) + 5 * Mth.sin(t * 0.25F) * part(t, down, down + 8);
        }
        turf(ps, vc, s, sway);
        ps.popPose();
    }

    /** The piece of lawn itself, standing on the origin. */
    private static void turf(PoseStack ps, VertexConsumer vc, Set s, float sway) {
        ps.pushPose();
        Parts.box(ps, vc, Tex.DIRT, -2 * P, 0, -2 * P, 3 * P, P, 2 * P, s.light, 0xFFFFFF);
        Parts.box(ps, vc, Tex.PLAIN, -2 * P, P, -2 * P, 3 * P, 2 * P, 2 * P, s.light, 0x79B04A);
        ps.translate(P / 2, 2 * P, 0);
        ps.mulPose(Axis.ZP.rotationDegrees(sway));
        Parts.box(ps, vc, Tex.PLAIN, -P / 2, 0, -P / 2, P / 2, 3 * P, P / 2, s.light, 0x4E8A2C);
        Parts.box(ps, vc, Tex.PLAIN, P / 2, P, -P / 2, 3 * P / 2, 2 * P, P / 2, s.light, 0x5E9A34);
        ps.translate(0, 3 * P, 0);
        ps.mulPose(Axis.ZP.rotationDegrees(sway * 0.6F));
        Parts.box(ps, vc, Tex.PLAIN, -3 * P / 2, 0, -P / 2, 3 * P / 2, P, P / 2, s.light, 0xFFD83A);
        Parts.box(ps, vc, Tex.PLAIN, -P / 2, 0.001F, -3 * P / 2, P / 2, P - 0.001F, 3 * P / 2, s.light, 0xFFD83A);
        Parts.box(ps, vc, Tex.PLAIN, -P / 2, P, -P / 2, P / 2, 1.5F * P, P / 2, s.light, 0xF29A1E);
        ps.popPose();
    }

    private static final int SLABS = 12;

    /** They go one after the other, those next to the camera last. */
    private static float slabFalls(int i) { return BREAK + 3 + 3 * BITS[i][2] + 1.5F * (1 + Mth.cos(i * Mth.TWO_PI / SLABS)); }

    /** Plates of the ground jump up, tip over the edge and slide in. They lie straight, like blocks, three on each side. */
    private void slabs(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        if (t < BREAK - 1 || t > BREAK + 24) return;
        Ground.Rim full = rim(BREAK + 14, s.room);
        Cut.keep(ps, 0, 1, 0, 0);
        for (int i = 0; i < SLABS; i++) {
            float at = slabFalls(i), tip = part(t, at, at + 5), a = i * Mth.TWO_PI / SLABS, w = P * (BITS[i][3] < 0.5F ? 4 : 5), r = full.at(a);
            if (tip >= 1) continue;
            float jump = 0.16F * Flow.pop(part(t, BREAK - 1, BREAK + 3)) + 0.05F * Mth.sin(t * 2.4F + i * 2) * (1 - tip), turn = Math.round(a / Mth.HALF_PI) * 90;
            ps.pushPose();
            ps.translate(Mth.sin(a) * r * (0.85F - 0.25F * tip * tip), jump - 0.9F * tip * tip * tip, middle(s.room) + Mth.cos(a) * r * (0.85F - 0.25F * tip * tip));
            ps.mulPose(Axis.YP.rotationDegrees(turn));
            // The middle of the plate goes over the edge: from then on it is a slide.
            ps.mulPose(Axis.XP.rotationDegrees(7 * Mth.sin(i * 3F) * part(t, BREAK, BREAK + 3) + 72 * tip * tip));
            Parts.box(ps, vc, Tex.STONE, -w, -3 * P, -4 * P, w, 0, 4 * P, s.light, 0xFFFFFF);
            Parts.box(ps, vc, Tex.HERE, -w, 0, -4 * P, w, P, 4 * P, s.light, 0xFFFFFF);
            ps.popPose();
        }
        Cut.off();
    }

    /** How hard it burns: when it breaks open, behind whoever climbs, and once more behind the back. */
    private static float roar(float t) { return Math.max(0.8F * during(t, BREAK + 2, BREAK + 11, 4), Math.max(0.55F * during(t, GRAB2 - 2, SLAM, 8), during(t, STEP2 - 6, SLAM, 4))); }

    /** How high the lava shoots up, in blocks: at the breaking, and at the end once more. */
    private static float geyser(float t) { return 3.4F * Flow.out(part(t, BREAK + 1, BREAK + 5)) * (1 - Flow.in(part(t, BREAK + 6, BREAK + 12))) + 3 * Flow.out(part(t, STEP2 - 3, STEP2 + 1)) * (1 - Flow.in(part(t, SLAM - 5, SLAM - 1))); }

    private void fire(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, mid = middle(s.room);
        if (t < BREAK || t > SLAM + 3) return;
        blaze(ps, vc, s, mid, rim(Math.min(t, SLAM - 0.5F), s.room), roar(t), geyser(t), Math.min(1, (front(s.room) - rear(s.room)) / 2.4F), Flow.pop(part(t, BREAK + 8, BREAK + 13)) * (1 - part(t, SLAM - 3, SLAM)), t >= BREAK + 4 && t <= SLAM - 1, 99, -s.room.back(), 99);
        if (t <= SLAM) embers(ps, vc, s, mid, part(t, BREAK + 2, BREAK + 6));
    }

    /**
     * What burns in a pit. hard: how high the flames are, high: the pillar of lava in blocks, slim: how thick it is, burns: the flames on the far edge, lumps: whether lava jumps up.
     * half, far, near: nothing burns further to the sides than that, and nothing further back than far, or, if near is given, nothing in front of it: no more planes are left for a cut.
     */
    private static void blaze(PoseStack ps, VertexConsumer vc, Set s, float mid, Ground.Rim rim, float hard, float high, float slim, float burns, boolean lumps, float half, float far, float near) {
        float t = s.t;
        high = Math.min(high, s.room.up() - 0.1F);
        // Nothing burns under the ground or behind a wall.
        Cut.keep(ps, 0, 1, 0, 0);
        Cut.keep(ps, 1, 0, 0, -Math.min(half, s.room.right()));
        Cut.keep(ps, -1, 0, 0, -Math.min(half, s.room.left()));
        if (near > 9) Cut.keep(ps, 0, 0, 1, far); else Cut.keep(ps, 0, 0, -1, -near);
        Parts.airy = true;
        if (high > 0.1F) spout(ps, vc, s, mid, high, slim);
        // The fire of the game, a block large, stands in the pit, and along its far edge on the ground.
        for (int i = 0; i < (s.few ? 5 : 9) && hard > 0.02F; i++) {
            float[] b = BITS[i];
            float a = i * 2.4F, r = rim.at(a) * (i == 0 ? 0 : 0.4F + 0.3F * b[5]), top = 1.9F * hard * (0.75F + 0.25F * Mth.sin(t * 0.35F + i * 2)) * (0.7F + 0.5F * b[3]);
            for (float y = top - 1; y > -1; y -= 0.875F) if (y + 1 < s.room.up()) flame(ps, vc, Mth.sin(a) * r, y, mid + Mth.cos(a) * r, 45);
        }
        for (int i = 0; i < 7 && burns > 0.02F; i++) {
            float a = Mth.PI + (i - 3) * 0.55F, r = rim.at(a) + 0.12F;
            flame(ps, vc, Mth.sin(a) * r, -1 + (0.6F + 0.4F * BITS[i][2]) * burns, mid + Mth.cos(a) * r, 0);
        }
        // Lumps of lava jump up between it.
        for (int i = 0; i < (s.few ? 8 : 20); i++) {
            float[] b = BITS[i];
            float k = (b[1] + t * (0.05F + 0.03F * b[2])) % 1, a = b[0], r = rim.at(a) * (0.2F + 0.5F * b[5]), y = 4 * k * (1 - k) * (0.5F + 1.9F * b[3]) * Math.max(0.3F, hard) - 0.15F, size = P * (b[4] < 0.4F ? 1 : b[4] < 0.85F ? 1.5F : 2);
            if (y + size > s.room.up() || !lumps) continue;
            ps.pushPose();
            ps.translate(Mth.sin(a) * r, y, mid + Mth.cos(a) * r);
            ps.mulPose(Axis.YP.rotation(b[4] * 6 + t * 0.2F));
            ps.mulPose(Axis.XP.rotation(k * 7));
            Parts.cube(ps, vc, Tex.LAVA, size, Parts.BRIGHT, 0xFFFFFF);
            ps.popPose();
        }
        Parts.airy = false;
        Cut.off();
    }

    /** They go higher than the flames. */
    private static void embers(PoseStack ps, VertexConsumer vc, Set s, float mid, float much) {
        float t = s.t;
        for (int i = 0; i < (s.few ? 8 : 26); i++) {
            float[] b = BITS[i];
            float k = (b[3] + t * (0.018F + 0.014F * b[4])) % 1, y = 0.1F + 3.6F * k;
            if (y > s.room.up()) continue;
            ps.pushPose();
            ps.translate(Mth.sin(b[0] + 2 * k) * (0.4F + 0.9F * b[2]), y, mid + Mth.cos(b[0] + 2 * k) * (0.3F + 0.6F * b[5]));
            Parts.sprite(ps, vc, i % 3 == 0 ? Tex.FLAME : Tex.EMBER, 0, 0.1F * (1 - k) * much, Parts.BRIGHT, 0xFFFFFFFF);
            ps.popPose();
        }
    }

    private static void flame(PoseStack ps, VertexConsumer vc, float x, float y, float z, float turn) {
        ps.pushPose();
        ps.translate(x, y, z);
        ps.mulPose(Axis.YP.rotationDegrees(turn));
        for (int i = 0; i < 2; i++) {
            Parts.card(ps, vc, Tex.FIRE, 0, -0.5F, 0, 0.5F, 1, Parts.BRIGHT, 0xFFFFFFFF);
            ps.mulPose(Axis.YP.rotationDegrees(90));
        }
        ps.popPose();
    }

    /** A pillar of lava, of blocks that swell and shrink on their way up, and break up at the top. */
    private static void spout(PoseStack ps, VertexConsumer vc, Set s, float mid, float high, float slim) {
        float t = s.t;
        int n = Mth.ceil(high / (6 * P));
        for (int i = 0; i < n; i++) {
            float y = high - (n - i) * 6 * P, k = i / (float) n, swell = Mth.sin(i * 1.9F - t * 1.3F);
            int w = Math.max(1, Math.round((6 - 2.5F * k + 1.2F * swell) * slim));
            ps.pushPose();
            ps.translate(P * Math.round(1.4F * Mth.sin(i * 1.3F + t * 0.7F) * k), y, mid + P * Math.round(1.4F * Mth.cos(i * 1.7F + t * 0.6F) * k));
            Parts.box(ps, vc, Tex.LAVA, -w * P, 0, -w * P, w * P, 6 * P, w * P, Parts.BRIGHT, i % 3 == 0 ? 0xFFFFFF : i % 3 == 1 ? 0xFFD8B0 : 0xF0B090);
            ps.popPose();
        }
        // What falls back from the top, all round.
        for (int i = 0; i < (s.few ? 5 : 12); i++) {
            float[] b = BITS[i + 20];
            float k = (b[1] + t * 0.09F) % 1, r = 0.2F + 0.9F * k * b[2] * slim, y = high * (1 - k * k) + 0.5F * k * (1 - k), size = P * (b[4] < 0.5F ? 1 : 2);
            if (y + size > s.room.up()) continue;
            ps.pushPose();
            ps.translate(Mth.sin(b[0]) * r, y, mid + Mth.cos(b[0]) * r);
            ps.mulPose(Axis.XP.rotation(k * 6));
            Parts.cube(ps, vc, Tex.LAVA, size, Parts.BRIGHT, 0xFFFFFF);
            ps.popPose();
        }
    }

    /** Where the two sides have met, broken blocks stand up in a row. */
    private void scar(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        if (t < SLAM - 1) return;
        float up = Flow.pop(part(t, SLAM - 1, SLAM + 3)), sink = ease(t, before + 10, before + after - 3), wide = Math.min(1.35F, s.room.sides() - 0.15F);
        for (int i = 0; i < 11; i++) {
            float[] b = BITS[i];
            float edge = Math.abs(i / 5F - 1), x = (i / 5F - 1) * wide, h = P * Math.round(2 + (1 - edge) * 4 + 2 * b[2]), w = P * (b[3] < 0.5F ? 2 : 3), lift = hop(t, SLAM + 1, SLAM + 6 + 3 * b[5], 0.1F + 0.2F * b[4]);
            ps.pushPose();
            ps.translate(x, -h * (1 - up) - (h + P) * sink + lift + 0.0007F * i, middle(s.room) + (i % 2 == 0 ? P : -P));
            ps.mulPose(Axis.ZP.rotation(lift * 1.5F * (b[1] - 0.5F)));
            boolean hot = i % 3 == 1;
            Parts.box(ps, vc, hot ? Tex.MAGMA : i % 3 == 0 ? Tex.NETHERRACK : Tex.STONE, -w, -P, -w, w, h - P, w, hot ? Parts.lit(s.light, 14 - (int) (10 * part(t, SLAM + 6, before + 14))) : s.light, 0xFFFFFF);
            Parts.box(ps, vc, hot ? Tex.MAGMA : Tex.HERE, -w, h - P, -w, w, h, w, s.light, 0xFFFFFF);
            ps.popPose();
        }
    }

    /** One small flame has got away: it comes up in front of the foot, dances, and is trodden out. */
    private void lick(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, up = Flow.pop(part(t, LICK - 1, LICK + 3)) * (1 - part(t, LICK + 6, LICK + 7.5F));
        if (up <= 0.02F) return;
        ps.pushPose();
        ps.translate(-0.14F + 0.05F * Mth.sin(t * 1.1F), 0.22F * up + 0.05F * Math.abs(Mth.sin(t * 0.9F)), 0.24F);
        Parts.sprite(ps, vc, Tex.FLAME, 0, 0.25F * up, Parts.BRIGHT, 0xFFFFFFFF);
        ps.popPose();
    }

    // ---- smoke and dust ---------------------------------------------------------------------------

    @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
        if (!big) {
            dust(ps, vc, s, BURST, 10, 0, DUG, 0.7F, 0.12F, 0xB08A60);
            dust(ps, vc, s, HEAD, 10, 0, DUG, 0.7F, 0.12F, 0xB08A60);
            dust(ps, vc, s, HEAVE, 16, 0, DUG, 1.1F, 0.15F, 0xB08A60);
            dust(ps, vc, s, LAND, 14, 0, 0, 0.9F, 0.13F, 0xC8B090);
            dust(ps, vc, s, LAND + 5, 10, 0, DUG, 0.8F, 0.13F, 0xB08A60);
            dust(ps, vc, s, SHAKE + 3, 14, 0, 0, 1, 0.14F, 0xB08A60);
            return;
        }
        float mid = middle(s.room), front = front(s.room);
        smoke(ps, vc, s, mid, during(s.t, BREAK + 6, SLAM + 8, 8));
        hell(ps, vc, s, ease(s.t, GRAB - 3, GRAB) * (1 - ease(s.t, STOOD - 2, STEP2 + 2)));
        dust(ps, vc, s, CRACK, 14, 0, mid, 1.2F, 0.14F, 0xB8A088);
        dust(ps, vc, s, BREAK, 26, 0, mid, 2.2F, 0.22F, 0x8A7466);
        dust(ps, vc, s, BREAK + 7, 20, 0, mid, 2.4F, 0.2F, 0x7A665A);
        dust(ps, vc, s, GRAB, 6, -0.29F, front + 0.3F, 0.4F, 0.1F, 0xC8B090);
        dust(ps, vc, s, GRAB2, 6, 0.29F, front + 0.3F, 0.4F, 0.1F, 0xC8B090);
        dust(ps, vc, s, FOOT, 8, -0.12F, front + 0.3F, 0.6F, 0.11F, 0xC8B090);
        dust(ps, vc, s, STEP, 8, -0.12F, front / 2, 0.6F, 0.11F, 0xC8B090);
        dust(ps, vc, s, STEP2, 8, 0.12F, 0, 0.6F, 0.11F, 0xC8B090);
        dust(ps, vc, s, SLAM, 40, 0, mid, 2.8F, 0.26F, 0x8A7466);
        dust(ps, vc, s, LICK + 7, 14, -0.12F, 0.2F, 0.8F, 0.13F, 0x5A5452);
    }

    /** Thick smoke out of the pit, lit from below. */
    private static void smoke(PoseStack ps, VertexConsumer vc, Set s, float mid, float much) {
        float t = s.t;
        if (much <= 0.02F) return;
        for (int i = 0; i < (s.few ? 8 : 30); i++) {
            float[] b = BITS[i];
            float k = (b[1] + t * (0.014F + 0.01F * b[2])) % 1, y = 0.5F + (1.6F + 2.2F * b[3]) * k;
            if (y + 0.3F > s.room.up()) continue;
            ps.pushPose();
            ps.translate(Mth.sin(b[0]) * (0.7F + 0.7F * k), y, mid - 0.4F + Mth.cos(b[0]) * 0.5F);
            Parts.sprite(ps, vc, Tex.PUFF, k, 0.2F + 0.25F * k, s.light, (int) (235 * much) << 24 | Parts.mix(0xB0522A, 0x54463E, k * 2.2F));
            ps.popPose();
        }
    }

    /** The light of the lava on whoever climbs out of it: from below, in steps of four pixels, less and less the higher it is. */
    private static void hell(PoseStack ps, VertexConsumer vc, Set s, float k) {
        float t = s.t;
        if (k <= 0.01F || s.doll.gone) return;
        Matrix4f back = new Matrix4f(ps.last().pose()).invert();
        Vector3f at = new Vector3f();
        Cut.keep(ps, 0, 1, 0, 0);
        for (Skin.Limb limb : Skin.Limb.values()) {
            if (limb == Skin.Limb.HEAD) continue;
            boolean body = limb == Skin.Limb.BODY;
            float wide = PIXEL * (body ? 4.3F : 2.3F), deep = PIXEL * 2.3F, out = body ? 0 : PIXEL;
            ps.pushPose();
            s.doll.limb(ps, limb);
            if (s.doll.motion instanceof Held h) ps.translate(0, -h.out(limb) * PIXEL, 0);
            // The arms hang a little outside of their joint.
            float x = limb == Skin.Limb.RIGHT_ARM ? -out : limb == Skin.Limb.LEFT_ARM ? out : 0;
            for (int i = 0; i < 3; i++) {
                float y0 = -PIXEL * (4 * i + (body ? 4 : 2)), y1 = y0 + 4 * PIXEL;
                back.transformPosition(ps.last().pose().transformPosition(at.set(0, y0 + 2 * PIXEL, 0)));
                float a = 0.55F * (1 - part(at.y, 0.15F, 1));
                Parts.glass(ps, vc, Tex.PLAIN, x - wide, y0, -deep, x + wide, y1, deep, Parts.BRIGHT, (int) (255 * a * k * (0.85F + 0.15F * Mth.sin(t * 0.7F))) << 24 | 0xFF6414);
            }
            ps.popPose();
        }
        Cut.off();
    }

    /** Small clouds of the game that roll away from a hit. */
    private static void dust(PoseStack ps, VertexConsumer vc, Set s, int at, int n, float x, float z, float reach, float half, int rgb) {
        float age = s.t - at;
        if (age <= 0 || age > 24) return;
        for (int i = 0; i < n; i += s.few ? 2 : 1) {
            float[] b = BITS[(i * 3 + at) % BITS.length];
            float k = age / (10 + 12 * b[2] * Math.min(1, reach / 2));
            if (k >= 1) continue;
            float a = i * Mth.TWO_PI / n + b[1], far = reach * (0.3F + 0.7F * Flow.out(k)) * (0.6F + 0.5F * b[1]) * (Mth.cos(a) > 0.6F ? 0.7F : 1);
            ps.pushPose();
            ps.translate(x + Mth.sin(a) * far, half + 0.3F * reach * k * b[4], z + Mth.cos(a) * far);
            Parts.sprite(ps, vc, Tex.PUFF, k, half * (0.8F + 0.7F * b[3]), s.light, 0xE6000000 | (i % 2 == 0 ? rgb : Parts.mix(rgb, 0xFFFFFF, 0.18F)));
            ps.popPose();
        }
    }

    // ---- light ------------------------------------------------------------------------------------

    @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
        if (!big) return;
        float t = s.t, mid = middle(s.room), open = open(t) * shut(t), hard = roar(t), beat = 0.85F + 0.15F * Mth.sin(t * 0.7F);
        ps.pushPose();
        ps.translate(0, 0, mid);
        float cracks = part(t, CRACK, CRACK + 5) * (1 - ease(t, SLAM + 2, before + 14));
        Glow.pool(ps, vc, 1.4F + 1.8F * cracks, HOT, (0.3F * cracks + 0.5F * after(t, CRACK, 0.3F) + 0.6F * open) * beat * strength);
        ps.translate(0, 0.5F, 0);
        Glow.add(ps, vc, unit * 1.6F, HOT, 0.22F * open * hard * strength);
        Glow.add(ps, vc, unit * (1.4F + 1.4F * Flow.out((t - BREAK) / 6)), HOT, 0.45F * after(t, BREAK + 1, 0.4F) * strength);
        Glow.add(ps, vc, unit * (2 + 2 * Flow.out((t - SLAM) / 5)), unit * 0.35F, HOT, 0.6F * after(t, SLAM, 0.4F) * strength);
        ps.popPose();
        float place = front(s.room) + 0.3F;
        foot(ps, vc, s, unit, strength, -0.12F, place, FOOT);
        foot(ps, vc, s, unit, strength, -0.12F, place / 2, STEP);
        foot(ps, vc, s, unit, strength, 0.12F, 0, STEP2);
        foot(ps, vc, s, unit, strength, -0.12F, 0, CLOSE);
    }

    // ---- the ray ----------------------------------------------------------------------------------

    /** From inside to outside: how wide compared to the pit, how strong, and the colour below and above. */
    private static final float[][] LAYERS = {{0.34F, 0.42F}, {0.66F, 0.26F}, {1, 0.2F}};
    private static final int[][] FIRES = {{0xFFA83C, 0xFF3A0A}, {0xFF5A10, 0xD01A06}, {0xF02E06, 0x8C0A06}};
    /** The same for what one sees through: the colour of the pillar, whatever is behind it. */
    private static final float[] TINTS = {0.5F, 0.42F, 0.46F};
    private static final int[][] REDS = {{0xFF8A2A, 0xF03A0A}, {0xFF5210, 0xB81408}, {0xD02A08, 0x780A08}};
    /** Around the pit, and up: the pieces get longer, like the light gets calmer. */
    private static final int ROUND = 12, UP = 11;
    private static final float HIGHEST = 22;
    /** The light needs so long to get up, and to leave when the pit has shut. */
    private static final int RISE = 5, LEAVE = 9;

    /** How strong the light out of the pit is: it bursts out, beats like a heart, and flares up once more behind whoever walks away from it, until it is cut off. */
    private static float ray(float t) {
        float beat = Math.max(after(t % 14, 0, 0.35F), 0.7F * after(t % 14, 4, 0.35F));
        return part(t, BREAK, BREAK + 2) * (0.72F + 0.5F * after(t, BREAK + 1, 0.16F) + 0.14F * beat + 0.3F * ease(t, STOOD - 3, STEP + 3)) * (1 - ease(t, SLAM + 1, SLAM + LEAVE));
    }

    /** Hell shines out of the hole: a pillar of light up into the sky, with shafts all round that swing slowly, and streaks that run up in it. When the pit shuts, it is cut off below and flies away. */
    @Override boolean rays() { return big; }

    @Override void rays(PoseStack ps, VertexConsumer vc, Set s, float strength) {
        float t = s.t, mid = middle(s.room);
        leaks(ps, vc, s, mid, part(t, CRACK, BREAK) * (1 - part(t, BREAK + 1, BREAK + 4)), strength);
        if (t > SLAM + LEAVE) return;
        // The last light goes through the gap that is left, and that is all the brighter.
        float thin = t < SLAM - 4 ? 1 : t < SLAM ? Math.max(0.16F, shut(t)) : 0.16F, a = Math.min(1.55F, s.room.sides() + 0.1F) * Math.max(0.35F, t < SLAM ? open(t) : 1) * 0.92F, b = (front(s.room) - rear(s.room)) / 2 * Math.max(0.35F, t < SLAM ? open(t) : 1) * thin * 0.92F;
        pillar(ps, vc, s, mid, a, b, ray(t) * strength, 1 + 0.7F * (1 - thin), part(t, BREAK, BREAK + RISE), part(t, SLAM, SLAM + LEAVE), t < SLAM ? Flow.out(part(t, BREAK + 1, BREAK + 8)) : 0);
    }

    /**
     * The pillar itself, round the middle of the pit, a wide and b deep to each side. more: how much brighter it is because it is squeezed. up: how far its top has come, cut: how far it
     * has flown away from the ground, both 0 to 1. come: how long the shafts around it are.
     */
    private static void pillar(PoseStack ps, VertexConsumer vc, Set s, float mid, float a, float b, float power, float more, float up, float cut, float come) {
        if (power <= 0.01F) return;
        float t = s.t, most = Math.min(s.room.up() - 0.03F, HIGHEST), top = most * Flow.out(up), from = most * cut * cut, run = t * 0.42F;
        if (top - from < 0.2F) return;
        power *= more;
        // Seen in the game with Complementary: what one sees through is paler there, so the light itself has to do more. In the sun it is the other way round: light on bright sand is only white, the body has to carry the colour.
        float noon = Glow.noon;
        if (Glow.hot() && !Glow.tint) power *= 1.55F - 0.4F * noon;
        // Between walls it goes straight up, in the open it gets wider.
        float beside = s.room.sides(), behind = s.room.back() + mid, leans = 0.035F * Mth.clamp((Math.min(beside, behind) - 1.5F) / 3, 0, 1);
        ps.pushPose();
        ps.translate(0, 0, mid);
        for (int l = s.few ? 1 : 0; l < LAYERS.length; l++) {
            float wide = LAYERS[l][0], strong = (Glow.tint ? TINTS[l] * (1 + 0.75F * noon) : LAYERS[l][1]) * Math.min(Glow.tint ? 1.15F : 9, power);
            float y0 = from;
            for (int i = 0; i < UP; i++) {
                float k = (i + 1F) / UP, y1 = from + (top - from) * k * (0.35F + 0.65F * k), mean = (y0 + y1) / 2 / HIGHEST;
                // Strong at the ground, and a long way up still something.
                float fade = (float) Math.pow(1 - Math.min(1, mean), Glow.tint ? 1.7F - 0.8F * noon : 1.7F) * (i == UP - 1 && most == HIGHEST ? 0.4F : 1);
                int[] fire = (Glow.tint ? REDS : FIRES)[l];
                int rgb = Parts.mix(fire[0], fire[1], mean * 2.4F);
                if (Glow.tint && noon > 0) rgb = Parts.mix(rgb, 0x8A0A00, 0.6F * noon);
                for (int j = 0; j < ROUND; j++) {
                    float p = j * Mth.TWO_PI / ROUND + l * 0.26F, q = p + Mth.TWO_PI / ROUND, flare0 = 1 + leans * y0 * wide, flare1 = 1 + leans * y1 * wide;
                    // The mouth of the pit is not round, and every wall of the pillar has its own strength.
                    float own = 0.75F + 0.5F * BITS[(j * 5 + l * 7) % BITS.length][3] + 0.18F * Mth.sin(t * 0.35F + j * 2.1F + l);
                    // Its lower end is ragged, and so is the upper one.
                    float torn = from > 0 && i == 0 ? Math.min(y1 - y0, 2.6F * BITS[(j * 7 + l * 11) % BITS.length][2]) : 0, low = y0 + torn, high = i == UP - 1 && top < most ? y1 - (y1 - y0) * BITS[(j * 3 + l) % BITS.length][4] : y1;
                    float x0 = Mth.sin(p) * a * wide, z0 = Mth.cos(p) * b * wide, x1 = Mth.sin(q) * a * wide, z1 = Mth.cos(q) * b * wide, u = j * 0.5F + l * 0.3F;
                    Glow.wall(ps, vc, x0 * flare0, low, z0 * flare0, x1 * flare0, low, z1 * flare0, x1 * flare1, high, z1 * flare1, x0 * flare1, high, z0 * flare1, u, u + 0.5F, low - run * (1 + 0.4F * l), high - run * (1 + 0.4F * l), rgb, strong * fade * own);
                }
                y0 = y1;
            }
        }
        // A ceiling stops it, and lights up there.
        if (most < HIGHEST && top > most - 0.05F && from < most - 0.3F) for (int l = 0; l < 3; l++) {
            float x = a * (0.5F + 0.4F * l), z = Math.min(b * (0.6F + 0.45F * l), Math.max(b, behind));
            x = Math.min(x, Math.max(a, beside));
            float y = most - 0.01F * l, k = (Glow.tint ? 0.4F : 0.5F) * power * (1 - 0.28F * l);
            Glow.wall(ps, vc, -x, y, -z, x, y, -z, x, y, z, -x, y, z, 0, x * 2, 0, z * 2, (Glow.tint ? REDS : FIRES)[l][0], k);
        }
        if (come > 0) shafts(ps, vc, s, power, a, b, run, beside, behind, come);
        ps.popPose();
    }

    private static final Vector3f ROOT = new Vector3f(), TIP = new Vector3f();

    /** Shafts that lean out of the pit on all sides, longer and shorter ones, and swing. */
    private static void shafts(PoseStack ps, VertexConsumer vc, Set s, float power, float a, float b, float run, float beside, float behind, float come) {
        if (power <= 0.01F) return;
        float t = s.t;
        for (int i = 0; i < (s.few ? 5 : 11); i++) {
            float[] r = BITS[i * 3 + 1];
            float at = i * Mth.TWO_PI / 11 + 0.5F * r[1] + 0.012F * t * (i % 2 == 0 ? 1 : -1), lean = 0.3F + 0.55F * r[2] + 0.07F * Mth.sin(t * 0.09F + i), far = Math.min(s.room.up() - 0.05F, (3.2F + 4.8F * r[3]) * come);
            // Those that would point into the lens lean less.
            if (Mth.cos(at) > 0.4F) lean *= 0.45F;
            float x = Mth.sin(at), z = Mth.cos(at);
            // They stay on this side of the walls.
            lean = Math.min(lean, Math.min(Math.max(0.05F, beside - a * 0.45F) / Math.max(0.05F, Math.abs(x) * far), z > 0 ? 9 : Math.max(0.05F, behind - b * 0.45F) / Math.max(0.05F, -z * far)));
            ROOT.set(x * a * 0.45F, 0.05F, z * b * 0.45F);
            TIP.set(ROOT).add(x * lean * far, far, z * lean * far);
            float blink = 0.65F + 0.35F * Mth.sin(t * (0.2F + 0.15F * r[4]) + i * 1.7F);
            Glow.shaft(ps, vc, ROOT, TIP, 0.1F, 0.24F + 0.3F * r[5], Glow.tint ? Parts.mix(0xFF6A18, 0xC03000, Glow.noon) : 0xFF9430, Glow.tint ? Parts.mix(0xA81608, 0x7A0800, Glow.noon) : 0xC8200A, (Glow.tint ? 0.42F + 0.3F * Glow.noon : 0.55F) * Math.min(Glow.tint ? 1 : 9, power) * blink, Glow.tint ? -0.25F : 0, 9, run * 1.6F);
        }
    }

    /** Before the ground breaks, light already comes out of the cracks, thin and high, in time with the shaking. */
    private static void leaks(PoseStack ps, VertexConsumer vc, Set s, float mid, float k, float strength) {
        if (k <= 0.01F) return;
        float t = s.t;
        for (int i = 0; i < 9; i++) {
            float[] r = BITS[i * 4 + 2];
            float at = i * Mth.TWO_PI / 9 + r[1], out = 0.15F + 0.75F * r[2] * k, high = Math.min(s.room.up(), (0.5F + 2.2F * r[3]) * k * (0.7F + 0.3F * Mth.sin(t * 2.3F + i * 2)));
            ROOT.set(Mth.sin(at) * out, 0.02F, mid + Mth.cos(at) * out);
            TIP.set(ROOT).add(Mth.sin(at) * 0.25F * high, high, Mth.cos(at) * 0.25F * high);
            Glow.shaft(ps, vc, ROOT, TIP, 0.035F, 0.09F, 0xFFC060, 0xE03A0A, 0.9F * k * strength, 0, 4, t * 0.5F);
        }
    }

    /** It lights up everything around, from the pit. */
    @Override float lamp(float t, Room room, Vector3f at) {
        if (!big) return super.lamp(t, room, at);
        float hell = Math.min(1, ray(t)) + 0.35F * part(t, CRACK, CRACK + 3) * (t < BREAK + 2 ? 1 : 0);
        at.set(0, 1.1F, Mth.lerp(ease(t, SLAM, SLAM + 6), middle(room) * 0.6F, 0));
        return Math.max(super.lamp(t, room, at) * (t < BREAK ? 0.55F : 1), 14 * Math.min(1, hell));
    }

    private static void foot(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength, float x, float z, int at) {
        ps.pushPose();
        ps.translate(x, 0.05F, z);
        Glow.add(ps, vc, unit * 0.4F, unit * 0.22F, HOT, 0.7F * after(s.t, at, 0.12F) * strength);
        ps.popPose();
    }

    @Override void sound(int t, Room room, Noise.At at) {
        if (!big) {
            if (t == 1 || t == 5) at.play(SoundEvents.ROOTED_DIRT_BREAK, 0.7F, 0.6F);
            if (t == BURST) { at.play(SoundEvents.ROOTED_DIRT_BREAK, 1, 0.8F); at.play(SoundEvents.CHICKEN_EGG, 0.7F, 0.8F); }
            if (t == PAT || t == PAT + 3 || t == PAT + 6) at.play(SoundEvents.GRASS_HIT, 1, 1 + 0.12F * (t - PAT) / 3);
            if (t == SECOND) at.play(SoundEvents.ROOTED_DIRT_BREAK, 0.8F, 1);
            if (t == SLAP) at.play(SoundEvents.GRASS_FALL, 1, 0.9F);
            if (t == HEAD) { at.play(SoundEvents.CHICKEN_EGG, 1, 0.6F); at.play(SoundEvents.GRASS_BREAK, 1, 0.8F); }
            if (t == HEAVE) { at.play(SoundEvents.SLIME_JUMP, 0.9F, 1.1F); at.play(SoundEvents.GRAVEL_BREAK, 1, 0.8F); }
            if (t == LAND) at.play(SoundEvents.PLAYER_SMALL_FALL, 1, 1);
            if (t == SHAKE) at.play(SoundEvents.WOLF_SHAKE, 0.9F, 1);
            if (t == SHAKE + 12) at.play(SoundEvents.CHERRY_LEAVES_PLACE, 0.9F, 1.4F);
            return;
        }
        if (t == 1) at.play(SoundEvents.ROOTED_DIRT_BREAK, 0.7F, 0.6F);
        if (t == POKE) at.play(SoundEvents.ROOTED_DIRT_BREAK, 0.9F, 0.9F);
        if (t == CRACK) { at.play(SoundEvents.DEEPSLATE_BREAK, 1, 0.5F); at.play(SoundEvents.WARDEN_HEARTBEAT, 1, 0.6F); }
        if (t == BREAK) { at.play(SoundEvents.GENERIC_EXPLODE, 0.8F, 0.6F); at.play(SoundEvents.DEEPSLATE_BREAK, 1, 0.7F); }
        // The ray: it shoots up, hums, and is switched off by the ground.
        if (t == BREAK) at.play(SoundEvents.BEACON_ACTIVATE, 1, 0.5F);
        if (t == BREAK + 1) at.play(SoundEvents.WARDEN_SONIC_BOOM, 0.55F, 0.7F);
        if (t == GRAB + 4) at.play(SoundEvents.BEACON_AMBIENT, 1, 0.5F);
        if (t == SLAM) at.play(SoundEvents.BEACON_DEACTIVATE, 1, 0.6F);
        if (t == BREAK + 6) at.play(SoundEvents.FIRECHARGE_USE, 1, 0.5F);
        if (t == GRAB || t == GRAB2) at.play(SoundEvents.ANCIENT_DEBRIS_PLACE, 1, 0.7F);
        if (t == PUSH + 2) at.play(SoundEvents.GRAVEL_BREAK, 0.8F, 0.6F);
        if (t == FOOT || t == STEP || t == STEP2) { at.play(SoundEvents.NETHERITE_BLOCK_STEP, 1, 0.6F); at.play(SoundEvents.FIRE_EXTINGUISH, 0.15F, 1.6F); }
        if (t == STEP2 - 3) at.play(SoundEvents.BLAZE_SHOOT, 0.6F, 0.5F);
        if (t == SLAM) { at.play(SoundEvents.MACE_SMASH_GROUND_HEAVY, 1, 0.6F); at.play(SoundEvents.GENERIC_EXPLODE, 0.6F, 0.8F); }
        if (t == LICK) at.play(SoundEvents.FIRECHARGE_USE, 0.3F, 1.8F);
        if (t == LICK + 8) { at.play(SoundEvents.FIRE_EXTINGUISH, 0.7F, 1.3F); at.play(SoundEvents.PLAYER_SMALL_FALL, 1, 0.8F); }
    }

    // ---- the way out --------------------------------------------------------------------------------

    /** Stamps on the ground until it gives way, hangs there for a moment, and waves. Then once more out of the hole, with the flower. */
    private final class Plunge extends Exit {
        /** The foot comes down, the ground is gone, the figure notices it and falls, and lies at the bottom. */
        private static final int STAMP = 8, POP = 12, DROP = 24, THUD = 28;
        /** One arm comes up again and waves, something pulls at it, pulls it down, the hole shuts, and the flower lands on it. */
        private static final int REACH = 30, TUG = 38, YANK = 40, SNAP = 45, REST = 49;
        private static final int[] KNOCKS = {POP, THUD, SNAP};
        /** How far the shoulder is beside the middle of the hole, so that the hand is in the middle. */
        private static final float ASIDE = 0.4F;

        Plunge() { super(SceneCrawl.this, 42, 37); }

        /** Until the flower has landed. */
        @Override int last() { return 11; }

        @Override float far() { return SceneCrawl.this.far(); }

        @Override float wide() { return SceneCrawl.this.wide(); }

        @Override void figure(float t, Room room, Doll d) {
            if (t < THUD) { falls(t, d); return; }
            // Down there nobody sees how it gets up.
            d.gone = t < REACH - 1 || t >= YANK + 1.5F;
            d.x = ASIDE;
            d.y = -1.5F;
            // The arm always points up, also while the hand is still under the ground.
            float side = sway(t), rise = grip(t) - d.y - SHOULDER - 0.02F, up = Math.max(rise, 0.3F);
            d.st.lift = 180 - (float) Math.toDegrees(Mth.atan2(side, up));
            d.motion = new Held((Mth.sqrt(side * side + up * up) - ARM + rise - up) / PIXEL, 0, 8.2F, Skin.STILL);
        }

        private void falls(float t, Doll d) {
            // A look down between the feet, one foot up, and down with it.
            float look = during(t, 1, POP + 4.5F, 3), foot = ease(t, 2.5F, 5.5F) * (1 - Flow.in(part(t, STAMP - 1.5F, STAMP))), hit = wobble(t, STAMP, 1.5F, 0.45F), hang = Flow.pop(part(t, POP, POP + 3));
            d.pivot = HIP;
            d.pitch = 9 * look * (1 - 0.5F * hang) - 5 * foot;
            d.roll = -5 * foot;
            d.st.rightLeg = -78 * foot - d.pitch;
            d.st.leftLeg = -d.pitch;
            d.st.leftApart = -d.roll;
            d.st.headPitch = 40 * look - 6 * (1 - look) * hang;
            d.st.lift = 26 * foot + 24 * Math.max(0, hit);
            d.st.leftOut = 34 * foot + 24 * Math.max(0, hit);
            d.squash(0.2F * hit * (1 - hang));
            // Everything rattles, and it already knows that this was one too many.
            float rattles = part(t, STAMP + 1, POP) * (1 - hang);
            d.x = 0.03F * Mth.sin(t * 5.3F) * rattles;
            d.st.headTilt = 14 * Mth.sin(t * 1.4F) * rattles;
            if (t < POP) return;
            // The ground is gone, but the figure has not noticed yet: it treads in the air. Then it looks up, straight at you, and lifts one hand.
            float tread = hang * (1 - part(t, DROP - 1, DROP)), k = part(t, DROP, THUD), wave = during(t, POP + 4, DROP + 3, 2);
            d.y = 0.2F * hang + 0.025F * Mth.sin(t * 1.3F) * tread;
            d.st.rightLeg += 15 * Mth.sin(t * 1.5F) * tread;
            d.st.leftLeg -= 15 * Mth.sin(t * 1.5F) * tread;
            d.st.headTilt += 11 * wave;
            d.st.lift += 18 * hang + (122 + 24 * Mth.sin((t - POP - 5) * 1.9F)) * wave;
            d.st.leftOut += 18 * hang;
            if (k <= 0) return;
            // The feet go first and the head comes after, with the arms straight up.
            float down = 2.4F * k * k, longer = Math.min(0.32F, down / 1.85F) * (1 - part(t, DROP + 2.2F, THUD)), arms = Flow.out(part(t, DROP, DROP + 2.5F));
            d.y -= down;
            d.sy = 1 + longer;
            d.sx = d.sz = 1 - 0.5F * longer;
            d.st.lift = Mth.lerp(arms, d.st.lift, 168);
            d.st.leftOut = Mth.lerp(arms, d.st.leftOut, 168);
            d.st.headPitch -= 14 * arms;
        }

        /** Where the hand is: how far to the side, twice there and back, and how high. */
        private static float sway(float t) { return 0.4F * Mth.sin((t - REACH - 2) * Mth.TWO_PI / 3) * during(t, REACH + 1.5F, TUG + 0.5F, 1.2F); }

        private static float grip(float t) {
            float up = 1.08F * Flow.pop(part(t, REACH - 1, REACH + 2)), tug = Flow.pop(part(t, TUG, TUG + 1)) * 0.34F - 0.1F * ease(t, TUG + 1, YANK), yank = Flow.in(part(t, YANK, YANK + 1.5F));
            return -0.3F + 1.14F * up - tug - 1.4F * yank + 0.02F * Mth.sin(t * 6) * during(t, TUG, YANK + 1, 1);
        }

        /** The flower: held up in the hand, then it hangs in the air for a moment like somebody else did, and lands on the closed hole. */
        private void flower(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, sink = ease(t, before + 14, before + after - 2);
            if (t < REACH - 1 || sink >= 1) return;
            ps.pushPose();
            Cut.keep(ps, 0, 1, 0, 0);
            if (t < YANK) {
                float x = sway(t), y = grip(t), lean = (float) Math.toDegrees(Mth.atan2(x, y + 1.5F - SHOULDER));
                ps.translate(-x, y - 0.03F, 0);
                ps.mulPose(Axis.ZP.rotationDegrees(lean));
                turf(ps, vc, s, -22 * Mth.sin((t - REACH - 2.7F) * Mth.TWO_PI / 3) * during(t, REACH + 1.5F, TUG + 0.5F, 1.2F) + 26 * wobble(t, TUG, 1.6F, 0.4F));
            } else {
                float held = grip(YANK) - 0.03F, k = part(t, SNAP - 1, REST), bump = 0.07F * wobble(t, YANK, 1.5F, 0.4F), hit = t < REST ? 0 : 0.22F * wobble(t, REST, 1.3F, 0.4F), lies = (7.5F - 1.8F * ease(t, REST + 1, REST + 6)) * P;
                ps.translate(0, Mth.lerp(k * k, held + bump, lies) - (lies + 8 * P) * sink + hop(t, REST, REST + 4, 0.1F), 0);
                ps.scale(1 + 0.5F * hit, 1 - hit, 1 + 0.5F * hit);
                turf(ps, vc, s, 26 * wobble(t, YANK, 1.3F, 0.3F) + 36 * wobble(t, REST, 1.1F, 0.2F));
            }
            ps.popPose();
            Cut.off();
        }

        /** How far the hole is open. It snaps shut like a mouth. */
        private static float gapes(float t) { return Flow.pop(part(t, POP - 0.5F, POP + 1.5F)) * (1 - Flow.in(part(t, SNAP - 2, SNAP))); }

        @Override void cut(PoseStack ps, Set s) { if (s.t >= POP) Cut.keep(ps, 0, 1, 0, 0); }

        @Override void camera(float t, Room room, Cam c) {
            // Close when it looks at you, and down to the hole.
            float low = ease(t, DROP, REACH + 1), down = during(t, 2, POP + 3, 4), look = during(t, POP + 1, DROP + 5, 4);
            c.y = -0.22F * down - 0.7F * low;
            c.near = 1 - 0.08F * down - 0.16F * look - 0.3F * low * (1 - look);
            c.shake = 0.07F * after(t, STAMP, 0.6F) + 0.03F * part(t, STAMP + 1, POP) * (t < POP ? 1 : 0) + 0.08F * after(t, POP, 0.5F) + 0.05F * after(t, THUD, 0.5F) + 0.08F * after(t, SNAP, 0.4F);
        }

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, fade = 1 - ease(t, before + 8, before + after - 2);
            Ground.cracks(ps, vc, 3, 7, 0.1F, 1.25F, 0.55F * part(t, STAMP, STAMP + 1.5F) + 0.45F * part(t, STAMP + 1.5F, POP), 0.12F, s.light, (int) (200 * fade) << 24 | 0x2E1D10);
            shaft(ps, vc, s, 0, gapes(t));
            if (t < POP) Ground.shadow(ps, vc, 0, 0, 0.36F, 0.3F, 0, s.light);
        }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            // They have slid on top of one another, so they have further to go than their own height.
            if (t > POP - 1 && t < before + after - 2) clods(ps, vc, s, 0, 1, 0.3F * ease(t, REST, REST + 6) + 1.6F * ease(t, before + 14, before + after - 2), Flow.pop(part(t, POP - 1, POP + 1)), gapes(t), 0, 0.02F * during(t, REACH, YANK + 2, 2), KNOCKS);
            burst(ps, vc, s, STAMP, 8, -0.12F, 0, 0.7F, 0.45F, false);
            burst(ps, vc, s, POP, 22, 0, 0, 1.2F, 0.9F, false);
            burst(ps, vc, s, THUD, 7, 0, 0, 1.2F, 0.5F, false);
            burst(ps, vc, s, REACH, 7, 0, 0, 1.4F, 0.45F, false);
            burst(ps, vc, s, SNAP, 20, 0, 0, 1.5F, 0.55F, false);
            burst(ps, vc, s, REST, 5, 0, 0, 0.5F, 0.3F, false);
            flower(ps, vc, s);
        }

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            dust(ps, vc, s, STAMP, 8, -0.12F, 0, 0.6F, 0.1F, 0xC8B090);
            dust(ps, vc, s, POP, 16, 0, 0, 1.1F, 0.15F, 0xB08A60);
            dust(ps, vc, s, THUD, 14, 0, 0, 0.8F, 0.16F, 0xB08A60);
            dust(ps, vc, s, SNAP, 24, 0, 0, 1.4F, 0.18F, 0xB08A60);
            dust(ps, vc, s, REST, 6, 0, 0, 0.5F, 0.1F, 0xC8B090);
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == 4) at.play(SoundEvents.ARMOR_EQUIP_LEATHER, 0.6F, 1.1F);
            if (t == STAMP) { at.play(SoundEvents.PLAYER_SMALL_FALL, 1, 0.9F); at.play(SoundEvents.ROOTED_DIRT_BREAK, 0.8F, 0.6F); }
            if (t == POP) { at.play(SoundEvents.CHICKEN_EGG, 1, 0.6F); at.play(SoundEvents.ROOTED_DIRT_BREAK, 1, 0.8F); }
            if (t == DROP) at.play(SoundEvents.ENDER_PEARL_THROW, 0.9F, 0.7F);
            if (t == THUD) { at.play(SoundEvents.PLAYER_BIG_FALL, 0.9F, 0.8F); at.play(SoundEvents.GRAVEL_BREAK, 0.8F, 0.6F); }
            if (t == REACH) at.play(SoundEvents.CHICKEN_EGG, 0.8F, 0.9F);
            if (t == TUG) at.play(SoundEvents.SLIME_BLOCK_STEP, 0.9F, 1.3F);
            if (t == YANK) at.play(SoundEvents.SLIME_JUMP, 0.9F, 1.4F);
            if (t == SNAP) { at.play(SoundEvents.CHICKEN_EGG, 1, 0.5F); at.play(SoundEvents.ROOTED_DIRT_BREAK, 1, 0.6F); }
            if (t == REST) at.play(SoundEvents.CHERRY_LEAVES_PLACE, 1, 1.4F);
        }
    }

    /** The pit opens behind the back. No look: arms wide, and straight back into the fire. */
    private final class Embrace extends Exit {
        /** Cracks run out from under the feet, the gates of the pit fly open, the arms open, it tips over, and the fire takes it. */
        private static final int RUNS = 6, GAPES = 14, SPREAD = 19, TIPS = 30, TAKEN = 44;
        /** The gates slam, one pair after the other, away from whoever looks. Then a flame comes through the last crack. */
        private static final int[] SLAMS = {48, 50, 52, 55};
        private static final int SHUT = 55;

        Embrace() { super(SceneCrawl.this, 49, 36); }

        /** Until the last flame is out of the crack. */
        @Override int last() { return 12; }

        @Override float far() { return SceneCrawl.this.far(); }

        @Override float wide() { return SceneCrawl.this.wide(); }

        // ---- the pit behind the heels, from near to far, and its gates

        private static final float NEAR = -0.25F;
        private static final int PAIRS = 4;

        private static float far(Room room) { return -Math.max(1.05F, Math.min(room.back() + 0.1F, 3.25F)); }

        private static float half(Room room) { return Mth.clamp(room.sides() - 0.15F, 0.35F, 1.25F); }

        /** How far back it is open by now: it runs away from the heels. */
        private static float opened(float t, Room room) { return Mth.lerp(Flow.out(part(t, GAPES, GAPES + 5)), NEAR, far(room)); }

        /** The near edge of what the gates have left. */
        private static float left(float t, Room room) {
            float n = 0;
            for (int at : SLAMS) n += part(t, at - 1, at);
            return Mth.lerp(n / PAIRS, NEAR, far(room));
        }

        /** An uneven square round its own middle. */
        private static Ground.Rim square(float a, float b) {
            Ground.Rim rough = Ground.jagged(1, 0.05F, 5);
            return x -> rough.at(x) * Math.min(a / Math.max(0.001F, Math.abs(Mth.sin(x))), b / Math.max(0.001F, Math.abs(Mth.cos(x))));
        }

        // ---- the figure

        /** From the middle of the foot to its heel, and from the sole to the middle of the body. */
        private static final float HEEL = 0.117F, WAIST = 0.9F;

        /** How far it has tipped over the heels, degrees: slowly first, like a tree. */
        private static float tipped(float t) { return 96 * (float) Math.pow(part(t, TIPS, TIPS + 13), 2.3); }

        @Override void figure(float t, Room room, Doll d) {
            d.gone = t >= TAKEN;
            float breath = during(t, 1, RUNS + 5, 4), blast = during(t, GAPES, SPREAD + 3, 3.5F), wide = Flow.pop(part(t, SPREAD, SPREAD + 7)), ready = during(t, TIPS - 4, TIPS + 1, 2.5F);
            // Up on its toes and down on the heels: that is what breaks the ground. It bows its head, the blast pushes it, and the chin comes up.
            d.y = 0.08F * ease(t, 1, 4) * (1 - Flow.in(part(t, RUNS - 1.5F, RUNS)));
            d.pivot = HIP;
            d.pitch = 4 * breath + 7 * blast + 3.5F * ready;
            d.st.rightLeg = d.st.leftLeg = -d.pitch;
            d.st.headPitch = 20 * during(t, 1, SPREAD + 1, 5) - 15 * wide;
            d.st.lift = d.st.leftOut = 7 * breath + (74 + 26 * ease(t, TIPS + 4, TIPS + 11)) * wide + 1.5F * Mth.sin(t * 0.5F) * wide;
            d.squash(0.1F * wobble(t, RUNS, 1.6F, 0.5F) - 0.03F * wide);
            float heat = ease(t, GAPES, GAPES + 4);
            // Dark against the fire.
            d.tint = Parts.mix(Parts.mix(0xFFFFFF, 0x5E382C, 0.9F * heat), 0x20100C, 0.8F * ease(t, TIPS + 2, TIPS + 9));
            d.lit = 7 * heat;
            float turn = tipped(t);
            if (turn <= 0) return;
            // Over the heels, as stiff as a board, until they slip off the edge. Where there is a wall behind, that is sooner.
            float most = Math.min(78, (float) Math.toDegrees(Math.asin(Mth.clamp((room.back() - 0.3F) / 1.9F, 0.2F, 1)))), a = Math.min(turn, most) * Mth.DEG_TO_RAD, slips = TIPS + 13 * (float) Math.pow(most / 96, 1 / 2.3), age = Math.max(0, t - slips);
            float free = part(most, 40, 78), y = HEEL * Mth.sin(a), z = HEEL * (Mth.cos(a) - 1);
            d.pivot = 0;
            d.st.rightLeg = d.st.leftLeg = 0;
            if (age > 0) {
                // Falls and goes on turning: the soles are the last one sees.
                float speed = 13 * free, b = a + speed * age * Mth.DEG_TO_RAD, cy = y + WAIST * Mth.cos(a) - (0.17F * free + 0.03F) * age - 0.055F * age * age, cz = z - WAIST * Mth.sin(a) - 0.1F * Math.min(age, 4) * (1 - free);
                y = cy - WAIST * Mth.cos(b);
                z = cz + WAIST * Mth.sin(b);
                a = b;
            }
            d.y = y;
            d.z = z;
            d.pitch = -a * Mth.RAD_TO_DEG;
        }

        @Override void cut(PoseStack ps, Set s) {
            if (s.t < TIPS) return;
            Cut.keep(ps, 0, 1, 0, 0);
            Cut.keep(ps, 0, 0, 1, -s.room.back());
        }

        @Override void camera(float t, Room room, Cam c) {
            // A step back when the light comes, then slowly closer, and after the gates.
            float back = during(t, GAPES - 1, GAPES + 11, 5), closer = ease(t, GAPES + 5, TIPS + 6), low = ease(t, TAKEN, SHUT), start = during(t, 1, GAPES, 5);
            c.y = 0.4F * back + 0.1F * closer - 0.5F * low - 0.3F * start;
            c.z = far(room) * (0.1F * closer + 0.25F * low);
            c.near = 1 + 0.15F * back - 0.14F * closer - 0.1F * low - 0.12F * start;
            c.shake = 0.07F * after(t, RUNS, 0.4F) + 0.03F * part(t, RUNS + 2, GAPES) * (t < GAPES ? 1 : 0) + 0.15F * after(t, GAPES, 0.25F) + 0.12F * after(t, TAKEN, 0.3F) + 0.2F * after(t, SHUT, 0.3F);
            for (int i = 0; i < PAIRS - 1; i++) c.shake += 0.08F * after(t, SLAMS[i], 0.6F);
        }

        // ---- what lies on the ground

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, near = NEAR, far = opened(t, s.room), mid = (near + far) / 2, gone = part(t, before + 12, before + after - 3), size = Math.min(1, (NEAR - far(s.room)) / 3 + 0.25F);
            float hot = (1 - ease(t, SHUT + 2, before + 20)) * (0.85F + 0.15F * Mth.sin(t * 0.6F));
            veins(ps, vc, s, 3.2F * size, Flow.out(part(t, RUNS, RUNS + 7)), hot, gone);
            if (t >= GAPES && t < SHUT) {
                ps.pushPose();
                ps.translate(0, 0, mid);
                hellhole(ps, vc, s, mid, square(half(s.room), (near - far) / 2), 1.35F - 0.75F * during(t, GAPES, GAPES + 14, 6) - 0.95F * during(t, TAKEN - 1, SHUT + 4, 4));
                ps.popPose();
            }
            if (!s.doll.gone && t < TIPS + 11) Ground.shadow(ps, vc, 0, 0, 0.36F, 0.3F, 0, s.light);
            if (t > SHUT && t < SHUT + 9) {
                ps.pushPose();
                ps.translate(0, Ground.OVER + 0.006F, NEAR);
                float k = part(t, SHUT, SHUT + 9);
                Ground.ring(ps, vc, 0.6F + 2.6F * Flow.out(k), 0.16F, 0, 1, s.light, (int) (150 * (1 - k)) << 24 | 0xFFDDB0);
                ps.popPose();
            }
        }

        // ---- what one could touch

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, near = NEAR, all = far(s.room), mid = (near + all) / 2;
            gates(ps, vc, s);
            if (t >= GAPES && t < SHUT) {
                float far = opened(t, s.room), front = left(t, s.room), half = half(s.room);
                blaze(ps, vc, s, (front + far) / 2, square(half, (front - far) / 2), roars(t), high(t), Math.min(1, (near - all) / 2.4F), 0, t > GAPES + 3, half, 0, front);
            }
            if (t >= GAPES && t < SHUT + 3) embers(ps, vc, s, mid, part(t, GAPES + 1, GAPES + 5) * (1 - part(t, SHUT, SHUT + 3)));
            burst(ps, vc, s, RUNS, 8, 0, 0, 0.7F, 0.4F, true);
            burst(ps, vc, s, GAPES, 22, 0, mid, 1.3F, 1.7F, true);
            sparks(ps, vc, s, GAPES, mid);
            sparks(ps, vc, s, TAKEN, mid);
            burst(ps, vc, s, TAKEN, 16, 0, mid, 2, 1.5F, true);
            for (int i = 0; i < PAIRS; i++) burst(ps, vc, s, SLAMS[i], i == PAIRS - 1 ? 16 : 6, 0, place(i, s.room), i == PAIRS - 1 ? 1.8F : 1.2F, 0.5F, true);
            squeezed(ps, vc, s);
        }

        /** The middle of a pair of gates; 0 is the one right behind the heels, that opens and shuts first. */
        private static float place(int i, Room room) { return Mth.lerp((i + 0.5F) / PAIRS, NEAR, far(room)); }

        /** Plates of the ground with a hinge on the far side: they fly open like the doors of a cellar and slam shut again. Their edges fit into one another. */
        private void gates(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, half = half(s.room) + 2 * P, w = (NEAR - far(s.room)) / PAIRS, sink = 3 * P * ease(t, before + 12, before + after - 2);
            if (t < GAPES) return;
            // Next to a wall they only stand upright.
            float most = 88 + 47 * part(s.room.sides() - half, 0.1F, 0.9F);
            for (int i = 0; i < PAIRS; i++) {
                float opens = GAPES + 0.8F * i, k = part(t, SLAMS[i] - 4, SLAMS[i]), turn = most * Flow.pop(part(t, opens, opens + 5)) * (1 - k * k * k) + 6 * hop(t, SLAMS[i], SLAMS[i] + 3, 1);
                if (t < SLAMS[i] - 3) turn += 2.5F * Mth.sin(t * 1.9F + i * 2) * part(t, opens + 3, opens + 6);
                for (int side = -1; side < 2; side += 2) for (int j = 0; j < 2; j++) {
                    float[] b = BITS[i * 4 + j * 2 + (side + 1) / 2];
                    int tooth = Math.round(6 * BITS[i * 2 + j][4] - 3);
                    float z1 = NEAR - w * (i + j * 0.5F), z0 = z1 - w * 0.5F, x0 = side > 0 ? tooth * P - half : 0, x1 = side > 0 ? 0 : half + tooth * P;
                    ps.pushPose();
                    ps.translate(side * half, -2 * P - sink + 0.0009F * (i * 2 + j), 0);
                    ps.mulPose(Axis.ZP.rotationDegrees(-side * (turn + (b[1] - 0.5F) * 9 * Mth.sin(Math.min(1, turn / 60) * Mth.HALF_PI))));
                    boolean hot = b[3] < 0.35F;
                    Parts.box(ps, vc, hot ? Tex.MAGMA : Tex.NETHERRACK, x0, 0, z0, x1, P, z1, hot ? Parts.lit(s.light, 14 - (int) (10 * part(t, SHUT, before + 14))) : Parts.lit(s.light, t < SHUT ? 9 : 0), 0xFFFFFF);
                    Parts.box(ps, vc, Tex.STONE, x0, P, z0, x1, 3 * P, z1, s.light, 0xFFFFFF);
                    Parts.box(ps, vc, Tex.HERE, x0, 3 * P, z0, x1, 4 * P, z1, s.light, 0xFFFFFF);
                    ps.popPose();
                    if (side > 0 && t > SLAMS[i]) seam(ps, vc, t, tooth * P, z0, z1);
                }
            }
        }

        /** Where two gates meet it still glows from below until the last flame is out. */
        private static void seam(PoseStack ps, VertexConsumer vc, float t, float x, float z0, float z1) {
            float cold = part(t, SHUT + 3, SHUT + 11);
            if (cold < 1) Parts.box(ps, vc, cold < 0.5F ? Tex.LAVA : Tex.MAGMA, x - P, P, z0, x + P, 2.15F * P, z1, Parts.lit(0, 15 - (int) (9 * cold)), Parts.mix(0xFFFFFF, 0x5A4038, cold));
        }

        /** How hard it burns: at the opening, while it waits, and when it has got somebody. */
        private static float roars(float t) { return Math.max(0.9F * during(t, GAPES, GAPES + 10, 3.5F), Math.max(0.5F * during(t, GAPES + 4, SHUT, 4), 0.85F * during(t, TAKEN - 2, SLAMS[2], 3))); }

        /** The pillar of lava, in blocks. */
        private static float high(float t) { return 5.5F * Flow.out(part(t, TAKEN - 2, TAKEN + 2)) * (1 - Flow.in(part(t, TAKEN + 3, SLAMS[2]))); }

        /** The last flame. It gets through the crack, thin at first, shoots up, and is out. */
        private void squeezed(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, age = t - SHUT;
            if (age < 0 || age > 14) return;
            float z = place(PAIRS - 1, s.room);
            for (int i = 0; i < 9; i++) {
                float k = part(age, 0.4F * i, 7 + 0.7F * i), size = (i == 0 ? 0.5F : 0.34F - 0.02F * i) * Flow.pop(part(age, 0.4F * i, 2 + 0.4F * i)) * (1 - k * k);
                if (k <= 0 || k >= 1) continue;
                ps.pushPose();
                ps.translate((0.05F + 0.02F * i) * Mth.sin(i * 2.4F + t * 0.8F), 2 * P + size * 0.8F + (1.7F - 0.17F * i) * Flow.out(k), z + 0.06F * Mth.cos(i * 2.4F));
                Parts.sprite(ps, vc, Tex.FLAME, 0, size, Parts.BRIGHT, 0xFFFFFFFF);
                ps.popPose();
            }
        }

        // ---- smoke, dust and light

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t, mid = (NEAR + far(s.room)) / 2;
            // Gone before the gates shut: smoke that fades in front of the ray leaves holes in it.
            smoke(ps, vc, s, mid, during(t, GAPES + 5, TAKEN + 4, 3));
            // The fire shines on whoever comes too near.
            hell(ps, vc, s, ease(t, TIPS + 5, TIPS + 10));
            dust(ps, vc, s, RUNS, 12, 0, 0, 1.1F, 0.13F, 0xB8A088);
            dust(ps, vc, s, GAPES, 24, 0, mid, 2.2F, 0.2F, 0x8A7466);
            for (int i = 0; i < PAIRS; i++) dust(ps, vc, s, SLAMS[i], i == PAIRS - 1 ? 22 : 10, 0, place(i, s.room), i == PAIRS - 1 ? 2.6F : 1.5F, 0.16F, 0x8A7466);
            dust(ps, vc, s, SHUT + 5, 8, 0, place(PAIRS - 1, s.room), 0.4F, 0.14F, 0x5A5452);
        }

        @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
            float t = s.t, mid = (NEAR + far(s.room)) / 2, beat = 0.85F + 0.15F * Mth.sin(t * 0.7F), cracks = part(t, RUNS, RUNS + 5) * (1 - ease(t, SHUT + 2, before + 18)), pit = t < SHUT ? part(t, GAPES, GAPES + 3) : 0;
            Glow.pool(ps, vc, 1.2F + 1.6F * cracks, HOT, (0.3F * cracks + 0.5F * after(t, RUNS, 0.3F)) * beat * strength);
            ps.pushPose();
            ps.translate(0, 0, mid);
            Glow.pool(ps, vc, 3, HOT, 0.55F * pit * beat * strength);
            ps.translate(0, 0.5F, 0);
            Glow.add(ps, vc, unit * (1.4F + 1.4F * Flow.out((t - GAPES) / 6)), HOT, 0.45F * after(t, GAPES + 1, 0.4F) * strength);
            Glow.add(ps, vc, unit * (1.8F + 1.6F * Flow.out((t - TAKEN) / 5)), HOT, 0.6F * after(t, TAKEN, 0.3F) * strength);
            ps.popPose();
            ps.pushPose();
            ps.translate(0, 0.35F, place(PAIRS - 1, s.room));
            Glow.add(ps, vc, unit * (1.4F + 1.4F * Flow.out((t - SHUT) / 5)), unit * 0.3F, HOT, 0.6F * after(t, SHUT, 0.4F) * strength);
            Glow.add(ps, vc, unit * 0.6F, HOT, 0.5F * during(t, SHUT, SHUT + 7, 2) * strength);
            ps.popPose();
        }

        /** How strong the ray is: a burst, a heartbeat, a flare when it has got somebody, and then each pair of gates takes some of it. */
        private static float power(float t) {
            float beat = Math.max(after((t - GAPES) % 12, 0, 0.35F), 0.7F * after((t - GAPES) % 12, 4, 0.35F));
            return part(t, GAPES, GAPES + 2) * (0.76F + 0.5F * after(t, GAPES + 1, 0.16F) + 0.14F * beat + 0.2F * ease(t, SPREAD, TIPS) + 0.5F * after(t, TAKEN, 0.14F)) * (1 - ease(t, SHUT + 1, SHUT + LEAVE));
        }

        /** The light flies away when it is cut off. Under a roof the way is short. */
        private static float leaves(float t, Room room) { return part(t, SHUT, SHUT + (room.roofed() ? 4 : LEAVE)); }

        @Override boolean rays() { return true; }

        @Override void rays(PoseStack ps, VertexConsumer vc, Set s, float strength) {
            float t = s.t;
            leaks(ps, vc, s, -0.2F, part(t, RUNS + 1, GAPES) * (1 - part(t, GAPES + 1, GAPES + 4)), strength);
            if (t < GAPES || t > SHUT + LEAVE) return;
            float far = opened(t, s.room), front = Math.max(left(t, s.room), far + 0.16F), b = (front - far) / 2, all = (NEAR - far(s.room)) / 2;
            pillar(ps, vc, s, (front + far) / 2, half(s.room) * 0.96F, b * 0.96F, power(t) * strength, 1 + 0.5F * (t < TAKEN ? 0 : 1 - b / all), part(t, GAPES, GAPES + RISE), leaves(t, s.room), t < SLAMS[1] ? Flow.out(part(t, GAPES + 1, GAPES + 8)) : 0);
        }

        @Override float lamp(float t, Room room, Vector3f at) {
            float hell = Math.min(1, power(t)) + 0.35F * part(t, RUNS, RUNS + 3) * (t < GAPES + 2 ? 1 : 0);
            at.set(0, 1.1F, 0.3F * far(room) * ease(t, GAPES, GAPES + 4));
            return Math.max(super.lamp(t, room, at) * (t < GAPES ? 0.55F : 1), 14 * Math.min(1, hell) * ease(t, 0, RUNS));
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == RUNS) { at.play(SoundEvents.DEEPSLATE_BREAK, 1, 0.5F); at.play(SoundEvents.WARDEN_HEARTBEAT, 1, 0.6F); }
            if (t == GAPES) { at.play(SoundEvents.GENERIC_EXPLODE, 0.8F, 0.6F); at.play(SoundEvents.BEACON_ACTIVATE, 1, 0.5F); }
            if (t == GAPES + 1) at.play(SoundEvents.WARDEN_SONIC_BOOM, 0.5F, 0.7F);
            if (t == SPREAD + 1) { at.play(SoundEvents.ARMOR_EQUIP_LEATHER, 0.9F, 0.7F); at.play(SoundEvents.BEACON_AMBIENT, 1, 0.5F); }
            if (t == TIPS + 7) at.play(SoundEvents.PHANTOM_FLAP, 0.8F, 0.5F);
            if (t == TAKEN - 1) { at.play(SoundEvents.FIRECHARGE_USE, 1, 0.5F); at.play(SoundEvents.BLAZE_SHOOT, 0.7F, 0.5F); }
            for (int i = 0; i < PAIRS - 1; i++) if (t == SLAMS[i]) at.play(SoundEvents.ANCIENT_DEBRIS_PLACE, 1, 0.8F - 0.08F * i);
            if (t == SHUT) { at.play(SoundEvents.MACE_SMASH_GROUND_HEAVY, 1, 0.6F); at.play(SoundEvents.BEACON_DEACTIVATE, 1, 0.6F); }
            if (t == SHUT + 1) at.play(SoundEvents.FIRECHARGE_USE, 0.4F, 1.8F);
            if (t == SHUT + 6) at.play(SoundEvents.FIRE_EXTINGUISH, 0.4F, 1.5F);
        }
    }

    // ---- the picture in the shop --------------------------------------------------------------------

    /** Twelve by twelve pixels of ground with a hole in it, and a hand that comes out. */
    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {
        float a = Math.max(0, t), u = 0.058F;
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(26));
        ps.mulPose(Axis.YP.rotationDegrees(-28));
        for (int side = 0; side < 4; side++) {
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(90 * side));
            Parts.box(ps, vc, big ? Tex.NETHERRACK : Tex.DIRT, -6 * u, -7 * u, 4 * u, 4 * u, -4 * u, 6 * u, Parts.BRIGHT, 0xFFFFFF);
            Parts.box(ps, vc, big ? Tex.BLACKSTONE : Tex.PLAIN, -6 * u, -4 * u, 4 * u, 4 * u, (side % 2 == 0 ? -3 : -2) * u, 6 * u, Parts.BRIGHT, big ? 0xFFFFFF : 0x79B04A);
            ps.popPose();
        }
        Parts.airy = big;
        Parts.box(ps, vc, big ? Tex.LAVA : Tex.COARSE_DIRT, -4 * u, -7 * u, -4 * u, 4 * u, -4.5F * u, 4 * u, Parts.BRIGHT, big ? 0xFFFFFF : 0x6A5A50);
        Parts.airy = false;
        ps.mulPose(Axis.ZP.rotationDegrees(-8 + 8 * Mth.sin(a * 0.5F)));
        Parts.box(ps, vc, Tex.PLAIN, -1.5F * u, -6 * u, -1.5F * u, 1.5F * u, 2 * u, 1.5F * u, Parts.BRIGHT, big ? 0x4A3230 : 0x2FA39A);
        Parts.box(ps, vc, Tex.PLAIN, -1.5F * u, 2 * u, -1.5F * u, 1.5F * u, 6 * u, 1.5F * u, Parts.BRIGHT, big ? 0x86594C : 0xE8B48C);
        if (big) Parts.box(ps, vc, Tex.MAGMA, -1.53F * u, -6 * u, -1.53F * u, 1.53F * u, -2 * u, 1.53F * u, Parts.BRIGHT, 0xFFFFFF);
        ps.popPose();
    }
}
