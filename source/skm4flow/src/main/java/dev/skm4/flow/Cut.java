package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Cuts what {@link Parts} and {@link Skin} draw off at planes: whatever comes through a portal or out of the ground is not there yet behind it, also on a stage without a ground. */
final class Cut {
    private static final Vector4f[] PLANES = {new Vector4f(), new Vector4f(), new Vector4f(), new Vector4f()};
    private static int n;

    private Cut() {}

    /** Only what has nx * x + ny * y + nz * z >= d in this pose is drawn from now on, until off(). Up to four planes at once: only what is on the right side of all. */
    static void keep(PoseStack ps, float nx, float ny, float nz, float d) {
        if (n < PLANES.length) new Matrix4f(ps.last().pose()).invert().transpose().transform(PLANES[n++].set(nx, ny, nz, -d));
    }

    static void off() { n = 0; }

    static boolean on() { return n > 0; }

    interface Corner { void put(float x, float y, float z, float u, float v); }

    private static float[] now = new float[60], next = new float[60];
    private static final Vector3f AT = new Vector3f();

    /** Four corners x, y, z, u, v in the pose; what is left of the face goes to `to` as faces of four corners, placed already. */
    static void face(PoseStack.Pose p, Corner to, float... c) {
        int count = 4;
        for (int i = 0; i < 4; i++) {
            p.pose().transformPosition(c[i * 5], c[i * 5 + 1], c[i * 5 + 2], AT);
            now[i * 5] = AT.x; now[i * 5 + 1] = AT.y; now[i * 5 + 2] = AT.z; now[i * 5 + 3] = c[i * 5 + 3]; now[i * 5 + 4] = c[i * 5 + 4];
        }
        for (int k = 0; k < n; k++) {
            Vector4f q = PLANES[k];
            int out = 0;
            for (int i = 0; i < count; i++) {
                int a = i * 5, b = (i + 1) % count * 5;
                float da = q.x * now[a] + q.y * now[a + 1] + q.z * now[a + 2] + q.w, db = q.x * now[b] + q.y * now[b + 1] + q.z * now[b + 2] + q.w;
                if (da >= 0) System.arraycopy(now, a, next, out++ * 5, 5);
                if (da >= 0 != db >= 0) {
                    float t = da / (da - db);
                    for (int j = 0; j < 5; j++) next[out * 5 + j] = now[a + j] + (now[b + j] - now[a + j]) * t;
                    out++;
                }
            }
            float[] swap = now; now = next; next = swap;
            count = out;
            if (count < 3) return;
        }
        for (int i = 1; i + 1 < count; i += 2) for (int j : new int[] {0, i, i + 1, Math.min(i + 2, count - 1)}) to.put(now[j * 5], now[j * 5 + 1], now[j * 5 + 2], now[j * 5 + 3], now[j * 5 + 4]);
    }
}
