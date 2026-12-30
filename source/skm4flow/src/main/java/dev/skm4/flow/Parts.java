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
    /** As bright, but only to be seen well, like a painting: with a shader pack on it does not shine, see {@link Hot}. */
    static final int SHOWN = 0xEF00EF;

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

    /** While a special entrance is drawn: everything comes from the {@link Sheet}, and a plain box or plain paint gets the grain of a block. */
    static boolean rough;
    /** The tick of the scene, for surfaces that move. */
    static float time;

    /** The same normal for all, towards the light, as with the petals: they shimmer by their colours and never turn black on one side. */
    static void vertex(PoseStack.Pose p, VertexConsumer vc, int cell, float x, float y, float z, float u, float v, int light, int argb) {
        vc.addVertex(p, x, y, z).setColor(argb).setUv((cell % ROW + 0.01F + 0.98F * u) / ROW * own(), (cell / ROW + 0.01F + 0.98F * v) / ROW * own()).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(0, Glow.inWorld() ? 1 : -0.5F, Glow.inWorld() ? 0 : 0.85F);
    }

    /** Our own pictures lie in the corner of the large sheet. */
    private static float own() { return rough ? 128F / Sheet.SIZE : 1; }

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

    /** One that can be seen through, for the soft kind: glass, smoke, mist. argb: with its alpha. */
    static void glass(PoseStack ps, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1, int light, int argb) { if (argb >>> 24 > 3) sides(ps, vc, WHITE, null, x0, y0, z0, x1, y1, z1, light, argb); }

    /** Lit from its own sides, like a block. */
    static void box(PoseStack ps, VertexConsumer vc, int cell, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) { sides(ps, vc, cell, null, x0, y0, z0, x1, y1, z1, light, 0xFF000000 | rgb); }

    /** Only in scenes: made of a block of the game, sixteen pixels to a block, whatever its size. rgb: 0xFFFFFF leaves the block as it is. */
    static void box(PoseStack ps, VertexConsumer vc, Tex t, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) { sides(ps, vc, WHITE, t, x0, y0, z0, x1, y1, z1, light, 0xFF000000 | rgb); }

    static void cube(PoseStack ps, VertexConsumer vc, Tex t, float half, int light, int rgb) { box(ps, vc, t, -half, -half, -half, half, half, half, light, rgb); }

    static void glass(PoseStack ps, VertexConsumer vc, Tex t, float x0, float y0, float z0, float x1, float y1, float z1, int light, int argb) { if (argb >>> 24 > 3) sides(ps, vc, WHITE, t, x0, y0, z0, x1, y1, z1, light, argb); }

    private static void sides(PoseStack ps, VertexConsumer vc, int cell, Tex t, float x0, float y0, float z0, float x1, float y1, float z1, int light, int c) {
        PoseStack.Pose p = ps.last();
        if (rough && t == null && cell == WHITE) t = Tex.PLAIN;
        side(p, vc, cell, t, x0, y1, z0, x1, y1, z0, x1, y0, z0, x0, y0, z0, 0, 0, -1, light, c);
        side(p, vc, cell, t, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, 0, 0, 1, light, c);
        side(p, vc, cell, t, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, -1, 0, 0, light, c);
        side(p, vc, cell, t, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, 1, 0, 0, light, c);
        side(p, vc, cell, t, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 1, 0, light, c);
        side(p, vc, cell, t, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, light, c);
    }

    /** The most pixels that a side finds on the sheet in one go. */
    private static final int MOST = 48;

    private static void side(PoseStack.Pose p, VertexConsumer vc, int cell, Tex t, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float nx, float ny, float nz, int light, int c) {
        if (t == null || t.card) {
            float k = own() / ROW, u = cell % ROW, v = cell / ROW;
            if (t != null) { k = 1F / Sheet.ROW; u = t.cell % Sheet.ROW; v = t.cell / Sheet.ROW; }
            quad(p, vc, ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, (u + 0.01F) * k, (v + 0.01F) * k, (u + 0.99F) * k, (v + 0.99F) * k, nx, ny, nz, light, c);
            return;
        }
        // The pixels belong to the place in the pose, so they stay where they are when a box grows.
        float wide = (nx != 0 ? bz - az : bx - ax) * 16, high = (ny != 0 ? dz - az : ay - dy) * 16, u = (nx != 0 ? az : ax) * 16, v = (ny != 0 ? az : -ay) * 16;
        if (Math.abs(wide) < 0.01F || Math.abs(high) < 0.01F) return;
        int at = t.now(time), n = Math.max(1, Mth.ceil(Math.abs(wide) / MOST - 0.001F)), m = Math.max(1, Mth.ceil(Math.abs(high) / MOST - 0.001F));
        for (int i = 0; i < n; i++) for (int j = 0; j < m; j++) {
            float a = (float) i / n, b = (i + 1F) / n, e = (float) j / m, f = (j + 1F) / m, u0 = start(u + wide * a), v0 = start(v + high * e);
            quad(p, vc, ax + (bx - ax) * a + (dx - ax) * e, ay + (by - ay) * a + (dy - ay) * e, az + (bz - az) * a + (dz - az) * e, ax + (bx - ax) * b + (dx - ax) * e, ay + (by - ay) * b + (dy - ay) * e, az + (bz - az) * b + (dz - az) * e,
                    ax + (bx - ax) * b + (dx - ax) * f, ay + (by - ay) * b + (dy - ay) * f, az + (bz - az) * b + (dz - az) * f, ax + (bx - ax) * a + (dx - ax) * f, ay + (by - ay) * a + (dy - ay) * f, az + (bz - az) * a + (dz - az) * f,
                    u(at, u0), v(at, v0), u(at, u0 + wide / n), v(at, v0 + high / m), nx, ny, nz, light, c);
        }
    }

    /** The same pixel in the first sixteen, a hair inside of it. */
    static float start(float pixel) { float k = pixel - 16 * Mth.floor(pixel / 16); return k < 0.02F ? 0.02F : k; }

    static float u(int cell, float pixel) { return (cell % Sheet.ROW * Sheet.CELL + Math.min(pixel, Sheet.CELL - 0.02F)) / Sheet.SIZE; }

    static float v(int cell, float pixel) { return (cell / Sheet.ROW * Sheet.CELL + Math.min(pixel, Sheet.CELL - 0.02F)) / Sheet.SIZE; }

    private static void quad(PoseStack.Pose p, VertexConsumer vc, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float v0, float u1, float v1, float nx, float ny, float nz, int light, int c) {
        if (Cut.on()) {
            Cut.face(p, (x, y, z, u, v) -> { vc.addVertex(x, y, z); finish(p, vc, u, v, nx, ny, nz, light, c); }, ax, ay, az, u0, v0, bx, by, bz, u1, v0, cx, cy, cz, u1, v1, dx, dy, dz, u0, v1);
            return;
        }
        vc.addVertex(p, ax, ay, az); finish(p, vc, u0, v0, nx, ny, nz, light, c);
        vc.addVertex(p, bx, by, bz); finish(p, vc, u1, v0, nx, ny, nz, light, c);
        vc.addVertex(p, cx, cy, cz); finish(p, vc, u1, v1, nx, ny, nz, light, c);
        vc.addVertex(p, dx, dy, dz); finish(p, vc, u0, v1, nx, ny, nz, light, c);
    }

    private static void finish(PoseStack.Pose p, VertexConsumer vc, float u, float v, float nx, float ny, float nz, int light, int c) {
        vc.setColor(c).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light);
        // Only one of them: the game keeps the first normal it is given.
        if (airy) lift(vc, p, nx, ny, nz); else vc.setNormal(p, nx, ny, nz);
    }

    // ---- pictures of the game ---------------------------------------------------------------------------

    /** Only in scenes: a particle of the game, always turned to who looks. life: 0 to 1, which one of a series. half: in the units of the pose. */
    static void sprite(PoseStack ps, VertexConsumer vc, Tex t, float life, float half, int light, int argb) {
        if (argb >>> 24 < 4 || half <= 0) return;
        int cell = t.at(life);
        float[] at = Glow.card(ps, half);
        for (int i = 0; i < 4; i++) vc.addVertex(at[i * 3], at[i * 3 + 1], at[i * 3 + 2]).setColor(argb).setUv(u(cell, i == 1 || i == 2 ? 63.9F : 0.1F), v(cell, i >= 2 ? 63.9F : 0.1F)).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(0, Glow.inWorld() ? 1 : -0.5F, Glow.inWorld() ? 0 : 0.85F);
    }

    /** Only in scenes: a picture of the game upright in the pose, from x0, y0 below to x1, y1 above; the same from both sides. */
    static void card(PoseStack ps, VertexConsumer vc, Tex t, float life, float x0, float y0, float x1, float y1, int light, int argb) {
        if (argb >>> 24 < 4) return;
        int cell = t.card ? t.at(life) : t.now(time);
        float far = t.card ? 63.9F : 15.98F;
        quad(ps.last(), vc, x0, y1, 0, x1, y1, 0, x1, y0, 0, x0, y0, 0, u(cell, 0.1F), v(cell, 0.1F), u(cell, far), v(cell, far), 0, 0, 1, light, argb);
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
        if (rough && Ground.level(ps)) {
            // Whatever is painted on the ground is made of pixels.
            Ground.pixels(ps, vc, Tex.PLAIN, Math.min(Math.min(ax, bx), Math.min(cx, dx)), Math.min(Math.min(az, bz), Math.min(cz, dz)), Math.max(Math.max(ax, bx), Math.max(cx, dx)), Math.max(Math.max(az, bz), Math.max(cz, dz)), light,
                    (x, z) -> { boolean a = right(ax, az, bx, bz, x, z), b = right(bx, bz, cx, cz, x, z), c = right(cx, cz, dx, dz, x, z), d = right(dx, dz, ax, az, x, z); return a == b && b == c && c == d ? argb : 0; });
            return;
        }
        square(ps, vc, ax, az, bx, bz, cx, cz, dx, dz, light, argb);
    }

    private static boolean right(float ax, float az, float bx, float bz, float x, float z) { return (bx - ax) * (z - az) - (bz - az) * (x - ax) >= 0; }

    private static void square(PoseStack ps, VertexConsumer vc, float ax, float az, float bx, float bz, float cx, float cz, float dx, float dz, int light, int argb) {
        PoseStack.Pose p = ps.last();
        vertex(p, vc, WHITE, ax, 0, az, 0.5F, 0.5F, light, argb);
        vertex(p, vc, WHITE, bx, 0, bz, 0.5F, 0.5F, light, argb);
        vertex(p, vc, WHITE, cx, 0, cz, 0.5F, 0.5F, light, argb);
        vertex(p, vc, WHITE, dx, 0, dz, 0.5F, 0.5F, light, argb);
    }

    /** Part of a circle, k0 to k1 of the whole. */
    static void arc(PoseStack ps, VertexConsumer vc, float reach, float half, float k0, float k1, int steps, int light, int argb) {
        if (argb >>> 24 < 4) return;
        if (rough && Ground.level(ps)) { Ground.ring(ps, vc, reach, half, k0, k1, light, argb); return; }
        int n = Math.max(1, Math.round(steps * (k1 - k0)));
        for (int i = 0; i < n; i++) {
            float a = (k0 + (k1 - k0) * i / n) * Mth.TWO_PI, b = (k0 + (k1 - k0) * (i + 1) / n) * Mth.TWO_PI, in = reach - half, out = reach + half;
            paint(ps, vc, Mth.sin(a) * in, Mth.cos(a) * in, Mth.sin(b) * in, Mth.cos(b) * in, Mth.sin(b) * out, Mth.cos(b) * out, Mth.sin(a) * out, Mth.cos(a) * out, light, argb);
        }
    }

    private static final java.util.Map<Character, String> FONT = new java.util.HashMap<>();
    static {
        String[] all = ("0 111101101101111 1 010110010010111 2 111001111100111 3 111001011001111 4 101101111001001 5 111100111001111 6 111100111101111 7 111001010010010 8 111101111101111 9 111101111001111 "
                + "A 010101111101101 B 110101110101110 C 111100100100111 D 110101101101110 E 111100111100111 F 111100111100100 G 111100101101111 H 101101111101101 I 111010010010111 J 001001001101111 "
                + "K 101101110101101 L 100100100100111 M 101111111101101 N 110101101101101 O 111101101101111 P 111101111100100 Q 111101101111001 R 110101110101101 S 111100111001111 T 111010010010010 "
                + "U 101101101101111 V 101101101101010 W 101101111111101 X 101101010101101 Y 101101010010010 Z 111001010100111 ! 010010010000010 - 000000111000000").split(" ");
        for (int i = 0; i < all.length; i += 2) FONT.put(all[i].charAt(0), all[i + 1]);
    }

    /** Letters of three by five squares, to be read by somebody who stands at the origin and looks along +z. u: one square. */
    static void write(PoseStack ps, VertexConsumer vc, String text, float x, float z, float u, int light, int argb) {
        float left = x + (text.length() * 4 - 1) * u / 2;
        for (int i = 0; i < text.length(); i++) {
            String s = FONT.get(text.charAt(i));
            if (s != null) for (int j = 0; j < 15; j++) if (s.charAt(j) == '1') {
                float x1 = left - (i * 4 + j % 3) * u, z1 = z + (2.5F - j / 3) * u;
                if (argb >>> 24 > 3) square(ps, vc, x1, z1, x1 - u, z1, x1 - u, z1 - u, x1, z1 - u, light, argb);
            }
        }
    }
}
