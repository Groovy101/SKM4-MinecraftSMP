package dev.skm4.flags.client;

import dev.skm4.flags.Curve;
import dev.skm4.flags.Design;
import dev.skm4.flags.Dial;
import dev.skm4.flags.Kind;
import dev.skm4.flags.Layer;
import dev.skm4.flags.Point;
import dev.skm4.flags.Spec;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** What can be worked out once for a piece: where every flag of a line hangs and which picture it gets. All places are seen from the first point. */
public final class Look {
    /** One thing on a line. left, right: the ends of its upper edge, down: where it hangs, out: towards whoever sees its front, sway: how much it moves with the cord. */
    static final class Bit {
        final Vector3f left, right, down, out;
        float sway;
        int light, stretch;
        Design front, back;
        Atlas.Slot f, b;
        int seed;
        Bit(Vector3f l, Vector3f r, Vector3f d, Vector3f o) { left = l; right = r; down = d; out = o; }
    }
    static final class Stretch {
        Vec3 a, b;
        double sag, length;
        /** Sideways, for the sway of the cord. */
        final Vector3f side = new Vector3f();
        /** Lengths along the hanging cord, at even steps of u. */
        final double[] along = new double[33];
        final Vector3f[] cord;
        int[] light;
        Stretch(Vec3 a, Vec3 b, int slack) {
            this.a = a; this.b = b;
            sag = Curve.sag(a, b, slack);
            Vec3 p = a;
            for (int i = 1; i <= 32; i++) { Vec3 q = Curve.at(a, b, sag, i / 32.0); along[i] = along[i - 1] + p.distanceTo(q); p = q; }
            length = along[32];
            double h = Math.hypot(b.x - a.x, b.z - a.z);
            if (h > 1e-3) side.set((float) (-(b.z - a.z) / h), 0, (float) ((b.x - a.x) / h)); else side.set(1, 0, 0);
            int n = Mth.clamp((int) Math.ceil(length / 0.6), sag < 0.02 ? 1 : 4, 64);
            cord = new Vector3f[n + 1];
            for (int i = 0; i <= n; i++) cord[i] = Curve.at(a, b, sag, i / (double) n).toVector3f();
            light = new int[n + 1];
        }
        /** From a length along the cord to u. */
        double u(double s) {
            if (s <= 0) return length < 1e-6 ? 0 : s / length;
            if (s >= length) return 1 + (s - length) / Math.max(1e-6, length);
            int i = 1;
            while (along[i] < s) i++;
            return (i - 1 + (s - along[i - 1]) / Math.max(1e-9, along[i] - along[i - 1])) / 32;
        }
        Vec3 at(double s) { return Curve.at(a, b, sag, u(s)); }
    }

    public final Spec spec;
    final List<Point> points;
    final float turn;
    final List<Stretch> stretches = new ArrayList<>();
    final List<Bit> bits = new ArrayList<>();
    double length;
    long lit = -1000;
    int light;
    float open = 1;
    int age = -1;
    boolean complete;
    int seed;

    public Look(Spec spec, List<Point> points, float turn, int seed) {
        this.spec = spec;
        this.points = points;
        this.turn = turn;
        this.seed = seed;
        if (!spec.kind().line) return;
        int slack = spec.get(Dial.SLACK);
        for (int i = 1; i < points.size(); i++) { Stretch s = new Stretch(points.get(i - 1).at(), points.get(i).at(), slack); stretches.add(s); length += s.length; }
        if (spec.kind() != Kind.WIDE && spec.kind() != Kind.CORD) spread();
        if (spec.kind() == Kind.LETTERS) write();
    }

    /** The same light everywhere, for items, the preview and the designer. */
    Look lit(int l) {
        light = l;
        for (Stretch s : stretches) java.util.Arrays.fill(s.light, l);
        for (Bit b : bits) b.light = l;
        return this;
    }

    /** Hangs the flags along the cord, with the same gap everywhere and the same room at both ends. */
    private void spread() {
        Kind k = spec.kind();
        double w = spec.blocks(Dial.WIDTH), gap = k == Kind.CHAIN ? -w * 0.3 : spec.blocks(Dial.GAP);
        for (int j = 0; j < stretches.size(); j++) {
            Stretch s = stretches.get(j);
            boolean steep = Math.abs(s.b.y - s.a.y) > 0.94 * s.a.distanceTo(s.b), up = steep && k == Kind.LETTERS;
            // Letters on an upright cord stand under each other, so there they need their height.
            double each = up ? spec.blocks(Dial.HEIGHT) : w, room = s.length - (k == Kind.CHAIN ? 0 : 0.12);
            int n = (int) Math.floor((room + gap + 1e-4) / (each + gap));
            if (n < 1 && room > each * 0.5) n = 1;
            if (n < 1) continue;
            n = Math.min(n, 600);
            double step = n == 1 ? 0 : Math.min((room - each) / (n - 1), (each + gap) * 1.6), from = (s.length - step * (n - 1)) / 2;
            for (int i = 0; i < n; i++) {
                double m = from + step * i;
                Bit b;
                if (up) {
                    boolean top = s.a.y > s.b.y;
                    Vector3f p = s.at(top ? m : s.length - m).toVector3f().add(0, (float) each / 2, 0), o = outward(points.get(top ? j : j + 1), s), x = new Vector3f(o).cross(0, -1, 0).normalize();
                    b = new Bit(new Vector3f(x).mul((float) -w / 2).add(p), new Vector3f(x).mul((float) w / 2).add(p), new Vector3f(0, -1, 0), o);
                    p.fma(0, x);
                    b.left.fma(0.03F, o); b.right.fma(0.03F, o);
                } else {
                    Vector3f l = s.at(m - w / 2).toVector3f(), r = s.at(m + w / 2).toVector3f(), t = new Vector3f(r).sub(l).normalize(), d = down(t, points.get(j), s);
                    b = new Bit(l, r, d, new Vector3f(d).cross(t).normalize());
                }
                double u = Mth.clamp(s.u(m), 0, 1);
                b.sway = (float) (4 * u * (1 - u));
                b.stretch = j;
                b.seed = bits.size();
                b.front = b.back = spec.design(bits.size());
                bits.add(b);
            }
        }
    }

