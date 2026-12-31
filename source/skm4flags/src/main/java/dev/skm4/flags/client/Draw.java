package dev.skm4.flags.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skm4.flags.Design;
import dev.skm4.flags.Dial;
import dev.skm4.flags.Kind;
import dev.skm4.flags.Point;
import dev.skm4.flags.Spec;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws a piece, in the world, in the hand or in the designer. Everything is seen from its first point. */
public final class Draw {
    private static final int GOLD = 0xF2B01E;
    private static final float PI = Mth.PI;

    private final MultiBufferSource buffers;
    private final PoseStack.Pose pose;
    private final Matrix4f m;
    /** The camera, seen from the piece. */
    private final Vector3f eye;
    private final Look look;
    private final Spec spec;
    private final double time;
    /** How hard the wind blows here, and which way. */
    private final float wind, wx, wz;
    /** 0: close, 1: further away, 2: far. */
    private final int far;
    private int light;
    private VertexConsumer out;
    private Atlas.Slot slot;

    private Draw(Look look, PoseStack p, MultiBufferSource buffers, Vector3f eye, int light, double time, float wind, float wx, float wz, int far) {
        this.look = look; this.spec = look.spec; this.buffers = buffers; this.pose = p.last(); this.m = pose.pose(); this.eye = eye; this.light = light; this.time = time + (look.seed & 1023) * 0.37;
        this.wind = Math.min(1.6F, wind * spec.get(Dial.WIND) / 100F); this.wx = wx; this.wz = wz; this.far = far;
    }

    /** wind: 0 still, 0.35 a normal day, 1 and more a storm. */
    public static void piece(Look look, PoseStack p, MultiBufferSource b, Vector3f eye, int light, double time, float wind, float wx, float wz, int far) {
        look.fetch();
        Draw d = new Draw(look, p, b, eye, light, time, wind, wx, wz, far);
        if (look.spec.kind().line) d.line(); else if (!look.points.isEmpty()) d.single();
    }

    // ---- small tools ----

    private void use(Atlas.Slot s) { if (slot != s) { if (slot == null || slot.page != s.page) out = buffers.getBuffer(s.type()); slot = s; } }
    private static int shade(int c, float f) { return 0xFF000000 | Painter.shade(c, Mth.clamp(f, 0, 1.3F)); }
    private void put(float x, float y, float z, int color, float u, float v, int l) { put(x, y, z, color, u, v, l, 0, 1, 0); }
    private final Vector3f t = new Vector3f(), n = new Vector3f();
    private void put(float x, float y, float z, int color, float u, float v, int l, float nx, float ny, float nz) {
        m.transformPosition(x, y, z, t);
        pose.transformNormal(nx, ny, nz, n);
        out.addVertex(t.x, t.y, t.z, color, slot.u0 + (slot.u1 - slot.u0) * u, slot.v0 + (slot.v1 - slot.v0) * v, OverlayTexture.NO_OVERLAY, l, n.x, n.y, n.z);
    }

    /** A box in the frame of three directions. grain: the streaks of a pole instead of plain colour. */
    private void box(Vector3f c, Vector3f x, Vector3f y, Vector3f z, float hx, float hy, float hz, int color, int l, boolean grain) {
        use(grain ? Atlas.grain() : Atlas.white());
        for (int f = 0; f < 6; f++) {
            int a = f >> 1, s = (f & 1) * 2 - 1;
            Vector3f n = a == 0 ? x : a == 1 ? y : z, p = a == 0 ? y : x, q = a == 2 ? y : z;
            float hn = (a == 0 ? hx : a == 1 ? hy : hz) * s, hp = a == 0 ? hy : hx, hq = a == 2 ? hy : hz;
            float cx = c.x + n.x * hn, cy = c.y + n.y * hn, cz = c.z + n.z * hn;
            // Only the sides that are seen.
            if ((eye.x - cx) * n.x * s + (eye.y - cy) * n.y * s + (eye.z - cz) * n.z * s <= 0) continue;
            float ny = n.y * s, b = ny > 0.5F ? 1 : ny < -0.5F ? 0.6F : 0.74F + 0.13F * Math.abs(n.z);
            if (lamp) b = 0.8F + 0.2F * b;
            int k = shade(color, b);
            float along = Math.max(0.25F, Math.min(4, 2 * (a == 1 ? hq : hy)));
            for (int i = 0; i < 4; i++) {
                float e = i == 0 || i == 3 ? -1 : 1, g = i < 2 ? -1 : 1;
                float u = (e + 1) / 2, v = (g + 1) / 2;
                if (a == 0) { float w = u; u = v; v = w; }
                put(cx + p.x * hp * e + q.x * hq * g, cy + p.y * hp * e + q.y * hq * g, cz + p.z * hp * e + q.z * hq * g, k, u, v, l);
            }
        }
    }
    /** The box that is being drawn shines by itself: its sides are hardly darker than its top. */
    private boolean lamp;
    private static final Vector3f X = new Vector3f(1, 0, 0), Y = new Vector3f(0, 1, 0), Z = new Vector3f(0, 0, 1);

