package dev.skm4.flow;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;

/**
 * Light for shader packs. A pack lights whatever is drawn as a body, also what should shine by itself: lava came out like orange cloth, and light that is added to the picture was
 * treated like dust in the air. Only one kind of thing is left alone by all packs, the eyes of spiders and endermen. So with a pack on, all light is drawn like eyes, several times on
 * top of itself: then it gets brighter than white, and the pack makes it bloom. Nothing of the game's drawing in here, so that the lab can show it too.
 */
final class Hot {
    private Hot() {}

    /** So many times on top of itself. */
    static int times = 2;
    /** How much brighter than without a pack, for light and for things that shine by themselves on top of what they are already. */
    static final float LIGHT = 1.35F, BODY = 0.8F;

    /** The colour that has to be given to an eye, so that all copies together add `gain` times this one: packs raise it to the power of 1.5. */
    private static int eye(int c, float gain) {
        float k = gain / times / 255 * (c >>> 24) / 255;
        return 0xFF000000 | one((c >> 16 & 255) * k) << 16 | one((c >> 8 & 255) * k) << 8 | one((c & 255) * k);
    }

    private static int one(float x) { return Math.min(255, Math.round(255 * (float) Math.pow(x, 2 / 3F))); }

    /** The same colour, but fuller: gold and lava stay gold and lava, and do not turn white. */
    private static int deep(int c) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, most = Math.max(1, Math.max(r, Math.max(g, b)));
        return c & 0xFF000000 | r * r / most << 16 | g * g / most << 8 | b * b / most;
    }

    private static void put(VertexConsumer to, float x, float y, float z, float u, float v, int c) {
        to.addVertex(x, y, z).setColor(c).setUv(u, v).setUv1(0, 10).setUv2(240, 240).setNormal(0, 1, 0);
    }

    // ---- light ------------------------------------------------------------------------------------

    /** Takes what is written for {@link Glow}: place, picture, colour, in this order. */
    static final class Light implements VertexConsumer {
        private final VertexConsumer to;
        private final float[] v = new float[20];
        private final int[] c = new int[4];
        private int n;

        Light(VertexConsumer to) { this.to = to; }

        @Override public VertexConsumer addVertex(float x, float y, float z) { v[n * 5] = x; v[n * 5 + 1] = y; v[n * 5 + 2] = z; return this; }
        @Override public VertexConsumer setUv(float u, float w) { v[n * 5 + 3] = u; v[n * 5 + 4] = w; return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            c[n] = eye(a << 24 | r << 16 | g << 8 | b, LIGHT);
            if (++n == 4) {
                n = 0;
                for (int k = 0; k < times; k++) for (int i = 0; i < 4; i++) put(to, v[i * 5], v[i * 5 + 1], v[i * 5 + 2], v[i * 5 + 3], v[i * 5 + 4], c[i]);
            }
            return this;
        }
        @Override public VertexConsumer setUv1(int u, int w) { return this; }
        @Override public VertexConsumer setUv2(int u, int w) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    // ---- things that shine by themselves ----------------------------------------------------------

    private static float[] kept = new float[4096];
    private static int[] tint = new int[1024];
    private static int count;

    /** Passes everything on, and keeps the faces that are as bright as can be. {@link #shine} draws them once more as light. */
    static final class Ear implements VertexConsumer {
        private final VertexConsumer to;
        private int corner, bright, begun = count;
        private boolean lit, normal;
        private float x, y, z, u, v;
        private int c;

        Ear(VertexConsumer to) { this.to = to; }

        @Override public VertexConsumer addVertex(float x, float y, float z) { to.addVertex(x, y, z); this.x = x; this.y = y; this.z = z; normal = false; return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { to.setColor(r, g, b, a); c = a << 24 | r << 16 | g << 8 | b; return this; }
        @Override public VertexConsumer setUv(float u, float v) { to.setUv(u, v); this.u = u; this.v = v; return this; }
        @Override public VertexConsumer setUv1(int u, int v) { to.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { to.setUv2(u, v); lit = u >= 240 && v >= 240; return this; }
        @Override public VertexConsumer setNormal(float nx, float ny, float nz) {
            to.setNormal(nx, ny, nz);
            // The last thing of a corner. Whoever gives two normals is not counted twice.
            if (normal) return this;
            normal = true;
            if (corner == 0) { begun = count; bright = 0; }
            if (lit) { bright++; keep(); }
            if (++corner == 4) { corner = 0; if (bright < 4) count = begun; }
            return this;
        }

        private void keep() {
            if (count == tint.length) { tint = Arrays.copyOf(tint, count * 2); kept = Arrays.copyOf(kept, kept.length * 2); }
            if (count * 5 + 5 > kept.length) kept = Arrays.copyOf(kept, kept.length * 2);
            int i = count * 5;
            kept[i] = x; kept[i + 1] = y; kept[i + 2] = z; kept[i + 3] = u; kept[i + 4] = v;
            tint[count++] = c;
        }
    }

    static boolean any() { return count > 0; }

    static void forget() { count = 0; }

    static void shine(VertexConsumer to) {
        for (int k = 0; k < times; k++) for (int i = 0; i < count; i++) put(to, kept[i * 5], kept[i * 5 + 1], kept[i * 5 + 2], kept[i * 5 + 3], kept[i * 5 + 4], eye(deep(tint[i]), BODY));
        count = 0;
    }
}
