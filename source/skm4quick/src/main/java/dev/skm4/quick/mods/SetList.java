package dev.skm4.quick.mods;

import java.util.AbstractList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** A list that is only added to and asked "is this in it?". It answers from a set, at once and from any thread. */
public final class SetList<T> extends AbstractList<T> {
    private final Set<T> set = ConcurrentHashMap.newKeySet();

    @Override public boolean add(T value) { return set.add(value); }
    @Override public boolean contains(Object value) { return set.contains(value); }
    @Override public int size() { return set.size(); }
    @Override public boolean isEmpty() { return set.isEmpty(); }
    @Override public T get(int index) { return List.copyOf(set).get(index); }
}