    /** A rod from a to b with a square section. */
    private void rod(Vector3f a, Vector3f b, float thick, int color, int l, boolean grain) {
        Vector3f y = new Vector3f(b).sub(a);
        float len = y.length();
        if (len < 1e-4F) return;
        y.div(len);
        Vector3f x = Math.abs(y.y) > 0.99F ? new Vector3f(1, 0, 0) : new Vector3f(y).cross(0, 1, 0).normalize(), z = new Vector3f(x).cross(y).normalize();
        if (Math.abs(y.y) > 0.99F && look.turn != 0) { float c = Mth.cos(look.turn * Mth.DEG_TO_RAD), s = Mth.sin(look.turn * Mth.DEG_TO_RAD); x.set(c, 0, s); z.set(-s, 0, c); }
        box(new Vector3f(a).add(b).mul(0.5F), x, y, z, thick / 2, len / 2, thick / 2, color, l, grain);
    }

    /** A strip that always shows its width to the camera. */
    private void strip(float ax, float ay, float az, float bx, float by, float bz, float half, int color, int la, int lb) {
        float tx = bx - ax, ty = by - ay, tz = bz - az, ex = eye.x - (ax + bx) / 2, ey = eye.y - (ay + by) / 2, ez = eye.z - (az + bz) / 2;
        float sx = ty * ez - tz * ey, sy = tz * ex - tx * ez, sz = tx * ey - ty * ex, l = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (l < 1e-6F) return;
        l = half / l;
        sx *= l; sy *= l; sz *= l;
        // A little nearer than the cloth that hangs on it.
        float e = 0.012F / (float) Math.sqrt(ex * ex + ey * ey + ez * ez + 1e-6F);
        ax += ex * e; ay += ey * e; az += ez * e; bx += ex * e; by += ey * e; bz += ez * e;
        put(ax + sx, ay + sy, az + sz, color, 0.1F, 0.5F, la);
        put(ax - sx, ay - sy, az - sz, color, 0.9F, 0.5F, la);
        put(bx - sx, by - sy, bz - sz, color, 0.9F, 0.5F, lb);
        put(bx + sx, by + sy, bz + sz, color, 0.1F, 0.5F, lb);
    }

    // ---- lines ----

    private float sway(int stretch) {
        Look.Stretch s = look.stretches.get(stretch);
        return (float) (Math.min(0.35, 0.03 + s.sag * 0.25) * wind * (Math.sin(time * 1.3 + stretch * 2.1) + 0.6 * (wx * s.side.x + wz * s.side.z)) * (s.sag < 0.02 ? 0.3 : 1));
    }

    private void line() {
        // Damaged world data can leave a line with a single point: nothing to draw, and hooks() would crash the game.
        if (look.stretches.isEmpty()) return;
        Kind k = spec.kind();
        int thick = spec.get(Dial.CORD_SIZE);
        for (int j = 0; j < look.stretches.size(); j++) {
            Look.Stretch s = look.stretches.get(j);
            float sway = sway(j);
            if (thick > 0) {
                use(Atlas.grain());
                // Far away it stays wide enough to be seen.
                float half = thick * 0.0125F + 0.0125F, d = 0;
                if (far > 0) half = Math.max(half, (float) Math.sqrt(Math.max(0, near(s))) * 0.0006F);
                int c = spec.get(Dial.CORD), step = far == 2 ? Math.max(1, (s.cord.length - 1) / 4) : 1;
                for (int i = 0; i + 1 < s.cord.length; i += step) {
                    int e = Math.min(s.cord.length - 1, i + step);
                    Vector3f a = s.cord[i], b = s.cord[e];
                    float u = i / (float) (s.cord.length - 1), v = e / (float) (s.cord.length - 1), p = 4 * u * (1 - u) * sway, q = 4 * v * (1 - v) * sway;
                    strip(a.x + s.side.x * p, a.y, a.z + s.side.z * p, b.x + s.side.x * q, b.y, b.z + s.side.z * q, half, shade(c, (i / step & 1) == 0 ? 0.97F : 0.88F), light(s.light[i]), light(s.light[e]));
                }
            }
        }
        if (far < 2) hooks(thick);
        if (k == Kind.WIDE) wide();
        if (k == Kind.CHAIN && far > 0) { chain(); return; }
        for (int i = 0; i < look.bits.size(); i++) {
            Look.Bit b = look.bits.get(i);
            int l = light(b.light);
            switch (k) {
                case BUNTING, LETTERS -> flag(b, i, l);
                case BULBS -> bulb(b, i, l);
                case LANTERNS -> lantern(b, i, l);
                case CHAIN -> link(b, i, l, 1, b.front.color());
                default -> {}
            }
        }
    }

    private int light(int l) { return spec.get(Dial.GLOW) == 1 && spec.kind() != Kind.BULBS ? LightTexture.FULL_BRIGHT : l; }
    private double near(Look.Stretch s) { return eye.distanceSquared((float) (s.a.x + s.b.x) / 2, (float) (s.a.y + s.b.y) / 2, (float) (s.a.z + s.b.z) / 2); }

