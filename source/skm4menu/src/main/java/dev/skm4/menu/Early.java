package dev.skm4.menu;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;

/** Reads from Drippy's first window how far its animation is, so that the pair goes on from there without a jump. If that does not work, nothing is lost but the smooth change. */
final class Early {
    private static final String HOME = "de.keksuccino.drippyloadingscreen.earlywindow";
    private static Object playback;
    static String why = "";

    private Early() {}

    /** While the first window is still there. */
    static void look() {
        if (playback != null) return;
        try {
            Field f = Class.forName("net.neoforged.fml.loading.ImmediateWindowHandler").getDeclaredField("provider");
            f.setAccessible(true);
            Object from = f.get(null);
            why = "window is " + from;
            if (from == null) return;
            Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
            ArrayDeque<Object> next = new ArrayDeque<>(List.of(from));
            while (!next.isEmpty() && seen.size() < 4000) {
                Object o = next.poll();
                if (o == null || !seen.add(o)) continue;
                if (o.getClass().getSimpleName().equals("AnimationPlayback")) {
                    // the bar and other small pictures have playbacks too, but only one frame
                    if (((long[]) get(o, "frameDurationsNanos")).length > 100) { playback = o; return; }
                    continue;
                }
                if (o instanceof Map<?, ?> m) { next.addAll(m.values().stream().filter(Objects::nonNull).toList()); continue; }
                if (o instanceof Collection<?> c) { next.addAll(c.stream().filter(Objects::nonNull).toList()); continue; }
                if (o instanceof Optional<?> p) { p.ifPresent(next::add); continue; }
                if (o instanceof java.util.concurrent.atomic.AtomicReference<?> r) { if (r.get() != null) next.add(r.get()); continue; }
                if (o instanceof Object[] a) { for (Object q : a) if (q != null) next.add(q); continue; }
                if (o != from && !o.getClass().getName().startsWith(HOME)) continue;   // another mod may have put itself around the window
                for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) for (Field q : c.getDeclaredFields()) {
                    if (q.getType().isPrimitive() || Modifier.isStatic(q.getModifiers())) continue;
                    q.setAccessible(true);
                    Object v = q.get(o);
                    if (v != null) next.add(v);
                }
            }
            why += ", no animation in " + seen.size() + " objects";
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            why = e.toString();
            SKM4Menu.LOG.debug("[SKM4 Menu] The first window does not say where it is", e);
        }
    }

    private static Object get(Object o, String name) throws ReflectiveOperationException { Field f = o.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(o); }

    /** Seconds since the start of the present round of the animation, or -1. */
    static double seconds() {
        look();
        if (playback == null) return -1;
        try {
            long[] all = (long[]) get(playback, "frameDurationsNanos");
            int at = (int) get(playback, "frameIndex");
            long t = 0;
            for (int i = 0; i < at && i < all.length; i++) t += all[i];
            return (t + Math.max(0, System.nanoTime() - (long) get(playback, "frameStartedAtNanos"))) / 1e9;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }
}
