package dev.skm4.quick.lists;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import dev.skm4.quick.SKM4Quick;

/** Says once per game start that a change is in use, so the log shows that it applied. */
public final class Once {
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();

    public static void log(String text) { if (TOLD.add(text)) SKM4Quick.LOG.info(text); }
}
