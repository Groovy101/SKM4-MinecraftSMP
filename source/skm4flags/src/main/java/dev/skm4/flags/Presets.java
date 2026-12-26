package dev.skm4.flags;

import dev.skm4.flags.Design.Outline;
import dev.skm4.flags.Layer.Type;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The looks that come with the mod: the plain one of each kind, and the ready-made sets. */
public final class Presets {
    private Presets() {}

    /** The colours of our menu and film. */
    public static final int MAROON = 0x9E2430, GOLD = 0xF2B01E, CREAM = 0xFFF3D6, CORD = 0xF4EAD0, RED = 0xC9372D, BLUE = 0x2F68C6, GREEN = 0x418A38, WOOD = 0x5A3D22, STEEL = 0xCFD6D8;

    public record Set(String name, List<Spec> pieces) {}

    // ---- small helpers ----
    private static Layer stripes(int turn, int count, int... colors) { return Layer.of(Type.STRIPES, "", colors).with(Dial.TURN, turn).with(Dial.COUNT, count); }
    private static Layer border(int size, int inset, int color) { return Layer.of(Type.BORDER, "", color).with(Dial.SIZE, size).with(Dial.INSET, inset); }
    private static Layer shape(String s, int x, int y, int size, int color) { return Layer.of(Type.SHAPE, s, color).with(Dial.X, x).with(Dial.Y, y).with(Dial.SIZE, size); }
    private static Layer mark(String s, int x, int y, int size, int color) { return Layer.of(Type.MARK, s, color).with(Dial.X, x).with(Dial.Y, y).with(Dial.SIZE, size); }
    private static Layer text(String s, int x, int y, int size, int color) { return Layer.of(Type.TEXT, s, color).with(Dial.X, x).with(Dial.Y, y).with(Dial.SIZE, size); }
    private static Design plain(Outline o, int c) { return Design.of(o, c); }
    private static Design[] each(Outline o, int... c) { Design[] d = new Design[c.length]; for (int i = 0; i < c.length; i++) d[i] = plain(o, c[i]); return d; }
    private static Design[] edged(Outline o, int edge, int... c) { Design[] d = new Design[c.length]; for (int i = 0; i < c.length; i++) d[i] = Design.of(o, c[i], border(2, 0, edge)); return d; }

    // ---- the school ----
    /** The flag in the yard of the menu. */
    public static final Design FLAG = Design.of(Outline.SQUARE, MAROON, border(2, 0, GOLD), mark("word", 50, 50, 62, CREAM));
    /** The banner that is carried in the film. */
    public static final Design BANNER = Design.of(Outline.SWALLOWTAIL, 0x7A1A24, border(1, 1, CREAM), mark("word", 50, 18, 70, CREAM), mark("peak", 50, 43, 46, 0xF0E4C4));

    public static final Spec SCHOOL_FLAG = Spec.of(Kind.POLE, FLAG).with(Dial.WIDTH, 44).with(Dial.HEIGHT, 20).with(Dial.POLE, 128).with(Dial.POLE_COLOR, STEEL);

    private static final Map<Kind, Spec> PLAIN = new EnumMap<>(Kind.class);
    static {
        PLAIN.put(Kind.BUNTING, Spec.of(Kind.BUNTING, each(Outline.TRIANGLE, RED, GOLD, BLUE, GREEN)));
        PLAIN.put(Kind.LETTERS, Spec.of(Kind.LETTERS, each(Outline.SWALLOWTAIL, MAROON, GOLD)).with("SKM4"));
        PLAIN.put(Kind.BULBS, Spec.of(Kind.BULBS, each(Outline.SQUARE, 0xFFE2A0)));
        PLAIN.put(Kind.LANTERNS, Spec.of(Kind.LANTERNS, each(Outline.SQUARE, RED, GOLD)).with(Dial.GLOW, 1));
        PLAIN.put(Kind.CHAIN, Spec.of(Kind.CHAIN, each(Outline.SQUARE, RED, GOLD, BLUE, GREEN)));
        PLAIN.put(Kind.CORD, Spec.of(Kind.CORD));
        PLAIN.put(Kind.WIDE, Spec.of(Kind.WIDE, Design.of(Outline.SQUARE, MAROON, border(2, 0, GOLD), text("WELCOME", 50, 50, 60, CREAM))));
        PLAIN.put(Kind.POLE, Spec.of(Kind.POLE, FLAG));
        PLAIN.put(Kind.WALL, Spec.of(Kind.WALL, BANNER).with(Dial.WIDTH, 24).with(Dial.HEIGHT, 34).with(Dial.POLE, 32));
        PLAIN.put(Kind.HANGING, Spec.of(Kind.HANGING, BANNER).with(Dial.WIDTH, 24).with(Dial.HEIGHT, 34));
        PLAIN.put(Kind.SMALL, Spec.of(Kind.SMALL, FLAG));
        PLAIN.put(Kind.STREAMER, Spec.of(Kind.STREAMER, each(Outline.SQUARE, RED, GOLD, BLUE)));
    }
    public static Spec plain(Kind k) { return PLAIN.get(k); }

