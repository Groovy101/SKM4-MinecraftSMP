package dev.skm4.tv.client;

import org.lwjgl.system.MemoryUtil;

/** A picture that is put together in memory, away from the render thread. */
final class Canvas {
    static final int WIDE = 480, HIGH = 270;
    static final int CREAM = 0xFFF4EAD0, GOLD = 0xFFF2B01E, DARK = 0xFF2A1A16, RED = 0xFFC9372D, GREY = 0xFFB5A898;
    /** Alpha, red, green, blue. */
    final int[] px = new int[WIDE * HIGH];

    private void dot(int x, int y, int c) {
        if (x < 0 || y < 0 || x >= WIDE || y >= HIGH) return;
        int a = c >>> 24, i = y * WIDE + x;
        if (a == 255) { px[i] = c; return; }
        int o = px[i], r = mix(o >> 16 & 255, c >> 16 & 255, a), g = mix(o >> 8 & 255, c >> 8 & 255, a), b = mix(o & 255, c & 255, a);
        px[i] = 0xFF000000 | r << 16 | g << 8 | b;
    }
    private static int mix(int from, int to, int a) { return from + (to - from) * a / 255; }

    void fill(int x, int y, int w, int h, int c) { for (int j = y; j < y + h; j++) for (int i = x; i < x + w; i++) dot(i, j, c); }
    /** From one colour above to another one below. */
    void fade(int x, int y, int w, int h, int above, int below) {
        for (int j = 0; j < h; j++) {
            int a = 255 * j / Math.max(1, h - 1), c = 0;
            for (int s = 0; s < 32; s += 8) c |= mix(above >>> s & 255, below >>> s & 255, a) << s;
            fill(x, y + j, w, 1, c);
        }
    }
    /** The warm brown ground of all cards, with a thin frame. */
    Canvas ground() {
        fade(0, 0, WIDE, HIGH, 0xFF3A2620, 0xFF170D0B);
        for (int i = 0; i < 2; i++) { int d = 8 + i; fill(d, d, WIDE - 2 * d, 1, 0xFF5C3B2E); fill(d, HIGH - 1 - d, WIDE - 2 * d, 1, 0xFF5C3B2E); fill(d, d, 1, HIGH - 2 * d, 0xFF5C3B2E); fill(WIDE - 1 - d, d, 1, HIGH - 2 * d, 0xFF5C3B2E); }
        return this;
    }

    /** A round button with a triangle. */
    void play(int cx, int cy, int r) {
        for (int y = -r - 4; y <= r + 4; y++) for (int x = -r - 4; x <= r + 4; x++) {
            double d = Math.sqrt(x * x + y * y);
            if (d <= r - 4) dot(cx + x, cy + y, 0xF0000000 | CREAM & 0xFFFFFF); else if (d <= r) dot(cx + x, cy + y, DARK); else if (d <= r + 4) dot(cx + x, cy + y, 0x60000000);
            double u = x + r * 0.32;
            if (u >= 0 && Math.abs(y) <= (r * 0.95 - u) * 0.58) dot(cx + x, cy + y, RED);
        }
    }

    /** Another picture over the whole canvas, cut at the sides or above and below so that nothing is stretched. */
    void cover(long from, int w, int h) {
        double k = Math.min((double) w / WIDE, (double) h / HIGH), ox = (w - WIDE * k) / 2, oy = (h - HIGH * k) / 2;
        for (int y = 0; y < HIGH; y++) for (int x = 0; x < WIDE; x++) {
            int r = 0, g = 0, b = 0;
            // Four samples for each pixel are enough: the pictures are hardly larger than the canvas.
            for (int s = 0; s < 4; s++) {
                int sx = Math.clamp((int) (ox + (x + 0.25 + s % 2 * 0.5) * k), 0, w - 1), sy = Math.clamp((int) (oy + (y + 0.25 + s / 2 * 0.5) * k), 0, h - 1);
                int c = MemoryUtil.memGetInt(from + ((long) sy * w + sx) * 4);
                r += c & 255; g += c >> 8 & 255; b += c >> 16 & 255;
            }
            px[y * WIDE + x] = 0xFF000000 | r / 4 << 16 | g / 4 << 8 | b / 4;
        }
    }

    // ---- text: big 1 has letters 16 pixels high, 2 has 32 and so on ----

    void text(String s, int x, int y, int big, int color) {
        for (int i = 0; i < s.length(); ) {
            int c = s.codePointAt(i);
            i += Character.charCount(c);
            Glyphs.Glyph g = Glyphs.of(c);
            for (int k = 0; k < 2; k++) for (int v = 0; v < 16; v++) for (int u = 0; u < g.wide(); u++) if (g.at(u, v)) fill(x + u * big + (1 - k) * big, y + v * big + (1 - k) * big, big, big, k == 0 ? 0xB0000000 : color);
            x += g.wide() * big;
        }
    }
    /** In the middle, as large as asked or as fits. */
    void middle(String s, int y, int big, int color) {
        while (big > 1 && Glyphs.width(s) * big > WIDE - 48) big--;
        s = cut(s, (WIDE - 48) / big);
        text(s, (WIDE - Glyphs.width(s) * big) / 2, y, big, color);
    }
    /** Shortens a text that is too long. */
    static String cut(String s, int room) {
        if (Glyphs.width(s) <= room) return s;
        int n = s.length();
        while (n > 0 && Glyphs.width(s.substring(0, n) + "...") > room) n = s.offsetByCodePoints(n, -1);
        return s.substring(0, n).stripTrailing() + "...";
    }
    /** One or two lines, broken between words where possible. */
    static String[] lines(String s, int room) {
        if (Glyphs.width(s) <= room) return new String[] {s};
        int n = 0, space = 0;
        while (n < s.length() && Glyphs.width(s.substring(0, n + Character.charCount(s.codePointAt(n)))) <= room) { if (s.charAt(n) == ' ') space = n; n += Character.charCount(s.codePointAt(n)); }
        if (space > n / 3) n = space;
        return new String[] {s.substring(0, n).strip(), cut(s.substring(n).strip(), room)};
    }

    /** The pixels as the graphics card wants them. Whoever gets them has to free them with MemoryUtil.nmemFree. */
    long pixels() {
        long p = MemoryUtil.nmemAllocChecked(px.length * 4L);
        for (int i = 0; i < px.length; i++) { int c = px[i]; MemoryUtil.memPutInt(p + i * 4L, 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255); }
        return p;
    }
}
