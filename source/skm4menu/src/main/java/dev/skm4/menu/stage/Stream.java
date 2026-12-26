package dev.skm4.menu.stage;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/** Corners of everything that moves, written new for each picture. Same layout as the baked mesh, so one shader draws both. */
public final class Stream {
    ByteBuffer data = MemoryUtil.memAlloc(Baker.STRIDE * 4 * 2048);
    private float[] light = new float[21];
    private final Vector3f[] p = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
    private final Vector3f n = new Vector3f(), e = new Vector3f();
    private final float[] amb = new float[3], lamp = new float[3];

    private int quads;

    void clear() { data.clear(); quads = 0; }
    int quads() { return quads; }
    /** Light that falls on the following faces, from Baker.probe. */
    void light(float[] probe) { light = probe; }

    /** c: four corners (top left, bottom left, bottom right, top right), uv in 0..1 or null for one spot. */
    void quad(Matrix4f m, float[] c, float u1, float v1, float u2, float v2, int tint, int glow, float shade) {
        for (int i = 0; i < 4; i++) m.transformPosition(p[i].set(c[i * 3], c[i * 3 + 1], c[i * 3 + 2]));
        write(u1, v1, u1, v2, u2, v2, u2, v1, tint, glow, shade);
    }

    void face(Matrix4f m, Kind.Face f, int glow) {
        float[] c = f.p(), t = f.uv();
        for (int i = 0; i < 4; i++) m.transformPosition(p[i].set(c[i * 3], c[i * 3 + 1], c[i * 3 + 2]));
        write(t[0], t[1], t[2], t[3], t[4], t[5], t[6], t[7], f.tint(), Math.max(glow, f.glow() ? 255 : 0), 1);
    }

    private void write(float ua, float va, float ub, float vb, float uc, float vc, float ud, float vd, int tint, int glow, float shade) {
        if (data.remaining() < Baker.STRIDE * 4) data = MemoryUtil.memRealloc(data, data.capacity() * 2);
        p[1].sub(p[0], n);
        p[2].sub(p[0], e);
        n.cross(e);
        float l = n.length();
        if (l < 1e-9f) return;
        n.div(l);
        int ix = n.x < 0 ? 0 : 3, iy = n.y < 0 ? 6 : 9, iz = n.z < 0 ? 12 : 15;
        for (int q = 0; q < 3; q++) { amb[q] = light[ix + q] * n.x * n.x + light[iy + q] * n.y * n.y + light[iz + q] * n.z * n.z; lamp[q] = light[18 + q]; }
        quads++;
        for (int i = 0; i < 4; i++) Baker.put(data, p[i].x, p[i].y, p[i].z, i == 0 ? ua : i == 1 ? ub : i == 2 ? uc : ud, i == 0 ? va : i == 1 ? vb : i == 2 ? vc : vd, n.x, n.y, n.z, 0, tint, glow, amb, shade, lamp, 0);
    }

    private final float[] c = new float[12];

    /** A box in one colour. u, v: a white spot of the texture. */
    void box(Matrix4f m, float x1, float y1, float z1, float x2, float y2, float z2, float u, float v, int tint, int glow) {
        for (int f = 0; f < 6; f++) { side(f, x1, y1, z1, x2, y2, z2, c); quad(m, c, u, v, u, v, tint, glow, 1); }
    }

    /** Corners of one side of a box, seen from outside: top left, bottom left, bottom right, top right. */
    static void side(int f, float x1, float y1, float z1, float x2, float y2, float z2, float[] o) {
        switch (f) {
            case 0 -> set(o, x1, y2, z1, x1, y1, z1, x1, y1, z2, x1, y2, z2);
            case 1 -> set(o, x2, y2, z2, x2, y1, z2, x2, y1, z1, x2, y2, z1);
            case 2 -> set(o, x1, y1, z2, x1, y1, z1, x2, y1, z1, x2, y1, z2);
            case 3 -> set(o, x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1);
            case 4 -> set(o, x2, y2, z1, x2, y1, z1, x1, y1, z1, x1, y2, z1);
            default -> set(o, x1, y2, z2, x1, y1, z2, x2, y1, z2, x2, y2, z2);
        }
    }

    private static void set(float[] o, float... v) { System.arraycopy(v, 0, o, 0, 12); }
}