    /** What the cord is tied to: a peg in the wall, or a knot around a post. */
    private void hooks(int thick) {
        for (int i = 0; i < look.points.size(); i++) {
            Point p = look.points.get(i);
            Vector3f at = p.at().toVector3f();
            Look.Stretch s = look.stretches.get(Math.min(i, look.stretches.size() - 1));
            int l = light(s.light[i < look.stretches.size() ? 0 : s.light.length - 1]);
            float w = 0.03F + 0.008F * thick;
            if (!p.at().equals(p.held())) {
                Vector3f wall = new Vector3f(p.face().step()).mul((float) -Point.OUT).add(at);
                rod(wall, new Vector3f(p.face().step()).mul(0.02F).add(at), 0.05F, 0x4A3A2C, l, false);
            }
            box(at, X, Y, Z, w, w, w, spec.get(Dial.CORD), l, false);
        }
    }

    /** One flag of a line. It swings on the cord, more at the free end. */
    private void flag(Look.Bit b, int i, int l) {
        float h = spec.blocks(Dial.HEIGHT), sw = sway(b.stretch) * b.sway;
        Vector3f side = look.stretches.get(b.stretch).side, o = b.out;
        float ox = side.x * sw, oz = side.z * sw;
        boolean front = (eye.x - b.left.x) * o.x + (eye.y - b.left.y) * o.y + (eye.z - b.left.z) * o.z > 0;
        Atlas.Slot s = front ? b.f : b.b;
        Design d = front ? b.front : b.back;
        boolean blank = s == null;
        use(blank ? Atlas.white() : s);
        float push = wx * o.x + wz * o.z;
        int rows = far == 0 ? h > 1.2F ? 5 : h > 0.7F ? 3 : 1 : far == 1 && h > 1.2F ? 2 : 1;
        float swing = wind * (0.55F * Mth.sin((float) (time * 2.6 + i * 0.7)) + 0.26F * Mth.sin((float) (time * 4.3 + i * 1.9))) + 0.45F * wind * push;
        float py = 0, pz = 0;
        int color = blank ? d.color() : 0xFFFFFF;
        float base = 0.9F + 0.08F * Math.abs(o.z);
        for (int r = 0; r < rows; r++) {
            float k1 = r / (float) rows, k2 = (r + 1F) / rows;
            float z1 = pz, y1 = py;
            float a = swing + (rows > 1 ? wind * 0.5F * k2 * Mth.sin((float) (time * 5.1 + i * 0.7 - k2 * 3.2)) : 0);
            a = Mth.clamp(a, -1.2F, 1.2F);
            pz = z1 + h / rows * Mth.sin(a);
            py = y1 + h / rows * Mth.cos(a);
            int c = shade(color, base + 0.16F * a * (front ? 1 : -1));
            quad(b, o, ox, oz, y1, z1, py, pz, k1, k2, front, c, l);
        }
    }
    private void quad(Look.Bit b, Vector3f o, float ox, float oz, float y1, float z1, float y2, float z2, float v1, float v2, boolean front, int c, int l) {
        Vector3f d = b.down, a = b.left, e = b.right;
        float u0 = front ? 0 : 1, u1 = 1 - u0;
        put(a.x + ox + d.x * y1 + o.x * z1, a.y + d.y * y1 + o.y * z1, a.z + oz + d.z * y1 + o.z * z1, c, u0, v1, l);
        put(a.x + ox + d.x * y2 + o.x * z2, a.y + d.y * y2 + o.y * z2, a.z + oz + d.z * y2 + o.z * z2, c, u0, v2, l);
        put(e.x + ox + d.x * y2 + o.x * z2, e.y + d.y * y2 + o.y * z2, e.z + oz + d.z * y2 + o.z * z2, c, u1, v2, l);
        put(e.x + ox + d.x * y1 + o.x * z1, e.y + d.y * y1 + o.y * z1, e.z + oz + d.z * y1 + o.z * z1, c, u1, v1, l);
    }

    /** How bright a lamp is just now, 0 to 1. Slow on purpose: fast blinking can make people ill. */
    private float lamp(int i) {
        return switch (spec.get(Dial.BLINK)) {
            case 1 -> 0.62F + 0.38F * Mth.sin((float) (Wind.clock * 1.6 + i * 2.4 + Math.sin(i * 12.9) * 3));
            case 2 -> 0.35F + 0.65F * Math.max(0, Mth.sin((float) (Wind.clock * 2.2 - i * PI / 2)));
            default -> 1;
        };
    }

    private void bulb(Look.Bit b, int i, int l) {
        float r = spec.blocks(Dial.WIDTH) / 2, sw = sway(b.stretch) * b.sway, on = lamp(i);
        Vector3f side = look.stretches.get(b.stretch).side, c = new Vector3f(b.left).add(b.right).mul(0.5F).add(side.x * sw, -r * 0.5F, side.z * sw);
        if (far < 2) box(c, X, Y, Z, r * 0.5F, r * 0.55F, r * 0.5F, 0x33302C, l, false);
        c.y -= r * 1.45F;
        int color = b.front.color();
        lamp = on > 0.3F;
        box(c, X, Y, Z, r, r, r, shade(Painter.mix(color, 0xFFFFFF, 0.25F * on), 0.45F + 0.8F * on) & 0xFFFFFF, lamp ? LightTexture.FULL_BRIGHT : l, false);
        lamp = false;
    }

