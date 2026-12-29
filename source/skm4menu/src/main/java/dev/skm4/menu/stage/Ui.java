package dev.skm4.menu.stage;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

import static dev.skm4.menu.stage.Calc.*;
import static org.lwjgl.opengl.GL32C.*;

/**
 * Flat drawing on top of the stage: buttons, bar, letters. Everything is made of whole screen pixels, so it is sharp at every window size.
 * Places are given on a grid of 480 x 270 that is fitted into the middle of the window. The camera is fitted the same way, so boards and letters stay together.
 */
public final class Ui {
    private static final int STRIDE = 20;
    private static final String V = "in vec2 aPos; in vec2 aUv; in vec4 aCol; uniform vec2 uSize; out vec2 vUv; out vec4 vCol; void main() { vUv = aUv; vCol = aCol; gl_Position = vec4(aPos.x / uSize.x * 2. - 1., 1. - aPos.y / uSize.y * 2., 0., 1.); }";
    private static final String F = "in vec2 vUv; in vec4 vCol; uniform sampler2D uTex; uniform float uUse; out vec4 o; void main() { o = vCol * mix(vec4(1.), texture(uTex, vUv), uUse); }";

    private int program, vao, vbo, title;
    private ByteBuffer data = MemoryUtil.memAlloc(STRIDE * 6 * 4096);
    private int solid;
    private boolean titled;
    public int width, height, target;
    /** Screen pixels for one step of the grid, and the corner of the grid. */
    public double scale, left, top;
    /** Size of one drawn pixel of the letters and edges. */
    public int px;
    /** Seconds, for things that shimmer. */
    public double time;
    private float alpha = 1;

    public void init(ByteBuffer titleRgba, int w, int h) { try (Gl.Guard g = new Gl.Guard()) { setUp(titleRgba, w, h); } }

