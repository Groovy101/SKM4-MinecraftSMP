package dev.skm4.menu.stage;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Finds every moment at which Mona or Melly passes through a block, a door, the flag pole or each other. Uses the real boxes of the figures
 * (with the outer layer of the skin) and the real faces of the blocks. No window, no game: bench/run.sh -c clip [scene...] [gap=metres] [every=seconds] [fps=pictures] [all]
 * Scenes: loop (loading screen, first window and menu), join (every way out of the loop, stairs, hall), sent (thrown out). Without a name: all.
 * fps: pictures a second (120). every: seconds between two tries of the way out (0.25). gap: also names everything that comes closer than this. all: every line, not only the worst 40. Ends with 1 if anything was found.
 */
public final class Clip {
    private static double DT = 1 / 120.;
    /** The sole is allowed to touch the ground: the outer layer of the skin is a quarter pixel (1.6 cm) thick. */
    private static final double GROUND = .03, FREE = .002;
    private static final String[] WHO = {"Mona", "Melly"}, PART = {"body", "head", "right arm", "left arm", "right leg", "left leg"};

    /** A convex shape: its corners and the directions in which it can be told apart from another one. */
    private static final class Shape {
        final double[][] p, n, e;
        final double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
        Shape(double[][] p, double[][] n, double[][] e) {
            this.p = p; this.n = n; this.e = e;
            for (double[] a : p) for (int q = 0; q < 3; q++) { lo[q] = Math.min(lo[q], a[q]); hi[q] = Math.max(hi[q], a[q]); }
        }
    }

    private static final class Hit {
        String scene, who, part, what;
        double from, to, worst, at;
        double[] place;
    }

    private static double gap;
    private static final ThreadLocal<Map<String, Hit>> open = ThreadLocal.withInitial(HashMap::new);
    private static final List<Hit> hits = Collections.synchronizedList(new ArrayList<>());
    private static final Set<String> unknown = Collections.synchronizedSet(new TreeSet<>());
    private static Blocks yard, hall;
    private static Kind[] yardKinds, hallKinds;
    private static final Map<Kind, List<Shape>> shapes = Collections.synchronizedMap(new IdentityHashMap<>());

    /* ---------- reading what the show keeps to itself ---------- */

