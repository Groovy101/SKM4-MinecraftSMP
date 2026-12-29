package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Locale;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** What is left on the ground where somebody came. It fades after some seconds. t counts ticks from the moment they stand there. */
enum Mark {
    NONE, RING, HOPSCOTCH, STAMP, BATIK;

    static final int LIFE = 160;

    static Mark find(String id) {
        for (Mark m : values()) if (m.name().equalsIgnoreCase(id)) return m;
        return NONE;
    }

    String id() { return name().toLowerCase(Locale.ROOT); }

    /** The pose stands at the feet, blocks, y up. yaw: which way they looked. */
    void draw(PoseStack ps, VertexConsumer vc, float t, float yaw, int around, int main, int trim) {
        if (this == NONE || t < 0 || t >= LIFE) return;
        float stay = 1 - Flow.smooth((t - LIFE + 40) / 40);
        int lit = Parts.lit(around, 7);
        ps.pushPose();
        ps.translate(0, 0.035F, 0);
        ps.mulPose(Axis.YP.rotationDegrees(-yaw));
        switch (this) {
            case RING -> ring(ps, vc, t, stay, lit, Parts.mix(main, 0xFFFFFF, 0.72F));
            case HOPSCOTCH -> hopscotch(ps, vc, t, stay, lit, Parts.mix(main, 0xFFFFFF, 0.72F), Parts.mix(trim, 0xFFFFFF, 0.35F));
            case STAMP -> stamp(ps, vc, t, stay, lit, Parts.mix(main, 0x2A0A18, 0.22F));
            default -> batik(ps, vc, t, stay, lit, Parts.mix(main, 0x2A0A18, 0.12F), Parts.mix(trim, 0xFFFFFF, 0.25F));
        }
        ps.popPose();
    }

    private static int see(float alpha, int rgb) { return (int) (255 * Flow.clamp(alpha)) << 24 | rgb; }

    /** By hand, with a compass on a string: two rounds that never quite meet, and short strokes outside. */
    private static void ring(PoseStack ps, VertexConsumer vc, float t, float stay, int lit, int chalk) {
        float k = Flow.smooth(t / 13), m = Flow.smooth((t - 4) / 13);
        int c = see(0.92F * stay, chalk), d = see(0.7F * stay, chalk);
        Parts.arc(ps, vc, 1.28F, 0.045F, 0.02F, 0.02F + 0.96F * k, 44, lit, c);
        ps.pushPose();
        ps.translate(0.03F, 0.004F, -0.02F);
        Parts.arc(ps, vc, 0.98F, 0.024F, 0.4F, 0.4F + 1.02F * m, 40, lit, d);
        ps.popPose();
        for (int i = 0; i < 12; i++) {
            float up = Flow.pop((t - 5 - i * 0.7F) / 5), a = i * Mth.TWO_PI / 12, l = i % 3 == 0 ? 0.34F : 0.18F;
            if (up <= 0.01F) continue;
            Parts.stroke(ps, vc, Mth.sin(a) * 1.42F, Mth.cos(a) * 1.42F, Mth.sin(a) * (1.42F + l * up), Mth.cos(a) * (1.42F + l * up), 0.034F, lit, c);
        }
    }

    /** Where the fields lie, half fields to the side: x, z. */
    private static final float[][] FIELDS = {{0, 0}, {1, 1}, {-1, 1}, {0, 2}, {1, 3}, {-1, 3}, {0, 4}, {0, 5}};

    private static void hopscotch(PoseStack ps, VertexConsumer vc, float t, float stay, int lit, int chalk, int bright) {
        float side = 0.72F;
        for (int i = 0; i < 8; i++) {
            float k = Flow.smooth((t - i * 2.2F) / 5) * 4;
            if (k <= 0) break;
            float cx = FIELDS[i][0] * side / 2, z = 0.75F + FIELDS[i][1] * side, x0 = cx - side / 2, x1 = cx + side / 2;
            float[][] p = {{x1, z}, {x0, z}, {x0, z + side}, {x1, z + side}, {x1, z}};
            for (int e = 0; e < 4; e++) {
                float u = Flow.clamp(k - e);
                if (u > 0) Parts.stroke(ps, vc, p[e][0], p[e][1], Mth.lerp(u, p[e][0], p[e + 1][0]), Mth.lerp(u, p[e][1], p[e + 1][1]), 0.03F, lit, see(0.9F * stay, chalk));
            }
            float in = Flow.pop((t - i * 2.2F - 4) / 5);
            if (in > 0.01F) Parts.write(ps, vc, String.valueOf(i + 1), cx, z + side / 2, 0.075F * in, lit, see(0.95F * stay, i % 2 == 0 ? bright : chalk));
        }
        // Home.
        float k = Flow.smooth((t - 19) / 8);
        if (k > 0) {
            ps.pushPose();
            ps.translate(0, 0, 0.75F + 6 * side);
            for (int i = 0; i < 12; i++) if (i / 12F < k) {
                float a = -Mth.HALF_PI + i * Mth.PI / 12, b = a + Mth.PI / 12;
                Parts.stroke(ps, vc, Mth.sin(a) * side * 0.8F, Mth.cos(a) * side * 0.8F, Mth.sin(b) * side * 0.8F, Mth.cos(b) * side * 0.8F, 0.03F, lit, see(0.9F * stay, chalk));
            }
            ps.popPose();
        }
    }