    private void setUp(ByteBuffer titleRgba, int w, int h) {
        program = Gl.program(V, F, "aPos", "aUv", "aCol");
        vao = glGenVertexArrays();
        vbo = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vbo);
        glEnableVertexAttribArray(0); glEnableVertexAttribArray(1); glEnableVertexAttribArray(2);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, STRIDE, 0);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, STRIDE, 8);
        glVertexAttribPointer(2, 4, GL_UNSIGNED_BYTE, true, STRIDE, 16);
        glBindVertexArray(0);
        title = Gl.texture(GL_RGBA8, w, h, GL_RGBA, GL_UNSIGNED_BYTE, titleRgba, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 5);
        glGenerateMipmap(GL_TEXTURE_2D);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        titleRatio = (double) h / w;
    }

    public double titleRatio = .372;

    public void begin(int w, int h, double seconds) {
        time = seconds;
        measure(w, h);
        data.clear();
        solid = 0;
        titled = false;
        alpha = 1;
    }

    /** Fits the grid into a window of this size. */
    public void measure(int w, int h) {
        width = w; height = h;
        scale = Math.min(w / 480., h / 270.);
        left = (w - 480 * scale) / 2;
        top = (h - 270 * scale) / 2;
        px = Math.max(1, (int) Math.round(scale));
    }

    /** Grid to screen. */
    public double x(double g) { return left + g * scale; }
    public double y(double g) { return top + g * scale; }
    public void alpha(double a) { alpha = (float) clamp(a); }

    /** Draws everything since begin(). */
    public void end() {
        try (Gl.Guard g = new Gl.Guard()) {
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            int n = data.position() / STRIDE;
            glBufferData(GL_ARRAY_BUFFER, data.duplicate().order(data.order()).flip(), GL_STREAM_DRAW);
            glUseProgram(program);
            glUniform2f(glGetUniformLocation(program, "uSize"), width, height);
            glUniform1i(glGetUniformLocation(program, "uTex"), 0);
            glViewport(0, 0, width, height);
            glEnable(GL_BLEND);
            glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, title);
            int use = glGetUniformLocation(program, "uUse");
            int first = titled ? solid : n;
            glUniform1f(use, 0);
            glDrawArrays(GL_TRIANGLES, 0, first);
            if (titled) {
                glUniform1f(use, 1);
                glDrawArrays(GL_TRIANGLES, first, 6);
                glUniform1f(use, 0);
                glDrawArrays(GL_TRIANGLES, first + 6, n - first - 6);
            }
        }
    }

    /* ---------- basic shapes, in screen pixels ---------- */

    private void corner(double x, double y, float u, float v, int argb) {
        data.putFloat((float) x).putFloat((float) y).putFloat(u).putFloat(v);
        data.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) ((argb >>> 24) * alpha));
    }

    private void quad(double x1, double y1, double x2, double y2, int a, int b, int c, int d) {
        if (x2 <= x1 || y2 <= y1) return;
        if (data.remaining() < STRIDE * 6) data = MemoryUtil.memRealloc(data, data.capacity() * 2);
        corner(x1, y1, 0, 0, a); corner(x1, y2, 0, 1, b); corner(x2, y2, 1, 1, c);
        corner(x1, y1, 0, 0, a); corner(x2, y2, 1, 1, c); corner(x2, y1, 1, 0, d);
    }

    public void rect(double x1, double y1, double x2, double y2, int argb) { quad(Math.round(x1), Math.round(y1), Math.round(x2), Math.round(y2), argb, argb, argb, argb); }
    /** Colour from top to bottom. */
    public void shade(double x1, double y1, double x2, double y2, int above, int below) { quad(Math.round(x1), Math.round(y1), Math.round(x2), Math.round(y2), above, below, below, above); }

    /** Colour from left to right. */
    public void across(double x1, double y1, double x2, double y2, int from, int to) { quad(Math.round(x1), Math.round(y1), Math.round(x2), Math.round(y2), from, from, to, to); }

    /** The logo. Only once per picture. */
    public void logo(double gx, double gy, double gw, double a) {
        if (a <= 0 || titled) return;
        solid = data.position() / STRIDE;
        titled = true;
        int c = (int) (clamp(a) * 255) << 24 | 0xffffff;
        quad(x(gx), y(gy), x(gx + gw), y(gy) + gw * scale * titleRatio, c, c, c, c);
    }

    public static int mix(int a, int b, double k) {
        k = clamp(k);
        int o = 0;
        for (int s = 0; s < 32; s += 8) o |= (int) Math.round(lerp(a >>> s & 255, b >>> s & 255, k)) << s;
        return o;
    }
    public static int solid(int rgb) { return 0xff000000 | rgb; }
    public static int see(int rgb, double a) { return (int) (clamp(a) * 255) << 24 | rgb & 0xffffff; }

    /* ---------- letters ---------- */

    /** One line of pixel letters. k: screen pixels per letter pixel. */
    public void text(String s, double x, double y, int k, int argb) {
        int ox = (int) Math.round(x), oy = (int) Math.round(y);
        for (int i = 0; i < s.length(); i++) {
            int[] r = Letters.rows(s.charAt(i));
            for (int j = 0; j < 7; j++) for (int b = 0; b < 5; b++) {
                if ((r[j] >> 4 - b & 1) == 0) continue;
                int n = 1;
                while (b + n < 5 && (r[j] >> 4 - b - n & 1) == 1) n++;
                int ax = ox + (i * 6 + b) * k, ay = oy + j * k;
                quad(ax, ay, ax + n * k, ay + k, argb, argb, argb, argb);
                b += n;
            }
        }
    }

    public void shadowed(String s, double x, double y, int k, int argb, int shadow) { text(s, x + k, y + k, k, shadow); text(s, x, y, k, argb); }
    /** Biggest letter size up to want, so that the text is not wider than room. */
    public static int fit(String s, double room, int want) { int k = want; while (k > 1 && Letters.width(s) * k > room) k--; return k; }

    /** Breaks a text into lines of at most n letters. */
    public static java.util.List<String> lines(String s, int n) {
        java.util.List<String> o = new java.util.ArrayList<>();
        for (String part : s.split("\n")) {
            StringBuilder b = new StringBuilder();
            for (String w : part.trim().split("\\s+")) {
                while (w.length() > n) { if (b.length() > 0) { o.add(b.toString()); b.setLength(0); } o.add(w.substring(0, n)); w = w.substring(n); }
                if (b.length() > 0 && b.length() + 1 + w.length() > n) { o.add(b.toString()); b.setLength(0); }
                if (b.length() > 0) b.append(' ');
                b.append(w);
            }
            o.add(b.toString());
        }
        return o;
    }

    /* ---------- small pictures on the buttons ---------- */

    private static final java.util.Map<String, String[]> ICONS = new java.util.HashMap<>();
    static {
        ICONS.put("join", new String[] {".#########.", ".#.......#.", ".#.##.##.#.", ".#.##.##.#.", ".#.......#.", ".#.##.##.#.", ".#.##.##.#.", ".#.....#.#.", ".#.##.##.#.", ".#.##.##.#.", "###########"});
        ICONS.put("single", new String[] {"........##.", ".......####", "......###.#", ".....###.#.", "....###.#..", "...###.#...", "..###.#....", ".###.#.....", ".##.#......", ".###.......", "##........."});
        ICONS.put("multi", new String[] {"...........", ".##.....##.", "####...####", "####...####", ".##..#..##.", "....###....", "###.###.###", "####.#.####", "###.###.###", "##.#####.##", "...#####..."});
        ICONS.put("mods", new String[] {"....###....", ".##.###.##.", ".#########.", "..###.###..", "###.....###", "###..#..###", "###.....###", "..###.###..", ".#########.", ".##.###.##.", "....###...."});
        ICONS.put("options", new String[] {"...........", "..###......", "#######.###", "..###......", "...........", "......###..", "###.#######", "......###..", "...........", ".###.......", "######.####"});
        ICONS.put("quit", new String[] {"######.....", "#..........", "#......#...", "#......##..", "#..#######.", "#..########", "#..#######.", "#......##..", "#......#...", "#..........", "######....."});
        ICONS.put("credits", new String[] {".....#.....", ".....#.....", "....###....", "....###....", "###########", ".#########.", "..#######..", "...#####...", "..#######..", "..###.###..", ".##.....##."});
        ICONS.put("play", new String[] {"..##.......", "..####.....", "..######...", "..########.", "..#########", "..#########", "..#########", "..########.", "..######...", "..####.....", "..##......."});
        ICONS.put("stats", new String[] {"...........", "........###", "........###", "........###", "....###.###", "....###.###", "....###.###", "###.###.###", "###.###.###", "###.###.###", "###########"});
        ICONS.put("keys", new String[] {"...........", "...........", "###########", "#.#.#.#.#.#", "###########", "##.#.#.#.##", "###########", "##.......##", "###########", "...........", "..........."});
        ICONS.put("skin", new String[] {"...........", ".###...###.", "#####.#####", "###########", "##.#####.##", "...#####...", "...#####...", "...#####...", "...#####...", "...#####...", "..........."});
        ICONS.put("back", new String[] {"...........", "....#......", "...##......", "..###......", ".##########", "###########", ".##########", "..###......", "...##......", "....#......", "..........."});
        ICONS.put("again", new String[] {"...#####.#.", "..##...###.", ".##....###.", "##....####.", "##.........", "##.........", "##.......##", ".##.....##.", "..##...##..", "...#####...", "..........."});
    }

    public void icon(String name, double x, double y, int k, int argb) {
        String[] a = ICONS.get(name);
        if (a == null) return;
        int ox = (int) Math.round(x), oy = (int) Math.round(y);
        for (int j = 0; j < a.length; j++) for (int i = 0; i < 11; i++) {
            if (a[j].charAt(i) != '#') continue;
            int n = 1;
            while (i + n < 11 && a[j].charAt(i + n) == '#') n++;
            quad(ox + i * k, oy + j * k, ox + (i + n) * k, oy + (j + 1) * k, argb, argb, argb, argb);
            i += n;
        }
    }

    /* ---------- buttons ---------- */

    /** Face, light edge, dark side, letters. */
    public record Paint(int face, int light, int side, int ink) {}
    public static final Paint GOLD = new Paint(0xf2b01e, 0xffe27a, 0xa85a0c, 0x4a1210), RED = new Paint(0xad3a34, 0xdd7566, 0x6a1c1a, 0xfff6dc), BLUE = new Paint(0x365ea8, 0x7a9fdb, 0x1d386c, 0xfff6dc),
            GREEN = new Paint(0x418a38, 0x83c66a, 0x245420, 0xfff6dc), CREAM = new Paint(0xeadcb2, 0xfffbe6, 0x9a8453, 0x4a1210),
            /* the bunga raya */ HIBISCUS = new Paint(0xbe2066, 0xea5898, 0x6e0c3a, 0xfff6dc), OFF = new Paint(0x8d8a82, 0xa5a299, 0x5f5c56, 0x38352f);

    /** One button: what the player does to it and how far it has moved. The movement is a spring, so it is quick, a little lively and never late. */
    public static final class Key {
        public boolean over, focus, down, enabled = true;
        private double lift, liftSpeed, press, pressSpeed, glow, sweep = 9, ring;
        /** Seconds since it appeared; negative: not yet. */
        public double age = 9;
        private boolean was;

        public void update(double dt) {
            dt = Math.min(dt, .05);
            boolean on = enabled && (over || focus);
            if (on && !was) sweep = 0;
            was = on;
            sweep += dt;
            age += dt;
            glow = follow(glow, on ? 1 : 0, 16, dt);
            ring = follow(ring, focus && enabled ? 1 : 0, 18, dt);
            for (int i = 0; i < 4; i++) {
                double h = dt / 4;
                liftSpeed += (((on && !down ? 1 : 0) - lift) * 620 - liftSpeed * 24) * h;
                lift += liftSpeed * h;
                pressSpeed += (((down && enabled ? 1 : 0) - press) * 1500 - pressSpeed * 42) * h;
                press += pressSpeed * h;
            }
        }

        /** A press without a mouse, for the keyboard. */
        public void tap() { pressSpeed = 42; }
        /** Pressed all the way down, for the moment after a click. */
        public double pressed() { return press; }
    }

    /** Draws a button. x, y, w, h: its resting face on the screen. The dark side below the face is what makes it look like a key that can be pushed. */
    public void button(Key k, String label, String icon, Paint p, double x, double y, double w, double h, int letter) {
        if (k.age < 0) return;
        float was = alpha;
        Face f = face(k, label, p, x, y, w, h);
        p = f.paint;
        int e = f.e, bx = f.x, fy = f.y, bw = f.w, bh = f.h;
        // picture and letters move with the face
        int ink = solid(p.ink), ik = icon == null ? 0 : letter, tw = Letters.width(label) * letter, gap = icon == null ? 0 : (tw + 16 * letter > bw - 10 * e ? 3 : 5) * letter, all = tw + 11 * ik + gap;
        if (icon != null && all > bw - 4 * e) { ik = 0; gap = 0; all = tw; }
        double tx = bx + (bw - all) / 2., ty = fy + (bh - 7 * letter) / 2.;
        int under = !k.enabled ? 0 : p.ink == GOLD.ink() ? see(0xffffff, .38) : see(0x000000, .38);
        if (ik > 0) {
            double nod = Math.round(Math.sin(clamp(k.sweep / .35) * Math.PI) * 1.5) * letter * (k.enabled ? 1 : 0);
            icon(icon, tx + ik, fy + (bh - 11 * ik) / 2. + ik - nod, ik, under);
            icon(icon, tx, fy + (bh - 11 * ik) / 2. - nod, ik, ink);
        }
        shadowed(label, tx + 11 * ik + gap, ty, letter, ink, under);
        alpha = was;
    }

    /**
     * A key with a picture on the left, a big word and a line of small words under it.
     * shine: 0 to 1 while a band of light runs over it, else below 0; strength: how bright that band is. badge: the word on a small tag at the corner, or null.
     */
    public void wide(Key k, String label, String icon, String[] words, Paint p, double x, double y, double w, double h, double shine, double strength, String badge, double bob) {
        if (k.age < 0) return;
        float was = alpha;
        Face f = face(k, label, p, x, y, w, h);
        p = f.paint;
        int e = f.e, bx = f.x, fy = f.y, bw = f.w, bh = f.h, room = bw - 8 * e;
        if (k.enabled && shine >= 0 && shine <= 1) sweep(bx + e, fy + e, bw - 2 * e, bh - 2 * e, shine, strength);
        int letters = 0;
        for (String s : words) letters += Letters.width(s);
        int big = fit(label, room - 16 * px, 2 * px), small = px;
        while (small > 1 && (letters + 5 * (words.length - 1)) * small > room) small--;
        // the picture is as big as the two lines beside it allow
        int ik = Math.max(1, big), gap = 6 * px, between = 9 * small;
        int line = letters * small + between * (words.length - 1), block = Math.max(Letters.width(label) * big, line);
        while (ik > 1 && 11 * ik + gap + block > room) ik--;
        if (11 * ik + gap + block > room) { between = 7 * small; line = letters * small + between * (words.length - 1); block = Math.max(Letters.width(label) * big, line); }
        boolean pic = 11 * ik + gap + block <= room;
        int left = bx + (bw - block - (pic ? 11 * ik + gap : 0)) / 2 + (pic ? 11 * ik + gap : 0);
        int ink = solid(p.ink), under = k.enabled ? see(0x000000, .45) : 0;
        int tall = 7 * big + 4 * px + 7 * small, ty = fy + (bh - tall + 1) / 2;
        if (pic) {
            double nod = Math.round(Math.sin(clamp(k.sweep / .35) * Math.PI) * 1.5) * px * (k.enabled ? 1 : 0);
            int ix = left - gap - 11 * ik, iy = (int) Math.round(fy + (bh - 11 * ik) / 2. - nod);
            icon(icon, ix + px, iy + px, ik, under);
            icon(icon, ix, iy, ik, ink);
        }
        shadowed(label, left + (block - Letters.width(label) * big) / 2, ty, big, ink, under);
        int sx = left + (block - line) / 2, sy = ty + 7 * big + 4 * px;
        for (int i = 0; i < words.length; i++) {
            shadowed(words[i], sx, sy, small, 0xffffe4ef, under);
            sx += Letters.width(words[i]) * small;
            if (i < words.length - 1) { int dx = sx + (between - small) / 2; rect(dx, sy + 3 * small, dx + small, sy + 4 * small, 0xffffd84a); }
            sx += between;
        }
        if (badge != null) {
            int tw = Letters.width(badge) * px + 6 * px, th = 11 * px, tx = bx + bw - tw + 5 * px, top = fy - 7 * px + (int) Math.round(bob) * e;
            rect(tx - e, top, tx + tw + e, top + th, 0xff2a120c);
            rect(tx, top - e, tx + tw, top + th + e, 0xff2a120c);
            rect(tx, top, tx + tw, top + th, 0xffffd84a);
            rect(tx, top, tx + tw, top + e, 0xfffff3b0);
            rect(tx, top + th - e, tx + tw, top + th, 0xffd8961a);
            text(badge, tx + 3 * px, top + 2 * px, px, 0xff5a0a2c);
        }
        alpha = was;
    }

    /** Where the face of a key has come to rest or moved, and in which colours. */
    private record Face(int e, int x, int y, int w, int h, Paint paint) {}

    /** The key without what is written on it. Leaves alpha faded in for the writing: the caller puts it back. */
    private Face face(Key k, String label, Paint p, double x, double y, double w, double h) {
        double in = k.age > .5 ? 1 : 1 - Math.pow(1 - k.age / .5, 3) * Math.cos(k.age / .5 * 5.2);
        int e = Math.max(1, Math.min(px, (int) (h / 9)));
        if (!k.enabled) p = OFF;
        double deep = 4 * e, a = clamp(k.age * 6);
        alpha *= (float) a;
        double drop = (1 - in) * h * .7;
        int bx = (int) Math.round(x), bw = (int) Math.round(w), bh = (int) Math.round(h), base = (int) Math.round(y + deep + drop);
        // face: up when the mouse is on it, down onto the ground when pressed
        double move = k.enabled ? -k.lift * 2.4 * e + k.press * (deep - .5 * e) + Math.max(0, k.lift) * k.press * 2.4 * e : deep - e;
        int fy = (int) Math.round(y + drop + Math.min(move, deep));
        double held = k.enabled ? clamp(k.press) : 0;
        int face = mix(mix(solid(p.face), solid(p.light), .5 * k.glow * (1 - held)), solid(p.side), .3 * held), side = solid(p.side), light = mix(solid(p.light), 0xffffffff, .35 * k.glow), low = mix(solid(p.face), solid(p.side), .45);
        // shadow on the ground, wider when the button is up
        double up = base - fy;
        for (int i = 0; i < 3; i++) rect(bx - (2 - i) * e + e, base + bh - e + i, bx + bw + (2 - i) * e - e, base + bh + (3 - i) * e, 0x28000000);
        if (k.ring > .02) ring(bx, fy, bw, base + bh - fy, e, k.ring);
        // dark edge around everything, corners cut by one pixel; it lights up under the mouse
        int edge = mix(mix(side, 0xff120806, .62), 0xfffff6d8, k.enabled ? k.glow * (1 - held) * (1 - clamp(k.ring)) : 0);
        rect(bx - e, fy + e, bx + bw + e, base + bh - e, edge);
        rect(bx, fy - e, bx + bw, base + bh + e, edge);
        rect(bx + e, fy - e, bx + bw - e, base + bh, edge);
        // side, then face
        if (up > 0) { rect(bx, fy + bh - e, bx + bw, base + bh, side); rect(bx + e, base + bh - e, bx + bw - e, base + bh, mix(side, 0xff000000, .25)); }
        rect(bx, fy, bx + bw, fy + bh, face);
        shade(bx, fy, bx + bw, fy + bh, see(0xffffff, .13), see(0x000000, .10));
        grain(bx, fy, bw, bh, e, label.hashCode());
        rect(bx, fy, bx + bw, fy + e, light);
        rect(bx, fy + e, bx + e, fy + bh - e, mix(face, light, .6));
        rect(bx, fy + bh - e, bx + bw, fy + bh, low);
        rect(bx + bw - e, fy + e, bx + bw, fy + bh - e, low);
        if (held > .02) { shade(bx, fy, bx + bw, fy + 4 * e, see(p.side, .9 * held), see(p.side, 0)); rect(bx, fy, bx + e, fy + bh, see(p.side, .6 * held)); }
        if (k.enabled && k.sweep < .45) sweep(bx + e, fy + e, bw - 2 * e, bh - 2 * e, k.sweep / .45);
        return new Face(e, bx, fy, bw, bh, p);
    }

    /** A groove with a knob in it. */
    public void slider(Key k, String label, double value, double x, double y, double w, double h, int letter) {
        int e = Math.max(1, Math.min(px, (int) (h / 9))), bx = (int) Math.round(x), by = (int) Math.round(y + 4 * e), bw = (int) Math.round(w), bh = (int) Math.round(h);
        if (k.ring > .02) ring(bx, by, bw, bh, e, k.ring);
        rect(bx - e, by + e, bx + bw + e, by + bh - e, 0xff2a120c);
        rect(bx + e, by - e, bx + bw - e, by + bh + e, 0xff2a120c);
        rect(bx, by, bx + bw, by + bh, 0xff3b2415);
        rect(bx, by, bx + bw, by + 2 * e, 0xff1b0d0a);
        rect(bx, by + bh - e, bx + bw, by + bh, 0xff6a4527);
        int kw = Math.max(6 * e, bh / 2), kx = (int) Math.round(bx + clamp(value) * (bw - kw)), lift = (int) Math.round(k.lift * e - Math.max(0, k.press) * e);
        rect(bx + e, by + 2 * e, kx, by + bh - e, 0xff9a6a1a);
        rect(kx - e, by - 2 * e - lift, kx + kw + e, by + bh + 2 * e, 0xff2a120c);
        rect(kx, by - e - lift, kx + kw, by + bh + e, solid(GOLD.side));
        rect(kx, by - e - lift, kx + kw, by + bh - 2 * e - lift, mix(solid(GOLD.face), solid(GOLD.light), .4 * k.glow));
        rect(kx, by - e - lift, kx + kw, by - lift, solid(GOLD.light));
        outlined(label, bx + (bw - Letters.width(label) * letter) / 2., by + (bh - 7 * letter) / 2., letter, 0xfffff6dc);
    }

    /** Frame for the keyboard: white with a dark line around it, closed, drawn on top of the neighbours. */
    private void ring(double x, double y, double w, double h, int e, double a) {
        int d = see(0x2a0f0f, a), c = see(0xffffff, a);
        rect(x - 4 * e, y - 4 * e, x + w + 4 * e, y + h + 4 * e, d);
        rect(x - 3 * e, y - 3 * e, x + w + 3 * e, y + h + 3 * e, c);
    }

    /** Light and dark pixels like in a block texture. */
    private void grain(int x, int y, int w, int h, int e, int seed) {
        int cols = w / e, rows = h / e;
        for (int i = 0, n = cols * rows / 14; i < n; i++) {
            int r = (seed * 31 + i) * 0x9E3779B1;
            r ^= r >>> 15; r *= 0x85EBCA77; r ^= r >>> 13;
            int cx = (r & 0xffff) * cols >> 16, cy = (r >>> 16) * rows >> 16, len = 1 + (r >>> 5 & 1);
            rect(x + cx * e, y + cy * e, Math.min(x + w, x + (cx + len) * e), y + (cy + 1) * e, (r & 64) == 0 ? 0x12ffffff : 0x12000000);
        }
    }

    /** A band of light that runs over the face once. */
    private void sweep(int x, int y, int w, int h, double u) { sweep(x, y, w, h, u, .22); }
    private void sweep(int x, int y, int w, int h, double u, double strength) {
        int e = Math.max(1, px);
        double at = -h + (w + 2 * h) * ss(0, 1, u), band = h * .8;
        for (int j = 0; j < h; j += e) {
            double a = Math.max(0, at - j * .6), b = Math.min(w, at - j * .6 + band);
            if (b > a) rect(x + a, y + j, x + b, Math.min(y + h, y + j + e), see(0xffffff, strength));
        }
    }

    /* ---------- loading bar ---------- */

    /** The bar that later becomes the Join button. done: real progress from 0 to 1, or below 0 if unknown. busy: full, but the game still works. morph: 0 bar, 1 button. */
    public void bar(double done, boolean busy, String what, double x, double y, double w, double h, double a) {
        if (a <= 0) return;
        float was = alpha;
        alpha *= (float) a;
        int e = px, bx = (int) Math.round(x), by = (int) Math.round(y), bw = (int) Math.round(w), bh = (int) Math.round(h);
        rect(bx - e, by + e, bx + bw + e, by + bh + 2 * e, 0x50000000);
        rect(bx - e, by, bx + bw + e, by + bh, 0xff2a120c);
        rect(bx, by - e, bx + bw, by + bh + e, 0xff2a120c);
        rect(bx, by, bx + bw, by + bh, 0xff7a4a22);
        rect(bx, by, bx + bw, by + e, 0xffb27a3e);
        rect(bx, by + bh - e, bx + bw, by + bh, 0xff4d2b12);
        grain(bx, by, bw, bh, e, 77);
        int ix = bx + 2 * e, iy = by + 2 * e, iw = bw - 4 * e, ih = bh - 4 * e;
        rect(ix, iy, ix + iw, iy + ih, 0xff1b0d0a);
        rect(ix, iy, ix + iw, iy + e, 0xff0d0605);
        double full = clamp(done) * iw;
        if (full > 0) {
            int c = 0xfff2b01e;
            rect(ix, iy, ix + full, iy + ih, c);
            rect(ix, iy, ix + full, iy + e, 0xffffe27a);
            rect(ix, iy + ih - e, ix + full, iy + ih, 0xffb8650f);
            // light runs along the filled part: the game is alive
            double at = mod(time * (busy ? .55 : .4), 1) * (iw + 60 * e) - 30 * e;
            for (int i = 0; i < 6; i++) { double p = at + i * 3 * e, q = Math.min(p + 3 * e, full); if (q > Math.max(0, p)) rect(ix + Math.max(0, p), iy, ix + q, iy + ih, see(0xffffff, .3 * Math.sin((i + .5) / 6 * Math.PI))); }
            if (!busy && done < 1) rect(ix + full - e, iy, ix + full, iy + ih, 0xfffff3c0);
        }
        // steps of a ruler, so that small progress can be seen
        for (int i = 1; i < 20; i++) rect(ix + iw * i / 20., iy, ix + iw * i / 20. + Math.max(1, e / 2), iy + ih, 0x30000000);
        String pct = busy || done < 0 ? "" : (int) Math.floor(clamp(done) * 100) + "%";
        int k = pct.isEmpty() ? fit(what, bw, px) : fit(what + "          ", bw, px);
        double ty = by - 12 * k;
        outlined(what, bx + (bw - Letters.width(what) * k) / 2., ty, k, 0xfffff6dc);
        if (!pct.isEmpty()) outlined(pct, bx + bw - Letters.width(pct) * k, ty, k, 0xffffd84a);
        alpha = was;
    }

    /** Letters that can be read on any background. */
    public void outlined(String s, double x, double y, int k, int argb) {
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 2; dy++) if (dx != 0 || dy != 0) text(s, x + dx * k, y + dy * k, k, 0xff24100b);
        text(s, x, y, k, argb);
    }

    /* ---------- boards ---------- */

    /** A dark strip behind a short text. */
    public void strip(double x1, double y1, double x2, double y2) { rect(x1 + px, y1 - px, x2 - px, y2 + px, 0xd82a1512); rect(x1, y1, x1 + px, y2, 0xd82a1512); rect(x2 - px, y1, x2, y2, 0xd82a1512); }

    /** A wooden notice board. */
    public void sign(double x1, double y1, double x2, double y2, double a) {
        float was = alpha;
        alpha *= (float) a;
        int e = px;
        rect(x1 + 2 * e, y1 + 3 * e, x2 + 3 * e, y2 + 4 * e, 0x55000000);
        rect(x1 - e, y1, x2 + e, y2, 0xff2a120c);
        rect(x1, y1 - e, x2, y2 + e, 0xff2a120c);
        rect(x1, y1, x2, y2, 0xff8a5628);
        grain((int) x1, (int) y1, (int) (x2 - x1), (int) (y2 - y1), e, 5);
        rect(x1, y1, x2, y1 + e, 0xffc18848);
        rect(x1, y2 - e, x2, y2, 0xff5b3417);
        rect(x1 + 4 * e, y1 + 4 * e, x2 - 4 * e, y2 - 4 * e, 0xff16302a);
        rect(x1 + 4 * e, y1 + 4 * e, x2 - 4 * e, y1 + 5 * e, 0xff0c1c18);
        grain((int) x1 + 4 * e, (int) y1 + 5 * e, (int) (x2 - x1) - 8 * e, (int) (y2 - y1) - 9 * e, e, 9);
        for (int i = 0; i < 4; i++) { double cx = i % 2 == 0 ? x1 + 1.5 * e : x2 - 2.5 * e, cy = i < 2 ? y1 + 1.5 * e : y2 - 2.5 * e; rect(cx, cy, cx + e, cy + e, 0xffe9c98a); }
        alpha = was;
    }
}
