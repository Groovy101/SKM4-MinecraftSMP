package dev.skm4.quick.models;

import java.util.Arrays;

import dev.skm4.quick.SKM4Quick;
import it.unimi.dsi.fastutil.Hash;
import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.objects.ObjectOpenCustomHashSet;

/** FerriteCore's store of equal quads, cut into 64 parts with a lock each. */
public final class QuadPool implements Hash.Strategy<int[]> {
    /** True once FerriteCore's reload listener, which empties this pool, exists. */
    public static volatile boolean cleared;
    private static final ObjectOpenCustomHashSet<int[]>[] PARTS = parts();

    @SuppressWarnings("unchecked")
    private static ObjectOpenCustomHashSet<int[]>[] parts() {
        ObjectOpenCustomHashSet<int[]>[] p = new ObjectOpenCustomHashSet[64];
        Arrays.setAll(p, i -> new ObjectOpenCustomHashSet<>(new QuadPool()));
        return p;
    }

    public static int[] same(int[] quad) {
        ObjectOpenCustomHashSet<int[]> part = PARTS[hash(quad) >>> 26];
        synchronized (part) { return part.addOrGet(quad); }
    }

    public static void ready() {
        cleared = true;
        SKM4Quick.LOG.info("Models: FerriteCore quad store with many locks active");
    }

    public static void clear() {
        for (ObjectOpenCustomHashSet<int[]> part : PARTS) synchronized (part) { part.clear(); part.trim(); }
    }

    private static int hash(int[] quad) { // same as FerriteCore
        int h = 0;
        for (int i : quad) h = 31 * h + HashCommon.murmurHash3(i);
        return h;
    }

    @Override public int hashCode(int[] quad) { return hash(quad); }
    @Override public boolean equals(int[] a, int[] b) { return Arrays.equals(a, b); }
}
