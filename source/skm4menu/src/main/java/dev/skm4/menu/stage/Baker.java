package dev.skm4.menu.stage;

import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Turns blocks into triangles with light painted in: how much sky each corner sees, the colour that sunlit blocks throw back,
 * and the glow of lanterns. Runs on a background thread. The sun itself is not baked, the graphics card does that with a shadow map.
 */
public final class Baker {
    /** Bytes per corner: place 12, texture 8, normal and wind 4, tint and glow 4, sky light 4, lamp light 4. */
    public static final int STRIDE = 36;
    private static final float INSET = .006f;
    static final int[][] SIDE = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
    private static final int DIRS = 44, SLOT = 21;
    private static final float[][] DIR = new float[DIRS][];

    static {
        for (int i = 0; i < DIRS; i++) {
            double y = 1 - (i + .5) * 2 / DIRS, r = Math.sqrt(1 - y * y), a = i * 2.399963;
            DIR[i] = new float[] {(float) (Math.cos(a) * r), (float) y, (float) (Math.sin(a) * r)};
        }
    }

    /** Which piece of the mesh a block belongs to, or -1 to leave it out. */
    public interface Piece { int of(int x, int y, int z); }

    /** Finished corners. Pieces are drawn one by one: piece i has its solid faces at first[i], count[i] and its see-through ones at first[i + pieces]. */
    public static final class Mesh {
        public ByteBuffer data;
        public int[] first, count;
        public int quads;
        public void free() { if (data != null) MemoryUtil.memFree(data); data = null; }
    }

    private final Blocks b;
    private final Kind[] kinds;
    private final boolean[] solid;
    private final float[] stops;
    private final float sx, sy, sz;
    private final float[] sunColour;
    private final int[] slot;
    private float[] data = new float[SLOT * 4096];
    private int slots;
    private final byte[] lit;
    private int[][] lamps = new int[0][];
    private int hit, hitSide;
    private float through;

