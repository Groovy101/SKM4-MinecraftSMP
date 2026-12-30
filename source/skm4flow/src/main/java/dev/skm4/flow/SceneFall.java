package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

/** Falls from the sky, flat on the face; the upgrade comes down like a meteor and lands like a hero. */
final class SceneFall extends Scene {
    private final boolean big;
    /** The moment of the hit. */
    private static final int SPLAT = 26, HIT = 22;
    /** Flat on the ground, pulled up on the hips, and standing. */
    private static final int UP = 44, STAND = 54;
    /** The hero lifts the head, and rises. */
    private static final int LOOKS = 54, RISES = 64, STOOD = 92;

    SceneFall(boolean big) {
        super(big ? "hero" : "skyfall", big ? 100 : 60, big ? 36 : 22);
        this.big = big;
    }

    private static final int SKY = 0xFF8FC4F2, RED = 0xC4202C, HOT = 0xFF7A1E;

    /** The numbers of 40 pieces that fly: direction, reach, height, size, spin. Always the same ones. */
    private static final float[][] BITS = new float[40][6];
    static {
        RandomSource r = RandomSource.create(41);
        for (int i = 0; i < BITS.length; i++) {
            BITS[i][0] = (i + r.nextFloat() * 0.8F) / BITS.length * Mth.TWO_PI * 5;
            for (int j = 1; j < 6; j++) BITS[i][j] = r.nextFloat();
        }
    }

    /** How high it begins: out of the sky, or out of a hole in the ceiling. */
    private static float from(Room room) { return room.roofed() ? room.up() + 0.4F : 14; }

    /** Dark until the hit. */
    @Override float lamp(float t, Room room, org.joml.Vector3f at) { return super.lamp(t, room, at) * (!big ? 1 : t < HIT ? 0.6F : 1 + 0.4F * (float) Math.exp(-(t - HIT) * 0.05F)); }

    @Override float far() { return big ? 4.8F : 4.2F; }

    @Override float wide() { return big ? 6.5F : 5; }

    @Override int stay() { return big ? 34 : 24; }

    // ---- the figure -------------------------------------------------------------------------------

    @Override void figure(float t, Room room, Doll d) { if (big) hero(t, room, d); else flat(t, room, d); }

    private void flat(float t, Room room, Doll d) {
        d.pivot = 0.9F;
        if (t < SPLAT) {
            float k = part(t, 6, SPLAT);
            d.gone = t < 6;
            // Lies on the air like somebody who has just understood what is going on.
            d.y = -0.77F + from(room) * (1 - 0.7F * k - 0.3F * k * k);
            d.pitch = 90;
            d.yaw = 200 * (1 - k);
            d.roll = 10 * Mth.sin(t * 0.9F);
            d.st.lift = 115 + 28 * Mth.sin(t * 2.1F);
            d.st.leftOut = 115 - 28 * Mth.sin(t * 2.1F + 0.6F);
            d.st.rightApart = 24 + 12 * Mth.sin(t * 1.9F);
            d.st.leftApart = 24 - 12 * Mth.sin(t * 1.9F);
            d.st.headPitch = -50;
            d.sz = 1 + 0.12F * k;
            return;
        }
        // Flat as a sheet, a little spring, and then nothing for a moment.
        float hit = wobble(t, SPLAT, 1.1F, 0.2F), up = ease(t, UP, STAND - 1);
        if (t < UP) {
            float twitch = during(t, 36, 40, 1.5F);
            d.pitch = 90;
            d.y = -0.77F - 0.1F * Math.max(0, hit) + 0.12F * Math.max(0, -hit);
            d.sz = 1 - 0.78F * Math.max(0, hit) + 0.2F * Math.max(0, -hit);
            d.sx = 1 + 0.3F * Math.max(0, hit);
            d.sy = 1 + 0.14F * Math.max(0, hit);
            d.st.lift = 112 + 12 * hit;
            d.st.leftOut = 112 + 12 * hit;
            d.st.rightApart = d.st.leftApart = 24 + 10 * hit;
            // One leg still kicks.
            d.st.rightLeg = 38 * twitch * Math.abs(Mth.sin(t * 1.9F));
            float push = ease(t, 40, UP);
            d.st.lift -= 60 * push;
            d.st.leftOut -= 60 * push;
            d.y -= 0.02F * push;
            d.sy *= 1 - 0.1F * push;
            return;
        }
        // Jumps up from there in one go, too far, and comes down on both feet.
        float land = wobble(t, STAND, 1.4F, 0.55F) * (1 - part(t, before - 3, before));
        d.pitch = 90 * (1 - up) - 14 * Mth.sin(up * Mth.PI) * (t < STAND ? 1 : 0);
        d.y = -0.79F * (1 - up) + hop(t, UP, STAND, 0.75F);
        float out = 1 - ease(t, STAND - 4, STAND + 2);
        d.st.lift = 52 + 90 * Mth.sin(up * Mth.PI);
        d.st.lift *= out;
        d.st.leftOut = d.st.lift;
        d.st.rightApart = d.st.leftApart = 24 * (1 - up);
        d.st.headTilt = 9 * land;
        d.st.headPitch = 10 * land;
        d.squash(0.16F * land);
        d.sy += 0.1F * Mth.sin(up * Mth.PI) * (t < STAND ? 1 : 0);
    }