    private static Spec letters(String w, Outline o, int... c) { return Spec.of(Kind.LETTERS, each(o, c)).with(w); }
    private static Spec wide(Design d, int height) { return Spec.of(Kind.WIDE, d).with(Dial.HEIGHT, height); }
    private static Spec house(String name, int c, int mark) {
        return Spec.of(Kind.HANGING, Design.of(Outline.POINT, c, border(1, 1, 0xFFFFFF), shape("star", 50, 28, 50, mark), text(name, 50, 56, 16, 0xFFFFFF))).with(Dial.WIDTH, 26).with(Dial.HEIGHT, 32);
    }

    public static final List<Set> ALL = List.of(
            new Set("School", List.of(
                    SCHOOL_FLAG,
                    Spec.of(Kind.BUNTING, edged(Outline.TRIANGLE, CREAM, MAROON, GOLD)).with(Dial.WIDTH, 10).with(Dial.HEIGHT, 12),
                    letters("SKM4", Outline.SWALLOWTAIL, MAROON, 0x7A1A24),
                    wide(Design.of(Outline.SQUARE, MAROON, border(2, 0, GOLD), mark("crest", 7, 50, 90, CREAM), mark("crest", 93, 50, 90, CREAM), text("SELAMAT DATANG", 50, 50, 55, CREAM)), 28),
                    Spec.of(Kind.HANGING, Design.of(Outline.SWALLOWTAIL, 0x7A1A24, border(1, 1, CREAM), mark("crest", 50, 40, 88, CREAM))).with(Dial.WIDTH, 32).with(Dial.HEIGHT, 48),
                    Spec.of(Kind.WALL, Design.of(Outline.FRINGE, GOLD, stripes(0, 2, MAROON, GOLD), border(1, 0, CREAM))),
                    Spec.of(Kind.SMALL, FLAG))),
            new Set("Playground", List.of(
                    PLAIN.get(Kind.BUNTING),
                    Spec.of(Kind.BUNTING, each(Outline.HALF, RED, GOLD, BLUE, GREEN)).with(Dial.WIDTH, 14).with(Dial.HEIGHT, 7).with(Dial.GAP, 0),
                    Spec.of(Kind.BUNTING, each(Outline.PENNANT, RED, 0xFFFFFF)).with(Dial.WIDTH, 6).with(Dial.HEIGHT, 28).with(Dial.GAP, 6),
                    PLAIN.get(Kind.CHAIN), PLAIN.get(Kind.STREAMER))),
            new Set("Merdeka", List.of(
                    Spec.of(Kind.BUNTING, each(Outline.TRIANGLE, 0xCC0001, 0xFFFFFF, 0x010066, 0xFFCC00)).with(Dial.WIDTH, 10).with(Dial.HEIGHT, 13),
                    letters("MERDEKA", Outline.SQUARE, 0xCC0001, 0x010066),
                    wide(Design.of(Outline.SQUARE, 0xFFFFFF, stripes(90, 7, 0xCC0001, 0xFFFFFF), shape("square", 50, 50, 100, 0x010066).with(Dial.SIZE, 56).with(Dial.ASPECT, 500), text("MERDEKA!", 50, 50, 44, 0xFFCC00)), 28),
                    Spec.of(Kind.HANGING, Design.of(Outline.POINT, 0x010066, stripes(0, 5, 0xCC0001, 0xFFFFFF, 0x010066, 0xFFFFFF, 0xCC0001), shape("sun", 50, 40, 60, 0xFFCC00))),
                    Spec.of(Kind.SMALL, Design.of(Outline.SQUARE, 0xFFFFFF, stripes(90, 4, 0xCC0001, 0xFFFFFF, 0x010066, 0xFFCC00))))),
            new Set("Raya", List.of(
                    Spec.of(Kind.LANTERNS, each(Outline.SQUARE, 0x1E8C4E, 0xF2C230)).with(Dial.GLOW, 1),
                    Spec.of(Kind.BUNTING, Design.of(Outline.POINT, 0x14693A, border(1, 0, 0xF2C230), shape("crescent", 50, 42, 60, 0xF2C230)), Design.of(Outline.POINT, 0xF2C230, border(1, 0, 0x14693A), shape("star", 50, 42, 60, 0x14693A))).with(Dial.WIDTH, 12).with(Dial.HEIGHT, 14),
                    wide(Design.of(Outline.SCALLOP, 0x14693A, border(1, 1, 0xF2C230), shape("crescent", 5, 46, 60, 0xF2C230), shape("star", 95, 46, 60, 0xF2C230), text("SELAMAT HARI RAYA", 50, 46, 44, 0xFFF3D6)), 28))),
            new Set("New Year", List.of(
                    PLAIN.get(Kind.LANTERNS),
                    letters("HAPPY NEW YEAR", Outline.SQUARE, 0xB5121B),
                    Spec.of(Kind.HANGING, Design.of(Outline.FRINGE, 0xB5121B, border(1, 1, GOLD), text("\u5E74\n\u5E74\n\u6709\n\u9918", 50, 46, 84, GOLD))).with(Dial.WIDTH, 16).with(Dial.HEIGHT, 48))),
            new Set("Deepavali", List.of(
                    Spec.of(Kind.BUNTING, Design.of(Outline.HALF, 0xC2185B, shape("sun", 50, 30, 60, 0xFFB300)), Design.of(Outline.HALF, 0x6A1B9A, shape("drop", 50, 36, 50, 0xFFB300)), Design.of(Outline.HALF, 0xEF6C00, shape("star", 50, 34, 60, 0x6A1B9A))).with(Dial.WIDTH, 16).with(Dial.HEIGHT, 8).with(Dial.GAP, 1),
                    Spec.of(Kind.BULBS, each(Outline.SQUARE, 0xFFB300, 0xFF4F9A, 0xB56CFF)).with(Dial.BLINK, 1))),
            new Set("Birthday", List.of(
                    letters("HAPPY BIRTHDAY", Outline.ROUND, 0xF48FB1, 0x81D4FA, 0xFFE082, 0xA5D6A7, 0xCE93D8),
                    Spec.of(Kind.BUNTING, Design.of(Outline.TRIANGLE, 0xF48FB1, Layer.of(Type.CHECKS, "", 0xFFFFFF).with(Dial.COUNT, 4)), Design.of(Outline.TRIANGLE, 0x81D4FA, stripes(0, 6, 0x81D4FA, 0xFFFFFF)), plain(Outline.TRIANGLE, 0xFFE082)).with(Dial.WIDTH, 10).with(Dial.HEIGHT, 12),
                    Spec.of(Kind.STREAMER, each(Outline.SQUARE, 0xF48FB1, 0x81D4FA, 0xFFE082)))),
            new Set("Sports Day", List.of(
                    house("RED", 0xC62828, 0xFFFFFF), house("BLUE", 0x1565C0, 0xFFFFFF), house("YELLOW", 0xE0A800, 0xFFFFFF), house("GREEN", 0x2E7D32, 0xFFFFFF),
                    wide(Design.of(Outline.SQUARE, 0xFFFFFF, Layer.of(Type.CHECKS, "", 0x15151A).with(Dial.COUNT, 32), shape("square", 50, 50, 60, 0x15151A).with(Dial.ASPECT, 500), text("FINISH", 50, 50, 46, 0xFFFFFF)), 28),
                    wide(Design.of(Outline.SQUARE, 0x2E7D32, border(2, 0, 0xFFFFFF), text("START", 50, 50, 60, 0xFFFFFF)), 24),
                    Spec.of(Kind.BUNTING, each(Outline.TRIANGLE, 0xC62828, 0x1565C0, 0xE0A800, 0x2E7D32)).with(Dial.WIDTH, 12).with(Dial.HEIGHT, 16).with(Dial.GAP, 4),
                    Spec.of(Kind.POLE, Design.of(Outline.FEATHER, 0x1565C0, Layer.of(Type.GRADIENT, "", 0x1565C0, 0x4FC3F7), text("GO", 45, 50, 60, 0xFFFFFF))).with(Dial.WIDTH, 30).with(Dial.HEIGHT, 16).with(Dial.POLE, 72))),
            new Set("Night lights", List.of(
                    PLAIN.get(Kind.BULBS),
                    Spec.of(Kind.BULBS, each(Outline.SQUARE, 0xFF5252, 0xFFD740, 0x40C4FF, 0x69F0AE)).with(Dial.BLINK, 2),
                    Spec.of(Kind.LANTERNS, each(Outline.SQUARE, 0xFFF3D6)).with(Dial.GLOW, 1).with(Dial.BLINK, 1))));

    /** All looks of one kind, the plain one first. */
    public static List<Map.Entry<String, Spec>> of(Kind k) {
        List<Map.Entry<String, Spec>> l = new ArrayList<>();
        l.add(Map.entry("Plain", plain(k)));
        for (Set s : ALL) for (Spec x : s.pieces) if (x.kind() == k && !x.equals(plain(k))) l.add(Map.entry(s.name, x));
        return l;
    }
}
