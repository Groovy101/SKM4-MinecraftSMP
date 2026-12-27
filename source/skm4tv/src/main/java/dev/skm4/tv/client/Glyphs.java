package dev.skm4.tv.client;

import com.ibm.icu.text.ArabicShaping;
import com.ibm.icu.text.Bidi;
import com.mojang.blaze3d.platform.NativeImage;
import dev.skm4.tv.SKM4Tv;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;
import java.util.zip.ZipInputStream;

/**
 * The letters of the game as pixels, to write on the cards. Plain letters come from the normal font, all others (Chinese, Jawi and so on) from the game's large font.
 * The same as in SKM4 Flags, only that the large font is not kept in memory. Always used under the lock of {@link Paint}.
 */
final class Glyphs {
    private Glyphs() {}

    /** Pixels on a grid of half letter pixels, so that both fonts fit: 16 high, wide with the gap to the next letter. */
    record Glyph(int wide, BitSet bits) { boolean at(int x, int y) { return x >= 0 && x < wide && y >= 0 && y < 16 && bits.get(y * 40 + x); } }

    private static final Glyph SPACE = new Glyph(8, new BitSet()), NOTHING = new Glyph(0, new BitSet());
    private static Glyph[] plain;
    private static final Int2ObjectOpenHashMap<Glyph> made = new Int2ObjectOpenHashMap<>();

    static void forget() { plain = null; made.clear(); }

    private static void readPlain() {
        plain = new Glyph[128];
        try (var in = Minecraft.getInstance().getResourceManager().open(ResourceLocation.withDefaultNamespace("textures/font/ascii.png")); NativeImage p = NativeImage.read(in)) {
            // A resource pack may have letters with more pixels.
            int c = p.getWidth() / 16;
            for (int k = 33; k < 127; k++) {
                BitSet b = new BitSet();
                int right = 0;
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    int px = (k % 16) * c + x * c / 16, py = (k / 16) * c + y * c / 16;
                    if ((p.getPixelRGBA(px, py) >>> 24) > 100) { b.set(y * 40 + x); right = Math.max(right, x + 1); }
                }
                plain[k] = new Glyph(right + 2, b);
            }
        } catch (Exception e) { SKM4Tv.LOG.warn("[SKM4 TV] The font of the game could not be read", e); }
    }

    /** Gets the letters of this text ready that are not in the normal font. */
    static void need(String s) {
        IntOpenHashSet want = new IntOpenHashSet();
        s.codePoints().filter(c -> c >= 127 && !made.containsKey(c)).forEach(want::add);
        if (want.isEmpty()) return;
        if (made.size() > 2000) made.clear();
        try (var in = new ZipInputStream(Minecraft.getInstance().getResourceManager().open(ResourceLocation.withDefaultNamespace("font/unifont.zip")))) {
            for (var e = in.getNextEntry(); e != null && !want.isEmpty(); e = in.getNextEntry()) {
                if (!e.getName().endsWith(".hex")) continue;
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.US_ASCII));
                for (String l = r.readLine(); l != null && !want.isEmpty(); l = r.readLine()) {
                    int colon = l.indexOf(':');
                    if (colon <= 0) continue;
                    int c = Integer.parseInt(l, 0, colon, 16);
                    if (want.remove(c)) made.put(c, big(l.substring(colon + 1)));
                }
            }
        } catch (Exception e) { SKM4Tv.LOG.warn("[SKM4 TV] The large font of the game could not be read", e); }
        // Pictures like a smiling face are not in any font of the game.
        for (int c : want) made.put(c, NOTHING);
    }

    private static Glyph big(String hex) {
        int wide = hex.length() / 16 * 4, left = wide, right = 0;
        BitSet b = new BitSet();
        for (int y = 0; y < 16; y++) for (int x = 0; x < wide; x++) if ((Character.digit(hex.charAt((y * wide + x) / 4), 16) >> (3 - x % 4) & 1) != 0) { left = Math.min(left, x); right = Math.max(right, x + 1); b.set(y * 40 + x); }
        if (right == 0) return SPACE;
        BitSet t = new BitSet();
        for (int y = 0; y < 16; y++) for (int x = left; x < right; x++) if (b.get(y * 40 + x)) t.set(y * 40 + x - left);
        return new Glyph(right - left + 2, t);
    }

    static Glyph of(int c) {
        if (c == ' ') return SPACE;
        if (plain == null) readPlain();
        if (c < 127) return c < 0 || plain[c] == null ? SPACE : plain[c];
        Glyph g = made.get(c);
        return g == null ? NOTHING : g;
    }

    /** Joins Arabic letters and puts text that runs from right to left in the order in which it is drawn, as the game does. */
    static String shaped(String s) {
        if (!Bidi.requiresBidi(s.toCharArray(), 0, s.length())) return s;
        try {
            Bidi b = new Bidi(new ArabicShaping(ArabicShaping.LETTERS_SHAPE).shape(s), 127);
            b.setReorderingMode(Bidi.REORDER_DEFAULT);
            return b.writeReordered(Bidi.DO_MIRRORING);
        } catch (Exception e) { return s; }
    }

    static int width(String s) { int w = 0; for (int i = 0; i < s.length(); ) { int c = s.codePointAt(i); i += Character.charCount(c); w += of(c).wide; } return Math.max(0, w - 2); }
}
