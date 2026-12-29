package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Locale;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/** What appears on somebody when the wind has let them go, for two and a half seconds. All of boxes. t counts ticks from the moment they stand there. */
enum Reveal {
    NONE, HALO, MORTAR, HORNS, WINGS, TANJAK, LIONHEAD, FIRSTBELL;

    static final int LIFE = 54;
    /** Far away, or many at once: without the small things. */
    static boolean few;
    /** A pixel of a player's skin, in blocks. */
    private static final float PX = 0.9375F / 16;
    /** Where the head turns. */
    private static final float NECK = 24 * PX;

    static Reveal find(String id) {
        for (Reveal r : values()) if (r.name().equalsIgnoreCase(id)) return r;
        return NONE;
    }

    String id() { return name().toLowerCase(Locale.ROOT); }

    /** It sits on the head, so there is no room for a crown. */
    boolean head() { return this != NONE && this != WINGS; }

    /** How much higher the name has to be, in blocks. */
    float high() { return switch (this) { case HALO, MORTAR -> 0.34F; case TANJAK -> 0.42F; case LIONHEAD -> 0.5F; case FIRSTBELL -> 1.35F; default -> 0; }; }

    /** All of it, 0 to 1: it grows at the beginning and is gone at the end. */
    static float there(float t) { return Flow.smooth(t / 3) * (1 - Flow.in((t - LIFE + 9) / 9)); }

    /** Falls from high, and jumps twice, less each time. 1: up there, 0: at its place. */
    private static float bounce(float t) {
        if (t <= 0) return 1;
        if (t < 7) return 1 - t * t / 49;
        float a = (t - 7) / 6, b = (t - 13) / 4;
        return a < 1 ? 4 * a * (1 - a) * 0.3F : b < 1 ? 4 * b * (1 - b) * 0.08F : 0;
    }

