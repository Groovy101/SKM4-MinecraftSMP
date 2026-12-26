package dev.skm4.quick.mods;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.function.Function;

import dev.skm4.quick.SKM4Quick;

public final class Workers {
    private static final Set<String> SAID = ConcurrentHashMap.newKeySet();

    /** One log line per speed-up, so that a start-up log shows which ones really work. */
    public static void active(String what) {
        if (!SAID.contains(what) && SAID.add(what)) SKM4Quick.LOG.info("Speed-up active: {}", what);
    }

    public static boolean isActive(String what) { return SAID.contains(what); }

    /** Does the work on all cores but one and returns the results in the order of the input. An error in one item is thrown here. */
    public static <A, B> List<B> map(Collection<A> items, Function<A, B> work) {
        return map(Math.max(1, Runtime.getRuntime().availableProcessors() - 1), items, work);
    }

    public static <A, B> List<B> map(int threads, Collection<A> items, Function<A, B> work) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        ForkJoinPool pool = new ForkJoinPool(threads, p -> {
            ForkJoinWorkerThread thread = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(p);
            thread.setContextClassLoader(loader);  // NeoForge finds mod classes through it
            return thread;
        }, null, false);
        try {
            // a parallel stream that is started inside a pool stays in that pool
            return pool.submit(() -> items.parallelStream().map(work).toList()).join();
        } finally {
            pool.shutdown();
        }
    }
}
