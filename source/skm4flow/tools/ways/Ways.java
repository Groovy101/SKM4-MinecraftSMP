import dev.skm4.flow.*;
import java.io.*; import java.nio.*; import java.nio.file.*; import java.util.*;

/** Tries the camera's way down on the real map, from every place where somebody can stand: the old straight one against the new ones. */
public class Ways {
    static int x0, y0, z0, X, Y, Z; static byte[] g;
    static boolean solid(double x, double y, double z) { int i = (int) Math.floor(x) - x0, j = (int) Math.floor(y) - y0, k = (int) Math.floor(z) - z0; if (i < 0 || k < 0 || i >= X || k >= Z || j >= Y) return false; if (j < 0) return true; return g[24 + (i * Z + k) * Y + j] == 1; }
    static boolean free(double ax, double ay, double az, double bx, double by, double bz) { double d = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az)); int n = Math.max(1, (int) Math.ceil(d / 0.05)); for (int i = 0; i <= n; i++) { double t = i / (double) n; if (solid(ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t)) return false; } return true; }
    static double[] look(float pitch, float yaw) { double y = Math.toRadians(yaw), p = Math.toRadians(pitch); return new double[]{-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)}; }
    static float back(double ex, double ey, double ez, double[] l, float dist) { for (double d = 0; d <= dist + 0.3; d += 0.05) if (solid(ex - l[0] * d, ey - l[1] * d, ez - l[2] * d)) return (float) Math.max(0, d - 0.3); return dist; }
    /** As in Rig, without the plants. */
    static List<Way.Spot> shots(double ex, double ey, double ez, float own) {
        record S(Way.Spot s, float v) {} List<S> all = new ArrayList<>(); float dist = 3.6F;
        for (float pitch : new float[]{9, 24, 38}) for (float off : new float[]{205, 155, 230, 130, 180, 255, 105, 280, 80}) { double[] l = look(pitch, own + off); float d = back(ex, ey, ez, l, dist); boolean legs = free(ex, ey - 1.27, ez, ex - l[0] * d, ey - l[1] * d, ez - l[2] * d); all.add(new S(new Way.Spot(own + off, pitch, d), 2 * d / dist + (legs ? 1 : 0) - pitch / 90)); }
        all.sort((a, b) -> Float.compare(b.v, a.v)); return all.stream().filter(s -> s.s.dist() > 2).limit(10).map(S::s).toList();
    }
    static boolean old(double ex, double ey, double ez, Way.Spot from, Way.Spot to) { for (int i = 0; i <= 14; i++) { float k = i / 14F, t = sm(k), ti = sm((k - .25F) / .75F); double d = Math.exp(Math.log(from.dist() + .4) * (1 - t) + Math.log(to.dist() + .4) * t) - .4; double[] l = look(from.pitch() + (to.pitch() - from.pitch()) * ti, from.yaw() + (to.yaw() - from.yaw()) * t); if (back(ex, ey, ez, l, (float) d) < d - .5) return false; } return true; }
    static float sm(float x) { x = Math.max(0, Math.min(1, x)); return x * x * x * (x * (x * 6 - 15) + 10); }
    public static void main(String[] a) throws Exception {
        g = Files.readAllBytes(Path.of(a[0])); ByteBuffer b = ByteBuffer.wrap(g).order(ByteOrder.LITTLE_ENDIAN); x0 = b.getInt(); y0 = b.getInt(); z0 = b.getInt(); X = b.getInt(); Y = b.getInt(); Z = b.getInt();
        float sky = Sight.sky(10); Random r = new Random(5); int[][] n = new int[2][10]; long time = 0, worst = 0; int tried = 0;
        List<double[]> named = new ArrayList<>();
        for (int x = -45; x <= 45; x += 2) for (int z = -120; z <= 75; z += 2) for (int y = 62; y <= 110; y++) {
            if (!solid(x, y - 1, z) || solid(x, y, z) || solid(x, y + 1, z)) continue; one(x + .5, y, z + .5, r.nextFloat() * 360, sky, n, false); }
        for (int k = 0; k < 2; k++) { int all = Arrays.stream(n[k]).limit(7).sum(); System.out.printf("%s %d places | OLD cut %d (%.0f%%) | NEW straight %d, bends %s, indoors %d (%.0f%%), from the front %d%n", k == 0 ? "open sky " : "roof over", all, n[k][8], 100. * n[k][8] / Math.max(1, all), n[k][0], Arrays.toString(Arrays.copyOfRange(n[k], 1, 5)), n[k][6], 100. * n[k][6] / Math.max(1, all), n[k][9]); }
        System.out.printf("turned and swung meanwhile: %d of %d lose their way and get the breaking picture%n", lost, asked);
        System.out.println("spawn in the pondok, seen from 8 sides:"); for (int i = 0; i < 8; i++) one(.5, 69, 64.5, i * 45, sky, null, true);
        System.out.println("last login of the owner:"); for (int i = 0; i < 4; i++) one(-2696.5 + 2710, 70.79, -1421.84 + 1464, i * 90, sky, null, true);
        System.out.printf("time of one search: average %.2f ms, worst %.2f ms (this test's own clip is much slower than the game's)%n", all / 1e6 / Math.max(1, count), max / 1e6);
    }
    static long all, max; static int count, asked, lost; static final Random T = new Random(3);
    static void one(double px, double py, double pz, float own, float sky, int[][] n, boolean say) {
        double ex = px, ey = py + 1.62, ez = pz; int top = 0; for (int y = (int) py + 2; y < y0 + Y; y++) if (solid(px, y, pz)) top = y; boolean inside = Sight.inside(10, top - ey);
        Way.Spot from = new Way.Spot(own + 60, 76, sky); List<Way.Spot> shots = shots(ex, ey, ez, own); Way.Air air = (p, q, s, t, u, v) -> free(ex + p, ey + q, ez + s, ex + t, ey + u, ez + v);
        long t0 = System.nanoTime(); Way w = shots.isEmpty() || inside ? null : Way.find(from, shots, 1, air); long t = System.nanoTime() - t0; all += t; max = Math.max(max, t); count++;
        boolean cut = !inside && (shots.isEmpty() || !old(ex, ey, ez, from, new Way.Spot(from.yaw() + wrap(shots.get(0).yaw() - from.yaw()), shots.get(0).pitch(), shots.get(0).dist())));
        // Found open, and then the camera has swung and the player has turned a little by the time it leaves: is there still a way?
        if (w != null && n != null) { asked++; float swing = 25 * (2 * T.nextFloat() - 1), turned = own + 90 * (2 * T.nextFloat() - 1); Way.Spot now = new Way.Spot(own + 60 + swing, 76, sky * .9F); boolean ok = false; for (float look : new float[]{turned, own, turned + 120, turned - 120}) { List<Way.Spot> s2 = shots(ex, ey, ez, look); if (!ok && !s2.isEmpty()) ok = Way.find(now, s2, 1, air) != null; } if (!ok) lost++; }
        if (n != null) { int[] m = n[top > 0 ? 1 : 0]; m[w == null ? 6 : w.bend()]++; if (cut) m[8]++; if (w != null && Math.abs(wrap(w.end().yaw() - own - 180)) < 60) m[9]++; }
        if (say) System.out.printf("  looks %3.0f: old %s, new %s%n", own, inside ? "indoors" : cut ? "CUT" : "ok", w == null ? "indoors" : "way " + w.bend() + ", ends at yaw " + Math.round(w.end().yaw() - own) + " pitch " + Math.round(w.end().pitch()));
    }
    static float wrap(float a) { a %= 360; return a >= 180 ? a - 360 : a < -180 ? a + 360 : a; }
}
