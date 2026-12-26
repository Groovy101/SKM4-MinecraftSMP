package dev.skm4.flags.client;

import com.mojang.blaze3d.platform.NativeImage;
import dev.skm4.flags.Design;
import dev.skm4.flags.Dial;
import dev.skm4.flags.Layer;
import dev.skm4.flags.SKM4Flags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Paints a design into pixels. Outlines and shapes keep to a grid of sixteen to a block, text and marks may be finer. */
final class Painter {
    private Painter() {}

    /** A finished picture, colours as 0xAARRGGBB. */
    record Picture(int w, int h, int[] px) {}
    /** Pictures that come from files, by name. An empty one if there is none. */
    private static final Map<String, Picture> FILES = new HashMap<>();
    private static final Picture NONE = new Picture(1, 1, new int[1]);

    static void forget() { FILES.clear(); }

    private static final String[] WORD = {"WWW.W.W.W...W.W.W", "W...W.W.WW.WW.W.W", "WWW.WW..W.W.W.WWW", "..W.W.W.W...W...W", "WWW.W.W.W...W...W"};
    private static final String[] PEAK = {"....G....", "...GGG...", "....G....", ".........", "...W.....", "..WWW..W.", ".WWWWW.W.", "WWWWWWWWW"};

    /** No picture gets finer when it would then have more pixels than this. Anybody can make a design, and everybody nearby has to paint it. */
    private static final int MOST = 1 << 18;
    /** Would the picture have too many pixels at twice this density? */
    private static boolean full(int wide, int high, float dense) { return wide * dense / 16 * (high * dense / 16) * 4 > MOST; }

    /** Pixels to a block. wide, high: in sixteenths of a block. */
    private static float dense(Design d, int wide, int high) {
        // Very wide banners get fewer, text that would not fit gets more.
        float dense = Math.min(32, 1024F * 16 / Math.max(wide, high));
        // The logo as well: on a small flag its pixels would run into each other.
        for (int i = 0; i < 2; i++) for (Layer l : d.layers()) {
            if (l.type() != Layer.Type.MARK || l.hidden() || l.what().equals("crest") || Math.max(wide, high) * dense / 16 > 256 || full(wide, high, dense)) continue;
            String[] s = l.what().equals("word") ? WORD : PEAK;
            if (Math.min(wide * dense / 16 / s[0].length(), high * dense / 16 / s.length) * l.get(Dial.SIZE) / 100 < 1) { dense *= 2; break; }
        }
        for (Layer l : d.layers()) {
            if (l.type() != Layer.Type.TEXT || l.hidden() || l.what().isBlank() || Math.max(wide, high) * dense / 16 > 512 || full(wide, high, dense)) continue;
            // Letters have whole pixels, so on a coarse grid they may get much smaller than they should be.
            float k = scale(l, wide * dense / 16 * room(d, l, wide, high), high * dense / 16);
            if (k < 1 || k < 4 && k / Math.floor(k) > 1.3) { dense *= 2; break; }
        }
        return dense;
    }
    private static int width(int wide, float dense) { return Math.max(4, Math.round(wide * dense / 16)); }
    private static int height(int high, float dense) { return Math.max(3, Math.round(high * dense / 16)); }

    /** How large the picture gets, to find a place for it before it is painted. */
    static int[] size(Design d, int wide, int high) { float k = dense(d, wide, high); return new int[] {width(wide, k), height(high, k)}; }

    /** flies: the free end is on the right, not below. back: the picture for the other side. A design that cannot be painted becomes plain cloth: it must never end the game. */
    static Picture paint(Design d, int wide, int high, boolean flies, boolean back) {
        try { return painted(d, wide, high, flies, back); } catch (RuntimeException e) {
            SKM4Flags.LOG.warn("This design could not be painted: {}", d, e);
            int[] s = size(d, wide, high), px = new int[s[0] * s[1]];
            Arrays.fill(px, 0xFF000000 | d.color());
            return new Picture(s[0], s[1], px);
        }
    }

