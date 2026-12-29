package dev.skm4.tv.client;

import dev.skm4.tv.SKM4Tv;
import net.minecraft.Util;
import org.lwjgl.system.MemoryUtil;

import java.util.concurrent.atomic.AtomicLong;

/** The plain cards. Each one is painted when it is needed for the first time and stays until the resources of the game are loaded again. */
enum Card {
    TRAILER("trailer", 1, false), OFF("off", 1, false), NO_TRAILER("no_trailer", 1, false),
    NO_VIDEO("no_video", 2, false), VIDEO("video", 2, true),
    NO_NAME("no_name", 3, false), NAME("name", 3, true),
    NO_SIGNAL("no_signal", 4, false);

    final String key;
    final int channel;
    final boolean play;
    private final Shot shot;
    private boolean asked;
    /** Painted, but not on the graphics card yet. */
    private final AtomicLong done = new AtomicLong();
    private static volatile int age;

    Card(String key, int channel, boolean play) { this.key = key; this.channel = channel; this.play = play; shot = new Shot("card/" + key, true); }

    /** null: it is still being painted. */
    Shot get() {
        if (shot.ready()) return shot;
        if (!asked) {
            asked = true;
            int then = age;
            Util.backgroundExecutor().execute(() -> {
                try {
                    long p = Paint.card(this);
                    long old = age == then ? done.getAndSet(p) : p;
                    if (old != 0) MemoryUtil.nmemFree(old);
                } catch (Exception e) { SKM4Tv.LOG.warn("[SKM4 TV] The card {} could not be painted", key, e); }
            });
        }
        return null;
    }

    private static final Card[] ALL = values();
    /** At most one per frame. Tells if it did something. */
    static boolean upload() {
        for (Card c : ALL) {
            long p = c.done.getAndSet(0);
            if (p == 0) continue;
            c.shot.put(p, Canvas.WIDE, Canvas.HIGH);
            MemoryUtil.nmemFree(p);
            return true;
        }
        return false;
    }
    static void forget() {
        age++;
        for (Card c : ALL) { c.shot.free(); c.asked = false; long p = c.done.getAndSet(0); if (p != 0) MemoryUtil.nmemFree(p); }
    }
}
