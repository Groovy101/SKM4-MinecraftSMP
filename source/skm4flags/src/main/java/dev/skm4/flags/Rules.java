package dev.skm4.flags;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;
import java.util.Locale;

/** What the server allows. Only the file of the server counts. */
public final class Rules {
    private Rules() {}
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue PER_PLAYER, PER_CHUNK, STRETCH, LENGTH;
    public static final ModConfigSpec.BooleanValue TEXT;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> WORDS;

    /** More points than this never go into one line. */
    public static final int POINTS = 16;

    static {
        var b = new ModConfigSpec.Builder();
        PER_PLAYER = b.comment("How many pieces one player may have in the world. A line counts as one. Operators have no limit.").defineInRange("perPlayer", 200, 0, 100000);
        PER_CHUNK = b.comment("How many pieces may start in one chunk. Operators have no limit.").defineInRange("perChunk", 64, 0, 10000);
        STRETCH = b.comment("The longest distance between two points of a line, in blocks.").defineInRange("stretch", 48, 2, 64);
        LENGTH = b.comment("The longest line with all its corners, in blocks.").defineInRange("length", 96, 2, 128);
        TEXT = b.comment("false: only operators may write text on flags and hang letters.").define("textForEverybody", true);
        WORDS = b.comment("Text with one of these in it is refused. Capitals and spaces make no difference.").defineListAllowEmpty("blockedWords", List.of(), () -> "", o -> o instanceof String);
        SPEC = b.build();
    }

    /** Only letters and digits, small, and without accents: whatever is put between the letters does not hide a word. */
    private static String bare(String s) {
        // Letters in circles, boxes and flags, which Java does not take for letters.
        s = s.codePoints().map(c -> c >= 0x1F150 && c <= 0x1F169 ? 'a' + c - 0x1F150 : c >= 0x1F170 && c <= 0x1F189 ? 'a' + c - 0x1F170 : c >= 0x1F1E6 && c <= 0x1F1FF ? 'a' + c - 0x1F1E6 : c).collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append).toString();
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFKD).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    /** The blocked word in this text, or null. */
    public static String blocked(String text) {
        String t = bare(text);
        for (String w : WORDS.get()) { String x = bare(w); if (!x.isEmpty() && t.contains(x)) return w; }
        return null;
    }
}
