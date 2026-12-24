package dev.skm4.intro.client;

import net.minecraft.util.Mth;

/** Curves from 0 to 1. Everything in the film is a function of time, so these are its only "physics". */
public final class Ease {
    private Ease() {}

    public static float clamp(float x) { return Mth.clamp(x, 0, 1); }
    /** 0 before a, 1 after b, a straight line in between. */
    public static float span(float t, float a, float b) { return clamp((t - a) / (b - a)); }
    /** The same with a soft start and end. */
    public static float smooth(float t, float a, float b) { return smooth(span(t, a, b)); }
    public static float smooth(float x) { x = clamp(x); return x * x * x * (x * (x * 6 - 15) + 10); }
    /** Softer at both ends than linear, but never standing still in the middle: for long camera moves. */
    public static float glide(float x) { x = clamp(x); return 0.35F * x + 0.65F * (x * x * (3 - 2 * x)); }
    public static float out(float x) { x = 1 - clamp(x); return 1 - x * x * x; }
    public static float in(float x) { x = clamp(x); return x * x * x; }
    /** Goes a little past the mark and settles. */
    public static float pop(float x) { x = clamp(x) - 1; return 1 + 2.7F * x * x * x + 1.7F * x * x; }
    /** Up, hold, down: for things that appear and go again. */
    public static float window(float t, float in, float full, float from, float gone) { return Math.min(smooth(t, in, full), 1 - smooth(t, from, gone)); }
    /** A number from 0 to 1 that is always the same for the same input. */
    public static float noise(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFFFF) / (float) 0x1000000;
    }
}