    private static Picture painted(Design d, int wide, int high, boolean flies, boolean back) {
        float dense = dense(d, wide, high);
        int w = width(wide, dense), h = height(high, dense), g = Math.max(1, Math.round(dense / 16));
        int[] px = new int[w * h];
        boolean[] in = new boolean[w * h];
        float long_ = flies ? (float) w / h : (float) h / w;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            // The middle of the cell of the grid; the other side is seen mirrored.
            float cx = (cell(back ? w - 1 - x : x, g) + g / 2F) / w, cy = (cell(y, g) + g / 2F) / h;
            in[y * w + x] = flies ? d.outline().cloth(cy, cx, long_) : d.outline().cloth(cx, cy, long_);
            px[y * w + x] = d.color();
        }
        for (Layer l : d.layers()) if (!l.hidden()) layer(l, d, px, in, w, h, g, back);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            // The weave: every cell a little lighter or darker.
            int n = (cell(back ? w - 1 - x : x, g) / g * 73856093) ^ (y / g * 19349663);
            n = (n ^ n >>> 13) * 1274126177;
            px[i] = in[i] ? 0xFF000000 | shade(px[i], 0.955F + 0.055F * ((n >>> 16 & 255) / 255F)) : 0;
        }
        return new Picture(w, h, px);
    }

    private static int cell(int x, int g) { return x - x % g; }
    static int shade(int c, float f) { return Math.min(255, (int) ((c >> 16 & 255) * f)) << 16 | Math.min(255, (int) ((c >> 8 & 255) * f)) << 8 | Math.min(255, (int) ((c & 255) * f)); }
    static int mix(int a, int b, float t) {
        return (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255) << 16 | (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255) << 8 | (int) Mth.lerp(t, a & 255, b & 255);
    }
    static float light(int c) { return ((c >> 16 & 255) * 0.299F + (c >> 8 & 255) * 0.587F + (c & 255) * 0.114F) / 255; }

    private static void layer(Layer l, Design d, int[] px, boolean[] in, int w, int h, int g, boolean back) {
        double turn = Math.toRadians(l.get(Dial.TURN)), cos = Math.cos(turn), sin = Math.sin(turn);
        switch (l.type()) {
            case STRIPES, GRADIENT -> {
                double far = Math.abs(cos) * w / 2 + Math.abs(sin) * h / 2;
                int n = l.get(Dial.COUNT), colors = l.colors().size();
                float thick = l.get(Dial.THICK) / 100F;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    double cx = cell(back ? w - 1 - x : x, g) + g / 2.0 - w / 2.0, cy = cell(y, g) + g / 2.0 - h / 2.0, t = Mth.clamp((cx * cos + cy * sin + far) / (2 * far), 0, 0.99999);
                    if (l.type() == Layer.Type.GRADIENT) {
                        if (colors < 2) { px[y * w + x] = l.color(0); continue; }
                        double s = Math.floor(t * 16) / 15 * (colors - 1);
                        int k = Math.min(colors - 2, (int) s);
                        px[y * w + x] = mix(l.color(k), l.color(k + 1), (float) (s - k));
                        continue;
                    }
                    // A little more, so that an edge right on the middle of a pixel falls the same way along the whole stripe.
                    int i = (int) (t * n + 1e-6);
                    if (colors == 1 && i % 2 == 1 || Math.abs(t * n - i - 0.5) * 2 > thick + 1e-5) continue;
                    px[y * w + x] = l.color(colors == 1 ? 0 : i);
                }
            }
            case CHECKS -> {
                int n = l.get(Dial.COUNT);
                double s = (double) w / n;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int k = (int) (((back ? w - 1 - x : x) + 0.5) / s) + (int) ((y + 0.5) / s);
                    if (l.colors().size() == 1 ? k % 2 == 0 : true) px[y * w + x] = l.color(k);
                }
            }
            case BORDER -> {
                int cw = (w + g - 1) / g, ch = (h + g - 1) / g;
                int[] far = new int[cw * ch];
                for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) far[y * cw + x] = in[Math.min(h - 1, y * g) * w + Math.min(w - 1, x * g)] ? 9999 : 0;
                // How many cells it is to the nearest edge, in two sweeps.
                for (int pass = 0; pass < 2; pass++) for (int k = 0; k < cw * ch; k++) {
                    int i = pass == 0 ? k : cw * ch - 1 - k, x = i % cw, y = i / cw, s = pass == 0 ? -1 : 1;
                    if (far[i] == 0) continue;
                    int m = Math.min(at(far, cw, ch, x + s, y), at(far, cw, ch, x, y + s));
                    m = Math.min(m, Math.min(at(far, cw, ch, x + s, y + s), at(far, cw, ch, x - s, y + s)));
                    far[i] = Math.min(far[i], m + 1);
                }
                int from = l.get(Dial.INSET), to = from + Math.min(l.get(Dial.SIZE), 16);
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int f = far[y / g * cw + x / g]; if (f > from && f <= to) px[y * w + x] = l.color(0); }
            }
            case SHAPE -> {
                double half = Math.min(w, h) * l.get(Dial.SIZE) / 200.0, hx = half * l.get(Dial.ASPECT) / 100.0, x0 = w * l.get(Dial.X) / 100.0, y0 = h * l.get(Dial.Y) / 100.0;
                int line = l.get(Dial.OUTLINE);
                double edge = 1 + g * 1.3 / Math.max(1, half);
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    double cx = cell(back ? w - 1 - x : x, g) + g / 2.0 - x0, cy = cell(y, g) + g / 2.0 - y0;
                    double sx = (cx * cos + cy * sin) / hx, sy = (-cx * sin + cy * cos) / half;
                    if (shape(l.what(), sx, sy)) px[y * w + x] = l.color(0);
                    else if (line >= 0 && shape(l.what(), sx / edge, sy / edge)) px[y * w + x] = line;
                }
            }
            case PATTERN -> {
                ResourceLocation id = ResourceLocation.tryParse(l.what());
                Picture p = id == null ? NONE : file(id.withPath(s -> "textures/entity/banner/" + s + ".png"));
                // Some mods keep other pictures in the same folder, which are not laid out like a banner.
                if (p.w < 32 || p.h < p.w) return;
                float s = p.w / 64F;
                if (l.get(Dial.STRETCH) == 1) {
                    // As on a banner of the game. The turn is in quarters.
                    int q = Math.round(l.get(Dial.TURN) / 90F) & 3;
                    for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                        float a = ((back ? w - 1 - x : x) + 0.5F) / w, b = (y + 0.5F) / h, u = q == 0 ? a : q == 1 ? b : q == 2 ? 1 - a : 1 - b, v = q == 0 ? b : q == 1 ? 1 - a : q == 2 ? 1 - b : a;
                        over(px, y * w + x, tint(p.px[(int) ((1 + v * 40) * s) * p.w + (int) ((1 + u * 20) * s)], l.color(0)));
                    }
                } else picture(crop(p, (int) s, (int) (11 * s), (int) (20 * s), (int) (20 * s)), l, px, w, h, back, l.color(0), true);
            }
            case MARK -> {
                if (l.what().equals("crest")) { picture(file(SKM4Flags.id("textures/mark/crest.png")), l, px, w, h, back, -1, false); return; }
                String[] s = l.what().equals("word") ? WORD : PEAK;
                int[] p = new int[s[0].length() * s.length];
                for (int i = 0; i < p.length; i++) { char c = s[i / s[0].length()].charAt(i % s[0].length()); p[i] = c == '.' ? 0 : 0xFF000000 | (c == 'G' ? l.colors().size() > 1 ? l.color(1) : 0xF2B01E : l.color(0)); }
                picture(new Picture(s[0].length(), s.length, p), l, px, w, h, back, -1, true);
            }
            case ITEM -> picture(item(l.what()), l, px, w, h, back, -1, false);
            case TEXT -> { if (!l.what().isBlank()) text(l, room(d, l, w, h), px, w, h, back); }
        }
    }

    private static int at(int[] a, int w, int h, int x, int y) { return x < 0 || y < 0 || x >= w || y >= h ? 0 : a[y * w + x]; }
    private static int tint(int p, int c) {
        return p & 0xFF000000 | (p >> 16 & 255) * (c >> 16 & 255) / 255 << 16 | (p >> 8 & 255) * (c >> 8 & 255) / 255 << 8 | (p & 255) * (c & 255) / 255;
    }
    private static void over(int[] px, int i, int c) { int a = c >>> 24; if (a > 8) px[i] = a > 247 ? c & 0xFFFFFF : mix(px[i], c, a / 255F); }
    private static Picture crop(Picture p, int x, int y, int w, int h) {
        int[] o = new int[w * h];
        for (int i = 0; i < w * h; i++) o[i] = p.px[Math.min(p.h - 1, y + i / w) * p.w + Math.min(p.w - 1, x + i % w)];
        return new Picture(w, h, o);
    }

    /** Never mirrored: on the back only its place is. SIZE is its longer side against the shorter side of the cloth, or its width if that fits better. */
    private static void picture(Picture p, Layer l, int[] px, int w, int h, boolean back, int tint, boolean pixels) {
        if (p == NONE) return;
        double k = Math.min((double) w / p.w, (double) h / p.h) * l.get(Dial.SIZE) / 100.0;
        // Pixel letters keep whole pixels, or some would be wider than others.
        if (pixels && k > 1 && l.get(Dial.TURN) % 90 == 0) k = Math.max(1, Math.round(k));
        double t = Math.toRadians(back ? -l.get(Dial.TURN) : l.get(Dial.TURN)), cos = Math.cos(t), sin = Math.sin(t);
        double x0 = w * (back ? 100 - l.get(Dial.X) : l.get(Dial.X)) / 100.0, y0 = h * l.get(Dial.Y) / 100.0;
        if (pixels) { x0 = Math.round(x0 - p.w * k / 2) + p.w * k / 2; y0 = Math.round(y0 - p.h * k / 2) + p.h * k / 2; }
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double cx = x + 0.5 - x0, cy = y + 0.5 - y0, sx = (cx * cos + cy * sin) / k + p.w / 2.0, sy = (-cx * sin + cy * cos) / k + p.h / 2.0;
            if (k < 1) { int c = area(p, sx, sy, 1 / k); if (c != 0) over(px, y * w + x, tint < 0 ? c : tint(c, tint)); continue; }
            if (sx < 0 || sy < 0 || sx >= p.w || sy >= p.h) continue;
            int c = p.px[(int) sy * p.w + (int) sx];
            over(px, y * w + x, tint < 0 ? c : tint(c, tint));
        }
    }

    /** The average of a square of pixels, for pictures that are made smaller. */
    private static int area(Picture p, double x, double y, double s) {
        int x1 = (int) Math.floor(x - s / 2 + 0.5), x2 = Math.max(x1 + 1, (int) Math.floor(x + s / 2 + 0.5)), y1 = (int) Math.floor(y - s / 2 + 0.5), y2 = Math.max(y1 + 1, (int) Math.floor(y + s / 2 + 0.5));
        if (x2 <= 0 || y2 <= 0 || x1 >= p.w || y1 >= p.h) return 0;
        long a = 0, r = 0, g = 0, b = 0;
        for (int j = Math.max(0, y1); j < Math.min(p.h, y2); j++) for (int i = Math.max(0, x1); i < Math.min(p.w, x2); i++) { int c = p.px[j * p.w + i], o = c >>> 24; a += o; r += (long) (c >> 16 & 255) * o; g += (long) (c >> 8 & 255) * o; b += (long) (c & 255) * o; }
        return a == 0 ? 0 : (int) (a / ((long) (x2 - x1) * (y2 - y1))) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
    }

    private static boolean shape(String s, double x, double y) {
        double r = Math.sqrt(x * x + y * y), a = Math.abs(x), b = Math.abs(y);
        return switch (s) {
            case "ring" -> r <= 1 && r >= 0.62;
            case "square" -> a <= 1 && b <= 1;
            case "diamond" -> a + b <= 1;
            case "triangle" -> y <= 0.8 && a <= (y + 1) * 0.55;
            case "star" -> { double t = Math.atan2(x, -y), k = 2 * Math.PI / 5, m = Math.abs(((t % k) + k) % k - k / 2), in = 0.4; double p = k / 2 - m; yield r * (Math.cos(p) + Math.sin(p) * (1 - in * Math.cos(k / 2)) / (in * Math.sin(k / 2))) <= 1; }
            case "crescent" -> r <= 1 && (x - 0.36) * (x - 0.36) + y * y > 0.62;
            case "heart" -> { double u = x * 1.2, v = -y * 1.15 + 0.1, q = u * u + v * v - 0.75; yield q * q * q - u * u * v * v * v * 1.6 <= 0; }
            case "sun" -> r <= 0.55 || r <= 1 && r >= 0.66 && Math.abs(((Math.atan2(y, x) / (Math.PI / 4)) % 1 + 1) % 1 - 0.5) > 0.27;
            case "plus" -> a <= 0.3 && b <= 1 || b <= 0.3 && a <= 1;
            case "cross" -> Math.abs(a - b) <= 0.36 && a <= 1 && b <= 1;
            case "chevron" -> Math.abs(y - a * 0.9 + 0.35) <= 0.32 && a <= 1;
            case "hexagon" -> a <= 0.87 && b + a * 0.577 <= 1;
            case "drop" -> y > 0.2 ? x * x + (y - 0.35) * (y - 0.35) <= 0.42 : a <= (y + 1) * 0.52;
            default -> r <= 1;
        };
    }

    // ---- text ----

    private static String[] lines(Layer l) { return Arrays.stream(l.what().split("\n", -1)).map(Glyphs::shaped).toArray(String[]::new); }

    /** How much of the width the text may take, 1 for all: it does not run into pictures at its sides, however short the banner is. */
    private static float room(Design d, Layer l, float w, float h) {
        float x = l.get(Dial.X) / 100F, free = 0.5F;
        for (Layer o : d.layers()) {
            if (o.hidden() || o.type() != Layer.Type.MARK && o.type() != Layer.Type.ITEM && o.type() != Layer.Type.SHAPE || Math.abs(o.get(Dial.Y) - l.get(Dial.Y)) > 25) continue;
            float at = o.get(Dial.X) / 100F, half = Math.min(w, h) * o.get(Dial.SIZE) / 200F / w * (o.type() == Layer.Type.SHAPE ? o.get(Dial.ASPECT) / 100F : 1);
            // Only what stands beside it, not what lies behind it.
            if (Math.abs(at - x) > 0.3F && (at < 0.25F || at > 0.75F)) free = Math.min(free, Math.abs(at - x) - half - 0.01F);
        }
        return Math.max(0.2F, free * 2);
    }

    /** How many pixels of the cloth one pixel of a letter gets. Text always gets small enough to fit. */
    private static float scale(Layer l, float w, float h) {
        String[] s = lines(l);
        int wide = 1;
        for (String x : s) wide = Math.max(wide, Glyphs.width(x));
        float letters = wide / 2F, high = s.length * 9 - 2;
        double t = Math.toRadians(l.get(Dial.TURN)), c = Math.abs(Math.cos(t)), n = Math.abs(Math.sin(t));
        float want = h * l.get(Dial.SIZE) / 100F / high;
        return (float) Math.min(want, Math.min(w * 0.96 / (letters * c + high * n), h * 0.98 / (letters * n + high * c)));
    }

    private static void text(Layer l, float room, int[] px, int w, int h, boolean back) {
        String[] s = lines(l);
        float k = scale(l, w * room, h);
        k = k >= 1 ? (float) Math.floor(k + 0.02F) : k;
        int wide = 1;
        for (String x : s) wide = Math.max(wide, Glyphs.width(x));
        // The text on a grid of half letter pixels, with room for the outline.
        int pad = 3, mw = wide + 2 * pad, mh = s.length * 18 - 2 + 2 * pad;
        boolean[] m = new boolean[mw * mh];
        for (int i = 0; i < s.length; i++) {
            int[] x = {pad + (wide - Glyphs.width(s[i])) / 2 / 2 * 2};
            int y0 = pad + i * 18;
            s[i].codePoints().forEach(c -> {
                Glyphs.Glyph q = Glyphs.of(c);
                for (int y = 0; y < 16; y++) for (int j = 0; j < q.wide(); j++) if (q.at(j, y) && x[0] + j < mw) m[(y0 + y) * mw + x[0] + j] = true;
                x[0] += q.wide();
            });
        }
        double t = Math.toRadians(back ? -l.get(Dial.TURN) : l.get(Dial.TURN)), cos = Math.cos(t), sin = Math.sin(t), f = 2 / k;
        double x0 = w * (back ? 100 - l.get(Dial.X) : l.get(Dial.X)) / 100.0, y0 = h * l.get(Dial.Y) / 100.0;
        // On whole pixels, and the middle of the capitals in the middle.
        if (l.get(Dial.TURN) == 0) { x0 = Math.round(x0 - wide * k / 4) + wide * k / 4; y0 = Math.round(y0 - (s.length * 9 - 2) * k / 2) + (s.length * 9 - 2) * k / 2; }
        int line = l.get(Dial.OUTLINE), r = Math.max(1, (int) Math.ceil(k / 2));
        boolean[] ink = new boolean[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            double cx = x + 0.5 - x0, cy = y + 0.5 - y0;
            int sx = (int) Math.floor((cx * cos + cy * sin) * f + wide / 2.0) + pad, sy = (int) Math.floor((-cx * sin + cy * cos) * f + (s.length * 18 - 4) / 2.0) + pad;
            ink[y * w + x] = sx >= 0 && sy >= 0 && sx < mw && sy < mh && m[sy * mw + sx];
        }
        boolean[] edge = line < 0 ? null : grown(ink, w, h, r);
        for (int i = 0; i < w * h; i++) if (ink[i]) px[i] = l.color(0); else if (edge != null && edge[i]) px[i] = line;
    }

    /** Every place with ink no more than r pixels away in both directions: first along the rows, then along the columns. Takes the same time for every r. */
    private static boolean[] grown(boolean[] ink, int w, int h, int r) {
        boolean[] a = new boolean[w * h], b = new boolean[w * h];
        for (int y = 0; y < h; y++) spread(ink, a, y * w, 1, w, r);
        for (int x = 0; x < w; x++) spread(a, b, x, w, h, r);
        return b;
    }
    private static void spread(boolean[] from, boolean[] to, int at, int step, int n, int r) {
        for (int i = 0, last = -r - 1; i < n; i++) { if (from[at + i * step]) last = i; if (i - last <= r) to[at + i * step] = true; }
        for (int i = n - 1, last = n + r; i >= 0; i--) { if (from[at + i * step]) last = i; if (last - i <= r) to[at + i * step] = true; }
    }

    // ---- pictures of the game ----

    private static Picture file(ResourceLocation id) {
        return FILES.computeIfAbsent(id.toString(), k -> {
            var r = Minecraft.getInstance().getResourceManager().getResource(id);
            if (r.isEmpty()) return NONE;
            try (var in = r.get().open(); NativeImage p = NativeImage.read(in)) { return read(p, p.getWidth(), p.getHeight()); } catch (Exception e) { return NONE; }
        });
    }
    private static Picture read(NativeImage p, int w, int h) {
        int[] o = new int[w * h];
        for (int i = 0; i < o.length; i++) { int c = p.getPixelRGBA(i % w, i / w); o[i] = c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255; }
        return new Picture(w, h, o);
    }
    private static Picture item(String what) {
        return FILES.computeIfAbsent("item " + what, k -> {
            ResourceLocation id = ResourceLocation.tryParse(what);
            if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return NONE;
            try {
                TextureAtlasSprite s = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(new ItemStack(BuiltInRegistries.ITEM.get(id))).getParticleIcon(net.neoforged.neoforge.client.model.data.ModelData.EMPTY);
                return read(s.contents().getOriginalImage(), s.contents().width(), s.contents().height());
            } catch (Exception e) { return NONE; }
        });
    }
    /** Can everything on it be painted now? */
    static boolean ready(Design d) { for (Layer l : d.layers()) if (l.type() == Layer.Type.TEXT && !Glyphs.ready(l.what())) return false; return true; }
}
