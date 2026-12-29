package dev.skm4.tv.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which videos get one of the few browsers. Plain Java, so that tools/check.mjs can try it. Distances are squared, in blocks; times in milliseconds. */
public final class Slots<T> {
    public static final int MOST = 2;
    /** A browser stays this long after the last TV with its video went out of sight or too far. */
    public static final long LINGER = 10_000;
    /** A TV that was drawn within this time is in sight. */
    private static final long SIGHT = 600;
    /** An open browser counts as this much nearer, so that two videos at the same distance do not take turns. */
    private static final double KEEPS = 2;
    /** A browser is only started for a video that has been in sight this long without a break, and then at most one in this time: starting one costs much. */
    public static final long SETTLE = 1500, BETWEEN = 3000;
    /** The browser of a TV that was switched off or over stays this long, silent: redstone and the remote may bring it right back. */
    public static final long OFF = 5000;

    /** One video. */
    public static final class Want<T> {
        public double far;
        public boolean big;
        /** The nearest TV that shows it. */
        public T tv;
        public long seen;
        /** Since when no TV shows it any more, or 0. */
        public long off;
        private long since, from;
    }
    private final Map<String, Want<T>> all = new HashMap<>();

    /** A TV with this video is in view. */
    public void see(String key, T tv, double far, boolean big, long now) {
        Want<T> w = all.computeIfAbsent(key, k -> new Want<>());
        if (w.tv == null || now - w.seen > SIGHT) w.from = now;
        // The nearest one of the last quarter of a second counts; a big TV anywhere near makes the picture big.
        if (w.tv == null || now - w.since > 250) { w.since = now; w.far = far; w.tv = tv; w.big = big; }
        else { if (far <= w.far) { w.far = far; w.tv = tv; } w.big |= big; }
        w.seen = now;
    }
    public Want<T> get(String key) { return all.get(key); }
    public void drop(String key) { all.remove(key); }
    public void clear() { all.clear(); started = Long.MIN_VALUE / 2; }
    public List<String> keys() { return new ArrayList<>(all.keySet()); }
    private long started = Long.MIN_VALUE / 2;
    public boolean isEmpty() { return all.isEmpty(); }

    /**
     * The videos that shall have a browser now: the nearest ones in sight first, then those that are open and have only just been lost. A new one has to have been
     * in sight for a while, and only one new one is started at a time. skip: those that do not play; shy: those that did not before, they only take what is free.
     */
    public Set<String> choose(Set<String> open, Set<String> skip, Set<String> shy, long now) {
        all.values().removeIf(w -> now - w.seen > LINGER);
        List<String> seen = new ArrayList<>(), gone = new ArrayList<>();
        all.forEach((k, w) -> { if (skip.contains(k)) return; if (now - w.seen <= SIGHT && w.off == 0) seen.add(k); else if (open.contains(k)) gone.add(k); });
        seen.sort(Comparator.<String>comparingInt(k -> shy.contains(k) && !open.contains(k) ? 1 : 0).thenComparingDouble(k -> Math.sqrt(all.get(k).far) - (open.contains(k) ? KEEPS : 0)));
        gone.sort(Comparator.comparingLong(k -> -all.get(k).seen));
        Set<String> chosen = new LinkedHashSet<>();
        for (String k : seen) {
            if (chosen.size() >= MOST) break;
            if (!open.contains(k)) {
                if (now - all.get(k).from < SETTLE || now - started < BETWEEN) continue;
                started = now;
            }
            chosen.add(k);
        }
        for (String k : gone) if (chosen.size() < MOST) chosen.add(k);
        return chosen;
    }

    /** How loud a video is, 0 to 1: full up to 2 blocks, nothing from 16 on. tv: the volume of the TV in percent, the others: the sliders of the game. */
    public static float loudness(double far, int tv, float master, float records) {
        float near = (float) Math.clamp((16 - Math.sqrt(far)) / 14, 0, 1);
        return Math.clamp(tv / 100F, 0, 1) * near * near * master * records;
    }
}