    private void lantern(Look.Bit b, int i, int l) {
        float w = spec.blocks(Dial.WIDTH) / 2, h = spec.blocks(Dial.HEIGHT), sw = sway(b.stretch) * b.sway, on = spec.get(Dial.GLOW) == 1 ? lamp(i) : 1;
        Vector3f side = look.stretches.get(b.stretch).side, top = new Vector3f(b.left).add(b.right).mul(0.5F).add(side.x * sw, 0, side.z * sw);
        float a = wind * (0.22F * Mth.sin((float) (time * 1.9 + i * 1.3)) + 0.2F * (wx * side.x + wz * side.z)), e = wind * 0.14F * Mth.sin((float) (time * 2.3 + i * 2.2));
        Vector3f along = new Vector3f(side.z, 0, -side.x), y = new Vector3f(side).mul(-a).fma(-e, along).add(0, 1, 0).normalize(), x = new Vector3f(along).fma(-along.dot(y), y).normalize(), z = new Vector3f(x).cross(y).normalize();
        int body = shade(b.front.color(), 0.55F + 0.5F * on) & 0xFFFFFF, trim = GOLD;
        Vector3f c = new Vector3f(top).fma(-0.1F, y);
        if (far < 2) rod(top, c, 0.03F, spec.get(Dial.CORD), l, false);
        float cap = h * 0.08F;
        if (far < 2) box(c.fma(-cap / 2, y), x, y, z, w * 0.55F, cap / 2, w * 0.55F, trim, l, false);
        c.fma(-cap / 2 - h * 0.09F, y);
        if (far < 2) box(c, x, y, z, w * 0.8F, h * 0.09F, w * 0.8F, body, l, false);
        c.fma(-h * 0.09F - h * 0.29F, y);
        painted(c, x, y, z, w, far < 2 ? h * 0.29F : h * 0.45F, b, on, l);
        if (far == 2) return;
        c.fma(-h * 0.29F - h * 0.09F, y);
        box(c, x, y, z, w * 0.8F, h * 0.09F, w * 0.8F, body, l, false);
        c.fma(-h * 0.09F - cap / 2, y);
        box(c, x, y, z, w * 0.55F, cap / 2, w * 0.55F, trim, l, false);
        c.fma(-cap / 2 - h * 0.13F, y);
        box(c, x, y, z, 0.022F, h * 0.13F, 0.022F, trim, l, false);
    }
    /** The middle of a lantern, with its design on all four sides. */
    private void painted(Vector3f c, Vector3f x, Vector3f y, Vector3f z, float w, float h, Look.Bit b, float on, int l) {
        if (b.f == null) { box(c, x, y, z, w, h, w, shade(b.front.color(), 0.55F + 0.5F * on) & 0xFFFFFF, l, false); return; }
        // Closed above and below.
        box(c, x, y, z, w * 0.96F, h * 0.995F, w * 0.96F, shade(b.front.color(), 0.55F + 0.5F * on) & 0xFFFFFF, l, false);
        use(b.f);
        for (int f = 0; f < 4; f++) {
            Vector3f o = new Vector3f((f & 1) == 0 ? z : x).mul(f < 2 ? 1 : -1), r = new Vector3f(y).cross(o);
            float cx = c.x + o.x * w, cy = c.y + o.y * w, cz = c.z + o.z * w;
            if ((eye.x - cx) * o.x + (eye.y - cy) * o.y + (eye.z - cz) * o.z <= 0) continue;
            int k = shade(0xFFFFFF, ((f & 1) == 0 ? 0.98F : 0.86F) * (0.55F + 0.5F * on));
            put(cx - r.x * w + y.x * h, cy - r.y * w + y.y * h, cz - r.z * w + y.z * h, k, 0, 0, l);
            put(cx - r.x * w - y.x * h, cy - r.y * w - y.y * h, cz - r.z * w - y.z * h, k, 0, 1, l);
            put(cx + r.x * w - y.x * h, cy + r.y * w - y.y * h, cz + r.z * w - y.z * h, k, 1, 1, l);
            put(cx + r.x * w + y.x * h, cy + r.y * w + y.y * h, cz + r.z * w + y.z * h, k, 1, 0, l);
        }
    }

    /** A paper chain from further away: every second ring, twice as long, and from far away only coloured strips. They still go through all colours. A long one has hundreds of rings. */
    private void chain() {
        int n = look.bits.size();
        if (far == 1) { for (int i = 0; i < n; i += 2) { Look.Bit b = look.bits.get(i); link(b, i / 2, light(b.light), 2, look.bits.get(i / 2).front.color()); } return; }
        use(Atlas.white());
        for (int i = 0; i < n; ) {
            Look.Bit a = look.bits.get(i), z = a;
            int e = i;
            while (e + 1 < n && e % 5 != 4 && look.bits.get(e + 1).stretch == a.stretch) z = look.bits.get(++e);
            float p = sway(a.stretch) * a.sway, q = sway(z.stretch) * z.sway;
            Vector3f s = look.stretches.get(a.stretch).side;
            strip(a.left.x + s.x * p, a.left.y, a.left.z + s.z * p, z.right.x + s.x * q, z.right.y, z.right.z + s.z * q, spec.blocks(Dial.WIDTH) * 0.4F, shade(look.bits.get(i / 5).front.color(), 0.9F), light(a.light), light(z.light));
            i = e + 1;
        }
    }

