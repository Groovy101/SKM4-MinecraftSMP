package dev.skm4.intro.client;

/** The look of the picture: black bars, colour, glow, soft background. */
public final class Look {
    /** warmth -1 (moonlight) to 1 (gold), light 1 is normal, fade 0 to 1 covers the picture with fadeColor (0xRRGGBB), focus: distance in blocks that is sharp (0: everything is). */
    public record Grade(float warmth, float light, float bloom, float vignette, float fade, int fadeColor, float focus, float blur) {
        public Grade fade(float k, int color) { return new Grade(warmth, light, bloom, vignette, Ease.clamp(k), color, focus, blur); }
        public Grade focus(float distance, float amount) { return new Grade(warmth, light, bloom, vignette, fade, fadeColor, distance, amount); }
        public Grade warmth(float w) { return new Grade(w, light, bloom, vignette, fade, fadeColor, focus, blur); }
        public Grade bloom(float b) { return new Grade(warmth, light, b, vignette, fade, fadeColor, focus, blur); }
    }

    public static final Grade PLAIN = new Grade(0.15F, 1, 0.35F, 0.5F, 0, 0, 0, 0);
    public static final int CREAM = 0xFFF6DC, GOLD = 0xF2B01E, MAROON = 0x4A1210;

    private Look() {}

    /** After the world has been drawn, before anything of the overlay. */
    static void apply(Grade g, float t) {}

    static void close() {}
}