    /**
     * The pose stands at the feet, blocks, y up. body, head: which way they look, in degrees as the game counts them.
     * main, trim: the colours of the wind that brought them.
     */
    void draw(PoseStack ps, VertexConsumer vc, float t, float body, float head, float headPitch, int around, int main, int trim) {
        if (this == NONE || t < 0 || t >= LIFE) return;
        float s = there(t);
        if (s <= 0.01F) return;
        int lit = Parts.lit(around, 11);
        ps.pushPose();
        if (this == WINGS) {
            ps.mulPose(Axis.YP.rotationDegrees(-body));
            ps.scale(PX, PX, PX);
            wings(ps, vc, t, lit, Parts.mix(main, 0xFFFFFF, 0.84F), Parts.mix(main, 0xFFFFFF, 0.42F), trim);
        } else if (this == FIRSTBELL) {
            ps.mulPose(Axis.YP.rotationDegrees(-body));
            ps.scale(PX, PX, PX);
            bell(ps, vc, t, s, lit);
        } else {
            if (this == HORNS) {
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(-body));
                ps.scale(PX, PX, PX);
                bars(ps, vc, t, Parts.lit(around, 4));
                ps.popPose();
            }
            ps.translate(0, NECK, 0);
            ps.mulPose(Axis.YP.rotationDegrees(-head));
            ps.mulPose(Axis.XP.rotationDegrees(headPitch));
            ps.scale(PX, PX, PX);
            switch (this) {
                case HALO -> halo(ps, vc, t, s, Parts.mix(main, 0xFFFFFF, 0.45F), Parts.mix(trim, 0xFFFFFF, 0.5F));
                case MORTAR -> mortar(ps, vc, t, s, lit, main, trim);
                case HORNS -> horns(ps, vc, t, s, lit);
                case TANJAK -> tanjak(ps, vc, t, s, lit, main, trim);
                default -> lion(ps, vc, t, s, lit);
            }
        }
        ps.popPose();
    }

    private static void halo(PoseStack ps, VertexConsumer vc, float t, float s, int main, int trim) {
        ps.translate(0, 11.5F + 22 * bounce(t) + 0.35F * Mth.sin(t * 0.2F), 0);
        float hit = Math.max(0, 1 - Math.abs(t - 7.5F) / 3);
        ps.mulPose(Axis.XP.rotationDegrees(9 + 5 * hit));
        ps.mulPose(Axis.ZP.rotationDegrees(7 * Mth.sin(t * 0.5F) * (float) Math.exp(-Math.max(0, t - 7) * 0.1F)));
        ps.mulPose(Axis.YP.rotation(t * 0.09F));
        ps.scale(s * (1 + 0.18F * hit), s * (1 - 0.3F * hit), s * (1 + 0.18F * hit));
        Parts.airy = true;
        for (int i = 0; i < 16; i++) {
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(i * 22.5F));
            Parts.box(ps, vc, -1.32F, -0.7F, 5.2F, 1.32F, 0.7F, 6.8F, Parts.BRIGHT, i % 4 == 0 ? trim : main);
            ps.popPose();
        }
        Parts.airy = false;
    }

    private static void mortar(PoseStack ps, VertexConsumer vc, float t, float s, int lit, int main, int trim) {
        int cloth = 0x262B52, edge = 0x3A4178;
        float up = bounce(t), hit = Math.max(0, 1 - Math.abs(t - 7.5F) / 3);
        ps.translate(0, 8 + 20 * up, 0);
        ps.mulPose(Axis.YP.rotation((1 - Flow.smooth(t / 8)) * 9));
        // It never sits quite straight.
        ps.mulPose(Axis.ZP.rotationDegrees(-8 * Flow.smooth((t - 5) / 4)));
        ps.scale(s * (1 + 0.12F * hit), s * (1 - 0.35F * hit), s * (1 + 0.12F * hit));
        Parts.box(ps, vc, -4.4F, -1.6F, -4.4F, 4.4F, 1.4F, 4.4F, lit, cloth);
        Parts.box(ps, vc, -4.5F, -1.7F, -4.5F, 4.5F, -0.9F, 4.5F, lit, Parts.mix(main, 0xFFFFFF, 0.15F));
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(45));
        Parts.box(ps, vc, -6.2F, 1.4F, -6.2F, 6.2F, 2.3F, 6.2F, lit, cloth);
        Parts.box(ps, vc, -6.3F, 1.3F, -6.3F, 6.3F, 1.7F, 6.3F, lit, edge);
        Parts.box(ps, vc, -0.7F, 2.3F, -0.7F, 0.7F, 3, 0.7F, lit, trim);
        // The tassel swings from the front corner.
        Parts.box(ps, vc, -0.25F, 2.3F, -0.25F, 6.1F, 2.6F, 0.25F, lit, trim);
        ps.translate(6.1F, 2.4F, 0);
        ps.mulPose(Axis.XP.rotationDegrees(38 * Mth.sin((t - 7) * 0.42F) * (float) Math.exp(-Math.max(0, t - 7) * 0.045F) * Flow.smooth((t - 5) / 3)));
        Parts.box(ps, vc, -0.25F, -3.2F, -0.25F, 0.25F, 0, 0.25F, lit, trim);
        Parts.box(ps, vc, -0.6F, -5.2F, -0.6F, 0.6F, -3, 0.6F, lit, Parts.mix(trim, 0xFFFFFF, 0.25F));
        ps.popPose();
        // A little confetti when it lands.
        float k = t - 7;
        if (k <= 0 || k > 24 || few) return;
        RandomSource r = RandomSource.create(5);
        for (int i = 0; i < 36; i++) {
            float side = i % 2 == 0 ? 1 : -1, a = r.nextFloat() * 2 - 1, out = 1 - (float) Math.exp(-k * 0.2F);
            float x = side * (5 + out * (5 + 13 * r.nextFloat())), y = out * (6 + 16 * r.nextFloat()) - 0.05F * k * k, z = a * 11 * out, h = (0.5F + 0.4F * r.nextFloat()) * (1 - Flow.in(k / 24));
            ps.pushPose();
            ps.translate(x, y, z);
            ps.mulPose(Axis.of(new org.joml.Vector3f(a, 0.6F, 1 - Math.abs(a)).normalize()).rotation(k * (0.3F + 0.3F * r.nextFloat())));
            Parts.box(ps, vc, -h, -h * 0.3F, -h * 0.7F, h, h * 0.3F, h * 0.7F, lit, switch (i % 4) { case 0 -> main; case 1 -> trim; case 2 -> 0xFFFFFF; default -> Parts.mix(main, trim, 0.5F); });
            ps.popPose();
        }
    }

    private static final int SHATTER = 16;

    /** The bars of the lock-up slam down round them, and burst. */
    private static void bars(PoseStack ps, VertexConsumer vc, float t, int lit) {
        float down = 1 - bounce(t * 1.35F), k = t - SHATTER;
        if (k > 16) return;
        RandomSource r = RandomSource.create(9);
        for (int i = 0; i < 8; i++) {
            float a = (i + 0.5F) * Mth.PI / 4, x = Mth.cos(a) * 11, z = Mth.sin(a) * 11;
            for (int p = 0; p < 5; p++) {
                float y = p * 7.4F, out = k <= 0 ? 0 : 1 - (float) Math.exp(-k * 0.16F), spin = r.nextFloat() * 2 - 1, far = 8 + 20 * r.nextFloat(), up = 4 + 12 * r.nextFloat();
                float s = k <= 0 ? 1 : 1 - Flow.in(k / 16);
                ps.pushPose();
                ps.translate(x + Mth.cos(a) * out * far, y + 3.7F + (1 - down) * 60 + out * up - (k > 0 ? 0.09F * k * k : 0), z + Mth.sin(a) * out * far);
                if (k > 0) { ps.mulPose(Axis.ZP.rotation(spin * k * 0.35F)); ps.mulPose(Axis.XP.rotation(k * 0.2F * spin)); }
                Parts.box(ps, vc, -0.75F * s, -3.7F * s, -0.75F * s, 0.75F * s, 3.7F * s, 0.75F * s, lit, p % 2 == 0 ? 0x5C6474 : 0x6C7486);
                ps.popPose();
            }
            if (k <= 0) for (int h = 0; h < 2; h++) {
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(-i * 45));
                float y = 3 + h * 31 + (1 - down) * 60;
                Parts.box(ps, vc, -4.4F, y, 9.7F, 4.4F, y + 1.6F, 11, lit, 0x4C5464);
                ps.popPose();
            }
        }
    }

    private static void horns(PoseStack ps, VertexConsumer vc, float t, float s, int lit) {
        float k = Flow.pop((t - SHATTER) / 7) * s;
        if (k <= 0.01F) return;
        for (int e = -1; e <= 1; e += 2) {
            ps.pushPose();
            ps.translate(e * 2.9F, 7.6F, 0.6F);
            ps.mulPose(Axis.ZP.rotationDegrees(-e * (16 + 5 * Mth.sin(t * 0.35F))));
            ps.scale(k, k, k);
            Parts.box(ps, vc, -1.1F, 0, -1.1F, 1.1F, 2.2F, 1.1F, lit, 0xC8242C);
            Parts.box(ps, vc, -0.75F + e * 0.35F, 2.2F, -0.75F, 0.75F + e * 0.35F, 3.8F, 0.75F, lit, 0xE23C3A);
            Parts.box(ps, vc, -0.4F + e * 0.2F, 3.8F, -0.4F, 0.4F + e * 0.2F, 5, 0.4F, lit, 0xFF7A5C);
            ps.popPose();
        }
    }

    /** An arm that rises from the back, a hand that reaches out, seven long feathers on the hand, six along the arm, and short ones over both. */
    private static void wings(PoseStack ps, VertexConsumer vc, float t, int lit, int white, int shade, int trim) {
        float fold = Flow.smooth((t - LIFE + 15) / 12), open = Flow.pop(t / 10) * (1 - fold), beat = t > 14 && t < 38 ? Mth.sin((t - 14) / 12 * Mth.TWO_PI) * (1 - (t - 14) / 32) : 0;
        float arm = Mth.lerp(open, -62, 50) + 13 * beat, hand = Mth.lerp(open, -88, 12) + 26 * beat;
        float wx = 11.5F * Mth.cos(arm * Mth.DEG_TO_RAD), wy = 11.5F * Mth.sin(arm * Mth.DEG_TO_RAD), ex = wx + 9 * Mth.cos(hand * Mth.DEG_TO_RAD), ey = wy + 9 * Mth.sin(hand * Mth.DEG_TO_RAD);
        Parts.airy = true;
        for (int e = -1; e <= 1; e += 2) {
            ps.pushPose();
            ps.translate(e * 1.4F, 20.5F, -2.6F);
            // The whole wing: a little back, and forward with the beat.
            ps.mulPose(Axis.YP.rotationDegrees(e * (20 - 20 * beat + 40 * fold)));
            for (int i = 0; i < 7; i++) {
                float k = i / 6F, grown = Flow.pop((t - 1.5F - (6 - i) * 0.8F) / 8) * (1 - 0.45F * fold), a = hand - 6 - k * Mth.lerp(open, 14, 74), l = (21.5F - 1.5F * i) * grown, x = Mth.lerp(k, ex, wx), y = Mth.lerp(k, ey, wy);
                feather(ps, vc, e, x, y, a, l, 1.95F, 0.3F, -0.06F * i, lit, i % 2 == 0 ? white : Parts.mix(white, shade, 0.16F), trim);
                if (!few) feather(ps, vc, e, x, y, a, l * 0.42F, 1.8F, 0.55F, -0.06F * i, lit, i % 2 == 0 ? shade : Parts.mix(shade, white, 0.25F), -1);
            }
            for (int i = 0; i < 6; i++) {
                float k = (i + 0.7F) / 6, grown = Flow.pop((t - 5 - i * 0.7F) / 8) * (1 - 0.45F * fold), a = Mth.lerp(open, -88, -72 - 5 * i) + 6 * beat, l = (12.5F - 0.9F * i) * grown, x = Mth.lerp(k, wx, 0), y = Mth.lerp(k, wy, 0);
                feather(ps, vc, e, x, y, a, l, 1.8F, 0.28F, -0.42F - 0.06F * i, lit, i % 2 == 0 ? Parts.mix(white, shade, 0.16F) : white, -1);
                if (!few) feather(ps, vc, e, x, y, a, l * 0.45F, 1.7F, 0.5F, -0.42F - 0.06F * i, lit, i % 2 == 0 ? Parts.mix(shade, white, 0.25F) : shade, -1);
            }
            bone(ps, vc, e, 0, 0, arm, 12.2F * Math.min(1, t / 4), lit, white);
            bone(ps, vc, e, wx, wy, hand, 10 * Flow.clamp((t - 1) / 5), lit, white);
            ps.popPose();
        }
        Parts.airy = false;
    }

    /** From x, y in the direction of angle, 0 outwards and 90 up. e: which side. tip: another colour for its end, or -1. */
    private static void feather(PoseStack ps, VertexConsumer vc, int e, float x, float y, float angle, float l, float w, float thick, float z, int lit, int rgb, int tip) {
        if (l < 0.3F) return;
        ps.pushPose();
        ps.translate(e * x, y, z);
        ps.mulPose(Axis.ZP.rotationDegrees(e > 0 ? angle : 180 - angle));
        float body = tip < 0 ? 0.8F : 0.72F;
        Parts.box(ps, vc, 0, -w, -thick, l * body, w, thick, lit, rgb);
        Parts.box(ps, vc, l * body, -w * 0.66F, -thick, l * (tip < 0 ? 1 : 0.9F), w * 0.66F, thick, lit, rgb);
        if (tip >= 0) Parts.box(ps, vc, l * 0.9F, -w * 0.4F, -thick, l, w * 0.4F, thick, lit, tip);
        ps.popPose();
    }

    private static void bone(PoseStack ps, VertexConsumer vc, int e, float x, float y, float angle, float l, int lit, int rgb) {
        ps.pushPose();
        ps.translate(e * x, y, 0);
        ps.mulPose(Axis.ZP.rotationDegrees(e > 0 ? angle : 180 - angle));
        Parts.box(ps, vc, -0.8F, -1.35F, -0.95F, l, 1.35F, 0.95F, lit, rgb);
        ps.popPose();
    }

    private static void tanjak(PoseStack ps, VertexConsumer vc, float t, float s, int lit, int main, int trim) {
        int cloth = Parts.mix(main, 0x1C1430, 0.42F), fold = Parts.mix(main, 0x1C1430, 0.2F);
        // Piece after piece comes from its side.
        float a = come(t, 0), b = come(t, 3), c = come(t, 6), d = come(t, 9);
        ps.scale(s, s, s);
        Parts.box(ps, vc, -4.6F, 5 + 26 * a, -4.6F, 4.6F, 8.4F + 26 * a, 4.6F, lit, cloth);
        ps.pushPose();
        ps.translate(-30 * b, 8, 0);
        ps.mulPose(Axis.ZP.rotationDegrees(-14));
        Parts.box(ps, vc, -4.4F, -0.6F, -4.2F, 4.2F, 2.2F, 4.2F, lit, fold);
        ps.popPose();
        ps.pushPose();
        ps.translate(2.2F + 30 * c, 9.4F, 1);
        ps.mulPose(Axis.ZP.rotationDegrees(-32));
        Parts.box(ps, vc, -2.6F, -1.5F, -2.8F, 2.6F, 4.2F, 2.2F, lit, cloth);
        Parts.box(ps, vc, -1.7F, 4.2F, -2.2F, 2.4F, 6.6F, 1.6F, lit, fold);
        Parts.box(ps, vc, -0.7F, 6.6F, -1.5F, 2.1F, 8.6F, 1, lit, cloth);
        ps.popPose();
        ps.pushPose();
        ps.translate(3, 8, 5 + 26 * d);
        ps.mulPose(Axis.ZP.rotationDegrees(38));
        Parts.box(ps, vc, -1.7F, -1.7F, -0.7F, 1.7F, 1.7F, 0.6F, lit, trim);
        Parts.box(ps, vc, -0.8F, -0.8F, 0.6F, 0.8F, 0.8F, 1.1F, lit, 0xFFFFFF);
        ps.popPose();
        // The gold thread runs round the band.
        float run = Flow.smooth((t - 12) / 9) * 4, y = 5.4F;
        int gold = Parts.mix(trim, 0xFFFFFF, 0.75F * Math.max(0, 1 - Math.abs(t - 21) / 5));
        for (int i = 0; i < 4; i++) {
            float k = Flow.clamp(run - i);
            if (k <= 0) break;
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(i * 90));
            Parts.box(ps, vc, -4.75F, y, 4.55F, -4.75F + 9.5F * k, y + 0.9F, 4.8F, lit, gold);
            Parts.box(ps, vc, -4.75F, y + 1.8F, 4.55F, -4.75F + 9.5F * k, y + 2.2F, 4.8F, lit, gold);
            ps.popPose();
        }
    }

    /** 1: far away, 0: there, a little too far at first. */
    private static float come(float t, float from) { return t < from ? 1 : 1 - Flow.pop((t - from) / 7); }

    private static void lion(PoseStack ps, VertexConsumer vc, float t, float s, int lit) {
        int red = 0xD4202A, dark = 0x9E141E, gold = 0xFFC53A, fur = 0xFFFDF4;
        float up = bounce(t), away = Flow.in((t - LIFE + 11) / 11), jaw = snap(t, 13) + snap(t, 21) + 0.25F, shake = (t > 27 && t < 40 ? Mth.sin((t - 27) * 1.05F) * 9 : 0);
        ps.translate(0, -0.6F + 34 * up + 20 * away, 0.6F);
        ps.mulPose(Axis.YP.rotationDegrees(shake));
        ps.mulPose(Axis.ZP.rotationDegrees(shake * 0.8F));
        ps.scale(s, s, s);
        // The head, open below and in front, so that one sees who is in it.
        Parts.box(ps, vc, -7, 6.5F, -6.5F, 7, 13.5F, 5.5F, lit, red);
        Parts.box(ps, vc, -7, -0.5F, -6.5F, -5, 6.5F, 4.5F, lit, red);
        Parts.box(ps, vc, 5, -0.5F, -6.5F, 7, 6.5F, 4.5F, lit, red);
        Parts.box(ps, vc, -5, -0.5F, -6.5F, 5, 6.5F, -5, lit, dark);
        // Upper lip with teeth, nose, and gold.
        Parts.box(ps, vc, -6.2F, 6.5F, 5.5F, 6.2F, 9, 9, lit, red);
        Parts.box(ps, vc, -6.4F, 6.1F, 5.3F, 6.4F, 6.9F, 9.2F, lit, fur);
        Parts.box(ps, vc, -2, 8.6F, 8.2F, 2, 10.6F, 10, lit, gold);
        for (int i = 0; i < 6; i++) Parts.box(ps, vc, -5.4F + i * 1.9F, 5, 8, -4.2F + i * 1.9F, 6.2F, 8.9F, lit, 0xFFFFFF);
        // Brows of fur, bulging gold balls under them that roll, and a horn with a mirror.
        for (int e = -1; e <= 1; e += 2) {
            Parts.box(ps, vc, e * 4 - 2, 9.6F, 5.4F, e * 4 + 2, 12.6F, 7, lit, 0xFFFFFF);
            Parts.box(ps, vc, e * 4 - 0.9F, 10.2F, 6.9F, e * 4 + 0.9F, 12, 7.5F, lit, 0x201018);
            float lid = t > 30 && t < 34 ? 1 : 0;
            Parts.box(ps, vc, e * 4 - 2.2F, 12.4F - 3 * lid, 5.4F, e * 4 + 2.2F, 13.6F, 7.9F, lit, gold);
            for (int i = 0; i < 4; i++) Parts.box(ps, vc, e * 4 - 2.6F + i * 1.4F, 13.4F, 5.2F, e * 4 - 1.7F + i * 1.4F, 14.8F + (i % 2) * 0.7F, 7.4F, lit, fur);
            // Ears.
            ps.pushPose();
            ps.translate(e * 7.4F, 11.5F, -1);
            ps.mulPose(Axis.ZP.rotationDegrees(-e * (30 + 14 * Mth.sin(t * 0.8F))));
            Parts.box(ps, vc, -0.8F, -1, -1.6F, 0.8F, 3.4F, 1.6F, lit, gold);
            Parts.box(ps, vc, -0.5F, 3.4F, -1.2F, 0.5F, 4.6F, 1.2F, lit, fur);
            ps.popPose();
        }
        Parts.box(ps, vc, -1.2F, 13.5F, 0, 1.2F, 17, 2.4F, lit, gold);
        Parts.box(ps, vc, -1.8F, 11, 5.5F, 1.8F, 13.4F, 6.3F, lit, 0xDFF4FF);
        // The mane.
        for (int i = 0; i < 7; i++) Parts.box(ps, vc, -7.4F + i * 2.2F, 12.8F, -7.4F, -5.7F + i * 2.2F, 15 + (i % 2) * 0.9F, -4.6F, lit, i % 2 == 0 ? fur : gold);
        for (int e = -1; e <= 1; e += 2) for (int i = 0; i < 4; i++) Parts.box(ps, vc, e * 7.4F - 0.6F, 0.5F + i * 2.8F, -6.9F, e * 7.4F + 0.6F, 2.8F + i * 2.8F, -4.6F, lit, i % 2 == 0 ? fur : gold);
        ps.pushPose();
        ps.translate(0, -0.2F, -1);
        ps.mulPose(Axis.XP.rotationDegrees(30 * jaw));
        Parts.box(ps, vc, -6, -1.8F, 1, 6, 0, 9, lit, red);
        Parts.box(ps, vc, -6.2F, -0.3F, 0.8F, 6.2F, 0.4F, 9.2F, lit, fur);
        for (int i = 0; i < 5; i++) Parts.box(ps, vc, -4.6F + i * 1.9F, 0.2F, 8, -3.4F + i * 1.9F, 1.4F, 8.9F, lit, 0xFFFFFF);
        for (int i = 0; i < 6; i++) Parts.box(ps, vc, -5 + i * 1.8F, -4.6F - (i % 2), 7.6F, -3.7F + i * 1.8F, -1.6F, 8.8F, lit, i % 2 == 0 ? fur : gold);
        ps.popPose();
    }

    /** Open, and shut with a bang. */
    private static float snap(float t, float at) { float k = (t - at) / 6; return k <= 0 || k >= 1 ? 0 : k < 0.7F ? Flow.smooth(k / 0.7F) : 1 - Flow.in((k - 0.7F) / 0.3F); }

    static float swing(float t) { return 34 * Mth.sin((t - 4) / 11 * Mth.PI) * Flow.smooth((t - 3) / 4) * (1 - Flow.smooth((t - 38) / 8)); }

    private static void bell(PoseStack ps, VertexConsumer vc, float t, float s, int lit) {
        int brass = 0xE8A92C, light = 0xFFD268, dark = 0xB87A18, wood = 0x7A4A28;
        ps.translate(0, 49 + 20 * bounce(t), 0);
        ps.scale(s, s, s);
        Parts.box(ps, vc, -8, -0.8F, -1, 8, 1, 1, lit, wood);
        for (int e = -1; e <= 1; e += 2) Parts.box(ps, vc, e * 8 - 0.8F, -1.6F, -1.4F, e * 8 + 0.8F, 1.8F, 1.4F, lit, light);
        ps.mulPose(Axis.ZP.rotationDegrees(swing(t)));
        Parts.box(ps, vc, -0.9F, -2.4F, -0.9F, 0.9F, 0, 0.9F, lit, dark);
        Parts.box(ps, vc, -2.4F, -4, -2.4F, 2.4F, -2.2F, 2.4F, lit, light);
        Parts.box(ps, vc, -3.6F, -9.5F, -3.6F, 3.6F, -4, 3.6F, lit, brass);
        Parts.box(ps, vc, -3.75F, -6.4F, -3.75F, 3.75F, -5.6F, 3.75F, lit, light);
        Parts.box(ps, vc, -4.8F, -11.4F, -4.8F, 4.8F, -9.5F, 4.8F, lit, brass);
        Parts.box(ps, vc, -5.6F, -12.4F, -5.6F, 5.6F, -11.4F, 5.6F, lit, light);
        ps.translate(0, -4, 0);
        ps.mulPose(Axis.ZP.rotationDegrees(-1.5F * swing(t - 2)));
        Parts.box(ps, vc, -0.4F, -8.5F, -0.4F, 0.4F, 0, 0.4F, lit, dark);
        Parts.box(ps, vc, -1.4F, -11, -1.4F, 1.4F, -8.3F, 1.4F, lit, dark);
    }

    /** The light that comes with it. unit: blocks in the units outside of the pose. */
    void shine(PoseStack ps, VertexConsumer vc, float t, float body, float unit, float strength, int main, int trim) {
        if (this == NONE || t < 0 || t >= LIFE) return;
        float s = there(t) * strength;
        ps.pushPose();
        switch (this) {
            case HALO -> {
                ps.translate(0, NECK + PX * (11.5F + 22 * bounce(t)), 0);
                Glow.add(ps, vc, 0.62F * unit, main, 0.5F * s);
                Glow.add(ps, vc, 0.95F * unit, 0.3F * unit, 0xFFF6DC, 0.4F * s);
                ps.translate(0, -NECK - PX * 11.5F, 0);
                Glow.pool(ps, vc, 1.5F, main, 0.35F * s);
            }
            case WINGS -> {
                ps.mulPose(Axis.YP.rotationDegrees(-body));
                ps.translate(0, 1.35F, -0.25F);
                float open = Flow.smooth(t / 9) * (1 - Flow.smooth((t - LIFE + 14) / 10));
                Glow.add(ps, vc, (0.9F + 0.9F * open) * unit, (0.6F + 0.4F * open) * unit, main, 0.4F * s);
            }
            case FIRSTBELL -> {
                ps.translate(0, 2.5F, 0);
                for (int i = 0; i < 3; i++) {
                    float k = (t - 9 - i * 11) / 15;
                    if (k <= 0 || k >= 1) continue;
                    ring(ps, vc, 0.5F + 2.6F * Flow.out(k), 0.16F, 0xFFD268, 0.8F * (1 - Flow.smooth(k)) * strength);
                }
                Glow.add(ps, vc, 0.9F * unit, 0xFFB52E, 0.35F * s);
            }
            case TANJAK -> {
                ps.translate(0, NECK + PX * 7, 0);
                Glow.add(ps, vc, 0.8F * unit, trim, 0.7F * Math.max(0, 1 - Math.abs(t - 21) / 6) * strength);
            }
            case LIONHEAD -> {
                ps.translate(0, NECK + PX * 5, 0);
                Glow.add(ps, vc, 1.1F * unit, 0xFFB02E, 0.45F * (snap(t, 13) + snap(t, 21) + 0.3F * there(t)) * strength);
            }
            case HORNS -> {
                ps.translate(0, 1, 0);
                Glow.add(ps, vc, 1.6F * unit, 0xFF5A3C, 0.6F * Math.max(0, 1 - Math.abs(t - SHATTER - 1) / 5) * strength);
            }
            default -> {
                ps.translate(0, NECK + PX * 9, 0);
                Glow.add(ps, vc, 0.9F * unit, trim, 0.5F * Math.max(0, 1 - Math.abs(t - 8) / 5) * strength);
            }
        }
        ps.popPose();
    }

    /** A ring of light round the figure, lying in the air. */
    private static void ring(PoseStack ps, VertexConsumer vc, float reach, float half, int rgb, float alpha) {
        org.joml.Vector3f a = new org.joml.Vector3f(), b = new org.joml.Vector3f();
        for (int i = 0; i < 32; i++) {
            float x = i * Mth.TWO_PI / 32, y = (i + 1) * Mth.TWO_PI / 32;
            Glow.line(ps, vc, a.set(Mth.cos(x) * reach, 0, Mth.sin(x) * reach), b.set(Mth.cos(y) * reach, 0, Mth.sin(y) * reach), half, rgb, alpha);
        }
    }

    /** What is heard in the tick t. */
    void sound(int t, Noise.At at) {
        switch (this) {
            case HALO -> { if (t == 7) at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.5F); if (t == 13) at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.6F, 1.8F); }
            case MORTAR -> { if (t == 7) { at.play(SoundEvents.WOOL_PLACE, 0.8F, 1.2F); at.play(SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.35F, 1.4F); } }
            case HORNS -> { if (t == 5) at.play(SoundEvents.IRON_DOOR_CLOSE, 0.7F, 0.9F); if (t == SHATTER) { at.play(SoundEvents.GLASS_BREAK, 0.6F, 0.8F); at.play(SoundEvents.CHAIN_BREAK, 0.9F, 0.8F); } }
            case WINGS -> { if (t == 2 || t == 18) at.play(SoundEvents.ENDER_DRAGON_FLAP, 0.45F, 1.55F); if (t == 9) at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 1.2F); }
            case TANJAK -> { if (t == 5 || t == 8 || t == 11 || t == 14) at.play(SoundEvents.ARMOR_EQUIP_LEATHER, 0.8F, 1 + t * 0.03F); if (t == 21) at.play(SoundEvents.BELL_RESONATE, 0.5F, 1.4F); }
            case LIONHEAD -> { if (t == 7) at.play(SoundEvents.WOOL_PLACE, 1, 0.7F); if (t == 18 || t == 26) at.play(SoundEvents.NOTE_BLOCK_BASEDRUM, 1, 0.8F); if (t == 18 || t == 26 || t == 32) at.play(SoundEvents.BELL_BLOCK, 0.5F, 1.7F); }
            case FIRSTBELL -> { if (t == 9 || t == 20 || t == 31) at.play(SoundEvents.BELL_BLOCK, 1, 0.9F); }
            default -> {}
        }
    }
}