    /** One fist and both feet on the ground, one leg far out, the other arm up behind: held as long as it takes to be admired. k: how much of it. */
    private static void pose(Doll d, float k, float head) {
        d.pivot = 0.75F;
        d.y = -0.46F * k;
        d.pitch = 42 * k;
        d.roll = -8 * k;
        d.st.rightApart = 62 * k;
        d.st.rightLeg = -18 * k;
        d.st.leftApart = 8 * k;
        d.st.leftLeg = -72 * k;
        d.st.rightSwing = -52 * k;
        d.st.lift = 8 * k;
        d.st.leftOut = 104 * k;
        d.st.leftSwing = 34 * k;
        d.st.headPitch = (24 - 70 * head) * k;
    }

    /** Out in the open the hero comes from far behind, so that one sees the fire grow; otherwise straight down. */
    private static float slant(Room room) { return room.roofed() || room.back() < Room.WIDE - 0.1F ? 0 : 19; }

    private static float high(Room room, float t) {
        float k = part(t, 8, HIT);
        return (slant(room) > 0 ? 11.5F * (1 - k) : from(room) * (1 - 0.55F * k - 0.45F * k * k)) + 0.1F * (1 - k);
    }

    private void hero(float t, Room room, Doll d) {
        if (t < HIT) {
            float k = part(t, 8, HIT);
            d.gone = t < 8;
            // All the way down into the crouch.
            d.y = high(room, t) - 0.58F * part(t, HIT - 3, HIT);
            d.pivot = 0.9F;
            d.z = -slant(room) * (1 - k);
            // Fist first.
            d.pitch = 128 - 86 * ease(t, HIT - 4, HIT);
            d.st.rightSwing = -172 + 110 * ease(t, HIT - 4, HIT);
            d.st.leftSwing = 14;
            d.sy = 1.25F - 0.25F * part(t, HIT - 3, HIT);
            d.tint = Parts.mix(0xFFFFFF, 0xFFB070, 0.8F);
            d.glow = 0.55F;
            return;
        }
        float hit = wobble(t, HIT, 1.0F, 0.24F), head = ease(t, LOOKS, LOOKS + 5), rise = ease(t, RISES, STOOD - 4), heat = 1 - ease(t, HIT + 4, RISES + 6);
        pose(d, 1 - rise, head);
        // The breath of somebody who has all the time in the world.
        d.y += -0.12F * hit * (1 - rise) + 0.012F * Mth.sin(t * 0.35F) * (1 - rise) * part(t, HIT + 8, HIT + 16);
        d.squash(0.2F * hit * (1 - rise));
        d.tint = Parts.mix(0xFFFFFF, 0xFF8A4A, 0.75F * heat);
        d.glow = 0.5F * (1 - part(t, HIT, HIT + 9));
        // Up: chest out and both fists down hard, then easy.
        float proud = during(t, STOOD - 8, before - 1, 5), snap = wobble(t, STOOD, 1.2F, 0.5F) * (1 - part(t, before - 3, before));
        d.pitch += -9 * proud;
        d.st.lift += 26 * proud;
        d.st.leftOut += 26 * proud;
        d.st.headPitch += -7 * proud;
        d.squash(Math.max(0, d.sy == 1 ? 0 : 1 - d.sy) + 0.07F * snap);
        if (t >= before - 0.01F) d.rest();
    }

    // ---- the camera -------------------------------------------------------------------------------

