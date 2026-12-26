package dev.skm4.flags.client;

import com.ibm.icu.text.ArabicShaping;
import com.ibm.icu.text.Bidi;
import com.mojang.blaze3d.platform.NativeImage;
import dev.skm4.flags.SKM4Flags;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.BitSet;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipInputStream;

/** The letters of the game as pixels, to paint them on cloth. Plain letters come from the normal font, all others (Chinese, Jawi and so on) from the game's large font. */
final class Glyphs {
    private Glyphs() {}

    /** Pixels on a grid of half letter pixels, so that both fonts fit: 16 high, wide with the gap to the next letter. */
    record Glyph(int wide, BitSet bits) { boolean at(int x, int y) { return x >= 0 && x < wide && y >= 0 && y < 16 && bits.get(y * 40 + x); } }

    private static final Glyph SPACE = new Glyph(8, new BitSet());
    private static Glyph[] plain;
    /** The large font, read once in the background when the first letter needs it. */
    private static volatile Map<Integer, String> big;
    private static CompletableFuture<Void> reading;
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
            // On a flag the 4 of the game looks like an A. This one is open at the top, as in the logo.
            BitSet four = new BitSet();
            String[] rows = {"#...#", "#...#", "#...#", "#####", "....#", "....#", "....#"};
            for (int y = 0; y < 14; y++) for (int x = 0; x < 10; x++) if (rows[y / 2].charAt(x / 2) == '#') four.set(y * 40 + x);
            plain['4'] = new Glyph(12, four);
        } catch (Exception e) { SKM4Flags.LOG.warn("The font of the game could not be read", e); }
    }

    private static void readBig() {
        Map<Integer, String> m = new ConcurrentHashMap<>();
        try (var in = new ZipInputStream(Minecraft.getInstance().getResourceManager().open(ResourceLocation.withDefaultNamespace("font/unifont.zip")))) {
            for (var e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                if (!e.getName().endsWith(".hex")) continue;
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.US_ASCII));
                for (String l = r.readLine(); l != null; l = r.readLine()) { int c = l.indexOf(':'); if (c > 0) m.put(Integer.parseInt(l.substring(0, c), 16), l.substring(c + 1)); }
            }
        } catch (Exception e) { SKM4Flags.LOG.warn("The large font of the game could not be read", e); }
        big = m;
    }

    /** Can this text be painted now? If not, the font is on its way. */
    static boolean ready(String s) {
        if (s.codePoints().allMatch(c -> c < 127)) return true;
        if (big != null) return true;
        if (reading == null) reading = CompletableFuture.runAsync(Glyphs::readBig, net.minecraft.Util.ioPool());
        return false;
    }

    static Glyph of(int c) {
        if (c == ' ') return SPACE;
        if (plain == null) readPlain();
        if (c < 127) return plain[c] == null ? SPACE : plain[c];
        Glyph g = made.get(c);
        if (g != null) return g;
        String hex = big == null ? null : big.get(c);
        if (hex == null) return SPACE;
        int wide = hex.length() / 16 * 4, left = wide, right = 0;
        BitSet b = new BitSet();
        for (int y = 0; y < 16; y++) for (int x = 0; x < wide; x++) if ((Character.digit(hex.charAt((y * wide + x) / 4), 16) >> (3 - x % 4) & 1) != 0) { left = Math.min(left, x); right = Math.max(right, x + 1); b.set(y * 40 + x); }
        if (right == 0) g = SPACE;
        else {
            BitSet t = new BitSet();
            for (int y = 0; y < 16; y++) for (int x = left; x < right; x++) if (b.get(y * 40 + x)) t.set(y * 40 + x - left);
            g = new Glyph(right - left + 2, t);
        }
        made.put(c, g);
        return g;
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

    static int width(String s) { int[] w = {0}; s.codePoints().forEach(c -> w[0] += of(c).wide); return Math.max(0, w[0] - 2); }
}