    private static final Map<String, Field> fields = new java.util.concurrent.ConcurrentHashMap<>();
    private static Object get(Object o, String name) {
        try {
            Field f = fields.get(o.getClass().getName() + name);
            if (f == null) { f = o.getClass().getDeclaredField(name); f.setAccessible(true); fields.put(o.getClass().getName() + name, f); }
            return f.get(o);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    private static double num(Object o, String name) { return ((Number) get(o, name)).doubleValue(); }

    /* ---------- shapes ---------- */

    private static double[] v(Vector3f a) { return new double[] {a.x, a.y, a.z}; }
    private static double[] sub(double[] a, double[] b) { return new double[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
    private static double[] cross(double[] a, double[] b) { return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]}; }
    private static double[] unit(double[] a) { double l = Math.sqrt(dot(a, a)); return l < 1e-9 ? null : new double[] {a[0] / l, a[1] / l, a[2] / l}; }

    /** A box in the space of m, grown by g metres. */
    private static Shape box(Matrix4f m, double x1, double y1, double z1, double x2, double y2, double z2, double g) {
        double[][] ax = new double[3][];
        Vector3f o = new Vector3f();
        double[] len = new double[3];
        for (int q = 0; q < 3; q++) {
            m.getColumn(q, o);
            len[q] = o.length();
            ax[q] = unit(v(o));
        }
        double[] a = {x1 - g / len[0], y1 - g / len[1], z1 - g / len[2]}, b = {x2 + g / len[0], y2 + g / len[1], z2 + g / len[2]};
        double[][] p = new double[8][];
        for (int i = 0; i < 8; i++) p[i] = v(m.transformPosition(o.set((float) ((i & 1) == 0 ? a[0] : b[0]), (float) ((i & 2) == 0 ? a[1] : b[1]), (float) ((i & 4) == 0 ? a[2] : b[2]))));
        return new Shape(p, ax, ax);
    }

    private static Shape face(double[][] p) {
        double[] a = unit(sub(p[1], p[0])), b = unit(sub(p[2], p[1]));
        if (a == null || b == null) return null;
        double[] n = unit(cross(a, b));
        return n == null ? null : new Shape(p, new double[][] {n, a, b}, new double[][] {a, b});
    }

    /** What stands in the way in the cell of this block, seen from the corner of the cell. */
    private static List<Shape> shape(Kind k) {
        return shapes.computeIfAbsent(k, q -> {
            List<Shape> l = new ArrayList<>();
            if (q == Kind.AIR || q.plant == 2 || Kind.id(q.state).endsWith(":air")) return l;
            if (q.solid || q.faces.length == 0) {
                if (q.faces.length == 0) unknown.add(q.state);
                l.add(box(new Matrix4f(), 0, 0, 0, 1, 1, 1, 0));
                return l;
            }
            for (Kind.Face f : q.faces) { Shape s = face(corners(f, null)); if (s != null) l.add(s); }
            return l;
        });
    }

    private static double[][] corners(Kind.Face f, Matrix4f m) {
        double[][] p = new double[4][];
        for (int i = 0; i < 4; i++) { Vector3f o = new Vector3f(f.p()[i * 3], f.p()[i * 3 + 1], f.p()[i * 3 + 2]); if (m != null) m.transformPosition(o); p[i] = v(o); }
        return p;
    }

    /** How deep two shapes are in each other, in metres, or 0. b is moved by (dx, dy, dz). */
    private static double depth(Shape a, Shape b, double dx, double dy, double dz) {
        double[] d = {dx, dy, dz};
        for (int q = 0; q < 3; q++) if (a.lo[q] >= b.hi[q] + d[q] || b.lo[q] + d[q] >= a.hi[q]) return 0;
        double best = 1e9;
        for (double[] n : a.n) if ((best = Math.min(best, over(a, b, n, d))) <= 0) return 0;
        for (double[] n : b.n) if ((best = Math.min(best, over(a, b, n, d))) <= 0) return 0;
        for (double[] e : a.e) for (double[] f : b.e) {
            double[] n = unit(cross(e, f));
            if (n != null && (best = Math.min(best, over(a, b, n, d))) <= 0) return 0;
        }
        return best;
    }

    private static double over(Shape a, Shape b, double[] n, double[] d) {
        double a1 = 1e9, a2 = -1e9, b1 = 1e9, b2 = -1e9, s = dot(n, d);
        for (double[] p : a.p) { double k = dot(p, n); a1 = Math.min(a1, k); a2 = Math.max(a2, k); }
        for (double[] p : b.p) { double k = dot(p, n) + s; b1 = Math.min(b1, k); b2 = Math.max(b2, k); }
        return Math.min(a2 - b1, b2 - a1);
    }

    /* ---------- one picture ---------- */

    private static void look(Show show, String scene, double t) {
        Rig[] rig = (Rig[]) get(show, "rig");
        if (rig[0].root.pos.y < -5 && rig[1].root.pos.y < -5) return;   // not on the stage yet
        double sent = num(show, "sentAt"), angle = num(show, "doorAngle");
        Shape[][] body = new Shape[2][], real = new Shape[2][];
        for (int i = 0; i < 2; i++) {
            Object[] parts = (Object[]) get(rig[i], "parts");
            body[i] = new Shape[parts.length];
            real[i] = new Shape[parts.length];
            for (int k = 0; k < parts.length; k++) {
                Object p = parts[k];
                double x = num(p, "w") / 2 + num(p, "grow"), y = num(p, "h"), z = num(p, "d") / 2 + num(p, "grow"), g = num(p, "grow");
                Matrix4f m = ((Rig.Node) get(p, "at")).world;
                body[i][k] = box(m, -x, -y - g, -z, x, g, z, gap);
                real[i][k] = gap == 0 ? body[i][k] : box(m, -x, -y - g, -z, x, g, z, 0);
            }
        }
        // the slice of pizza as one flat box. A hand holds it, so it is only looked at against the blocks and the body and head of the other one
        Vector3f at = (Vector3f) get(show, "pizza");
        Matrix4f pm = new Matrix4f().translation(at).rotateY((float) num(show, "pizzaYaw"));
        if (sent >= 0) pm.rotateX((float) num(show, "pizzaRoll")); else pm.rotateZ((float) num(show, "pizzaRoll"));
        Shape[] slice = slice(pm.scale(.054f));
        List<Shape> doors = doors(angle);
        Matrix4f id = new Matrix4f();
        Shape pole = box(id, 18.64, 0, 1.44, 18.76, 8.44, 1.56, 0);
        for (int i = 0; i < 2; i++) for (int k = 0; k < body[i].length; k++) {
            solid(show, scene, t, WHO[i], PART[k], body[i][k], real[i][k], k > 3);
            for (Shape d : doors) note(scene, t, WHO[i], PART[k], "school door", depth(body[i][k], d, 0, 0, 0), body[i][k], FREE);
            note(scene, t, WHO[i], PART[k], "flag pole", depth(body[i][k], pole, 0, 0, 0), body[i][k], FREE);
        }
        for (Shape piece : slice) { solid(show, scene, t, "Slice", "pizza", piece, piece, sent >= 0); for (Shape d : doors) note(scene, t, "Slice", "pizza", "school door", depth(piece, d, 0, 0, 0), piece, FREE); }
        for (int k = 0; k < 6; k++) for (int q = 0; q < 6; q++) note(scene, t, "Mona", PART[k], "Melly's " + PART[q], depth(real[0][k], real[1][q], 0, 0, 0), real[0][k], FREE);
        for (int i = 0; i < 2; i++) for (int k = 0; k < 2; k++) for (Shape piece : slice) note(scene, t, WHO[i], PART[k], "slice of pizza", depth(real[i][k], piece, 0, 0, 0), real[i][k], FREE);
    }

    /** The crust as a box, the rest as a wedge that ends in the tip. */
    private static Shape[] slice(Matrix4f m) {
        double[][] p = new double[8][];
        for (int i = 0; i < 8; i++) { double w = (i & 2) == 0 ? 4.5 : .5; p[i] = v(m.transformPosition(new Vector3f((float) ((i & 1) == 0 ? -w : w), (i & 2) == 0 ? 1.5f : 12.5f, (i & 4) == 0 ? -1.1f : 1.1f))); }
        double[] up1 = unit(sub(p[2], p[0])), up2 = unit(sub(p[3], p[1])), x = unit(sub(p[1], p[0])), z = unit(sub(p[4], p[0])), y = unit(cross(z, x));
        return new Shape[] {box(m, -5.5, -.5, -1.2, 5.5, 1.5, 1.2, 0), new Shape(p, new double[][] {z, y, cross(up1, z), cross(up2, z)}, new double[][] {x, z, up1, up2})};
    }

    private static List<Shape> doors(double angle) {
        List<Shape> l = new ArrayList<>();
        List<String> s = Props.states();
        for (int k = 0; k < 2; k++) for (int y = 0; y < 3; y++) {
            Matrix4f m = new Matrix4f().translation(k == 0 ? 12 : 14, 0, -.78f).rotateY((float) (k == 0 ? angle : -angle)).translate(k == 0 ? 0 : -1, y, -.906f);
            for (Kind.Face f : kinds.of(s.get(2 + (y == 0 ? 0 : 2) + k)).faces) { Shape q = face(corners(f, m)); if (q != null) l.add(q); }
        }
        return l;
    }

    /** One part against the blocks around it. */
    private static void solid(Show show, String scene, double t, String who, String part, Shape s, Shape real, boolean foot) {
        cells(show, scene, t, who, part, s, real, foot, yard, yardKinds, false);
        if (show.inside) cells(show, scene, t, who, part, s, real, foot, hall, hallKinds, true);
    }

    private static void cells(Show show, String scene, double t, String who, String part, Shape s, Shape real, boolean foot, Blocks b, Kind[] kinds, boolean ring) {
        for (int y = (int) Math.floor(s.lo[1]) - 1; y <= Math.floor(s.hi[1]); y++) for (int z = (int) Math.floor(s.lo[2]) - 1; z <= Math.floor(s.hi[2]) + 1; z++) for (int x = (int) Math.floor(s.lo[0]) - 1; x <= Math.floor(s.hi[0]) + 1; x++) {
            // in the tower the hall takes the place of the main building, as in Stage
            if (!ring && show.inside && x < 9 && z >= -22) continue;
            int cx = x - b.ox, cy = y - b.oy, cz = z - b.oz;
            if (ring && x > 8) continue;
            if (ring) cx = Math.floorMod(cx, b.dx);
            if (!b.inside(cx, cy, cz)) continue;
            Kind k = kinds[b.cells[b.at(cx, cy, cz)]];
            for (Shape q : shape(k)) {
                double d = depth(s, q, x, y, z);
                if (d <= 0) continue;
                // the ground is what a foot stands on: nothing to do with the gap, and the skin may sink into it a little
                boolean under = y + q.hi[1] <= real.lo[1] + .12;
                if (under) { d = depth(real, q, x, y, z); if (d <= 0) continue; }
                String id = Kind.id(k.state);
                note(scene, t, who, part, (under ? "ground: " : "") + id.substring(id.indexOf(':') + 1) + " (" + (ring ? Math.floorMod(x - b.ox, b.dx) + b.ox : x) + "," + y + "," + z + ")", d, s, under && foot ? GROUND : FREE);
            }
        }
    }

    private static void note(String scene, double t, String who, String part, String what, double depth, Shape s, double free) {
        if (depth <= free) return;
        String key = scene + who + part + what;
        Hit h = open.get().get(key);
        if (h == null || t - h.to > .1) {
            h = new Hit();
            h.scene = scene; h.who = who; h.part = part; h.what = what; h.from = t;
            open.get().put(key, h);
            hits.add(h);
        }
        h.to = t;
        if (depth > h.worst) { h.worst = depth; h.at = t; h.place = new double[] {(s.lo[0] + s.hi[0]) / 2, (s.lo[1] + s.hi[1]) / 2, (s.lo[2] + s.hi[2]) / 2}; }
    }

    private static Kind.Source kinds;

    private static Kind[] of(Blocks b) { Kind[] k = new Kind[b.palette.length]; for (int i = 0; i < k.length; i++) k[i] = kinds.of(b.palette[i]); return k; }

    public static void main(String[] a) throws Exception {
        List<String> want = new ArrayList<>();
        boolean all = false;
        double every = .25;
        for (String s : a) if (s.startsWith("gap=")) gap = Double.parseDouble(s.substring(4)); else if (s.startsWith("fps=")) DT = 1 / Double.parseDouble(s.substring(4)); else if (s.startsWith("every=")) every = Double.parseDouble(s.substring(6)); else if (s.equals("all")) all = true; else want.add(s);
        if (want.isEmpty()) want = List.of("loop", "join", "sent");
        Class<?> bench = Class.forName("Bench");
        bench.getMethod("kinds").invoke(null);
        @SuppressWarnings("unchecked") Map<String, Kind> map = (Map<String, Kind>) bench.getField("kinds").get(null);
        kinds = s -> { Kind k = map.get(s); if (k == null) throw new IllegalStateException("no kind: " + s + ", run tools/set-export.js"); return k; };
        Path set = Path.of("src/main/resources/assets/skm4menu/set");
        yard = Blocks.read(Files.newInputStream(set.resolve("yard.set"))); yardKinds = of(yard);
        hall = Blocks.read(Files.newInputStream(set.resolve("hall.set"))); hallKinds = of(hall);
        java.util.concurrent.atomic.LongAdder pictures = new java.util.concurrent.atomic.LongAdder();
        List<Runnable> work = new ArrayList<>();
        if (want.contains("loop")) work.add(() -> {
            Show s = new Show();
            s.cut(Show.Place.LOADING);
            s.clock = 32; s.update(0);
            for (int i = 0; i < 16 / DT; i++, pictures.increment()) { look(s, "loop", i * DT); s.update(DT); }
        });
        if (want.contains("join")) for (int n = 0; n < 16 / every; n++) {
            double at = n * every;
            work.add(() -> {
            Show s = new Show();
            s.clock = 32 + at; s.update(0);
            s.go(Show.Place.JOIN);
            // a whole round of the chase in the hall on top of the way there
            for (int i = 0; i < 32 / DT; i++, pictures.increment()) { s.update(DT); look(s, "join at %.2f".formatted(at), i * DT); }
            });
        }
        if (want.contains("sent")) work.add(() -> {
            Show s = new Show();
            s.cut(Show.Place.SENT); s.update(0);
            for (int i = 0; i < 12 / DT; i++, pictures.increment()) { look(s, "sent", i * DT); s.update(DT); }
        });
        // half of the processor, so that a game beside it keeps running
        var pool = java.util.concurrent.Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors() / 2));
        List<java.util.concurrent.Future<?>> all2 = new ArrayList<>();
        for (Runnable r : work) all2.add(pool.submit(r));
        for (var f : all2) f.get();
        pool.shutdown();
        report(all);
        System.out.printf("%d pictures looked at, %d overlaps%s%n", pictures.sum(), hits.size(), gap > 0 ? " (with a gap of " + gap + " m)" : "");
        for (String s : unknown) System.out.println("no faces known, taken as a full block: " + s);
        if (!hits.isEmpty()) System.exit(1);
    }

