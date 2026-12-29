package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The pictures of everything in the entrances, all on one sheet (tools/fx-art.js), and the shapes that wear them: cards, boxes, and flat paint on the ground. */
final class Parts {
    /** The places on the sheet, eight in a row. */
    static final int SAND = 0, FLY = 1, PAPER = 2, FLAME = 3, CLOUD = 4, BUBBLE = 5, KITE = 6, PACKET = 7, COIN = 8, KETUPAT = 9, LEAF = 10, BIT = 11, WHITE = 12, GLYPH = 16, GLYPHS = 16;
    private static final int ROW = 8;
    static final int BRIGHT = 0xF000F0;

    private static RenderType solid, soft;

    private Parts() {}

    private static ResourceLocation sheet() { return ResourceLocation.fromNamespaceAndPath(Flow.ID, "textures/fx/parts.png"); }

    static RenderType solid() { return solid == null ? solid = RenderType.entityCutoutNoCull(sheet()) : solid; }

    /** For what fades. */
    static RenderType soft() { return soft == null ? soft = RenderType.entityTranslucent(sheet()) : soft; }

    static int mix(int a, int b, float k) {
        k = Flow.clamp(k);
        return (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(k, a & 255, b & 255);
    }

    /** The light of the place, but at least this much of its own, 0 to 15. */
    static int lit(int around, int own) { return Math.max(around & 0xF0, own << 4) | Math.max(around >> 16 & 0xF0, own << 4) << 16; }

    // ---- cards --------------------------------------------------------------------------------------

    /** The same normal for all, towards the light, as with the petals: they shimmer by their colours and never turn black on one side. */
    static void vertex(PoseStack.Pose p, VertexConsumer vc, int cell, float x, float y, float z, float u, float v, int light, int argb) {
        vc.addVertex(p, x, y, z).setColor(argb).setUv((cell % ROW + 0.01F + 0.98F * u) / ROW, (cell / ROW + 0.01F + 0.98F * v) / ROW).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(0, Glow.inWorld() ? 1 : -0.5F, Glow.inWorld() ? 0 : 0.85F);
    }

    static void upright(PoseStack.Pose p, VertexConsumer vc, int cell, float x, float y, int light, int argb) {
        vertex(p, vc, cell, -x, y, 0, 0, 0, light, argb);
        vertex(p, vc, cell, x, y, 0, 1, 0, light, argb);
        vertex(p, vc, cell, x, -y, 0, 1, 1, light, argb);
        vertex(p, vc, cell, -x, -y, 0, 0, 1, light, argb);
    }

    static void flat(PoseStack.Pose p, VertexConsumer vc, int cell, float x, float z, int light, int argb) {
        vertex(p, vc, cell, -x, 0, -z, 0, 0, light, argb);
        vertex(p, vc, cell, x, 0, -z, 1, 0, light, argb);
        vertex(p, vc, cell, x, 0, z, 1, 1, light, argb);
        vertex(p, vc, cell, -x, 0, z, 0, 1, light, argb);
    }

    // ---- boxes --------------------------------------------------------------------------------------

    /** For what shines by itself: its sides differ less. */
    static boolean airy;

    static void box(PoseStack ps, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) { box(ps, vc, WHITE, x0, y0, z0, x1, y1, z1, light, rgb); }

    static void cube(PoseStack ps, VertexConsumer vc, int cell, float half, int light, int rgb) { box(ps, vc, cell, -half, -half, -half, half, half, half, light, rgb); }

    /** Lit from its own sides, like a block. */
    static void box(PoseStack ps, VertexConsumer vc, int cell, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) {
        PoseStack.Pose p = ps.last();
        int c = 0xFF000000 | rgb;
        side(p, vc, cell, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, 0, 0, -1, light, c);
        side(p, vc, cell, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, 0, 0, 1, light, c);
        side(p, vc, cell, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, -1, 0, 0, light, c);
        side(p, vc, cell, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, 1, 0, 0, light, c);
        side(p, vc, cell, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0, light, c);
        side(p, vc, cell, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, light, c);
    }

    private static void side(PoseStack.Pose p, VertexConsumer vc, int cell, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float nx, float ny, float nz, int light, int c) {
        corner(p, vc, cell, ax, ay, az, 0, 0, nx, ny, nz, light, c);
        corner(p, vc, cell, bx, by, bz, 1, 0, nx, ny, nz, light, c);
        corner(p, vc, cell, cx, cy, cz, 1, 1, nx, ny, nz, light, c);
        corner(p, vc, cell, dx, dy, dz, 0, 1, nx, ny, nz, light, c);
    }

    private static void corner(PoseStack.Pose p, VertexConsumer vc, int cell, float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, int c) {
        vc.addVertex(p, x, y, z).setColor(c).setUv((cell % ROW + 0.01F + 0.98F * u) / ROW, (cell / ROW + 0.01F + 0.98F * v) / ROW).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light);
        // Only one of them: the game keeps the first normal it is given.
        if (airy) lift(vc, p, nx, ny, nz); else vc.setNormal(p, nx, ny, nz);
    }