    /** Where the front of an upright line looks: away from the wall, or if there is none across the line. */
    private static Vector3f outward(Point p, Stretch s) {
        if (p.face().getAxis().isHorizontal() && !p.at().equals(p.held())) return p.face().step();
        return new Vector3f(s.side);
    }

    /** Which way a flag hangs from a cord with this direction. On a level cord straight down; the steeper the cord, the more it stands off from it. */
    static Vector3f down(Vector3f t, Point p, Stretch s) {
        float steep = Math.abs(t.y);
        if (steep < 0.45F) return new Vector3f(0, -1, 0);
        Vector3f off;
        if (steep > 0.985F) {
            off = p.face().getAxis().isHorizontal() ? p.face().getClockWise().step() : new Vector3f(s.side);
        } else off = new Vector3f(0, -1, 0).fma(t.y, t).normalize();
        float k = Mth.clamp((steep - 0.45F) / 0.4F, 0, 1);
        k = k * k * (3 - 2 * k);
        return new Vector3f(0, -1, 0).lerp(off, k).normalize();
    }

    /** Puts the letters on the flags. The back of a flag shows the letter that belongs there for whoever stands behind the line. */
    private void write() {
        int[] word = spec.word().codePoints().toArray();
        int n = bits.size();
        if (n == 0 || word.length == 0) return;
        int fill = spec.get(Dial.FILL);
        int[] text = new int[n];
        if (fill == 2) for (int i = 0; i < n; i++) { int k = i % (word.length + 1); text[i] = k < word.length ? word[k] : ' '; }
        else { int from = Math.max(0, (n - word.length) / 2); for (int i = 0; i < n; i++) text[i] = i >= from && i - from < word.length ? word[i - from] : fill == 1 ? -1 : ' '; }
        List<Bit> keep = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Bit b = bits.get(i);
            if (text[i] < 0) continue;
            Design d = b.front;
            boolean stands = b.down.y < -0.999F && Math.abs(b.left.y - b.right.y) < 1e-4 && stretches.get(b.stretch).a.distanceTo(stretches.get(b.stretch).b) * 0.94 < Math.abs(stretches.get(b.stretch).a.y - stretches.get(b.stretch).b.y);
            // Read from top to bottom an upright line is the same from both sides.
            b.front = lettered(d, text[i]);
            b.back = lettered(d, text[stands ? i : n - 1 - i] < 0 ? ' ' : text[stands ? i : n - 1 - i]);
            keep.add(b);
        }
        if (fill == 1) { bits.clear(); bits.addAll(keep); }
    }

    private Design lettered(Design d, int c) {
        if (c == ' ') return d;
        int ink = spec.get(Dial.INK);
        if (ink < 0) ink = Painter.light(d.color()) > 0.55F ? 0x4A1018 : 0xFFF3D6;
        int y = switch (d.outline()) { case TRIANGLE, HALF -> 34; case SWALLOWTAIL, POINT, FRINGE, SCALLOP, ZIGZAG, NOTCH, PENNANT -> 42; default -> 50; };
        return d.plus(Layer.of(Layer.Type.TEXT, Character.toString(c), ink).with(Dial.Y, y).with(Dial.SIZE, y == 34 ? 46 : y == 42 ? 58 : 66).with(Dial.OUTLINE, spec.get(Dial.OUTLINE)));
    }

    /** Fetches the pictures. Those that are not painted yet are tried again in the next frame. */
    void fetch() {
        if (complete && age == Atlas.age) return;
        if (age != Atlas.age) for (Bit b : bits) b.f = b.b = null;
        age = Atlas.age;
        complete = true;
        if (!spec.kind().cloth()) return;
        int w = spec.get(Dial.WIDTH), h = spec.get(Dial.HEIGHT);
        for (Bit b : bits) {
            if (b.f == null) b.f = Atlas.get(b.front, w, h, false, false);
            if (b.b == null) b.b = Atlas.get(b.back, w, h, false, true);
            if (b.f == null || b.b == null) complete = false;
        }
        if (age != Atlas.age) complete = false;
    }

    /** How large the cloth of a wide banner or a single piece is, in sixteenths. */
    int wide() {
        if (spec.kind() != Kind.WIDE) return spec.get(Dial.WIDTH);
        // Not to the sixteenth: banners of about the same length share a picture, and aiming does not paint a new one in every frame.
        int w = (int) Math.round(length * 16), step = w < 48 ? 1 : w < 128 ? 4 : w < 512 ? 8 : 16;
        return Math.max(4, Math.round(w / (float) step) * step);
    }

    static Direction face(Look l) { return l.points.isEmpty() ? Direction.UP : l.points.getFirst().face(); }
}