    /** A ring of paper. Every other one is turned, so they go through each other. */
    private void link(Look.Bit b, int i, int l, float longer, int color) {
        float r = spec.blocks(Dial.WIDTH) / 2, sw = sway(b.stretch) * b.sway, strip = r * 0.42F;
        Vector3f side = look.stretches.get(b.stretch).side, c = new Vector3f(b.left).add(b.right).mul(0.5F).add(side.x * sw, 0, side.z * sw);
        Vector3f t = new Vector3f(b.right).sub(b.left).normalize().mul(longer), u = new Vector3f(i % 2 == 0 ? b.down : b.out), v = new Vector3f(i % 2 == 0 ? b.out : b.down);
        use(Atlas.white());
        int n = far == 0 ? 8 : 4;
        r *= 1.12F;
        for (int k = 0; k < n; k++) {
            float a1 = (k + 0.5F) * 2 * PI / n, a2 = (k + 1.5F) * 2 * PI / n, c1 = Mth.cos(a1) * r, s1 = Mth.sin(a1) * r, c2 = Mth.cos(a2) * r, s2 = Mth.sin(a2) * r;
            int col = shade(color, 0.86F + 0.14F * Mth.sin(a1 + 0.8F) * (i % 2 == 0 ? -1 : 1));
            put(c.x + t.x * c1 + u.x * s1 - v.x * strip, c.y + t.y * c1 + u.y * s1 - v.y * strip, c.z + t.z * c1 + u.z * s1 - v.z * strip, col, 0.2F, 0.2F, l);
            put(c.x + t.x * c1 + u.x * s1 + v.x * strip, c.y + t.y * c1 + u.y * s1 + v.y * strip, c.z + t.z * c1 + u.z * s1 + v.z * strip, col, 0.2F, 0.8F, l);
            put(c.x + t.x * c2 + u.x * s2 + v.x * strip, c.y + t.y * c2 + u.y * s2 + v.y * strip, c.z + t.z * c2 + u.z * s2 + v.z * strip, col, 0.8F, 0.8F, l);
            put(c.x + t.x * c2 + u.x * s2 - v.x * strip, c.y + t.y * c2 + u.y * s2 - v.y * strip, c.z + t.z * c2 + u.z * s2 - v.z * strip, col, 0.8F, 0.2F, l);
        }
    }

    /** One long cloth from the first point to the last. */
    private void wide() {
        float h = spec.blocks(Dial.HEIGHT);
        Design d = spec.design(0);
        double before = 0;
        for (int j = 0; j < look.stretches.size(); j++) {
            Look.Stretch s = look.stretches.get(j);
            float sway = sway(j);
            int cols = Mth.clamp((int) Math.ceil(s.length / (far == 0 ? 0.5 : far == 1 ? 1.2 : 4)), 1, 128), rows = far == 0 ? 4 : far == 1 ? 2 : 1;
            Vector3f t = s.b.subtract(s.a).toVector3f().normalize(), dn = Look.down(t, look.points.get(j), s), o = new Vector3f(dn).cross(t).normalize();
            Vector3f mid = s.a.add(s.b).scale(0.5).toVector3f();
            boolean front = (eye.x - mid.x) * o.x + (eye.y - mid.y) * o.y + (eye.z - mid.z) * o.z > 0;
            Atlas.Slot q = Atlas.get(d, look.wide(), spec.get(Dial.HEIGHT), false, !front);
            use(q == null ? Atlas.white() : q);
            float push = wx * o.x + wz * o.z;
            float[][] g = new float[cols + 1][];
            for (int i = 0; i <= cols; i++) {
                float u = i / (float) cols, bow = 4 * u * (1 - u);
                Vector3f p = dev.skm4.flags.Curve.at(s.a, s.b, s.sag, u).toVector3f().add(s.side.x * sway * bow, 0, s.side.z * sway * bow);
                float[] c = g[i] = new float[(rows + 1) * 4];
                float x = (float) (u * s.length);
                for (int r = 0; r <= rows; r++) {
                    float k = r / (float) rows, wave = Mth.sin((float) (time * 2.4 - x * 1.1)) * 0.6F + Mth.sin((float) (time * 4.1 + x * 0.7)) * 0.3F;
                    float z = h * k * wind * (0.16F * wave + 0.3F * push * (0.4F + 0.6F * bow)) + h * 0.05F * wind * Mth.sin((float) (time * 3.3 - x * 2 + k * 3)) * k, y = h * k * (1 - 0.05F * wind);
                    c[r * 4] = p.x + dn.x * y + o.x * z; c[r * 4 + 1] = p.y + dn.y * y + o.y * z; c[r * 4 + 2] = p.z + dn.z * y + o.z * z;
                    c[r * 4 + 3] = 0.97F + 0.1F * k * wind * Mth.cos((float) (time * 2.4 - x * 1.1)) * (front ? 1 : -1);
                }
            }
            for (int i = 0; i < cols; i++) {
                float u1 = (float) ((before + s.length * i / cols) / look.length), u2 = (float) ((before + s.length * (i + 1) / cols) / look.length);
                if (!front) { u1 = 1 - u1; u2 = 1 - u2; }
                int l1 = light(s.light[i * (s.light.length - 1) / cols]), l2 = light(s.light[(i + 1) * (s.light.length - 1) / cols]);
                grid(g[i], g[i + 1], rows, u1, u2, q == null ? d.color() : 0xFFFFFF, l1, l2, 0);
            }
            before += s.length;
        }
    }