    /** The teacher's rubber stamp, a little crooked. */
    private static void stamp(PoseStack ps, VertexConsumer vc, float t, float stay, int lit, int ink) {
        float s = t < 4 ? 2.4F - 1.4F * t * t / 16 : 1 + 0.05F * (float) Math.exp(-(t - 4) * 0.5F) * Mth.cos((t - 4) * 1.6F), on = Flow.smooth(t / 3);
        int c = see(0.88F * on * stay, ink);
        ps.pushPose();
        // To be read by whoever stands in front of them, as the camera does.
        ps.mulPose(Axis.YP.rotationDegrees(194));
        ps.scale(s, 1, s);
        Parts.arc(ps, vc, 1.5F, 0.075F, 0, 1, 48, lit, c);
        Parts.arc(ps, vc, 1.3F, 0.03F, 0, 1, 44, lit, c);
        // The bar with the name of the school across it.
        Parts.write(ps, vc, "SKM4", 0, 0, 0.125F, lit, c);
        for (int e = -1; e <= 1; e += 2) {
            Parts.stroke(ps, vc, -1.18F, e * 0.44F, 1.18F, e * 0.44F, 0.028F, lit, c);
            star(ps, vc, 0, e * 0.82F, 0.27F, lit, c);
            for (int i = -1; i <= 1; i += 2) star(ps, vc, i * 0.55F, e * 0.72F, 0.13F, lit, c);
        }
        ps.popPose();
        // Dust from under it.
        float k = (t - 4) / 12;
        if (k <= 0 || k >= 1) return;
        for (int i = 0; i < 18; i++) {
            float a = i * Mth.TWO_PI / 18 + i % 3 * 0.1F, out = 1.6F + (0.5F + 0.3F * (i % 3)) * Flow.out(k), h = 0.13F * (1 - k);
            ps.pushPose();
            ps.translate(Mth.sin(a) * out, 0.05F + 0.25F * k, Mth.cos(a) * out);
            Parts.box(ps, vc, -h, 0, -h, h, 1.6F * h, h, lit, 0xE8DCC8);
            ps.popPose();
        }
    }

    private static void star(PoseStack ps, VertexConsumer vc, float x, float z, float r, int lit, int c) {
        for (int i = 0; i < 5; i++) {
            float a = i * Mth.TWO_PI / 5, l = a - Mth.TWO_PI / 10, n = a + Mth.TWO_PI / 10, in = r * 0.42F;
            Parts.paint(ps, vc, x, z, x + Mth.sin(l) * in, z + Mth.cos(l) * in, x + Mth.sin(a) * r, z + Mth.cos(a) * r, x + Mth.sin(n) * in, z + Mth.cos(n) * in, lit, c);
        }
    }

    /** A flower of eight, in three rounds, as on the cloth. */
    private static void batik(PoseStack ps, VertexConsumer vc, float t, float stay, int lit, int main, int trim) {
        for (int round = 2; round >= 0; round--) for (int i = 0; i < 8; i++) {
            float k = Flow.pop((t - round * 5 - i * 0.35F) / 8);
            if (k <= 0.01F) continue;
            float a = (i + (round % 2 == 0 ? 0 : 0.5F)) * Mth.TWO_PI / 8;
            ps.pushPose();
            ps.mulPose(Axis.YP.rotation(a));
            ps.translate(0, 0.004F * (2 - round), 0);
            int m = see(0.88F * stay, round == 1 ? trim : main), l = see(0.92F * stay, round == 1 ? main : trim), w = see(0.92F * stay, 0xFFFFFF);
            float near = new float[] {0.16F, 0.74F, 1.28F}[round], far = near + new float[] {0.72F, 0.78F, 0.72F}[round] * k, wide = new float[] {0.2F, 0.27F, 0.34F}[round] * k, mid = Mth.lerp(0.58F, near, far);
            petal(ps, vc, near, mid, far, wide, lit, m);
            ps.translate(0, 0.002F, 0);
            petal(ps, vc, Mth.lerp(0.18F, near, far), mid, Mth.lerp(0.84F, near, far), wide * 0.56F, lit, l);
            if (round == 2) {
                ps.mulPose(Axis.YP.rotation(Mth.TWO_PI / 16));
                Parts.stroke(ps, vc, 0, 1.52F, 0, 1.52F + 0.13F * k, 0.065F * k, lit, w);
                Parts.stroke(ps, vc, 0, 1.76F, 0, 1.76F + 0.09F * k, 0.045F * k, lit, m);
            }
            ps.popPose();
        }
        float k = Flow.pop(t / 7);
        ps.pushPose();
        ps.translate(0, 0.012F, 0);
        for (int i = 0; i < 8; i++) {
            float a = i * Mth.TWO_PI / 8, b = a + Mth.TWO_PI / 8, r = 0.17F * k;
            Parts.paint(ps, vc, 0, 0, Mth.sin(a) * r, Mth.cos(a) * r, Mth.sin(b) * r, Mth.cos(b) * r, 0, 0, lit, see(0.95F * stay, trim));
        }
        ps.popPose();
    }

    private static void petal(PoseStack ps, VertexConsumer vc, float near, float mid, float far, float wide, int lit, int c) {
        Parts.paint(ps, vc, 0, near, wide, mid, 0, far, -wide, mid, lit, c);
    }

    void sound(int t, Noise.At at) {
        switch (this) {
            case RING -> { if (t == 2 || t == 7) at.play(SoundEvents.CALCITE_STEP, 0.6F, 1.4F); }
            case HOPSCOTCH -> { if (t % 3 == 1 && t < 20) at.play(SoundEvents.CALCITE_PLACE, 0.45F, 1.1F + t * 0.03F); }
            case STAMP -> { if (t == 4) { at.play(SoundEvents.ANVIL_LAND, 0.22F, 0.8F); at.play(SoundEvents.WOOD_PLACE, 1, 0.6F); } }
            case BATIK -> { if (t == 1 || t == 6 || t == 11) at.play(SoundEvents.AMETHYST_BLOCK_RESONATE, 0.7F, 0.9F + t * 0.04F); }
            default -> {}
        }
    }
}
