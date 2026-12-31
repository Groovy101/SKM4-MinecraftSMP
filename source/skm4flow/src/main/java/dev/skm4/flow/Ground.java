package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Holes, cracks and paint on a ground that stays whole. All of it is made of pixels, sixteen to a block, and they lie on the lines of the blocks of the world, however the figure is turned.
 *
 * <p>A hole is painted flat on the ground, but every wall is painted there as one would see it through a real hole. So it looks deep from every side, and no block, no depth
 * buffer and no shader pack has to know. The pose stands on the ground, y up; for a ceiling scale it by -1 in y and give the eye like that too.
 */
final class Ground {
    /** So high over the ground, that nothing flickers. */
    static final float OVER = 0.03F;
    static final float PIXEL = 1 / 16F;

    private Ground() {}

    // ---- the lines of the world -------------------------------------------------------------------------

    private static final Matrix4f BACK = new Matrix4f(), M = new Matrix4f();
    private static final Vector3f V = new Vector3f();
    private static float facing;
    private static double worldX, worldZ;

    /** Where a scene stands. ps: its pose. turned: its turn round y against the world, radians. */
    static void stand(PoseStack ps, float turned, double x, double z) {
        ps.last().pose().invert(BACK);
        facing = turned;
        worldX = x;
        worldZ = z;
    }

    /** Whether the pose lies flat like the ground. */
    static boolean level(PoseStack ps) {
        BACK.mul(ps.last().pose(), M).transformDirection(V.set(0, 1, 0));
        return Math.abs(V.y) > 0.998F * V.length();
    }

    /** From here on in the directions of the world. turn, offX, offZ: how to come back from there: see localX. */
    private static float cos, sin, offX, offZ;

    /** Turns the pose to the lines of the world. unit: how large the squares are. Afterwards the lines are at whole units less offX and offZ. */
    private static void align(PoseStack ps, float unit) {
        BACK.mul(ps.last().pose(), M).transformDirection(V.set(0, 0, 1));
        float turn = (float) Mth.atan2(V.x, V.z) + facing;
        M.transformPosition(V.set(0, 0, 0));
        double x = worldX + V.x * Mth.cos(facing) + V.z * Mth.sin(facing), z = worldZ - V.x * Mth.sin(facing) + V.z * Mth.cos(facing);
        offX = (float) (x - Math.floor(x / unit) * unit);
        offZ = (float) (z - Math.floor(z / unit) * unit);
        // The pixels of the blocks themselves, not only of the squares.
        pixelX = (float) (x - Math.floor(x)) * 16;
        pixelZ = (float) (z - Math.floor(z)) * 16;
        cos = Mth.cos(-turn);
        sin = Mth.sin(-turn);
        ps.mulPose(Axis.YP.rotation(-turn));
    }

    private static float pixelX, pixelZ;

    private static float localX(float x, float z) { return x * cos + z * sin; }

    private static float localZ(float x, float z) { return -x * sin + z * cos; }

    // ---- pixels -----------------------------------------------------------------------------------------

    /** What colour the ground has at a place of the pose, argb; 0 for none. */
    interface Dot { int at(float x, float z); }

    private static final int WIDE = 256;
    private static final int[] GRID = new int[WIDE * WIDE];

