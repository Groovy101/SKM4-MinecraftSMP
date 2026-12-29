package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * The whirlwind of petals. Everything is worked out from the time alone, in blocks around the feet of the player with y up,
 * so the same wind blows in the world and in the menu.
 */
final class Petals {
    /** GATHER: up from the ground, into a funnel, tight around the player. FALL: blown out, then drifting down. SCATTER: off into the sky. */
    enum Act { GATHER, FALL, SCATTER }

    static final RenderType TYPE = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath(Flow.ID, "textures/fx/petal.png"));
    /** Ticks until the last petal lies on the ground and is gone. */
    static final int FALL = 48;
    private static final int COUNT = 260, MANY = 340;
    /** Blossom pinks with some of the red of the bunga raya. Admins get gold. */
    private static final int[] PINK = {0xFFB3D1, 0xFF94BE, 0xFFD3E4, 0xFF9CC6, 0xFFE9F1, 0xF0587C}, GOLD = {0xFFC52E, 0xFFE08A, 0xFFF3C4, 0xF7A81B, 0xFFD45A, 0xFFB92A};
    static final int PINK_LIGHT = 0xFF5C9E, GOLD_LIGHT = 0xFF9410;
    private static final float[][] R = new float[MANY][7];

    static {
        RandomSource r = RandomSource.create(44);
        for (float[] f : R) for (int i = 0; i < f.length; i++) f[i] = r.nextFloat();
    }

    private static float px, py, pz, size, yaw, pitch, roll, light;

    private Petals() {}

    /** Turns of the wind so far: slow at first, then faster and faster. */
    private static float turns(float t) { return 0.55F * t + 2.9F * t * t; }

    private static float funnel(float h) { return 0.5F + 0.36F * (float) Math.pow(Math.max(0, h), 1.15); }

    private static float close(float[] r, float tall) { return 0.62F - 0.12F * tall + 0.22F * r[4] + 0.07F * Mth.sin(tall * 5 + 1); }

    private static float tight(float t) { return Flow.smooth((t - 0.58F) / 0.32F); }

    private static boolean place(Act act, int i, float t) {
        float[] r = R[i];
        float angle, reach, tall = r[2] * 1.95F;
        light = 1;
        switch (act) {
            case GATHER -> {
                float start = r[0] * 0.3F, u = Flow.clamp((t - start) / (1 - start));
                if (u <= 0) return false;
                float h = (float) Math.pow(r[2], 0.75) * 3.5F * Flow.smooth((u - 0.06F) / 0.5F), g = tight(t);
                reach = Mth.lerp(Flow.smooth(u / 0.45F), 2.6F + 2.2F * r[3], funnel(h) * (0.88F + 0.24F * r[4]));
                // Most close in on the body, thinner towards the top. The rest keep circling outside, so the player shows through.
                boolean outside = r[6] > 0.62F;
                reach = Mth.lerp(g, reach, outside ? 0.95F + 0.7F * r[4] : close(r, tall));
                py = Mth.lerp(g, h + 0.04F, outside ? tall * 1.25F : tall);
                angle = r[1] * Mth.TWO_PI + turns(t) * Mth.TWO_PI * (0.85F + 0.3F * r[5]);
                size = Flow.smooth(u / 0.12F);
            }
            case FALL -> {
                float out = 1 - (float) Math.exp(-t * 0.2), sway = Mth.sin(t * 0.16F + r[1] * 9);
                boolean outside = r[6] > 0.62F;
                if (outside) tall *= 1.25F;
                reach = (outside ? 0.95F + 0.7F * r[4] : close(r, tall)) + out * (0.7F + 1.9F * r[3]);
                angle = r[1] * Mth.TWO_PI + turns(1) * Mth.TWO_PI * (0.85F + 0.3F * r[5]) + out * 2.4F + t * 0.012F + sway * 0.05F;
                py = tall + out * (0.35F + 1.2F * r[5]) - Math.max(0, t - 3) * 0.062F * (0.7F + 0.6F * r[6]) + sway * 0.06F;
                size = 1 - Flow.smooth((t - FALL + 14 - r[0] * 4) / 10);
                light = 1 - Flow.smooth(t / 22);
            }
            default -> {
                // The head goes first, the feet last.
                float k = Flow.clamp((t - 0.1F - (1 - r[2]) * 0.3F) / 0.6F);
                if (k <= 0) return false;
                py = tall + k * 0.5F + k * k * 4.2F;
                reach = Mth.lerp(Flow.smooth(k), 0.4F, funnel(py * 0.7F) * (0.85F + 0.35F * r[4]));
                angle = r[1] * Mth.TWO_PI + (0.35F * k + 2.1F * k * k) * Mth.TWO_PI * (0.85F + 0.3F * r[5]);
                size = Flow.smooth(k / 0.12F) * (1 - Flow.in((k - 0.55F) / 0.45F));
            }
        }
        if (size <= 0.02F) return false;
        px = Mth.cos(angle) * reach;
        pz = Mth.sin(angle) * reach;
        float tumble = act == Act.FALL ? 6 + t * 0.12F : t * 9;
        yaw = -angle + r[3] * 1.2F;
        pitch = r[4] * 6 + tumble * (0.5F + r[5]);
        roll = r[6] * 6 + tumble * 0.4F;
        if (act == Act.FALL && py < 0.03F) {
            // Landed: it lies still on the grass.
            py = 0.025F + 0.01F * r[4];
            pitch = 0;
            roll = 0;
        }
        size *= 0.075F + 0.05F * r[6];
        return true;
    }

    static void draw(PoseStack ps, VertexConsumer vc, Act act, float t, boolean admin, int around, boolean sparse) {
        int[] tints = admin ? GOLD : PINK;
        for (int i = 0; i < (admin ? MANY : COUNT); i += sparse ? 2 : 1) {
            if (!place(act, i, t)) continue;
            ps.pushPose();
            ps.translate(px, py, pz);
            ps.mulPose(Axis.YP.rotation(yaw));
            ps.mulPose(Axis.XP.rotation(pitch));
            ps.mulPose(Axis.ZP.rotation(roll));
            size *= Glow.clear(ps);
            ps.scale(size, size, size);
            // Lit by itself in the wind, and still a little afterwards: in the shade of a shader pack petals looked withered.
            int glow = (int) (15 * (0.65F + 0.35F * light));
            int lit = Math.max(around & 0xF0, glow << 4) | Math.max(around >> 16 & 0xF0, glow << 4) << 16;
            int tint = 0xFF000000 | tints[i % tints.length];
            PoseStack.Pose p = ps.last();
            // Two halves with a fold between them, so a petal is never a flat card.
            float dip = 0.32F;
            half(p, vc, -1, dip, 0, 0, 0, 0.5F, lit, tint);
            half(p, vc, 0, 0, 1, dip, 0.5F, 1, lit, tint);
            ps.popPose();
        }
    }

    /** One petal of the size of the pose, for a picture. */
    static void one(PoseStack ps, VertexConsumer vc, int i) {
        int tint = 0xFF000000 | PINK[i % PINK.length];
        half(ps.last(), vc, -1, 0.32F, 0, 0, 0, 0.5F, 0xF000F0, tint);
        half(ps.last(), vc, 0, 0, 1, 0.32F, 0.5F, 1, 0xF000F0, tint);
    }

    private static void half(PoseStack.Pose p, VertexConsumer vc, float x0, float y0, float x1, float y1, float u0, float u1, int light, int tint) {
        vertex(p, vc, x0, y0, -1, u0, 0, light, tint);
        vertex(p, vc, x1, y1, -1, u1, 0, light, tint);
        vertex(p, vc, x1, y1, 1, u1, 1, light, tint);
        vertex(p, vc, x0, y0, 1, u0, 1, light, tint);
    }

    private static void vertex(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, float u, float v, int light, int tint) {
        // The same normal for all, towards the light, which in menus comes from the front: petals should shimmer by their colours, not turn black on one side.
        vc.addVertex(p, x, y, z).setColor(tint).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(0, Glow.inWorld() ? 1 : -0.5F, Glow.inWorld() ? 0 : 0.85F);
    }

    /** The light of the petals with a short tail each, and the wind itself. unit: blocks in the units outside of the pose. */
    static void shine(PoseStack ps, VertexConsumer vc, Act act, float t, boolean admin, float unit, float strength, boolean sparse) {
        int rgb = admin ? GOLD_LIGHT : PINK_LIGHT;
        float step = act == Act.FALL ? 0.7F : 0.016F;
        for (int tail = 0; tail < (sparse ? 1 : 3); tail++) {
            float back = t - tail * step;
            if (back <= 0) break;
            for (int i = 0; i < (admin ? MANY : COUNT); i += sparse ? 2 : 1) {
                if (!place(act, i, back) || light < 0.05F) continue;
                ps.pushPose();
                ps.translate(px, py, pz);
                size *= Glow.clear(ps);
                Glow.add(ps, vc, unit * size * (3.4F - tail * 0.7F), rgb, (0.17F - tail * 0.045F) * light * strength);
                ps.popPose();
            }
        }
        if (act != Act.FALL) wind(ps, vc, act, t, admin ? 0xFFDC96 : 0xFFE6F2, strength);
    }

    /** Streaks of air that run round the funnel, thin at both ends. */
    static void wind(PoseStack ps, VertexConsumer vc, Act act, float t, int rgb, float strength) {
        boolean in = act == Act.GATHER;
        float power = Flow.smooth(t / 0.3F) * (1 - Flow.smooth((t - (in ? 0.84F : 0.6F)) / 0.16F)) * 0.42F * strength;
        if (power < 0.01F) return;
        var m = ps.last().pose();
        for (int j = 0; j < 9; j++) {
            float h = 0.12F + j * 0.36F, g = in ? tight(t) : 0, low = in ? Mth.lerp(g, h * Flow.smooth(t / 0.45F), h * 0.62F) : h * 0.6F + t * t * 4;
            float reach = Mth.lerp(g, funnel(low) + 0.12F + (in ? (1 - Flow.smooth(t / 0.4F)) * 2.2F : 0), 0.72F);
            float from = j * 2.4F + (in ? turns(t) : 0.35F * t + 2.1F * t * t) * Mth.TWO_PI * 1.12F, arc = 1.9F + (j % 3) * 0.5F;
            int n = 14;
            for (int s = 0; s < n; s++) {
                float a = s / (float) n, b = (s + 1) / (float) n;
                int ca = Glow.shade(rgb, power * Mth.sin(a * Mth.PI) * a), cb = Glow.shade(rgb, power * Mth.sin(b * Mth.PI) * b);
                float wa = 0.075F * Mth.sin(a * Mth.PI) + 0.004F, wb = 0.075F * Mth.sin(b * Mth.PI) + 0.004F;
                float xa = Mth.cos(from + a * arc) * reach, za = Mth.sin(from + a * arc) * reach, xb = Mth.cos(from + b * arc) * reach, zb = Mth.sin(from + b * arc) * reach;
                float ya = low + a * 0.28F, yb = low + b * 0.28F;
                vc.addVertex(m, xa, ya - wa, za).setUv(0.5F, 0).setColor(ca);
                vc.addVertex(m, xb, yb - wb, zb).setUv(0.5F, 0).setColor(cb);
                vc.addVertex(m, xb, yb + wb, zb).setUv(0.5F, 1).setColor(cb);
                vc.addVertex(m, xa, ya + wa, za).setUv(0.5F, 1).setColor(ca);
            }
        }
    }

    /** A flat ring of light that runs outwards over the ground when the wind lets go. t in ticks. */
    static void wave(PoseStack ps, VertexConsumer vc, float t, boolean two, int rgb, float strength) {
        var m = ps.last().pose();
        for (int w = 0; w < (two ? 2 : 1); w++) {
            float k = Flow.clamp((t - w * 4) / 15);
            if (k <= 0 || k >= 1) continue;
            float reach = 0.5F + Flow.out(k) * (two ? 5 - w * 1.4F : 3.6F), wide = 0.45F * (1 - 0.5F * k);
            int c = Glow.shade(rgb, 0.8F * (1 - Flow.smooth(k)) * strength);
            for (int i = 0; i < 40; i++) {
                float a = i * Mth.TWO_PI / 40, b = (i + 1) * Mth.TWO_PI / 40, in = reach - wide, out = reach + wide;
                vc.addVertex(m, Mth.cos(a) * in, 0.06F, Mth.sin(a) * in).setUv(0.5F, 0).setColor(c);
                vc.addVertex(m, Mth.cos(b) * in, 0.06F, Mth.sin(b) * in).setUv(0.5F, 0).setColor(c);
                vc.addVertex(m, Mth.cos(b) * out, 0.06F, Mth.sin(b) * out).setUv(0.5F, 1).setColor(c);
                vc.addVertex(m, Mth.cos(a) * out, 0.06F, Mth.sin(a) * out).setUv(0.5F, 1).setColor(c);
            }
        }
    }
}