    @Override void camera(float t, Room room, Cam c) {
        if (!big) {
            float low = during(t, SPLAT - 6, STAND, 8);
            // Up first, and then down together with whoever comes.
            float up = room.roofed() ? 0.5F : 2.3F;
            c.y = up * during(t, 0, SPLAT + 1, 9) - 0.45F * low;
            c.near = 1 + 0.25F * during(t, 0, SPLAT + 2, 9) - 0.12F * low;
            c.shake = 0.1F * (float) Math.exp(-Math.max(0, t - SPLAT) * 0.35F) * (t >= SPLAT ? 1 : 0);
            return;
        }
        float down = ease(t, HIT - 6, HIT + 2) * (1 - ease(t, RISES, STOOD)), close = ease(t, HIT + 12, LOOKS + 6) * (1 - ease(t, RISES + 4, STOOD + 4));
        c.y = (room.roofed() ? 0.6F : slant(room) > 0 ? 1.7F : 2.4F) * during(t, 0, HIT + 1, 8) - 0.55F * down;
        c.near = 1 + 0.12F * during(t, HIT - 8, HIT + 14, 6) - 0.3F * close;
        // First only a trembling, that something is coming.
        c.shake = 0.03F * part(t, 2, HIT) * (t < HIT ? 1 : 0) + (t >= HIT ? 0.26F * (float) Math.exp(-(t - HIT) * 0.17F) : 0) + (t >= STOOD ? 0.07F * (float) Math.exp(-(t - STOOD) * 0.5F) * (1 - part(t, STOOD, before + 5)) : 0);
    }

    // ---- the ground -------------------------------------------------------------------------------

