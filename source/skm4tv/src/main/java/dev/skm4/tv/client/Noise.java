package dev.skm4.tv.client;

import org.lwjgl.system.MemoryUtil;

/** The grey flicker between two channels. */
final class Noise {
    private Noise() {}
    private static final int WIDE = 80, HIGH = 45;
    private static final Shot SHOT = new Shot("noise", false);

    static Shot get() {
        if (SHOT.ready()) return SHOT;
        long p = MemoryUtil.nmemAllocChecked(WIDE * HIGH * 4L);
        java.util.Random r = new java.util.Random(4);
        for (int i = 0; i < WIDE * HIGH; i++) { int g = 30 + r.nextInt(170); MemoryUtil.memPutInt(p + i * 4L, 0xFF000000 | g << 16 | g << 8 | g); }
        SHOT.put(p, WIDE, HIGH);
        MemoryUtil.nmemFree(p);
        return SHOT;
    }
    static void forget() { SHOT.free(); }
}
