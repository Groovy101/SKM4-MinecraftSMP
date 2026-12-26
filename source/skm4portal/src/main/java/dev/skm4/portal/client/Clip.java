package dev.skm4.portal.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Vector3f;

/**
 * Leaves out everything that is still behind the portal, with armour, items and all: each face is cut where it goes through a plane.
 * It works on the finished corners, so it does not matter which mod draws what on the figure.
 */
public final class Clip implements MultiBufferSource {
    private final MultiBufferSource in;
    private final Vector3f way = new Vector3f();
    private final float far;
    private final Map<VertexConsumer, Cut> cuts = new IdentityHashMap<>();

    /** at, way: a point of the plane and the direction in which things stay, both as seen from the pose. */
    Clip(MultiBufferSource in, PoseStack pose, Vector3f at, Vector3f way) {
        this.in = in;
        pose.last().pose().transformPosition(at);
        pose.last().pose().transformDirection(way, this.way).normalize();
        far = this.way.dot(at);
    }

    @Override public VertexConsumer getBuffer(RenderType type) {
        // The game may close the last buffer when it is asked for another one.
        finish();
        VertexConsumer out = in.getBuffer(type);
        return type.mode() == VertexFormat.Mode.QUADS ? cuts.computeIfAbsent(out, Cut::new) : out;
    }

    public void finish() { for (Cut c : cuts.values()) c.flush(); }

    private final class Cut implements VertexConsumer {
        private static final int X = 0, Y = 1, Z = 2, U = 3, V = 4, NX = 5, NY = 6, NZ = 7;
        private final VertexConsumer out;
        private final float[][] v = new float[4][8];
        private final int[][] c = new int[4][3];
        private int n;

        Cut(VertexConsumer out) { this.out = out; }

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            if (n == 4) flush();
            float[] p = v[n];
            p[X] = x; p[Y] = y; p[Z] = z; p[U] = p[V] = p[NX] = p[NZ] = 0; p[NY] = 1;
            c[n][0] = -1; c[n][1] = 10 << 16; c[n][2] = 0xF000F0;
            n++;
            return this;
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) { if (n > 0) c[n - 1][0] = (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | b & 255; return this; }
        @Override public VertexConsumer setUv(float u, float w) { if (n > 0) { v[n - 1][U] = u; v[n - 1][V] = w; } return this; }
        @Override public VertexConsumer setUv1(int u, int w) { if (n > 0) c[n - 1][1] = u & 0xFFFF | w << 16; return this; }
        @Override public VertexConsumer setUv2(int u, int w) { if (n > 0) c[n - 1][2] = u & 0xFFFF | w << 16; return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { if (n > 0) { v[n - 1][NX] = x; v[n - 1][NY] = y; v[n - 1][NZ] = z; } return this; }

        private float side(float[] p) { return p[X] * way.x + p[Y] * way.y + p[Z] * way.z - far; }

        private void put(float[] p, int[] i) {
            out.addVertex(p[X], p[Y], p[Z]).setColor(i[0]).setUv(p[U], p[V]).setUv1(i[1] & 0xFFFF, i[1] >> 16 & 0xFFFF).setUv2(i[2] & 0xFFFF, i[2] >> 16 & 0xFFFF).setNormal(p[NX], p[NY], p[NZ]);
        }

        void flush() {
            if (n < 4) return;
            n = 0;
            float[] s = {side(v[0]), side(v[1]), side(v[2]), side(v[3])};
            int here = 0;
            for (float f : s) if (f >= 0) here++;
            if (here == 0) return;
            if (here == 4) { for (int i = 0; i < 4; i++) put(v[i], c[i]); return; }
            float[][] p = new float[8][];
            int[][] q = new int[8][];
            int m = 0;
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) % 4;
                if (s[i] >= 0) { p[m] = v[i]; q[m++] = c[i]; }
                if (s[i] >= 0 != s[j] >= 0) {
                    float k = s[i] / (s[i] - s[j]);
                    float[] r = new float[8];
                    for (int a = 0; a < 8; a++) r[a] = v[i][a] + (v[j][a] - v[i][a]) * k;
                    p[m] = r;
                    q[m++] = c[i];
                }
            }
            for (int i = 1; i + 1 < m; i += 2) {
                int last = Math.min(i + 2, m - 1);
                put(p[0], q[0]); put(p[i], q[i]); put(p[i + 1], q[i + 1]); put(p[last], q[last]);
            }
        }
    }
}