    /** The quads between two columns of places. */
    private void grid(float[] a, float[] b, int rows, float u1, float u2, int color, int l1, int l2, float v0) {
        for (int r = 0; r < rows; r++) {
            int i = r * 4, k = i + 4;
            float v1 = r / (float) rows, v2 = (r + 1F) / rows;
            put(a[i], a[i + 1], a[i + 2], shade(color, a[i + 3]), u1, v1, l1);
            put(a[k], a[k + 1], a[k + 2], shade(color, a[k + 3]), u1, v2, l1);
            put(b[k], b[k + 1], b[k + 2], shade(color, b[k + 3]), u2, v2, l2);
            put(b[i], b[i + 1], b[i + 2], shade(color, b[i + 3]), u2, v1, l2);
        }
    }

    // ---- single pieces ----

    private void single() {
        light = light(light);
        Direction face = Look.face(look);
        float a = look.turn * Mth.DEG_TO_RAD;
        // Where the front looks.
        Vector3f front = new Vector3f(-Mth.sin(a), 0, Mth.cos(a)), base = look.points.getFirst().at().equals(look.points.getFirst().held()) ? new Vector3f() : new Vector3f(face.step()).mul((float) -Point.OUT);
        switch (spec.kind()) {
            case POLE -> pole(front, face, base);
            case WALL -> wall(front, face, base, spec.get(Dial.ANGLE));
            case SMALL -> small(front, face, base);
            case HANGING -> hanging(front, face);
            case STREAMER -> streamer(face);
            default -> {}
        }
    }

    private void knob(Vector3f at, float size) { if (spec.get(Dial.KNOB) == 1) box(at, X, Y, Z, size, size, size, GOLD, light, false); }

    private void pole(Vector3f front, Direction face, Vector3f base) {
        float len = spec.blocks(Dial.POLE), thick = 0.09F + len * 0.006F, w = spec.blocks(Dial.WIDTH), h = spec.blocks(Dial.HEIGHT);
        Vector3f foot = new Vector3f(base), top;
        if (face.getAxis().isHorizontal()) { rod(base, new Vector3f(face.step()).mul(0.04F), thick * 0.8F, spec.get(Dial.POLE_COLOR), light, true); foot.set(0, -0.2F, 0); }
        else box(new Vector3f(base).add(0, 0.03F, 0), X, Y, Z, thick * 1.3F, 0.03F, thick * 1.3F, spec.get(Dial.POLE_COLOR), light, false);
        top = new Vector3f(foot).add(0, len, 0);
        rod(foot, top, thick, spec.get(Dial.POLE_COLOR), light, true);
        knob(new Vector3f(top).add(0, thick * 0.9F, 0), thick);
        float up = Math.max(h + 0.1F, (len - 0.06F) * spec.get(Dial.HOIST) / 100F);
        flies(new Vector3f(foot).add(0, up, 0), new Vector3f(front).cross(0, -1, 0).normalize(), front, new Vector3f(0, -1, 0), thick / 2, w, h);
    }

    /** Cloth whose upright edge is at the pole. top: the upper corner, fly: away from the pole, out: where the front looks. */
    private void flies(Vector3f top, Vector3f fly, Vector3f out, Vector3f down, float off, float w, float h) {
        // The front has the pole on its left; seen from behind it is on the right.
        boolean front = (eye.x - top.x) * out.x + (eye.y - top.y) * out.y + (eye.z - top.z) * out.z > 0;
        Design d = spec.design(0);
        Atlas.Slot q = Atlas.get(d, spec.get(Dial.WIDTH), spec.get(Dial.HEIGHT), true, !front);
        use(q == null ? Atlas.white() : q);
        int cols = far == 0 ? Mth.clamp((int) (w * 5), 5, 16) : far == 1 ? 5 : 2;
        float str = Math.min(1.25F, wind * 2.4F), droop = w * (0.16F + 0.42F * Math.max(0, 1 - str)), speed = 1, size = Math.min(1.5F, w / 2.75F + 0.35F);
        float[] last = null;
        for (int i = 0; i <= cols; i++) {
            float s = i / (float) cols, x = s * w, p = x / size;
            float z = x * (0.35F + 0.65F * str) * (0.127F * Mth.sin((float) (time * 5.2 - p * 3.8)) + 0.073F * Mth.sin((float) (time * 2.1 - p * 1.8))) * 1.15F;
            float dy = -droop * s * s + 0.027F * x * Mth.sin((float) (time * 4.1 - p * 3.2)), in = x * (1 - 0.13F * Math.max(0, 1 - str) * s) + off;
            float b = 0.95F + 0.13F * (0.3F + 0.7F * Math.min(1, str)) * s * Mth.cos((float) (time * 5.2 - p * 3.8)) * (front ? 1 : -1);
            float[] c = new float[8];
            for (int r = 0; r < 2; r++) {
                float y = r * h;
                c[r * 4] = top.x + fly.x * in + out.x * z + down.x * y;
                c[r * 4 + 1] = top.y + fly.y * in + out.y * z + down.y * y + dy;
                c[r * 4 + 2] = top.z + fly.z * in + out.z * z + down.z * y;
                c[r * 4 + 3] = b;
            }
            if (last != null) {
                float u1 = (i - 1F) / cols, u2 = s;
                if (!front) { u1 = 1 - u1; u2 = 1 - u2; }
                grid(last, c, 1, u1, u2, q == null ? d.color() : 0xFFFFFF, light, light, 0);
            }
            last = c;
        }
    }