    private static void report(boolean all) {
        // the 64 ways out share the stairs and the hall: one line for each kind of overlap, with the worst case
        Map<String, List<Hit>> groups = new LinkedHashMap<>();
        for (Hit h : hits) groups.computeIfAbsent(all ? h.scene + h.from + h.who + h.part + h.what : h.scene.split(" ")[0] + h.who + h.part + h.what, k -> new ArrayList<>()).add(h);
        List<List<Hit>> l = new ArrayList<>(groups.values());
        Comparator<Hit> deep = Comparator.comparingDouble(h -> -h.worst);
        for (List<Hit> g : l) g.sort(deep);
        l.sort((x, y) -> deep.compare(x.get(0), y.get(0)));
        System.out.println("  deep  times  worst at        scene          who    part        through                                   place of the part");
        int n = 0;
        for (List<Hit> g : l) {
            if (!all && ++n > 40) { System.out.println("  ... and " + (l.size() - 40) + " more kinds, see them with: all"); break; }
            Hit h = g.get(0);
            System.out.printf(Locale.ROOT, "%5.1f cm %4d  %5.2f (%5.2f-%5.2f) %-14s %-6s %-10s  %-42s %.2f %.2f %.2f%n", h.worst * 100, g.size(), h.at, h.from, h.to, h.scene, h.who, h.part, h.what, h.place[0], h.place[1], h.place[2]);
        }
    }
}
