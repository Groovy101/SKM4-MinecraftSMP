package dev.skm4.portal.client;

import java.awt.image.BufferedImage;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A small software renderer for the lab: boxes and textured faces with a depth buffer, seen from the film's camera. */
final class Raster {
    static int w, h;
    static int[] px;
    static float[] depth;
    static Vec3 cam = Vec3.ZERO;
    private static float fx, fy, fz, rx, ry, rz, ux, uy, uz, lens;
    private static final float NEAR = 0.05F;
    static float far = 110;

    static void begin(int width, int height, View v, int sky) {
        w = width; h = height;
        px = new int[w * h];
        depth = new float[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = mix(sky, 0xDDE8F2, y / (float) h * 0.8F);
        cam = v.pos();
        Vec3 f = v.look(), r = f.cross(new Vec3(0, 1, 0)).normalize(), u = r.cross(f);
        double a = -v.roll() * Mth.DEG_TO_RAD, c = Math.cos(a), s = Math.sin(a);
        Vec3 r2 = r.scale(c).add(u.scale(s)), u2 = u.scale(c).subtract(r.scale(s));
        fx = (float) f.x; fy = (float) f.y; fz = (float) f.z;
        rx = (float) r2.x; ry = (float) r2.y; rz = (float) r2.z;
        ux = (float) u2.x; uy = (float) u2.y; uz = (float) u2.z;
        lens = h / 2F / (float) Math.tan(v.fov() * Mth.DEG_TO_RAD / 2);
    }

    static int mix(int a, int b, float k) {
        k = Mth.clamp(k, 0, 1);
        return (int) Mth.lerp(k, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(k, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(k, a & 255, b & 255);
    }

    private static final int[][] FACES = {{0, 1, 5, 4}, {3, 7, 6, 2}, {0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}};
    private static final float[] SHADE = {0.5F, 1, 0.8F, 0.8F, 0.62F, 0.62F};

    /** Sides in the order down, up, north, south, west, east. shut: bits of sides that are hidden. */
    static void box(Matrix4f m, Vec3 origin, double x, double y, double z, float[] b, int rgb, int shut, float straight) {
        if (straight > 0) {
            double cx = origin.x + (x + 0.5) * straight - cam.x, cy = origin.y + (y + 0.5) * straight - cam.y, cz = origin.z + (z + 0.5) * straight - cam.z;
            double ahead = cx * fx + cy * fy + cz * fz;
            if (ahead < -straight || ahead > far) return;
            double side = Math.abs(cx * rx + cy * ry + cz * rz), high = Math.abs(cx * ux + cy * uy + cz * uz);
            if (side > (ahead + straight) * w / 2 / lens + straight || high > (ahead + straight) * h / 2 / lens + straight) return;
        }
        float ox = (float) (origin.x - cam.x), oy = (float) (origin.y - cam.y), oz = (float) (origin.z - cam.z);
        Vector3f[] c = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            c[i] = m.transformPosition(new Vector3f((float) x + b[(i & 1) == 0 ? 0 : 3], (float) y + b[(i & 2) == 0 ? 1 : 4], (float) z + b[(i & 4) == 0 ? 2 : 5]));
            c[i].add(ox, oy, oz);
        }
        for (int s = 0; s < 6; s++) {
            if ((shut >> s & 1) != 0) continue;
            int[] f = FACES[s];
            Vector3f p = c[f[0]], q = c[f[1]], r = c[f[2]], t = c[f[3]];
            float[] n = normal(p, q, r);
            // Which way is outside: away from the opposite corner.
            Vector3f in = c[7 - f[0]];
            if ((in.x - p.x) * n[0] + (in.y - p.y) * n[1] + (in.z - p.z) * n[2] > 0) { n[0] = -n[0]; n[1] = -n[1]; n[2] = -n[2]; }
            if (n[0] * p.x + n[1] * p.y + n[2] * p.z >= 0) continue;
            int col = shade(rgb, straight > 0 ? SHADE[s] : 0.62F + 0.28F * n[1] + 0.1F * Math.abs(n[2]));
            if (s == 1 && ((int) Math.floor(x) + (int) Math.floor(z) & 1) == 0 && straight > 0) col = shade(col, 0.92F);
            face(p, q, r, t, col, null, null);
        }
    }

    static float[] normal(Vector3f a, Vector3f b, Vector3f c) {
        float x = b.x - a.x, y = b.y - a.y, z = b.z - a.z, p = c.x - a.x, q = c.y - a.y, r = c.z - a.z;
        float nx = y * r - z * q, ny = z * p - x * r, nz = x * q - y * p, l = Mth.sqrt(nx * nx + ny * ny + nz * nz) + 1.0e-9F;
        return new float[] {nx / l, ny / l, nz / l};
    }

    static int shade(int rgb, float k) {
        return Math.min(255, (int) ((rgb >> 16 & 255) * k)) << 16 | Math.min(255, (int) ((rgb >> 8 & 255) * k)) << 8 | Math.min(255, (int) ((rgb & 255) * k));
    }

    /** Corners relative to the camera. uv: eight numbers 0 to 1, or null for one colour. */
    static void face(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, BufferedImage t, float[] uv) {
        Vector3f[] in = {a, b, c, d};
        float[][] v = new float[9][];
        float[][] e = new float[4][];
        for (int i = 0; i < 4; i++) {
            Vector3f p = in[i];
            e[i] = new float[] {p.x * rx + p.y * ry + p.z * rz, p.x * ux + p.y * uy + p.z * uz, p.x * fx + p.y * fy + p.z * fz, uv == null ? 0 : uv[i * 2], uv == null ? 0 : uv[i * 2 + 1]};
        }
        int n = 0;
        for (int i = 0; i < 4; i++) {
            float[] p = e[i], q = e[(i + 1) % 4];
            if (p[2] >= NEAR) v[n++] = p;
            if (p[2] >= NEAR != q[2] >= NEAR) {
                float k = (NEAR - p[2]) / (q[2] - p[2]);
                float[] r = new float[5];
                for (int j = 0; j < 5; j++) r[j] = Mth.lerp(k, p[j], q[j]);
                v[n++] = r;
            }
        }
        for (int i = 1; i + 1 < n; i++) tri(v[0], v[i], v[i + 1], rgb, t);
    }

    private static void tri(float[] a, float[] b, float[] c, int rgb, BufferedImage t) {
        float ax = w / 2F + a[0] / a[2] * lens, ay = h / 2F - a[1] / a[2] * lens, bx = w / 2F + b[0] / b[2] * lens, by = h / 2F - b[1] / b[2] * lens, cx = w / 2F + c[0] / c[2] * lens, cy = h / 2F - c[1] / c[2] * lens;
        float area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        if (Math.abs(area) < 1.0e-6F) return;
        int x0 = Math.max(0, (int) Math.floor(Math.min(ax, Math.min(bx, cx)))), x1 = Math.min(w - 1, (int) Math.ceil(Math.max(ax, Math.max(bx, cx))));
        int y0 = Math.max(0, (int) Math.floor(Math.min(ay, Math.min(by, cy)))), y1 = Math.min(h - 1, (int) Math.ceil(Math.max(ay, Math.max(by, cy))));
        float ia = 1 / a[2], ib = 1 / b[2], ic = 1 / c[2];
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            float X = x + 0.5F, Y = y + 0.5F;
            float wa = ((bx - X) * (cy - Y) - (by - Y) * (cx - X)) / area, wb = ((cx - X) * (ay - Y) - (cy - Y) * (ax - X)) / area, wc = 1 - wa - wb;
            if (wa < 0 || wb < 0 || wc < 0) continue;
            float iz = wa * ia + wb * ib + wc * ic;
            int i = y * w + x;
            if (iz <= depth[i]) continue;
            int col = rgb;
            if (t != null) {
                float u = (wa * a[3] * ia + wb * b[3] * ib + wc * c[3] * ic) / iz, v = (wa * a[4] * ia + wb * b[4] * ib + wc * c[4] * ic) / iz;
                int s = t.getRGB(Math.floorMod((int) (u * t.getWidth()), t.getWidth()), Math.floorMod((int) (v * t.getHeight()), t.getHeight()));
                if ((s >>> 24) < 128) continue;
                col = (s >> 16 & 255) * (rgb >> 16 & 255) / 255 << 16 | (s >> 8 & 255) * (rgb >> 8 & 255) / 255 << 8 | (s & 255) * (rgb & 255) / 255;
            }
            depth[i] = iz;
            px[i] = col;
        }
    }
}