    /** A pole that sticks out of the wall. Up to 60 degrees the cloth hangs down from it, steeper than that it flies from it. */
    private void wall(Vector3f front, Direction face, Vector3f base, int angle) {
        float len = spec.blocks(Dial.POLE), thick = 0.065F + len * 0.01F, w = Math.min(spec.blocks(Dial.WIDTH), len - 0.05F), h = spec.blocks(Dial.HEIGHT), a = angle * Mth.DEG_TO_RAD;
        Vector3f dir = new Vector3f(front).mul(Mth.cos(a)).add(0, Mth.sin(a) * (face == Direction.DOWN ? -1 : 1), 0), tip = new Vector3f(dir).mul(len).add(base);
        rod(base, tip, thick, spec.get(Dial.POLE_COLOR), light, true);
        box(new Vector3f(face.step()).mul(0.03F).add(base), X, Y, Z, thick * 1.2F, thick * 1.2F, thick * 1.2F, shade(spec.get(Dial.POLE_COLOR), 0.8F) & 0xFFFFFF, light, false);
        knob(new Vector3f(dir).mul(thick * 0.8F).add(tip), thick * 0.95F);
        Vector3f side = new Vector3f(0, -1, 0).cross(front).normalize();
        if (angle > 60) { flies(new Vector3f(dir).mul(-0.05F).add(tip), front, side, new Vector3f(dir).mul(-1), thick / 2, spec.blocks(Dial.WIDTH), Math.min(h, len - 0.1F)); return; }
        hangs(new Vector3f(dir).mul(len - w - 0.04F).add(base), new Vector3f(dir).mul(w), side, h, thick / 2, false);
    }

    private void small(Vector3f front, Direction face, Vector3f base) {
        float len = spec.blocks(Dial.POLE), thick = 0.045F, w = spec.blocks(Dial.WIDTH), h = spec.blocks(Dial.HEIGHT);
        int wood = spec.get(Dial.POLE_COLOR);
        if (face == Direction.UP) {
            box(new Vector3f(base).add(0, 0.03F, 0), X, Y, Z, 0.11F, 0.03F, 0.11F, wood, light, false);
            Vector3f top = new Vector3f(base).add(0, len, 0);
            rod(base, top, thick, wood, light, true);
            knob(new Vector3f(top).add(0, 0.03F, 0), 0.036F);
            flies(new Vector3f(top).add(0, -0.03F, 0), new Vector3f(front).cross(0, -1, 0).normalize(), front, new Vector3f(0, -1, 0), thick / 2, w, h);
            return;
        }
        Vector3f dir = new Vector3f(front).add(0, face == Direction.DOWN ? -1.2F : 1, 0).normalize(), tip = new Vector3f(dir).mul(len).add(base);
        rod(base, tip, thick, wood, light, true);
        knob(new Vector3f(dir).mul(0.03F).add(tip), 0.036F);
        flies(face == Direction.DOWN ? new Vector3f(dir).mul(-h - 0.02F).add(tip) : new Vector3f(dir).mul(-0.03F).add(tip), front, new Vector3f(0, -1, 0).cross(front).normalize(), new Vector3f(dir).mul(face == Direction.DOWN ? 1 : -1), thick / 2, w, h);
    }

    /** Cloth that hangs from its upper edge. from: its left corner seen from the front, along: to the right one. */
    private void hangs(Vector3f from, Vector3f along, Vector3f out, float h, float off, boolean wall) {
        Vector3f mid = new Vector3f(along).mul(0.5F).add(from);
        boolean front = (eye.x - mid.x) * out.x + (eye.y - mid.y) * out.y + (eye.z - mid.z) * out.z > 0;
        Design d = spec.design(0);
        Atlas.Slot q = Atlas.get(d, spec.get(Dial.WIDTH), spec.get(Dial.HEIGHT), false, !front);
        use(q == null ? Atlas.white() : q);
        int rows = far == 0 ? Mth.clamp((int) (h * 4), 4, 14) : far == 1 ? 3 : 1, cols = far == 0 ? 3 : 1;
        float push = wall ? Math.abs(wx * out.x + wz * out.z) * 0.6F : wx * out.x + wz * out.z, blow = Mth.clamp(wind * push * 0.8F, -0.7F, 0.7F), stir = 0.25F + Math.min(1.2F, wind * 2);
        float w = along.length();
        float[] last = null;
        for (int j = 0; j <= cols; j++) {
            float x = j / (float) cols;
            float[] c = new float[(rows + 1) * 4];
            for (int r = 0; r <= rows; r++) {
                float k = r / (float) rows, ph = (float) (time * 3.6 - k * 5 + x * 1.3), z = h * (blow * k * k * 0.75F + 0.055F * stir * k * Mth.sin(ph)), y = h * k * (1 - 0.22F * Math.abs(blow) * k);
                if (wall) z = Math.max(z, -0.05F + 0.02F * k);
                float e = (x - 0) + 0.03F * stir * k * h * Mth.sin((float) (time * 2.2 - k * 3)) / Math.max(0.3F, w);
                c[r * 4] = from.x + along.x * e + out.x * z;
                c[r * 4 + 1] = from.y + along.y * x - y - off;
                c[r * 4 + 2] = from.z + along.z * e + out.z * z;
                c[r * 4 + 3] = 0.94F + 0.12F * Math.min(1, stir) * k * Mth.cos(ph) * (front ? 1 : -1);
            }
            if (last != null) {
                float u1 = (j - 1F) / cols, u2 = x;
                if (!front) { u1 = 1 - u1; u2 = 1 - u2; }
                grid(last, c, rows, u1, u2, q == null ? d.color() : 0xFFFFFF, light, light, 0);
            }
            last = c;
        }
    }