    private static final org.joml.Vector3f N = new org.joml.Vector3f();

    /** Leans the normal to where the light comes from. */
    private static void lift(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z) {
        p.transformNormal(x, y, z, N);
        if (Glow.inWorld()) N.mul(0.45F).add(0, 0.85F, 0); else N.mul(0.5F).add(0.1F, -0.45F, 0.75F);
        N.normalize();
        vc.setNormal(N.x, N.y, N.z);
    }

    // ---- paint on the ground --------------------------------------------------------------------------

    /** A straight stroke. */
    static void stroke(PoseStack ps, VertexConsumer vc, float ax, float az, float bx, float bz, float half, int light, int argb) {
        float dx = bx - ax, dz = bz - az, l = Mth.sqrt(dx * dx + dz * dz);
        if (l < 1.0e-4F || argb >>> 24 < 4) return;
        float nx = -dz / l * half, nz = dx / l * half;
        paint(ps, vc, ax + nx, az + nz, bx + nx, bz + nz, bx - nx, bz - nz, ax - nx, az - nz, light, argb);
    }

    static void paint(PoseStack ps, VertexConsumer vc, float ax, float az, float bx, float bz, float cx, float cz, float dx, float dz, int light, int argb) {
        if (argb >>> 24 < 4) return;
        PoseStack.Pose p = ps.last();
        vertex(p, vc, WHITE, ax, 0, az, 0.5F, 0.5F, light, argb);
        vertex(p, vc, WHITE, bx, 0, bz, 0.5F, 0.5F, light, argb);
        vertex(p, vc, WHITE, cx, 0, cz, 0.5F, 0.5F, light, argb);
        vertex(p, vc, WHITE, dx, 0, dz, 0.5F, 0.5F, light, argb);
    }

    /** Part of a circle, k0 to k1 of the whole. */
    static void arc(PoseStack ps, VertexConsumer vc, float reach, float half, float k0, float k1, int steps, int light, int argb) {
        if (argb >>> 24 < 4) return;
        int n = Math.max(1, Math.round(steps * (k1 - k0)));
        for (int i = 0; i < n; i++) {
            float a = (k0 + (k1 - k0) * i / n) * Mth.TWO_PI, b = (k0 + (k1 - k0) * (i + 1) / n) * Mth.TWO_PI, in = reach - half, out = reach + half;
            paint(ps, vc, Mth.sin(a) * in, Mth.cos(a) * in, Mth.sin(b) * in, Mth.cos(b) * in, Mth.sin(b) * out, Mth.cos(b) * out, Mth.sin(a) * out, Mth.cos(a) * out, light, argb);
        }
    }

    private static final java.util.Map<Character, String> FONT = java.util.Map.ofEntries(
            java.util.Map.entry('1', "010110010010111"), java.util.Map.entry('2', "111001111100111"), java.util.Map.entry('3', "111001011001111"), java.util.Map.entry('4', "101101111001001"),
            java.util.Map.entry('5', "111100111001111"), java.util.Map.entry('6', "111100111101111"), java.util.Map.entry('7', "111001010010010"), java.util.Map.entry('8', "111101111101111"),
            java.util.Map.entry('S', "111100111001111"), java.util.Map.entry('K', "101101110101101"), java.util.Map.entry('M', "101111111101101"));

    /** Letters of three by five squares, to be read by somebody who stands at the origin and looks along +z. u: one square. */
    static void write(PoseStack ps, VertexConsumer vc, String text, float x, float z, float u, int light, int argb) {
        float left = x + (text.length() * 4 - 1) * u / 2;
        for (int i = 0; i < text.length(); i++) {
            String s = FONT.get(text.charAt(i));
            for (int j = 0; j < 15; j++) if (s.charAt(j) == '1') {
                float x1 = left - (i * 4 + j % 3) * u, z1 = z + (2.5F - j / 3) * u;
                paint(ps, vc, x1, z1, x1 - u, z1, x1 - u, z1 - u, x1, z1 - u, light, argb);
            }
        }
    }
}
