package dev.skm4.flags.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import dev.skm4.flags.Design;
import dev.skm4.flags.SKM4Flags;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Large pictures that hold all painted designs, so that everything in view is drawn in one go. */
public final class Atlas {
    private Atlas() {}

    private static final int SIDE = 2048, LEVELS = 3, PAD = 8, PAGES = 4;
    /** No more than this is painted in one frame, so that walking up to a decorated school does not stutter. */
    private static final int PER_FRAME = 6;
    /** And nothing more once painting has taken this long in one frame, in nanoseconds. */
    private static final long TIME = 6_000_000;

    /** Where a picture lies: the page and its corners, 0 to 1. */
    public static final class Slot {
        final Page page;
        public final float u0, v0, u1, v1;
        Slot(Page p, int x, int y, int w, int h) { page = p; u0 = (float) x / SIDE; v0 = (float) y / SIDE; u1 = (float) (x + w) / SIDE; v1 = (float) (y + h) / SIDE; }
        public RenderType type() { return page.type; }
    }
    private record Key(Design design, int wide, int high, boolean flies, boolean back) {}

    static final class Page extends AbstractTexture {
        final ResourceLocation id;
        final RenderType type;
        int shelfY, shelfH, x;
        final List<int[]> shelves = new ArrayList<>();
        Page(int n) {
            id = SKM4Flags.id("atlas/" + n);
            type = RenderType.entityCutoutNoCull(id);
            TextureUtil.prepareImage(getId(), LEVELS, SIDE, SIDE);
            Minecraft.getInstance().getTextureManager().register(id, this);
        }
        @Override public void load(ResourceManager m) {}
        /** The game asks for hard pixels without smaller copies; far away those would flicker. */
        @Override public void setFilter(boolean blur, boolean mipmap) { super.setFilter(false, true); }

        void empty() { shelves.clear(); shelfY = 0; }

        /** A free place, or null. Shelves: every row holds pictures of about the same height. */
        int[] room(int w, int h) {
            for (int[] s : shelves) if (s[1] >= h && s[1] <= h * 1.3F + 8 && s[2] + w <= SIDE) { int[] r = {s[2], s[0]}; s[2] += w; return r; }
            if (shelfY + h > SIDE) return null;
            int[] s = {shelfY, h, w};
            shelves.add(s);
            shelfY += h;
            return new int[] {0, s[0]};
        }
    }

    private static final List<Page> pages = new ArrayList<>();
    /** Two more pages for what is being changed in the designer, where every step of a slider is a new picture. They take turns, and the older one is emptied. */
    private static final Page[] drafts = new Page[2];
    private static int turn;
    /** True while something is drawn that is still being changed. */
    static boolean draft;
    private static final Map<Key, Slot> slots = new HashMap<>();
    /** Goes up when all places have become invalid. */
    public static int age;
    private static int painted;
    private static long spent;
    private static long cleared = -100000;
    private static Slot white, grain;

    public static void nextFrame() { painted = 0; spent = 0; }
    /** Resource packs have changed: paint everything again. */
    static void forget() { Painter.forget(); Glyphs.forget(); clear(); }

    private static void clear() {
        slots.clear();
        for (Page p : pages) p.empty();
        for (Page p : drafts) if (p != null) p.empty();
        white = grain = null;
        age++;
    }

    /** A white patch, for everything that has just one colour. */
    public static Slot white() { if (white == null) fixed(); return white; }
    /** Light streaks along the height, for poles. */
    public static Slot grain() { if (grain == null) fixed(); return grain; }
    /** These two never lie on a draft page. */
    private static void fixed() { boolean was = draft; draft = false; basics(); draft = was; }

    private static void basics() {
        int[] w = new int[256], g = new int[256];
        java.util.Random r = new java.util.Random(4);
        int[] streak = new int[16];
        for (int i = 0; i < 16; i++) streak[i] = 205 + r.nextInt(50);
        for (int i = 0; i < 256; i++) { w[i] = -1; int s = Math.min(255, Math.max(170, streak[i % 16] + r.nextInt(22) - 11)); g[i] = 0xFF000000 | s << 16 | s << 8 | s; }
        white = fill(place(16, 16), new Painter.Picture(16, 16, w));
        grain = fill(place(16, 16), new Painter.Picture(16, 16, g));
    }