    private void hanging(Vector3f front, Direction face) {
        float w = spec.blocks(Dial.WIDTH), h = spec.blocks(Dial.HEIGHT), thick = 0.06F + w * 0.012F;
        Vector3f right = new Vector3f(front).cross(0, -1, 0).normalize(), bar = new Vector3f();
        int wood = spec.get(Dial.POLE_COLOR);
        boolean wall = face.getAxis().isHorizontal();
        Vector3f l = new Vector3f(right).mul(-w / 2 - 0.07F), r = new Vector3f(right).mul(w / 2 + 0.07F);
        if (wall) for (int s = -1; s <= 1; s += 2) { Vector3f p = new Vector3f(right).mul(s * w * 0.36F); rod(new Vector3f(face.step()).mul((float) -Point.OUT).add(p), p, 0.05F, 0x4A3A2C, light, false); }
        else {
            bar.y = -0.3F;
            for (int s = -1; s <= 1; s += 2) { Vector3f p = new Vector3f(right).mul(s * w * 0.4F); rod(new Vector3f(p).add(0, (float) Point.OUT, 0), new Vector3f(p).add(bar), 0.03F, 0xD8C9A0, light, false); }
        }
        l.add(bar); r.add(bar);
        rod(l, r, thick, wood, light, true);
        if (spec.get(Dial.KNOB) == 1) { box(l, right, Y, front, thick * 0.7F, thick * 0.85F, thick * 0.85F, GOLD, light, false); box(r, right, Y, front, thick * 0.7F, thick * 0.85F, thick * 0.85F, GOLD, light, false); }
        hangs(new Vector3f(right).mul(-w / 2).add(bar).fma(thick / 2 + 0.012F, front), new Vector3f(right).mul(w), front, h, -thick * 0.2F, wall);
    }

    /** Twisted ribbons that hang from one point. */
    private void streamer(Direction face) {
        int n = spec.get(Dial.COUNT), rows = Mth.clamp((int) (spec.blocks(Dial.HEIGHT) * (far == 0 ? 10 : far == 1 ? 5 : 2)), 3, 60);
        float w = spec.blocks(Dial.WIDTH) / 2, h = spec.blocks(Dial.HEIGHT);
        box(new Vector3f(), X, Y, Z, 0.05F, 0.05F, 0.05F, GOLD, light, false);
        use(Atlas.white());
        for (int i = 0; i < n; i++) {
            float a0 = i * 2 * PI / n + look.turn * Mth.DEG_TO_RAD, spread = n == 1 ? 0 : 0.12F + 0.05F * n, len = h * (1 - 0.12F * (i % 3));
            float ax = Mth.cos(a0) * spread, az = Mth.sin(a0) * spread;
            if (face.getAxis().isHorizontal()) { ax += face.getStepX() * spread; az += face.getStepZ() * spread; }
            float[] p = null;
            int color = spec.design(i).color();
            for (int r = 0; r <= rows; r++) {
                float k = r / (float) rows, y = len * k, tw = y * 5.2F + a0 + 0.4F * Mth.sin((float) (time * 1.1 + i));
                float out = 1 - (1 - k) * (1 - k), blow = wind * k * k * h * 0.28F, zz = wind * 0.12F * k * Mth.sin((float) (time * 2.3 - k * 4 + i * 1.7));
                float cx = ax * out + wx * blow + wz * zz, cz = az * out + wz * blow - wx * zz, dx = Mth.cos(tw) * w, dz = Mth.sin(tw) * w;
                float[] c = {cx - dx, -y, cz - dz, 0.86F + 0.14F * Mth.cos(tw * 1 + 0.6F), cx + dx, -y, cz + dz, 0.86F + 0.14F * Mth.cos(tw + 0.6F)};
                if (p != null) {
                    put(p[0], p[1], p[2], shade(color, p[3]), 0.2F, 0.2F, light);
                    put(c[0], c[1], c[2], shade(color, c[3]), 0.2F, 0.8F, light);
                    put(c[4], c[5], c[6], shade(color, c[7]), 0.8F, 0.8F, light);
                    put(p[4], p[5], p[6], shade(color, p[7]), 0.8F, 0.2F, light);
                }
                p = c;
            }
        }
    }
}
