package dev.skm4.menu;

import dev.skm4.menu.mixin.ReloadAccessor;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * How far the loading of the game is. Its own number counts thousands of tiny tasks and says 99 percent after a few seconds, with most of the time still to come.
 * Here the real parts count (every part is first prepared and then put in place), and each part is as long as it took on this computer the last time.
 * Inside a long part the bar goes on with the clock. It is an estimate from the last start, and it is full only when the loading is really done.
 */
final class Progress {
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("skm4menu-times.txt");
    /** Per kind of loading (0 start of the game, 1 later): seconds, then pairs of parts done (0..1) and time gone (0..1). */
    private static final double[][] KNOWN = new double[2][];
    /** Until this computer has a time of its own: measured on the computer the pack is made on. */
    private static final double[][] USUAL = {
        {77.4, .235, .001, .49, .015, .5, .09, .58, .79, .595, .798, .6, .805, .615, .807},
        {70.1, .26, .02, .338, .035, .426, .043, .48, .048, .49, .09, .495, .134, .564, .897, .578, .9}};
    private static boolean read;

    private final int kind;
    private final boolean own;
    private final double[] plan;
    private final long began = System.nanoTime();
    private final List<double[]> seen = new ArrayList<>();
    private double parts = -1, partsAt, shown;
    private boolean over;
    private ReloadInstance inner;

    Progress(boolean again) {
        kind = again ? 1 : 0;
        if (!read) { read = true; read(); }
        own = KNOWN[kind] != null;
        plan = own ? KNOWN[kind] : USUAL[kind];
    }

    /** 0..1 */
    double at(ReloadInstance r) {
        if (!(inner instanceof ReloadAccessor)) inner = unwrap(r);
        double now = (System.nanoTime() - began) / 1e9, done = Math.max(0, parts);
        if (inner instanceof ReloadAccessor a && a.skm4menu$all() > 0) {
            double all = a.skm4menu$all();
            done = Math.max(done, (all - a.skm4menu$preparing().size() + Math.min(all, a.skm4menu$finished())) / (2 * all));
        } else if (inner != null) return shown = Math.max(shown, r.getActualProgress());
        if (done > parts) { parts = done; partsAt = now; seen.add(new double[] {done, now}); }
        double from = time(done, false), to = time(done, true), part = Math.max(.1, (to - from) * plan[0]), late = now - partsAt - part;
        // a part that takes longer than the last time: go on at half speed, the bar must not look dead
        double at = from + (to - from) * Math.min(1, (now - partsAt) / part) + Math.max(0, late) / plan[0] / 2;
        return shown = Math.max(shown, Math.min(.97, at));
    }

    /** Moonlight puts its own object around the loading: the real one is in a field of it, but only when Moonlight's own part is done. Null: not there yet. */
    private static ReloadInstance unwrap(ReloadInstance r) {
        ReloadInstance at = r;
        for (int depth = 0; depth < 4 && !(at instanceof ReloadAccessor); depth++) {
            ReloadInstance next = null;
            boolean later = false;
            for (Class<?> c = at.getClass(); c != null && next == null; c = c.getSuperclass()) for (var f : c.getDeclaredFields()) {
                if (f.getType().isPrimitive() || java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(at);
                    if (v instanceof java.util.concurrent.CompletableFuture<?> w) { if (!w.isDone()) later = true; else if (!w.isCompletedExceptionally()) v = w.getNow(null); }
                    if (v instanceof ReloadInstance i && i != at) { next = i; break; }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    SKM4Menu.LOG.debug("[SKM4 Menu] Could not look into {}", c, e);
                }
            }
            if (next == null) return later ? null : r;
            at = next;
        }
        return at;
    }

    boolean again() { return kind == 1; }

    /** Whole seconds that are left, or -1 if this computer has not been measured yet. */
    int left() { return own ? (int) Math.ceil((1 - shown) * plan[0]) : -1; }

    /** Time at which so many parts were done, or at which the next one was. */
    private double time(double done, boolean next) {
        double t = 0;
        for (int i = 1; i < plan.length; i += 2) {
            if (plan[i] > done + 1e-6) return next ? plan[i + 1] : t;
            t = plan[i + 1];
        }
        return next ? 1 : t;
    }

    void finish() {
        if (over) return;
        over = true;
        double all = (System.nanoTime() - began) / 1e9;
        SKM4Menu.LOG.info("[SKM4 Menu] Loading took {} s in {} steps", Math.round(all * 10) / 10., seen.size());
        if (seen.size() < 3 || all < 3) return;
        List<Double> out = new ArrayList<>(List.of(all));
        double last = -1;
        for (double[] p : seen) if (p[1] / all - last > .004 || p == seen.getLast()) { out.add(p[0]); out.add(last = p[1] / all); }
        KNOWN[kind] = out.stream().mapToDouble(Double::doubleValue).toArray();
        net.minecraft.Util.ioPool().execute(Progress::write);
    }

    private static void read() {
        try {
            if (!Files.exists(FILE)) return;
            int i = 0;
            for (String line : Files.readAllLines(FILE)) {
                if (line.startsWith("#") || i > 1) continue;
                double[] v = line.isBlank() ? null : Arrays.stream(line.trim().split(" ")).mapToDouble(Double::parseDouble).toArray();
                boolean good = v != null && v.length > 6 && v.length % 2 == 1 && v[0] > 0;
                for (int k = 3; good && k < v.length; k++) good = v[k] >= v[k - 2] && v[k] <= 1.0001;
                KNOWN[i++] = good ? v : null;
            }
        } catch (IOException | RuntimeException e) {
            SKM4Menu.LOG.debug("[SKM4 Menu] Could not read {}", FILE, e);
        }
    }

    private static synchronized void write() {
        try {
            List<String> out = new ArrayList<>(List.of("# How long loading took the last time, for the bar. Made by SKM4 Menu, can be deleted."));
            for (double[] v : KNOWN) out.add(v == null ? "" : String.join(" ", Arrays.stream(v).mapToObj(d -> String.format(Locale.ROOT, "%.3f", d)).toList()));
            Files.write(FILE, out);
        } catch (IOException e) {
            SKM4Menu.LOG.debug("[SKM4 Menu] Could not write {}", FILE, e);
        }
    }
}