    /** The painted design. null: not painted yet, come back in the next frame. */
    public static Slot get(Design d, int wide, int high, boolean flies, boolean back) {
        if (white == null) fixed();
        Key k = new Key(d, wide, high, flies, back && d.readable());
        Slot s = slots.get(k);
        if (s != null) return s;
        if (painted >= PER_FRAME || spent > TIME || !Painter.ready(d)) return null;
        // First the place: without one nothing is painted, or a full atlas would cost six pictures in every frame.
        int[] size = Painter.size(d, wide, high);
        Place at = place(size[0], size[1]);
        if (at == null) return null;
        painted++;
        long t = System.nanoTime();
        s = fill(at, Painter.paint(d, wide, high, flies, k.back));
        spent += System.nanoTime() - t;
        slots.put(k, s);
        return s;
    }

    private record Place(Page page, int x, int y) {}
    private static int side(int n) { return n + 2 * PAD + 7 & ~7; }
    private static Slot fill(Place at, Painter.Picture p) {
        upload(at.page, p, at.x, at.y, side(p.w()), side(p.h()));
        return new Slot(at.page, at.x + PAD, at.y + PAD, p.w(), p.h());
    }

    /** Keeps a place free for a picture of this size. null: everything is full just now. */
    private static Place place(int pw, int ph) {
        int w = side(pw), h = side(ph);
        if (draft) {
            for (int i = 0; i < 2; i++) {
                if (drafts[turn] == null) drafts[turn] = new Page(PAGES + turn);
                Page g = drafts[turn];
                int[] r = g.room(w, h);
                if (r != null) return new Place(g, r[0], r[1]);
                turn ^= 1;
                Page next = drafts[turn];
                if (next != null) { next.empty(); slots.values().removeIf(s -> s.page == next); age++; }
            }
            return null;
        }
        for (int i = 0; ; i++) {
            if (i == pages.size()) {
                if (i == PAGES) {
                    // Everything is full: start over with what is in view. Not again and again if that is too much.
                    if (Util.getMillis() - cleared < 20000) return null;
                    cleared = Util.getMillis();
                    clear();
                    basics();
                    i = 0;
                } else pages.add(new Page(i));
            }
            Page g = pages.get(i);
            int[] r = g.room(w, h);
            if (r == null) continue;
            return new Place(g, r[0], r[1]);
        }
    }

    private static void upload(Page g, Painter.Picture p, int x, int y, int w, int h) {
        // The edge goes on into the margin, or the smaller copies would get dark seams.
        int[] a = new int[w * h];
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) a[j * w + i] = p.px()[Math.clamp(j - PAD, 0, p.h() - 1) * p.w() + Math.clamp(i - PAD, 0, p.w() - 1)];
        g.bind();
        for (int l = 0; l <= LEVELS; l++) {
            if (l > 0) { a = half(a, w, h); w /= 2; h /= 2; x /= 2; y /= 2; }
            try (NativeImage n = new NativeImage(w, h, false)) {
                for (int i = 0; i < a.length; i++) { int c = a[i]; n.setPixelRGBA(i % w, i / w, c & 0xFF00FF00 | (c & 255) << 16 | c >> 16 & 255); }
                n.upload(l, x, y, false);
            }
        }
        g.setFilter(false, true);
    }

    private static int[] half(int[] a, int w, int h) {
        int[] o = new int[w / 2 * (h / 2)];
        for (int j = 0; j < h / 2; j++) for (int i = 0; i < w / 2; i++) {
            int r = 0, g = 0, b = 0, n = 0;
            for (int k = 0; k < 4; k++) { int c = a[(j * 2 + k / 2) * w + i * 2 + k % 2]; if (c >>> 24 > 127) { n++; r += c >> 16 & 255; g += c >> 8 & 255; b += c & 255; } }
            o[j * (w / 2) + i] = n < 2 ? 0 : 0xFF000000 | r / n << 16 | g / n << 8 | b / n;
        }
        return o;
    }

    static String state() { return slots.size() + " designs on " + pages.size() + " pages"; }
}