    public Baker(Blocks b, Kind.Source source, Vector3f sun, float[] sunColour) {
        this.b = b;
        kinds = new Kind[b.palette.length];
        for (int i = 0; i < kinds.length; i++) kinds[i] = source.of(b.palette[i]);
        int n = b.cells.length;
        solid = new boolean[n];
        stops = new float[n];
        slot = new int[n];
        lit = new byte[n];
        Arrays.fill(slot, -1);
        java.util.List<int[]> found = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            Kind k = kinds[b.cells[i]];
            solid[i] = k.solid;
            stops[i] = k.stops;
            if (k.light > 5) found.add(new int[] {i % b.dx, i / b.dx / b.dz, i / b.dx % b.dz, k.light, i});
        }
        lamps = found.toArray(lamps);
        sx = sun.x; sy = sun.y; sz = sun.z;
        this.sunColour = sunColour;
    }

    /** Walks a ray from the middle of a cell. True if it hits something; hit and hitSide say what. through is the light left by leaves on the way. */
    private boolean cast(int x, int y, int z, float dx, float dy, float dz, float far) {
        float px = .5f, py = .5f, pz = .5f;
        int stepX = dx > 0 ? 1 : -1, stepY = dy > 0 ? 1 : -1, stepZ = dz > 0 ? 1 : -1;
        float ix = Math.abs(1 / dx), iy = Math.abs(1 / dy), iz = Math.abs(1 / dz), tx = ix * px, ty = iy * py, tz = iz * pz, t;
        through = 1;
        while (true) {
            int side;
            if (tx < ty && tx < tz) { x += stepX; t = tx; tx += ix; side = dx > 0 ? 0 : 1; }
            else if (ty < tz) { y += stepY; t = ty; ty += iy; side = dy > 0 ? 2 : 3; }
            else { z += stepZ; t = tz; tz += iz; side = dz > 0 ? 4 : 5; }
            if (t > far || !b.inside(x, y, z)) return false;
            int i = b.at(x, y, z);
            float s = stops[i];
            if (s == 0) continue;
            if (s >= .6f) { hit = i; hitSide = side; return true; }
            through *= 1 - s;
            if (through < .06f) { hit = i; hitSide = side; return true; }
        }
    }

    private boolean sunny(int cell) {
        if (lit[cell] == 0) lit[cell] = (byte) (cast(cell % b.dx, cell / b.dx / b.dz, cell / b.dx % b.dz, sx, sy, sz, 200) ? 1 : 2);
        return lit[cell] == 2;
    }

    static void sky(float dx, float dy, float dz, float[] out) {
        if (dy < 0) { out[0] = .52f; out[1] = .42f; out[2] = .3f; return; }
        float k = (float) Math.pow(dy, .6);
        out[0] = .86f + (.34f - .86f) * k; out[1] = .95f + (.6f - .95f) * k; out[2] = 1.08f + (1.12f - 1.08f) * k;
    }

    private int slotOf(int cell) {
        int s = slot[cell];
        if (s >= 0) return s;
        s = slots++;
        if (slots * SLOT > data.length) data = Arrays.copyOf(data, data.length * 2);
        slot[cell] = s;
        int x = cell % b.dx, y = cell / b.dx / b.dz, z = cell / b.dx % b.dz, o = s * SLOT;
        // the far hills get fewer rays: nobody sees the difference
        boolean far = z + b.oz < -26 || Math.abs(x + b.ox) > 42;
        int step = far ? 3 : 1;
        float[] c = new float[3], sum = new float[6];
        for (int i = 0; i < DIRS; i += step) {
            float[] d = DIR[i];
            if (cast(x, y, z, d[0], d[1], d[2], 60)) {
                int h = hit, side = hitSide;
                float[] col = kinds[b.cells[h]].colour;
                float left = through, ndl = SIDE[side][0] * sx + SIDE[side][1] * sy + SIDE[side][2] * sz, light = 0;
                int nx = h % b.dx + SIDE[side][0], ny = h / b.dx / b.dz + SIDE[side][1], nz = h / b.dx % b.dz + SIDE[side][2];
                if (ndl > 0 && b.inside(nx, ny, nz) && sunny(b.at(nx, ny, nz))) light = ndl;
                for (int q = 0; q < 3; q++) c[q] = left * col[q] * col[q] * (sunColour[q] * light + .3f);
            } else {
                float left = through;
                sky(d[0], d[1], d[2], c);
                for (int q = 0; q < 3; q++) c[q] *= left;
            }
            for (int f = 0; f < 6; f++) {
                float w = d[f >> 1] * ((f & 1) == 0 ? -1 : 1);
                if (w <= 0) continue;
                sum[f] += w;
                for (int q = 0; q < 3; q++) data[o + f * 3 + q] += c[q] * w;
            }
        }
        for (int f = 0; f < 6; f++) for (int q = 0; q < 3; q++) data[o + f * 3 + q] /= Math.max(sum[f], 1e-4f);
        for (int[] l : lamps) {
            int lx = l[0] - x, ly = l[1] - y, lz = l[2] - z;
            float d2 = lx * lx + ly * ly + lz * lz;
            if (d2 > 90) continue;
            if (d2 > 1.5f) { float d = (float) Math.sqrt(d2); if (cast(x, y, z, lx / d + 1e-4f, ly / d + 1e-4f, lz / d + 1e-4f, d - 1)) continue; }
            float fall = 1 - d2 / 90, p = l[3] / 15f * 2.1f * fall * fall / (1 + .32f * d2);
            data[o + 18] += p; data[o + 19] += p * .62f; data[o + 20] += p * .3f;
        }
        return s;
    }

    /** The piece repeats along x: what is beyond one end is the other end. */
    public boolean ring;
    private final float[] amb = new float[3], lamp = new float[3];

    /** Light at a point for a face that looks along n. Fills amb and lamp, returns the darkening by solid neighbours. */
    private float sample(float px, float py, float pz, float nx, float ny, float nz) {
        px -= .5f; py -= .5f; pz -= .5f;
        int x0 = (int) Math.floor(px + 1e-4), y0 = (int) Math.floor(py + 1e-4), z0 = (int) Math.floor(pz + 1e-4);
        float fx = px - x0, fy = py - y0, fz = pz - z0, open = 0, shut = 0;
        Arrays.fill(amb, 0);
        Arrays.fill(lamp, 0);
        for (int i = 0; i < 8; i++) {
            float w = ((i & 1) == 0 ? 1 - fx : fx) * ((i & 2) == 0 ? 1 - fy : fy) * ((i & 4) == 0 ? 1 - fz : fz);
            if (w < .01f) continue;
            int x = x0 + (i & 1), y = y0 + (i >> 1 & 1), z = z0 + (i >> 2 & 1);
            if (ring) x = Math.floorMod(x, b.dx);
            if (!b.inside(x, y, z)) continue;
            int cell = b.at(x, y, z);
            if (solid[cell]) { shut += w; continue; }
            int o = slotOf(cell) * SLOT;
            open += w;
            float ax = nx * nx, ay = ny * ny, az = nz * nz;
            int ix = o + (nx < 0 ? 0 : 3), iy = o + (ny < 0 ? 6 : 9), iz = o + (nz < 0 ? 12 : 15);
            for (int q = 0; q < 3; q++) { amb[q] += w * (data[ix + q] * ax + data[iy + q] * ay + data[iz + q] * az); lamp[q] += w * data[o + 18 + q]; }
        }
        if (open > 0) for (int q = 0; q < 3; q++) { amb[q] /= open; lamp[q] /= open; }
        return open + shut > 0 ? 1 - .55f * shut / (open + shut) : 1;
    }

    /** Light for something that moves, at a place in the world: six directions of three colours, then the lamps. */
    public float[] probe(double x, double y, double z) {
        float[] out = new float[SLOT];
        int cx = (int) Math.floor(x) - b.ox, cy = (int) Math.floor(y) - b.oy, cz = (int) Math.floor(z) - b.oz;
        if (!b.inside(cx, cy, cz) || solid[b.at(cx, cy, cz)]) { Arrays.fill(out, 0, 18, .7f); return out; }
        System.arraycopy(data, slotOf(b.at(cx, cy, cz)) * SLOT, out, 0, SLOT);
        return out;
    }

    static int pack(float v, float max) { return (int) (Math.sqrt(Calc.clamp(v / max)) * 255 + .5); }

    public Mesh bake(int pieces, Piece piece, java.util.List<Decal> decals) {
        ByteBuffer[] out = new ByteBuffer[pieces * 2];
        for (int i = 0; i < out.length; i++) out[i] = MemoryUtil.memAlloc(STRIDE * 4 * 1024);
        try {
            for (int y = 0; y < b.dy; y++) for (int z = 0; z < b.dz; z++) for (int x = 0; x < b.dx; x++) {
                Kind k = kinds[b.cells[b.at(x, y, z)]];
                if (k.faces.length == 0) continue;
                int part = piece.of(x + b.ox, y + b.oy, z + b.oz);
                if (part < 0) continue;
                for (Kind.Face f : k.faces) {
                    if (f.cull() < 6) {
                        int nx = x + SIDE[f.cull()][0], ny = y + SIDE[f.cull()][1], nz = z + SIDE[f.cull()][2];
                        if (ring) nx = Math.floorMod(nx, b.dx);
                        if (!b.inside(nx, ny, nz)) { if (f.cull() != 3) continue; }
                        else if (solid[b.at(nx, ny, nz)] || f.clear() && b.cells[b.at(nx, ny, nz)] == b.cells[b.at(x, y, z)]) continue;
                        if (f.cull() == 4 && z + b.oz < -17) continue;   // backs of the hills
                    }
                    // a hair inside the picture of the block, else its neighbour in the big texture shows as white dots along the edges
                    float mu = (f.uv()[0] + f.uv()[2] + f.uv()[4] + f.uv()[6]) / 4, mv = (f.uv()[1] + f.uv()[3] + f.uv()[5] + f.uv()[7]) / 4;
                    int o = f.clear() ? part + pieces : part;
                    out[o] = room(out[o], 4);
                    float nx = f.nx(), ny = f.ny(), nz = f.nz(), off = f.cull() < 6 ? .5f : .3f;
                    if (k.plant == 2) { nx = 0; ny = 1; nz = 0; }
                    float[] p = f.p();
                    for (int i = 0; i < 4; i++) {
                        float px = x + p[i * 3], py = y + p[i * 3 + 1], pz = z + p[i * 3 + 2];
                        float ao = k.plant == 2 ? sample(x + .5f, y + .5f, z + .5f, 0, 1, 0) * (.55f + .45f * p[i * 3 + 1]) : sample(px + nx * off, py + ny * off, pz + nz * off, nx, ny, nz);
                        float wind = k.plant == 1 ? .28f : k.plant == 2 ? p[i * 3 + 1] : 0;
                        put(out[o], px + b.ox, py + b.oy, pz + b.oz, f.uv()[i * 2] + (mu - f.uv()[i * 2]) * INSET, f.uv()[i * 2 + 1] + (mv - f.uv()[i * 2 + 1]) * INSET, nx, ny, nz, wind, f.tint(), f.glow() ? 255 : 0, amb, ao, lamp, k.plant);
                    }
                }
            }
            if (decals != null) for (Decal d : decals) {
                out[d.piece] = room(out[d.piece], d.boxes.length / 7 * 20);
                d.write(this, out[d.piece]);
            }
            Mesh m = new Mesh();
            m.first = new int[out.length];
            m.count = new int[out.length];
            int total = 0;
            for (ByteBuffer o : out) total += o.position();
            m.data = MemoryUtil.memAlloc(Math.max(4, total));
            for (int i = 0; i < out.length; i++) {
                m.first[i] = m.data.position() / STRIDE / 4;
                m.count[i] = out[i].position() / STRIDE / 4;
                m.data.put(out[i].flip());
            }
            m.data.flip();
            m.quads = total / STRIDE / 4;
            return m;
        } finally {
            for (ByteBuffer o : out) MemoryUtil.memFree(o);
        }
    }

    private static ByteBuffer room(ByteBuffer o, int corners) {
        return o.remaining() >= STRIDE * corners ? o : MemoryUtil.memRealloc(o, Math.max(o.capacity() * 2, o.position() + STRIDE * corners));
    }

    /** Flat pixel art fixed to a wall that faces the viewer: letters and signs. boxes: x, y, w, h, depth, colour, colour of the edge. */
    public static final class Decal {
        final int piece;
        final float x, y, z, px;
        final float[] boxes, uv;

        /** x, y: top left corner on the wall at depth z. px: size of one pixel in blocks. uv: a white spot of the block texture. */
        public Decal(int piece, double x, double y, double z, double px, float[] boxes, float[] uv) {
            this.piece = piece; this.x = (float) x; this.y = (float) y; this.z = (float) z; this.px = (float) px; this.boxes = boxes; this.uv = uv;
        }

        void write(Baker k, ByteBuffer o) {
            for (int i = 0; i < boxes.length; i += 7) {
                float x1 = x + boxes[i] * px, x2 = x1 + boxes[i + 2] * px, y2 = y - boxes[i + 1] * px, y1 = y2 - boxes[i + 3] * px, z2 = z + boxes[i + 4] * px;
                int c = (int) boxes[i + 5], e = (int) boxes[i + 6];
                face(k, o, 0, 0, 1, c, x1, y2, z2, x1, y1, z2, x2, y1, z2, x2, y2, z2);
                face(k, o, 0, 1, 0, e, x1, y2, z, x1, y2, z2, x2, y2, z2, x2, y2, z);
                face(k, o, 0, -1, 0, e, x1, y1, z2, x1, y1, z, x2, y1, z, x2, y1, z2);
                face(k, o, -1, 0, 0, e, x1, y2, z, x1, y1, z, x1, y1, z2, x1, y2, z2);
                face(k, o, 1, 0, 0, e, x2, y2, z2, x2, y1, z2, x2, y1, z, x2, y2, z);
            }
        }

        private void face(Baker k, ByteBuffer o, float nx, float ny, float nz, int c, float... p) {
            float ao = k.sample((p[0] + p[6]) / 2 - k.b.ox, (p[1] + p[7]) / 2 - k.b.oy, z + .5f - k.b.oz, nx, ny, nz);
            for (int i = 0; i < 4; i++) put(o, p[i * 3], p[i * 3 + 1], p[i * 3 + 2], uv[0], uv[1], nx, ny, nz, 0, c, 0, k.amb, ao, k.lamp, 0);
        }
    }

    static void put(ByteBuffer o, float x, float y, float z, float u, float v, float nx, float ny, float nz, float wind, int tint, int glow, float[] amb, float ao, float[] lamp, int plant) {
        o.putFloat(x).putFloat(y).putFloat(z).putFloat(u).putFloat(v);
        o.put((byte) Math.round(nx * 127)).put((byte) Math.round(ny * 127)).put((byte) Math.round(nz * 127)).put((byte) Math.round(wind * 127));
        o.put((byte) (tint >> 16)).put((byte) (tint >> 8)).put((byte) tint).put((byte) glow);
        o.put((byte) pack(amb[0], 2)).put((byte) pack(amb[1], 2)).put((byte) pack(amb[2], 2)).put((byte) (ao * 255));
        o.put((byte) pack(lamp[0], 2)).put((byte) pack(lamp[1], 2)).put((byte) pack(lamp[2], 2)).put((byte) (plant > 0 ? 255 : 0));
    }
}