    /** Paints with pixels, in a part of the ground. The colours should be few: pixels of the same colour next to each other are one piece. */
    static void pixels(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float z0, float x1, float z1, int light, Dot dot) {
        ps.pushPose();
        align(ps, PIXEL);
        // The corners in the directions of the world.
        float ax = Float.MAX_VALUE, az = ax, bx = -ax, bz = -ax;
        for (int i = 0; i < 4; i++) {
            float x = (i & 1) == 0 ? x0 : x1, z = (i & 2) == 0 ? z0 : z1, wx = x * cos - z * sin, wz = x * sin + z * cos;
            ax = Math.min(ax, wx); bx = Math.max(bx, wx); az = Math.min(az, wz); bz = Math.max(bz, wz);
        }
        int i0 = Mth.floor((ax + offX) / PIXEL), j0 = Mth.floor((az + offZ) / PIXEL), w = Math.min(WIDE, Mth.ceil((bx + offX) / PIXEL) - i0), h = Math.min(WIDE, Mth.ceil((bz + offZ) / PIXEL) - j0);
        if (w > 0 && h > 0) {
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
                float x = (i0 + i + 0.5F) * PIXEL - offX, z = (j0 + j + 0.5F) * PIXEL - offZ, lx = localX(x, z), lz = localZ(x, z);
                int c = lx < x0 || lx > x1 || lz < z0 || lz > z1 ? 0 : dot.at(lx, lz);
                GRID[j * w + i] = c >>> 24 < 4 ? 0 : c;
            }
            lay(ps, vc, tex, i0, j0, w, h, light);
        }
        ps.popPose();
    }

    /** Lays what is in the grid, in pieces as large as possible. */
    private static void lay(PoseStack ps, VertexConsumer vc, Tex tex, int i0, int j0, int w, int h, int light) {
        PoseStack.Pose p = ps.last();
        int cell = tex.now(Parts.time);
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            int c = GRID[j * w + i];
            if (c == 0) continue;
            int n = 1, m = 1;
            while (i + n < w && n < 48 && GRID[j * w + i + n] == c) n++;
            down:
            while (j + m < h && m < 48) {
                for (int k = 0; k < n; k++) if (GRID[(j + m) * w + i + k] != c) break down;
                m++;
            }
            for (int k = 0; k < m; k++) java.util.Arrays.fill(GRID, (j + k) * w + i, (j + k) * w + i + n, 0);
            float x = (i0 + i) * PIXEL - offX, z = (j0 + j) * PIXEL - offZ, u = Parts.start(Math.round(x * 16 + pixelX)), v = Parts.start(Math.round(z * 16 + pixelZ));
            corner(p, vc, x, z, Parts.u(cell, u), Parts.v(cell, v), light, c);
            corner(p, vc, x + n * PIXEL, z, Parts.u(cell, u + n - 0.04F), Parts.v(cell, v), light, c);
            corner(p, vc, x + n * PIXEL, z + m * PIXEL, Parts.u(cell, u + n - 0.04F), Parts.v(cell, v + m - 0.04F), light, c);
            corner(p, vc, x, z + m * PIXEL, Parts.u(cell, u), Parts.v(cell, v + m - 0.04F), light, c);
        }
    }

    private static void corner(PoseStack.Pose p, VertexConsumer vc, float x, float z, float u, float v, int light, int argb) { corner(p, vc, x, 0, z, u, v, light, argb); }

    private static void corner(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, float u, float v, int light, int argb) {
        vc.addVertex(p, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(0, Glow.inWorld() ? 1 : -0.5F, Glow.inWorld() ? 0 : 0.85F);
    }

    /** Always the same number, 0 to 1, for a pixel near this place. */
    static float grain(float x, float z) {
        int h = Mth.floor(x * 16) * 73428767 ^ Mth.floor(z * 16) * 912931;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 1023) / 1023F;
    }

    /** A spot of one colour, round in steps. */
    static void disc(PoseStack ps, VertexConsumer vc, float halfX, float halfZ, int light, int argb) {
        if (halfX > 0.01F && halfZ > 0.01F) pixels(ps, vc, Tex.PLAIN, -halfX, -halfZ, halfX, halfZ, light, (x, z) -> { float a = x / halfX, b = z / halfZ; return a * a + b * b <= 1 ? argb : 0; });
    }

    /** Part of a ring, k0 to k1 of the whole. Its edge crumbles. */
    static void ring(PoseStack ps, VertexConsumer vc, float reach, float half, float k0, float k1, int light, int argb) {
        float in = Math.max(0, reach - half), out = reach + half, soft = Math.min(half, 0.13F);
        boolean whole = k1 - k0 > 0.999F;
        pixels(ps, vc, Tex.PLAIN, -out, -out, out, out, light, (x, z) -> {
            float r = x * x + z * z;
            if (r > out * out || r < in * in) return 0;
            r = Mth.sqrt(r);
            if (half > 0.09F && r > out - soft && grain(x + reach, z) < 0.4F) return 0;
            if (!whole) { float k = (float) Mth.atan2(x, z) / Mth.TWO_PI; k -= Mth.floor(k - k0); if (k > k1) return 0; }
            return argb;
        });
    }

    /** A round shadow under something that is `high` blocks up. half: how large it is there. */
    static void shadow(PoseStack ps, VertexConsumer vc, float x, float z, float halfX, float halfZ, float high, int light) {
        float k = Flow.clamp(1 - high / 6), g = 1 + high * 0.08F, a = halfX * g, b = halfZ * g;
        if (k <= 0 || a < 0.02F || b < 0.02F) return;
        ps.pushPose();
        ps.translate(x, OVER - 0.016F, z);
        pixels(ps, vc, Tex.PLAIN, -a, -b, a, b, light, (px, pz) -> {
            float d = px * px / (a * a) + pz * pz / (b * b);
            return d > 1 ? 0 : (int) ((d < 0.32F ? 110 : d < 0.66F ? 78 : 42) * k) << 24;
        });
        ps.popPose();
    }

    // ---- cracks -----------------------------------------------------------------------------------------

    private record Crack(long seed, int count, float from, float to, float wide, float turn, float x, float z) {}

    /** For each pixel: when the crack gets there, 0 to 1, or 2 for never; and how far it is from the middle of the crack, 0 to 1. */
    private record Lines(int i0, int j0, int n, float[] when, float[] side) {}

    /** A scene has up to four, and there may be seven scenes at once: with too few places every crack would be worked out anew for every picture. */
    private static final int KEPT = 64;
    private static final Map<Crack, Lines> CRACKS = new LinkedHashMap<>(16, 0.75F, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Crack, Lines> e) { return size() > KEPT; }
    };

    /**
     * Cracks that run outwards from the middle, thinner and thinner. from, to: blocks from the middle. grown: 0 to 1, how far they have come.
     * wide: at their beginning, in blocks. argb: of the crack; for glowing ones draw a narrower one in the colour of the light over it.
     */
    static void cracks(PoseStack ps, VertexConsumer vc, long seed, int count, float from, float to, float grown, float wide, int light, int argb) { cracks(ps, vc, seed, count, from, to, grown, wide, light, (at, side, x, z) -> argb); }

    /** The colour of a pixel of a crack. at: 0 at the beginning to 1 at the end; side: 0 in the middle of it to 1 at its edge. */
    interface Vein { int at(float at, float side, float x, float z); }

    static void cracks(PoseStack ps, VertexConsumer vc, long seed, int count, float from, float to, float grown, float wide, int light, Vein vein) {
        if (grown <= 0) return;
        ps.pushPose();
        // Under a hole: it swallows them.
        ps.translate(0, OVER - 0.012F, 0);
        align(ps, PIXEL);
        Lines l = CRACKS.computeIfAbsent(new Crack(seed, count, from, to, Math.round(wide * 32) / 32F, Math.round(Mth.atan2(sin, cos) * 200) / 200F, offX, offZ), Ground::run);
        for (int k = 0; k < l.n * l.n; k++) {
            if (l.when[k] > grown) { GRID[k] = 0; continue; }
            float x = (l.i0 + k % l.n + 0.5F) * PIXEL - offX, z = (l.j0 + k / l.n + 0.5F) * PIXEL - offZ;
            int c = vein.at(l.when[k], l.side[k], localX(x, z), localZ(x, z));
            GRID[k] = c >>> 24 < 4 ? 0 : c;
        }
        lay(ps, vc, Tex.PLAIN, l.i0, l.j0, l.n, l.n, light);
        ps.popPose();
    }

    private static Lines run(Crack c) {
        float reach = c.to * 1.32F + 0.2F;
        int i0 = Mth.floor((-reach + c.x) / PIXEL), j0 = Mth.floor((-reach + c.z) / PIXEL), n = Math.min(WIDE, Mth.ceil(2 * reach / PIXEL) + 1);
        Lines l = new Lines(i0, j0, n, new float[n * n], new float[n * n]);
        java.util.Arrays.fill(l.when, 2);
        RandomSource r = RandomSource.create(c.seed);
        // In the directions of the figure first, then turned to those of the world.
        for (int i = 0; i < c.count; i++) {
            float a = (i + 0.7F * (r.nextFloat() - 0.5F)) / c.count * Mth.TWO_PI, far = c.from + (c.to - c.from) * (0.6F + 0.4F * r.nextFloat()), x = Mth.sin(a) * c.from, z = Mth.cos(a) * c.from;
            int steps = 5;
            for (int j = 0; j < steps; j++) {
                float k0 = j / (float) steps, k1 = (j + 1) / (float) steps, turn = a + (r.nextFloat() - 0.5F) * 0.55F, d = c.from + (far - c.from) * k1;
                boolean branch = r.nextFloat() < 0.45F && j > 0;
                float side = r.nextFloat() < 0.5F ? -0.8F : 0.8F, longer = (far - c.from) * (0.16F + 0.14F * r.nextFloat()), nx = Mth.sin(turn) * d, nz = Mth.cos(turn) * d;
                draw(c, l, x, z, nx, nz, k0, k1, c.wide * (1 - k0), c.wide * (1 - k1));
                if (branch) draw(c, l, x, z, x + Mth.sin(turn + side) * longer, z + Mth.cos(turn + side) * longer, k0, Math.min(1, k0 + 0.33F), c.wide * (1 - k0) * 0.55F, 0);
                x = nx;
                z = nz;
            }
        }
        return l;
    }

    /** One stretch of a crack, pixel by pixel, at least one wide. */
    private static void draw(Crack c, Lines l, float ax, float az, float bx, float bz, float k0, float k1, float wa, float wb) {
        float back = -c.turn, co = Mth.cos(back), si = Mth.sin(back);
        int steps = Math.max(1, Mth.ceil(Mth.sqrt((bx - ax) * (bx - ax) + (bz - az) * (bz - az)) / PIXEL * 1.5F));
        for (int s = 0; s <= steps; s++) {
            float k = s / (float) steps, lx = Mth.lerp(k, ax, bx), lz = Mth.lerp(k, az, bz), x = lx * co + lz * si + c.x, z = -lx * si + lz * co + c.z, half = Mth.lerp(k, wa, wb) / 2, when = Mth.lerp(k, k0, k1);
            int i = Mth.floor(x / PIXEL) - l.i0, j = Mth.floor(z / PIXEL) - l.j0, more = Mth.ceil(half / PIXEL);
            for (int dj = -more; dj <= more; dj++) for (int di = -more; di <= more; di++) {
                float away = di == 0 && dj == 0 ? 0 : Mth.sqrt(di * di + dj * dj) * PIXEL / Math.max(half, 0.001F);
                int at = (j + dj) * l.n + i + di;
                if (away > 1 || i + di < 0 || i + di >= l.n || j + dj < 0 || j + dj >= l.n) continue;
                if (when < l.when[at]) l.when[at] = when;
                // A pixel of zero is new: nearest to the middle counts.
                l.side[at] = l.side[at] == 0 && l.when[at] == when ? away + 0.001F : Math.min(l.side[at], away + 0.001F);
            }
        }
    }

    // ---- holes ------------------------------------------------------------------------------------------

    /** The rim: how far it is from the middle in a direction, radians, atan2(x, z). */
    interface Rim { float at(float angle); }

    /** The colour of the walls and of the bottom, on top of their surface: down 0 at the rim to 1 at the bottom, whether it is the bottom, and where: angle, and x and z in blocks. Gives argb. */
    interface Look { int at(float down, boolean bottom, float angle, float x, float z); }

    private static final int ROUND = 40;

    /** An uneven rim, always the same for a seed. rough: 0 round to about 0.3 jagged. */
    static Rim jagged(float radius, float rough, long seed) {
        RandomSource r = RandomSource.create(seed);
        float[] k = new float[ROUND];
        for (int i = 0; i < ROUND; i++) k[i] = 1 + (r.nextFloat() - 0.5F) * 2 * rough;
        return a -> {
            float p = (a / Mth.TWO_PI % 1 + 1) % 1 * ROUND;
            int i = (int) p % ROUND;
            return radius * Mth.lerp(p - (int) p, k[i], k[(i + 1) % ROUND]);
        };
    }

    static void hole(PoseStack ps, VertexConsumer vc, Vector3f eye, boolean flat, Rim rim, float depth, int light, Look look) { hole(ps, vc, eye, flat, rim, depth, light, look, Tex.PLAIN, Tex.PLAIN); }

    private static Vector3f from = new Vector3f();
    private static boolean straight;
    private static float hx, hz;

    /** Where on the ground one sees a point that is so deep. */
    private static void see(float x, float down, float z) {
        float k = straight ? down / from.y : down / (from.y + down);
        hx = straight ? x + from.x * k : x + (from.x - x) * k;
        hz = straight ? z + from.z * k : z + (from.z - z) * k;
    }

    /**
     * Straight walls of blocks, with steps of a few pixels. s: for where the camera is and how bright it is there; light: Parts.BRIGHT for what shines by itself.
     * bottom, walls: what they are made of; several walls lie under one another, each as high as the next.
     */
    static void hole(PoseStack ps, VertexConsumer vc, Vector3f eye, boolean flat, Rim rim, float depth, int light, Look look, Tex bottom, Tex... walls) {
        float most = 0;
        for (int i = 0; i < ROUND; i++) most = Math.max(most, rim.at(i * Mth.TWO_PI / ROUND));
        if (most < 0.06F || depth < 0.02F) return;
        float unit = most < 0.75F ? 0.125F : 0.25F;
        ps.pushPose();
        ps.translate(0, OVER, 0);
        align(ps, unit);
        // The other way round from localX and localZ.
        from.set(eye.x * cos - eye.z * sin, flat ? Math.max(0.12F, eye.y) : Math.max(0.12F, eye.y - OVER), eye.x * sin + eye.z * cos);
        straight = flat;
        int i0 = Mth.floor((-most + offX) / unit) - 1, j0 = Mth.floor((-most + offZ) / unit) - 1, n = Mth.ceil(2 * most / unit) + 3;
        boolean[] open = new boolean[n * n];
        for (int j = 1; j < n - 1; j++) for (int i = 1; i < n - 1; i++) {
            float x = (i0 + i + 0.5F) * unit - offX, z = (j0 + j + 0.5F) * unit - offZ, r = rim.at((float) Mth.atan2(localX(x, z), localZ(x, z)));
            open[j * n + i] = x * x + z * z <= r * r;
        }
        // The opening in pieces: everything is cut off at them.
        java.util.List<float[]> parts = new java.util.ArrayList<>();
        boolean[] left = open.clone();
        int far = (int) (3 / unit);
        for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) if (left[j * n + i]) {
            int w = 1, h = 1;
            while (w < far && left[j * n + i + w]) w++;
            down:
            while (h < far) {
                for (int k = 0; k < w; k++) if (!left[(j + h) * n + i + k]) break down;
                h++;
            }
            for (int a = 0; a < h; a++) java.util.Arrays.fill(left, (j + a) * n + i, (j + a) * n + i + w, false);
            parts.add(new float[] {(i0 + i) * unit - offX, (j0 + j) * unit - offZ, (i0 + i + w) * unit - offX, (j0 + j + h) * unit - offZ});
        }
        PoseStack.Pose p = ps.last();
        for (float[] a : parts) {
            piece(0, a[0], depth, a[1], a[0], a[1], look, depth, true, 1);
            piece(1, a[2], depth, a[1], a[2], a[1], look, depth, true, 1);
            piece(2, a[2], depth, a[3], a[2], a[3], look, depth, true, 1);
            piece(3, a[0], depth, a[3], a[0], a[3], look, depth, true, 1);
            put(p, vc, bottom, parts, 0, light);
        }
        // The walls that one can see, the furthest first: those before them lie over them.
        java.util.List<float[]> seen = new java.util.ArrayList<>();
        for (int d = 0; d < 4; d++) {
            boolean alongX = d >= 2;
            int step = d % 2 == 0 ? -1 : 1;
            for (int a = 1; a < n - 1; a++) for (int b = 1; b < n - 1; b++) {
                if (!edge(open, n, alongX, a, b, step)) continue;
                int b1 = b + 1;
                while (b1 < n - 1 && b1 - b < far && edge(open, n, alongX, a, b1, step)) b1++;
                float at = ((alongX ? j0 : i0) + a + (step > 0 ? 1 : 0)) * unit - (alongX ? offZ : offX), s0 = ((alongX ? i0 : j0) + b) * unit - (alongX ? offX : offZ), s1 = ((alongX ? i0 : j0) + b1) * unit - (alongX ? offX : offZ), e = alongX ? from.z : from.x;
                // Only from the inner side.
                if (straight ? e * step < 0 : (e - at) * step < 0) {
                    float mx = alongX ? (s0 + s1) / 2 : at, mz = alongX ? at : (s0 + s1) / 2;
                    seen.add(new float[] {alongX ? 1 : 0, at, s0, s1, straight ? mx * from.x + mz * from.z : -(mx - from.x) * (mx - from.x) - (mz - from.z) * (mz - from.z)});
                }
                b = b1 - 1;
            }
        }
        seen.sort((a, b) -> Float.compare(a[4], b[4]));
        int layers = Mth.clamp(Math.round(depth / 0.25F), walls.length, 10), over = 1;
        for (float[] a : seen) for (int k = 0; k < layers; k++) {
            float h0 = depth * k / layers, h1 = depth * (k + 1) / layers, shade = a[0] == 1 ? 0.8F : 0.62F;
            boolean x = a[0] == 1;
            piece(0, x ? a[2] : a[1], h0, x ? a[1] : a[2], a[2], h0, look, depth, false, shade);
            piece(1, x ? a[3] : a[1], h0, x ? a[1] : a[3], a[3], h0, look, depth, false, shade);
            piece(2, x ? a[3] : a[1], h1, x ? a[1] : a[3], a[3], h1, look, depth, false, shade);
            piece(3, x ? a[2] : a[1], h1, x ? a[1] : a[2], a[2], h1, look, depth, false, shade);
            // Along the wall the pixels are those of the world too.
            float shift = x ? pixelX : pixelZ;
            for (int i = 0; i < 4; i++) PIECE[i * 8 + 2] += shift;
            put(p, vc, walls[Math.min(walls.length - 1, k * walls.length / layers)], parts, over++ * 0.00012F, light);
        }
        ps.popPose();
    }

    /** Whether there is a wall on this side of a square. */
    private static boolean edge(boolean[] open, int n, boolean alongX, int a, int b, int step) { return alongX ? open[a * n + b] && !open[(a + step) * n + b] : open[b * n + a] && !open[b * n + a + step]; }

    /** x, z on the ground, u, v in pixels, and r, g, b, a: four corners. */
    private static final float[] PIECE = new float[4 * 8];

    private static void piece(int i, float x, float down, float z, float u, float v, Look look, float depth, boolean bottom, float shade) {
        see(x, down, z);
        float lx = localX(x, z), lz = localZ(x, z);
        int c = look.at(Flow.clamp(down / depth), bottom, (float) Mth.atan2(lx, lz), lx, lz), k = i * 8;
        PIECE[k] = hx;
        PIECE[k + 1] = hz;
        PIECE[k + 2] = u * 16 + (bottom ? pixelX : 0);
        PIECE[k + 3] = v * 16 + (bottom ? pixelZ : 0);
        PIECE[k + 4] = (c >> 16 & 255) * shade;
        PIECE[k + 5] = (c >> 8 & 255) * shade;
        PIECE[k + 6] = (c & 255) * shade;
        PIECE[k + 7] = c >>> 24;
    }

    private static float[] now = new float[16 * 8], next = new float[16 * 8];

    /** Draws the piece as far as it is in the opening. */
    private static void put(PoseStack.Pose p, VertexConsumer vc, Tex tex, java.util.List<float[]> parts, float over, int light) {
        float x0 = Float.MAX_VALUE, z0 = x0, x1 = -x0, z1 = -x0, u = x0, v = x0;
        for (int i = 0; i < 4; i++) {
            x0 = Math.min(x0, PIECE[i * 8]); x1 = Math.max(x1, PIECE[i * 8]); z0 = Math.min(z0, PIECE[i * 8 + 1]); z1 = Math.max(z1, PIECE[i * 8 + 1]);
            u = Math.min(u, PIECE[i * 8 + 2]); v = Math.min(v, PIECE[i * 8 + 3]);
        }
        u = Parts.start(u) - u;
        v = Parts.start(v) - v;
        int cell = tex.now(Parts.time);
        for (float[] r : parts) {
            if (x1 <= r[0] || x0 >= r[2] || z1 <= r[1] || z0 >= r[3]) continue;
            System.arraycopy(PIECE, 0, now, 0, 32);
            int count = 4;
            for (int side = 0; side < 4 && count > 2; side++) {
                int axis = side & 1, out = 0;
                float at = r[side], sign = side < 2 ? 1 : -1;
                for (int i = 0; i < count; i++) {
                    int a = i * 8, b = (i + 1) % count * 8;
                    float da = (now[a + axis] - at) * sign, db = (now[b + axis] - at) * sign;
                    if (da >= 0) System.arraycopy(now, a, next, out++ * 8, 8);
                    if (da >= 0 != db >= 0) {
                        float t = da / (da - db);
                        for (int j = 0; j < 8; j++) next[out * 8 + j] = now[a + j] + (now[b + j] - now[a + j]) * t;
                        out++;
                    }
                }
                float[] swap = now; now = next; next = swap;
                count = out;
            }
            for (int i = 1; i + 1 < count; i += 2) for (int c = 0; c < 4; c++) {
                int k = (c == 0 ? 0 : Math.min(i + c - 1, count - 1)) * 8;
                corner(p, vc, now[k], over, now[k + 1], Parts.u(cell, now[k + 2] + u), Parts.v(cell, now[k + 3] + v), light, (int) now[k + 7] << 24 | (int) now[k + 4] << 16 | (int) now[k + 5] << 8 | (int) now[k + 6]);
            }
        }
    }
}