    @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        int hit = big ? HIT : SPLAT;
        if (t < hit) Ground.shadow(ps, vc, 0, 0, 0.2F + 0.6F * part(t, 0, hit), 0.2F + 0.6F * part(t, 0, hit), 2.6F * (1 - part(t, 2, hit)), s.light);
        else if (t < before) Ground.shadow(ps, vc, 0, 0, 0.75F, 0.75F, Math.max(0, s.doll.y), s.light);
        if (s.room.roofed()) ceiling(ps, vc, s, hit);
        if (t < hit) return;
        float age = t - hit, gone = part(t, before + 6, before + after - 2);
        if (!big) {
            // Where it has been: the shape of a person, pressed into the dust.
            float k = 1 - ease(t, STAND, before + after - 4);
            ps.pushPose();
            ps.translate(0, 0.02F, 0);
            int c = (int) (120 * k) << 24 | 0x3A2A18;
            Ground.pixels(ps, vc, Tex.PLAIN, -0.75F, -0.7F, 0.75F, 1.25F, s.light, (x, z) -> {
                float a = Math.abs(x);
                return z > 0.72F ? a < 0.26F ? c : 0 : z > 0 ? a < 0.27F || z > 0.36F && a < 0.75F && z < 0.62F ? c : 0 : a > 0.05F && a < 0.3F ? c : 0;
            });
            ps.popPose();
            Ground.cracks(ps, vc, 5, 7, 0.55F, 1.5F, part(age, 0, 3), 0.05F * k, s.light, (int) (150 * k) << 24 | 0x2A1E14);
            return;
        }
        int dark = (int) (235 * (1 - gone)) << 24, n = s.few ? 7 : 11;
        float grown = Flow.out(age / 7), glow = 1 - ease(t, HIT + 30, STOOD + 6), beat = 0.88F + 0.12F * Mth.sin(t * 0.45F);
        // Burnt ground that thins out, then the cracks: wide and dark, and the lava inside of them.
        float burnt = 1.55F * grown;
        ps.pushPose();
        ps.translate(0, 0.012F, 0);
        if (burnt > 0.1F) Ground.pixels(ps, vc, Tex.PLAIN, -burnt, -burnt, burnt, burnt, s.light, (x, z) -> {
            float r = Mth.sqrt(x * x + z * z) / burnt, g = Ground.grain(x, z);
            return r > 1 || g < r * r * 1.1F - 0.1F ? 0 : (int) ((r < 0.45F ? 165 : 120) * (1 - gone)) << 24 | (g > 0.7F ? 0x2E2018 : 0x1A1210);
        });
        ps.popPose();
        Ground.cracks(ps, vc, 9, n, 0.25F, 3.4F, grown, 0.25F, s.light, dark | 0x1C1412);
        if (glow > 0.01F) {
            ps.pushPose();
            ps.translate(0, 0.004F, 0);
            // It cools from the ends towards the middle.
            Ground.cracks(ps, vc, 9, n, 0.25F, 3.4F, Math.min(grown, 0.15F + glow), 0.125F, Parts.BRIGHT, (at, side, x, z) -> {
                float hot = Flow.clamp(glow * 1.5F - at * 0.7F + 0.25F * (Ground.grain(x, z) - 0.5F)) * beat;
                return hot < 0.08F ? 0 : 0xFF000000 | (hot > 0.72F ? 0xFFE27A : hot > 0.5F ? 0xFFA62E : hot > 0.28F ? 0xE8601A : 0x9A2C10);
            });
            ps.popPose();
        }
        // The blow runs outwards, and once more when the hero stands.
        ring(ps, vc, age, 11, 5.4F, 0.34F, 0xF4E6CC, s.light);
        ring(ps, vc, age - 3, 12, 4.2F, 0.16F, 0xFFD9A0, s.light);
        ring(ps, vc, t - STOOD, 10, 3.6F, 0.14F, 0xFFE2B8, s.light);
    }

    private static void ring(PoseStack ps, VertexConsumer vc, float age, float life, float reach, float half, int rgb, int light) {
        if (age <= 0 || age >= life) return;
        float k = age / life;
        ps.pushPose();
        ps.translate(0, 0.075F, 0);
        Parts.arc(ps, vc, 0.4F + reach * Flow.out(k), half * (1 - 0.6F * k), 0, 1, 40, light, (int) (200 * (1 - k) * (1 - k)) << 24 | rgb);
        ps.popPose();
    }

    /** Indoors there is a hole over it, and in the hole is the sky. */
    private static void ceiling(PoseStack ps, VertexConsumer vc, Set s, int hit) {
        float open = Flow.pop(part(s.t, 2, 8)) * (1 - ease(s.t, hit + 6, hit + 16));
        if (open <= 0.02F) return;
        ps.pushPose();
        ps.translate(0, s.room.up(), 0);
        ps.scale(1, -1, 1);
        Ground.hole(ps, vc, new Vector3f(s.eye.x, s.flat ? -s.eye.y : s.room.up() - s.eye.y, s.eye.z), s.flat, Ground.jagged(0.95F * open, 0.16F, 8), 0.9F, Parts.BRIGHT,
                (down, bottom, a, x, z) -> bottom ? SKY : 0xFF000000 | Parts.mix(0x5A4634, 0xA88A64, down));
        ps.popPose();
    }

    // ---- what flies -------------------------------------------------------------------------------

    @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
        if (big) meteor(ps, vc, s); else dizzy(ps, vc, s);
        int hit = big ? HIT : SPLAT;
        float age = s.t - hit;
        if (age <= 0) return;
        if (big) slabs(ps, vc, s, age);
        // Pieces of the ground fly up in a bow, jump once and stay, and sink away at the end.
        int n = (big ? 40 : 14) / (s.few ? 2 : 1);
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            float life = 11 + 9 * b[2] * (big ? 1.4F : 0.7F), k = Math.min(1, age / life), size = (big ? 0.05F + 0.1F * b[3] : 0.035F + 0.05F * b[3]) * (1 - ease(s.t, before + 2 + 10 * b[5], before + 16 + 10 * b[5]));
            if (size < 0.005F) continue;
            // Nothing right in front of the lens, and nothing between it and the fist.
            float way = big && Mth.cos(b[0]) > 0.6F ? b[0] + (Mth.sin(b[0]) > 0 ? 1.1F : -1.1F) : b[0];
            float reach = (big ? 1.1F + 3.1F * b[1] : 0.7F + 1.2F * b[1]) * Flow.out(k * 0.8F) / 0.992F, high = 4 * k * (1 - k) * (big ? 0.9F + 2.1F * b[2] : 0.5F + 0.8F * b[2]) + hop(age, life, life + 5, 0.16F);
            ps.pushPose();
            ps.translate(Mth.sin(way) * reach, high + size * 0.8F, Mth.cos(way) * reach);
            ps.mulPose(Axis.YP.rotation(b[4] * 6 + k * 5));
            ps.mulPose(Axis.XP.rotation((1 - (1 - k) * (1 - k)) * 6.283F * (b[5] > 0.5F ? 2 : 1)));
            boolean hot = big && b[5] < 0.3F && s.t < LOOKS;
            Parts.box(ps, vc, hot ? Tex.MAGMA : Tex.HERE, -size, -size * 0.7F, -size, size, size * 0.7F, size, hot ? Parts.lit(s.light, 15) : s.light, hot ? 0xFFFFFF : i % 3 == 0 ? 0xC8C0B8 : i % 3 == 1 ? 0xE4DED6 : 0xFFFFFF);
            ps.popPose();
        }
    }

    /** Four stars go round the head of whoever has just hit the ground. */
    private void dizzy(PoseStack ps, VertexConsumer vc, Set s) {
        float k = during(s.t, SPLAT + 5, UP + 2, 4);
        if (k <= 0) return;
        ps.pushPose();
        // The head lies in front, where it would be in the air.
        ps.translate(0, 0.55F, 1.02F);
        for (int i = 0; i < 4; i++) {
            float a = s.t * 0.42F + i * Mth.HALF_PI;
            ps.pushPose();
            ps.translate(Mth.sin(a) * 0.42F, 0.05F * Mth.sin(a * 2), Mth.cos(a) * 0.42F);
            ps.mulPose(Axis.YP.rotation(a * 1.7F));
            float h = 0.06F * k;
            Parts.airy = true;
            Parts.box(ps, vc, -h, -h * 0.34F, -h * 0.34F, h, h * 0.34F, h * 0.34F, Parts.BRIGHT, 0xFFD23C);
            Parts.box(ps, vc, -h * 0.34F, -h, -h * 0.33F, h * 0.34F, h, h * 0.33F, Parts.BRIGHT, 0xFFE27A);
            Parts.airy = false;
            ps.popPose();
        }
        ps.popPose();
    }

    /** The fire round a falling hero, and the long tail over it. */
    private void meteor(PoseStack ps, VertexConsumer vc, Set s) {
        cape(ps, vc, s);
        if (s.t < 8 || s.t >= HIT + 3) return;
        float fade = 1 - part(s.t, HIT, HIT + 3), y = s.t < HIT ? s.doll.y : 0, lean = slant(s.room) > 0 ? 1.45F : 0;
        Parts.airy = true;
        int n = s.few ? 14 : BITS.length;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            float k = (b[1] + s.t * (0.16F + 0.1F * b[2])) % 1, up = k * 4.2F * fade, size = (0.5F - 0.42F * k) * (0.6F + 0.6F * b[3]) * fade, out = (0.5F - 0.3F * k) * (0.5F + b[4]);
            if (s.room.roofed() && y + 1.1F + up > s.room.up()) continue;
            ps.pushPose();
            ps.translate(Mth.sin(b[0] + s.t * 0.5F) * out, y + 0.9F + up, s.doll.z - up * lean + Mth.cos(b[0] + s.t * 0.5F) * out);
            ps.mulPose(Axis.YP.rotation(b[5] * 6 + s.t * 0.6F));
            ps.mulPose(Axis.XP.rotation(b[4] * 6 + s.t * 0.4F));
            if (i % 3 == 0) Parts.sprite(ps, vc, Tex.FLAME, 0, size * 0.9F, Parts.BRIGHT, 0xFFFFFFFF);
            else Parts.cube(ps, vc, k < 0.3F ? Tex.SHROOMLIGHT : Tex.MAGMA, size * 0.5F, Parts.BRIGHT, k < 0.3F ? 0xFFF4D0 : k < 0.6F ? 0xFFD8A0 : 0xFFFFFF);
            ps.popPose();
        }
        Parts.airy = false;
    }

    /** Slabs of the ground stand up in a circle, and lie down again when it is over. */
    private void slabs(PoseStack ps, VertexConsumer vc, Set s, float age) {
        float up = Flow.pop(part(age, 0, 6)) * (1 - ease(s.t, STOOD - 2, before + 14));
        if (up <= 0.01F) return;
        for (int i = 0; i < 9; i++) {
            float a = (i + 0.4F * BITS[i][1]) / 9 * Mth.TWO_PI + 0.35F, w = 0.375F + 0.0625F * Math.round(2.5F * BITS[i][2]), tilt = (24 + 26 * BITS[i][3]) * up, r = 1.42F + 0.2F * BITS[i][4];
            // Not right in front of the lens.
            if (Mth.cos(a) > 0.86F) tilt *= 0.45F;
            ps.pushPose();
            ps.mulPose(Axis.YP.rotation(a));
            ps.translate(0, -0.06F, r);
            // The edge towards the middle sinks, the one outside comes up.
            ps.mulPose(Axis.XP.rotationDegrees(-tilt));
            Parts.box(ps, vc, Tex.HERE, -w, -0.1875F, 0, w, 0.03F * up, 0.625F, s.light, i % 2 == 0 ? 0xFFFFFF : 0xEAE4DC);
            // Broken off unevenly.
            Parts.box(ps, vc, Tex.HERE, -w + 0.125F, -0.1875F, 0.62F, w - 0.1875F, 0.03F * up, 0.75F, s.light, 0xEAE4DC);
            ps.popPose();
        }
    }

    private static final float LONG = 1.45F;

    /** Red, and in a wind of its own. It comes with the fire and burns away from below when the hero is done with it. */
    private void cape(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t, burnt = part(t, before - 2, before + 20);
        if (t < HIT - 2 || burnt >= 1) return;
        ps.pushPose();
        s.doll.limb(ps, Skin.Limb.BODY);
        float open = Flow.pop(part(t, HIT - 2, HIT + 7)), wind = 1 - 0.55F * ease(t, HIT + 10, RISES) + 0.75F * during(t, STOOD - 12, before + 16, 9), hem = -LONG * (1 - burnt);
        for (int side = -1; side <= 1; side += 2) {
            ps.pushPose();
            ps.translate(side * 0.2F, -0.03F, -0.05F);
            Parts.box(ps, vc, Tex.GOLD, -0.09F, -0.03F, -0.12F, 0.09F, 0.05F, 0.2F, s.light, 0xFFFFFF);
            ps.popPose();
        }
        // Seven pieces, each hanging on the one before. The wind comes from one side, so that one sees it past the body.
        ps.translate(0, 0, -0.16F);
        ps.mulPose(Axis.YP.rotationDegrees(-26 * wind * open));
        ps.mulPose(Axis.ZP.rotationDegrees(-20 * wind * open));
        float bend = 16 + 46 * wind, long_ = LONG / 7;
        for (int i = 0; i < 7; i++) {
            float wave = Mth.sin(t * 0.55F - i * 0.85F) * (5 + 9 * wind) * (i + 1) / 7;
            ps.mulPose(Axis.XP.rotationDegrees((i == 0 ? bend * open : -bend * 0.07F * open) + wave));
            float half = 0.27F + 0.05F * i, y0 = -long_, top = -long_ * i;
            if (top <= hem) break;
            float cut = Math.max(y0, hem - top);
            boolean edge = burnt > 0 && top + y0 <= hem + 0.02F;
            Parts.box(ps, vc, Tex.WOOL, -half, cut, -0.02F, half, 0.004F, 0.02F, edge ? Parts.lit(s.light, 14) : s.light, edge ? 0xFF8A2A : i % 2 == 0 ? RED : 0xB81A26);
            ps.translate(0, -long_, 0);
        }
        ps.popPose();
    }

    @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
        int hit = big ? HIT : SPLAT;
        float age = s.t - hit;
        if (big && slant(s.room) > 0 && s.t < HIT + 34) for (int i = 0; i < BITS.length; i += s.few ? 3 : 1) {
            // Each piece hangs where the fire was at its moment.
            float[] b = BITS[i];
            float when = 8 + (HIT - 8) * i / (float) BITS.length, old = s.t - when;
            if (old <= 0) continue;
            float k = old / (18 + 16 * b[1]), at = part(when, 8, HIT);
            if (k < 1) puff(ps, vc, Tex.SMOKE, k, (b[2] - 0.5F) * (0.5F + 1.2F * k), high(s.room, when) + 0.9F + (b[3] - 0.3F) * 0.8F * k, -slant(s.room) * (1 - at), 0.4F + 0.35F * Flow.out(k * 2), s.light, 235 << 24 | (old < 3 ? 0xFFB060 : i % 2 == 0 ? 0x5E5854 : 0x7A736C));
        }
        if (age <= 0) return;
        // A wall of dust that rolls outwards.
        int n = (big ? 40 : 16) / (s.few ? 2 : 1);
        float life = big ? 22 : 14;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            float k = age / (life * (0.7F + 0.5F * b[2]));
            if (k >= 1) continue;
            float reach = (big ? 0.7F + (Mth.cos(b[0]) > 0.6F ? 1.2F : 3.2F) * Flow.out(k) : 0.4F + 1.3F * Flow.out(k)) * (0.75F + 0.4F * b[1]), size = (big ? 0.26F : 0.15F) * (0.6F + 0.8F * b[3]) * (0.5F + Flow.out(k * 1.6F));
            puff(ps, vc, big && i % 2 == 0 ? Tex.SMOKE : Tex.PUFF, k, Mth.sin(b[0]) * reach, size * 0.6F + (big ? 0.7F : 0.3F) * k * b[4], Mth.cos(b[0]) * reach, big && i % 2 == 0 ? size * 1.7F : size, s.light, 0xFF000000 | (i % 3 == 0 ? 0xFFF3D2 : 0xEADAB4));
        }
        if (!big) return;
        // Overheated: it steams from the shoulders and the back, most of all when the hero stands up.
        float steam = during(s.t, HIT + 6, before + 24, 10);
        int m = s.few ? 10 : 34;
        for (int i = 0; i < m; i++) {
            float[] b = BITS[i];
            float k = (b[1] + s.t * (0.03F + 0.022F * b[2])) % 1, stands = ease(s.t, RISES, STOOD), a = b[0] * 1.7F;
            float size = 0.1F * (0.7F + 0.6F * b[4]);
            puff(ps, vc, Tex.PUFF, k, Mth.sin(a) * (0.3F + 0.16F * k), 0.7F + 0.7F * stands * b[3] + 1.1F * k, Mth.cos(a) * (0.26F + 0.16F * k) + 0.25F * (1 - stands), size, s.light, (int) (240 * steam * Math.min(1, k * 6)) << 24 | 0xF2F4F8);
        }
        float vent = s.t - STOOD;
        if (vent > 0 && vent < 16) for (int i = 0; i < (s.few ? 10 : 22); i++) {
            float[] b = BITS[i];
            float k = vent / 16, side = i % 2 == 0 ? 1 : -1;
            puff(ps, vc, Tex.PUFF, k, side * (0.3F + (1 + b[1]) * Flow.out(k)), 0.25F + 1.2F * b[3] * (0.6F + 0.4F * k), (b[2] - 0.5F) * (0.5F + 1.2F * k), 0.13F + 0.1F * k, s.light, 0xFFFAFBFF);
        }
    }

    /** A cloud of the game. life: 0 to 1, it gets less by itself. */
    private static void puff(PoseStack ps, VertexConsumer vc, Tex tex, float life, float x, float y, float z, float half, int light, int argb) {
        ps.pushPose();
        ps.translate(x, y, z);
        Parts.sprite(ps, vc, tex, life, half, light, argb);
        ps.popPose();
    }

    // ---- light ------------------------------------------------------------------------------------

    @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
        if (!big) return;
        float t = s.t;
        if (t >= 6 && t < HIT) {
            float y = s.doll.y + 0.8F;
            ps.pushPose();
            ps.translate(0, y, s.doll.z);
            Glow.add(ps, vc, unit * 2.6F, HOT, 0.75F * strength);
            Glow.add(ps, vc, unit * 1.1F, 0xFFE8A8, 0.9F * strength);
            ps.popPose();
            Glow.line(ps, vc, new Vector3f(0, y, s.doll.z), slant(s.room) > 0 ? new Vector3f(0, y + 5, s.doll.z - 8.2F) : new Vector3f(0, Math.min(s.room.up(), y + 7), 0), 0.5F, 0xFF9A3A, 0.6F * strength);
            Glow.pool(ps, vc, 0.6F + 2.6F * part(t, 6, HIT), HOT, 0.65F * part(t, 6, HIT) * strength);
            return;
        }
        if (t < HIT) return;
        float age = t - HIT, flash = (float) Math.exp(-age * 0.32F), glow = 1 - ease(t, HIT + 26, STOOD);
        Glow.pool(ps, vc, 2 + 2.4F * Flow.out(age / 8), 0xFF7A24, (0.9F * flash + 0.34F * glow) * strength);
        ps.pushPose();
        ps.translate(0, 0.9F, 0);
        Glow.add(ps, vc, unit * (2.2F + 2.6F * Flow.out(age / 5)), 0xFFD9A0, flash * strength);
        Glow.add(ps, vc, unit * (4 + 5 * Flow.out(age / 5)), unit * 0.2F, 0xFFF0D0, 0.9F * flash * strength);
        Glow.add(ps, vc, unit * 1.15F, HOT, 0.3F * glow * strength);
        if (t > STOOD) Glow.add(ps, vc, unit * 1.9F, 0xFFE2B8, 0.6F * (float) Math.exp(-(t - STOOD) * 0.3F) * strength);
        ps.popPose();
        // Sparks that rise out of the cracks.
        for (int i = 0; i < (s.few ? 6 : 18); i++) {
            float[] b = BITS[i];
            float k = (b[1] + t * (0.02F + 0.02F * b[2])) % 1, r = 0.4F + 1.9F * b[3];
            ps.pushPose();
            ps.translate(Mth.sin(b[0] + k) * r, 0.1F + 1.9F * k, Mth.cos(b[0] + k) * r);
            Glow.add(ps, vc, unit * (0.07F + 0.05F * b[4]), 0xFFB04A, 0.9F * glow * Mth.sin(k * Mth.PI) * strength);
            ps.popPose();
        }
    }

    @Override void sound(int t, Room room, Noise.At at) {
        if (!big) {
            if (t == 6) at.play(SoundEvents.ELYTRA_FLYING, 0.25F, 1.9F);
            if (t == SPLAT) { at.play(SoundEvents.PLAYER_BIG_FALL, 1, 0.8F); at.play(SoundEvents.SLIME_BLOCK_FALL, 1, 0.7F); }
            if (t == 36 || t == 39) at.play(SoundEvents.WOOL_STEP, 0.7F, 1.5F);
            if (t == UP) at.play(SoundEvents.SLIME_JUMP, 0.9F, 1.3F);
            if (t == STAND) at.play(SoundEvents.PLAYER_SMALL_FALL, 1, 1.1F);
            return;
        }
        if (t == 2) at.play(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.12F, 0.5F);
        if (t == 8) at.play(SoundEvents.FIRECHARGE_USE, 1, 0.5F);
        if (t == 10) at.play(SoundEvents.ELYTRA_FLYING, 0.5F, 1.8F);
        if (t == HIT) { at.play(SoundEvents.GENERIC_EXPLODE, 0.9F, 0.7F); at.play(SoundEvents.MACE_SMASH_GROUND_HEAVY, 1, 0.8F); }
        if (t == HIT + 4) at.play(SoundEvents.DEEPSLATE_BREAK, 1, 0.6F);
        if (t == HIT + 12) at.play(SoundEvents.FIRE_EXTINGUISH, 0.4F, 0.6F);
        if (t == LOOKS + 1) at.play(SoundEvents.ANVIL_LAND, 0.12F, 0.6F);
        if (t == RISES + 6) at.play(SoundEvents.ARMOR_EQUIP_LEATHER, 0.9F, 0.7F);
        if (t == STOOD) { at.play(SoundEvents.FIRE_EXTINGUISH, 0.6F, 0.8F); at.play(SoundEvents.MACE_SMASH_AIR, 0.7F, 0.8F); }
    }

    // ---- the picture in the shop --------------------------------------------------------------------

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {
        float a = Math.max(0, t);
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(14));
        ps.mulPose(Axis.YP.rotationDegrees(-24));
        if (big) {
            // A burning rock over broken ground.
            float y = 0.1F + 0.03F * Mth.sin(a * 0.4F);
            Parts.airy = true;
            for (int i = 0; i < 5; i++) Parts.box(ps, vc, i < 3 ? Tex.SHROOMLIGHT : Tex.MAGMA, -0.17F + 0.03F * i, y + 0.08F * i, -0.17F + 0.03F * i, 0.17F - 0.03F * i, y + 0.16F + 0.08F * i, 0.17F - 0.03F * i, Parts.BRIGHT, 0xFFFFFF);
            Parts.airy = false;
            Parts.box(ps, vc, Tex.MAGMA, -0.15F, y - 0.13F, -0.15F, 0.15F, y + 0.06F, 0.15F, Parts.BRIGHT, 0xFFFFFF);
            for (int i = 0; i < 6; i++) {
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(i * 60 + 10));
                ps.translate(0, -0.38F, 0.2F);
                ps.mulPose(Axis.XP.rotationDegrees(-32));
                Parts.box(ps, vc, Tex.COARSE_DIRT, -0.1F, -0.05F, 0, 0.1F, 0.02F, 0.24F, Parts.BRIGHT, 0xFFFFFF);
                ps.popPose();
            }
        } else {
            // A cloud, and what falls out of it.
            for (float[] c : new float[][] {{-0.22F, 0.24F, 0.17F}, {0.02F, 0.3F, 0.2F}, {0.24F, 0.24F, 0.15F}}) Parts.box(ps, vc, c[0] - c[2], c[1] - 0.1F, -0.13F, c[0] + c[2], c[1] + 0.12F, 0.13F, Parts.BRIGHT, 0xF2F6FF);
            for (int i = 0; i < 3; i++) {
                float y = 0.08F - (a * 0.03F + i * 0.18F) % 0.54F;
                Parts.box(ps, vc, -0.2F + 0.18F * i, y - 0.09F, -0.02F, -0.16F + 0.18F * i, y + 0.03F, 0.02F, Parts.BRIGHT, 0x8FC4F2);
            }
        }
        ps.popPose();
    }
}
