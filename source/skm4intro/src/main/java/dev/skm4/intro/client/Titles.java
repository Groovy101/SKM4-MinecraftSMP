package dev.skm4.intro.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.skm4.intro.SKM4Intro;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * Words on the picture. All of them come from the language files (skm4intro.*).
 * Sizes are parts of the picture's height, so they are the same at every GUI scale; whatever is too long for the picture is made smaller.
 * Letters that the film's own font doesn't have come from the game's.
 */
public final class Titles {
    /** Height of a capital letter in units of the font. */
    private static final float CAP = 7;
    /** Dots of the font per unit, in the files font/bold_1.json and so on. */
    private static final float[] SHARP = {2.5F, 5, 10, 18};
    private static final int BLACK = 0x0B0605, LIGHT_GOLD = 0xFFD468;

    private Titles() {}

    static int argb(float alpha, int rgb) { return (int) (Ease.clamp(alpha) * 255) << 24 | rgb & 0xFFFFFF; }

    /** The storyteller: one calm line in the lower part of the picture, from in to out (seconds of the scene). */
    public static void line(GuiGraphics g, Component text, float t, float in, float out, int width, int height) { line(g, text, t, in, out, width, height, 0.5F); }

    /** dark: how much the whole lower edge of the picture darkens behind it. Over snow a dark spot behind the words alone would look like dirt. */
    public static void line(GuiGraphics g, Component text, float t, float in, float out, int width, int height, float dark) {
        if (t <= in || t >= out) return;
        float a = Ease.smooth(t, in, in + 0.9F) * (1 - Ease.smooth(t, out - 0.7F, out)), size = height * 0.034F;
        // The letters keep drifting apart very slowly, as if the line was breathing out.
        float air = 0.055F + 0.045F * (1 - Ease.out((t - in) / 1.8F)) + 0.006F * (t - in), most = 0.055F + 0.006F * (out - in);
        Words[] rows = rows(text.getString(), size, most, width * 0.84F);
        float cap = fit(rows, size, most, width * 0.84F);
        float wide = wide(rows, cap, air), y = height * 0.815F - (rows.length - 1) * cap;
        if (dark > 0) {
            int from = (int) (height * 0.56F), full = (int) (height * 0.84F);
            g.fillGradient(-width, from, 2 * width, full, argb(0, BLACK), argb(dark * a, BLACK));
            g.fill(-width, full, 2 * width, 2 * height, argb(dark * a, BLACK));
            g.flush();
            shade(g, width / 2F, height * 0.815F - cap * 0.5F, wide * 1.05F + cap * 8, cap * (6 + rows.length), 0.64F * dark * a);
        }
        float gone = 1 - Ease.smooth(t, out - 0.7F, out);
        for (int r = 0; r < rows.length; r++) {
            float late = r * 0.45F;
            rows[r].draw(g, (width - rows[r].width(cap, air)) / 2, y + r * cap * 2.1F, cap, air, Look.CREAM, Look.CREAM, 1.25F, (i, k) -> {
                float s = Ease.smooth(t, in + late + k * 0.55F, in + late + k * 0.55F + 0.65F);
                return new Letter(s * gone, 0, (1 - s) * height * 0.012F, 1);
            });
        }
    }

    /** What the player has to do now, on the black card. */
    static void prompt(GuiGraphics g, Component text, float alpha, int width, int height) { prompt(g, text, alpha, 0.68F, width, height); }

    /** The player's name on "Click to play", above the request. */
    static void name(GuiGraphics g, String name, float alpha, int width, int height) {
        Words w = new Words(name, true);
        float air = 0.06F, cap = w.fit(height * 0.045F, air, width * 0.84F);
        w.draw(g, (width - w.width(cap, air)) / 2, height * 0.69F, cap, air, LIGHT_GOLD, Look.GOLD, 0, (i, k) -> new Letter(alpha, 0, 0, 1));
    }

    /** A short line around a middle, y is what it stands on. It becomes smaller rather than wider than most. */
    static void small(GuiGraphics g, String text, float x, float y, float cap, float most, int rgb, float alpha) {
        if (text.isEmpty()) return;
        Words w = new Words(text, false);
        cap = w.fit(cap, 0.07F, most);
        w.draw(g, x - w.width(cap, 0.07F) / 2, y, cap, 0.07F, rgb, rgb, 0, (i, k) -> new Letter(alpha, 0, 0, 1));
    }

    /** How wide that is. */
    static float wide(String text, float cap, float most) { return Math.min(most, new Words(text, false).width(cap, 0.07F)); }

    /** at: the line it stands on, as a part of the height. */
    static void prompt(GuiGraphics g, Component text, float alpha, float at, int width, int height) {
        Words w = new Words(text.getString(), false);
        float air = 0.1F, cap = w.fit(height * 0.028F, air, width * 0.84F);
        w.draw(g, (width - w.width(cap, air)) / 2, height * at, cap, air, Look.CREAM, Look.CREAM, 0, (i, k) -> new Letter(alpha, 0, 0, 1));
    }

    /** Somebody in the film speaks: name and words, written letter by letter. */
    public static void speech(GuiGraphics g, Component name, Component text, float t, float in, float out, int width, int height) {
        if (t <= in || t >= out) return;
        float gone = 1 - Ease.smooth(t, out - 0.45F, out), come = Ease.out((t - in) / 0.45F), a = Math.min(come, gone);
        Words[] says = rows(text.getString(), height * 0.034F, 0.03F, width * 0.8F);
        Words who = new Words(name.getString().toUpperCase(Locale.ROOT), true);
        float cap = fit(says, height * 0.034F, 0.03F, width * 0.8F), small = who.fit(height * 0.0215F, 0.22F, width * 0.8F);
        float wide = Math.max(wide(says, cap, 0.03F), who.width(small, 0.22F)), x = (width - wide) / 2;
        float y = height * (says.length == 1 ? 0.845F : 0.863F) - (says.length - 1) * cap * 2.05F + (1 - come) * height * 0.012F;
        float top = y - cap - height * 0.075F, bottom = height * (1 - Overlay.BARS) + 1, reach = wide * 0.5F + height * 0.16F;
        strip(g, width / 2F, top, bottom, reach, 0.66F * a);
        // A fine line of gold draws itself along the top of it.
        hair(g, width / 2F, top, reach * 0.94F * Ease.out((t - in) / 0.8F), px(height * 0.0022F), Look.GOLD, 0.9F * a);
        who.draw(g, x, y - cap - height * 0.026F, small, 0.22F, LIGHT_GOLD, Look.GOLD, 0.5F, (i, k) -> new Letter(a, 0, 0, 1));
        // Written at a reader's pace, but always done well before it goes.
        float pace = Math.min(1 / 26F, Math.max(0.3F, out - in - 1.6F) * 0.75F / Math.max(1, text.getString().length()));
        for (int r = 0; r < says.length; r++) {
            int before = r == 0 ? 0 : says[0].size();
            says[r].draw(g, x, y + r * cap * 2.05F, cap, 0.03F, 0xFFFFFF, Look.CREAM, 0.6F, (i, k) -> {
                float s = Ease.clamp((t - in - 0.3F - (before + i) * pace) / 0.13F);
                return new Letter(s * gone, 0, (1 - Ease.pop(s)) * height * 0.008F, 1);
            });
        }
    }

    /** The big name card when one of the three appears. right: on the right side of the picture. */
    public static void card(GuiGraphics g, Component name, Component role, float t, float in, float out, boolean right, int width, int height) {
        if (t <= in || t >= out) return;
        float side = right ? 1 : -1, leave = Ease.in((t - out + 0.5F) / 0.5F), gone = 1 - Ease.smooth(t, out - 0.45F, out);
        Words big = new Words(name.getString().toUpperCase(Locale.ROOT), true), small = new Words(role.getString().toUpperCase(Locale.ROOT), false);
        float room = width * 0.42F, cap = big.fit(height * 0.092F, 0.045F, room), little = small.fit(height * 0.027F, 0.24F, room);
        float wide = Math.max(big.width(cap, 0.045F), small.width(little, 0.24F)), edge = Math.min(width * 0.075F, height * 0.16F);
        // It never quite stops: a slow drift towards the middle until it leaves again.
        float drift = -side * (t - in) * height * 0.004F + side * leave * height * 0.12F;
        float x = (right ? width - edge - wide : edge) + drift, y = height * 0.6F;
        shade(g, x + wide / 2, y + height * 0.005F, wide * 0.85F + height * 0.12F, height * 0.27F, 0.74F * Ease.smooth(t, in, in + 0.5F) * gone);
        float bigX = right ? x + wide - big.width(cap, 0.045F) : x, smallX = right ? x + wide - small.width(little, 0.24F) : x;
        big.draw(g, bigX, y, cap, 0.045F, 0xFFFBEE, LIGHT_GOLD, 0.75F, (i, k) -> {
            // From the outside in, one letter after the other.
            float at = in + 0.05F + (right ? 1 - k : k) * 0.28F, s = Ease.clamp((t - at) / 0.55F);
            return new Letter(Ease.smooth(s * 1.7F) * gone, side * (1 - Ease.pop(s)) * height * 0.07F, 0, 1);
        });
        float line = Ease.smooth(t, in + 0.25F, in + 1.0F) * wide, thick = px(height * 0.0045F), ly = y + height * 0.03F;
        float from = right ? x + wide - line : x;
        fill(g, from, ly, from + line, ly + thick, argb((right ? 0.35F : 1) * gone, Look.GOLD), argb((right ? 1 : 0.35F) * gone, Look.GOLD));
        // A glint at the end that is being drawn.
        float tip = Ease.window(t, in + 0.25F, in + 0.45F, in + 0.8F, in + 1.15F);
        if (tip > 0) spark(g, right ? from : from + line, ly + thick / 2, height * 0.05F, LIGHT_GOLD, tip);
        small.draw(g, smallX, ly + thick + height * 0.026F + little, little, 0.24F, Look.CREAM, Look.CREAM, 1.25F, (i, k) -> {
            float s = Ease.smooth(t, in + 0.5F + k * 0.3F, in + 0.95F + k * 0.3F);
            return new Letter(s * gone, 0, (1 - s) * height * 0.01F, 1);
        });
    }

    /** Big words in the middle of the lower part, for a picture that has room there. */
    public static void word(GuiGraphics g, Component text, float t, float in, float out, int width, int height) { word(g, text, t, in, out, 0, width, height); }

    /** One word for a quick picture ("Build."). side: -1 is low on the left, 1 low on the right, both small enough to leave the picture to the people in it; 0 is the middle, larger. */
    public static void word(GuiGraphics g, Component text, float t, float in, float out, int side, int width, int height) {
        if (t <= in || t >= out) return;
        float s = Ease.clamp((t - in) / 0.3F), gone = 1 - Ease.smooth(t, out - 0.28F, out), a = Ease.clamp((t - in) / 0.1F) * gone;
        Words w = new Words(text.getString().toUpperCase(Locale.ROOT), true);
        float cap = side == 0 ? w.fit(height * 0.088F, 0.04F, width * 0.72F) : w.fit(height * 0.072F, 0.04F, width * 0.37F), edge = Math.min(width * 0.06F, height * 0.13F);
        // Large, a little too small, then right; after that it keeps growing by a hair.
        float size = Mth.lerp(Ease.pop(s), Math.min(side == 0 ? 1.55F : 1.9F, width * 0.97F / w.width(cap, 0.04F)), 1) * (1 + 0.012F * (t - in)) * (1 - 0.06F * (1 - gone));
        float wide = w.width(cap * size, 0.04F), foot = height * (side == 0 ? 0.8F : 0.822F), mid = foot - cap / 2, x = side < 0 ? edge : side > 0 ? width - edge - wide : (width - wide) / 2, line = foot + height * 0.024F, thick = px(height * 0.004F);
        shade(g, x + wide / 2, mid + cap * 0.1F, wide * 0.7F + height * 0.12F, cap * 2.1F, (side == 0 ? 0.6F : 0.5F) * a);
        w.draw(g, x, mid + cap * size / 2, cap * size, 0.04F, 0xFFFDF4, LIGHT_GOLD, 0.8F, (i, k) -> new Letter(a, 0, 0, 1));
        float drawn = Ease.out((t - in - 0.12F) / 0.5F);
        if (side == 0) hair(g, width / 2F, line, (wide * 0.5F + height * 0.02F) * drawn, thick, Look.GOLD, a);
        else fill(g, side < 0 ? x : x + wide - wide * drawn, line, side < 0 ? x + wide * drawn : x + wide, line + thick, argb(side < 0 ? a : a * 0.35F, Look.GOLD), argb(side < 0 ? a * 0.35F : a, Look.GOLD));
        // The punch itself: a short flash of light behind it.
        float hit = Ease.clamp((t - in) / 0.06F) * (1 - Ease.smooth(t, in + 0.06F, in + 0.55F));
        if (hit > 0) disc(g, Fx.LIGHT, x + wide / 2, mid, wide * 0.75F, cap * 1.5F, Look.GOLD, hit * 0.4F);
    }

    // ---- letters ----

    /** One row, or two when it would have to become much too small to fit into one. */
    private static Words[] rows(String text, float cap, float air, float most) {
        Words all = new Words(text, false);
        int cut = -1, mid = text.length() / 2;
        for (int i = text.indexOf(' '); i >= 0; i = text.indexOf(' ', i + 1)) if (cut < 0 || Math.abs(i - mid) < Math.abs(cut - mid)) cut = i;
        if (cut < 1 || all.fit(cap, air, most) > cap * 0.78F) return new Words[]{all};
        return new Words[]{new Words(text.substring(0, cut), false), new Words(text.substring(cut + 1), false)};
    }

    private static float fit(Words[] rows, float cap, float air, float most) {
        for (Words w : rows) cap = Math.min(cap, w.fit(cap, air, most));
        return cap;
    }

    private static float wide(Words[] rows, float cap, float air) {
        float wide = 0;
        for (Words w : rows) wide = Math.max(wide, w.width(cap, air));
        return wide;
    }

    /** How one letter is drawn: visibility, moved by (x, y) from its place, size. */
    record Letter(float alpha, float x, float y, float size) {}

    interface Motion {
        /** i: which letter, k: 0 for the first and 1 for the last. */
        Letter at(int i, float k);
    }

    /** One line of text in the film's font. Lengths are in GUI pixels, air is extra room after each letter as a part of the capital height. */
    static final class Words {
        private final Font font = Minecraft.getInstance().font;
        private final boolean bold;
        private final int[] code;
        private final Style[] style;
        private final float[] wide;
        private final float sum;

        Words(String text, boolean bold) {
            this.bold = bold;
            var codes = new it.unimi.dsi.fastutil.ints.IntArrayList();
            var styles = new java.util.ArrayList<Style>();
            // The game puts right-to-left languages into the order in which they are drawn, and joins their letters.
            Component.literal(text).getVisualOrderText().accept((i, s, c) -> { codes.add(c); styles.add(s); return true; });
            code = codes.toIntArray();
            style = styles.toArray(Style[]::new);
            wide = new float[code.length];
            float all = 0;
            ResourceLocation at = file(bold, 2);
            for (int i = 0; i < code.length; i++) all += wide[i] = font.getSplitter().stringWidth(FormattedCharSequence.codepoint(code[i], style[i].withFont(at)));
            sum = all;
        }

        int size() { return code.length; }

        float width(float cap, float air) { return sum * cap / CAP + Math.max(0, code.length - 1) * air * cap; }

        /** The wanted size, or as much as fits. */
        float fit(float cap, float air, float most) { return Math.min(cap, cap * most / Math.max(1, width(cap, air))); }

        /** y: the line the letters stand on. Colours from top to bottom. shadow: how dark the soft shadow is. */
        void draw(GuiGraphics g, float x, float y, float cap, float air, int top, int bottom, float shadow, Motion how) {
            float k = cap / CAP, dots = k * (float) Minecraft.getInstance().getWindow().getGuiScale();
            int which = 0;
            while (which < SHARP.length - 1 && SHARP[which] < dots) which++;
            ResourceLocation at = file(bold, which + 1);
            g.flush();
            Ink ink = new Ink(g.bufferSource());
            Matrix4f m = new Matrix4f();
            float r = cap * 0.045F + 0.35F / (float) Minecraft.getInstance().getWindow().getGuiScale();
            for (int layer = shadow > 0 ? 0 : 2; layer < 3; layer++) {
                float left = x;
                for (int i = 0; i < code.length; i++) {
                    Letter l = how.at(i, code.length < 2 ? 0 : i / (float) (code.length - 1));
                    float w = wide[i] * k;
                    if (l.alpha > 0.004F && code[i] != ' ') {
                        FormattedCharSequence one = FormattedCharSequence.codepoint(code[i], style[i].withFont(at));
                        float s = k * l.size, cx = left + l.x + w / 2 * (1 - l.size), cy = y + l.y;
                        if (layer == 2) put(g, ink, m, one, cx, cy, s, top, bottom, l.alpha);
                        // The shadow is the letter itself, many times, faint and a little moved: soft without a blur.
                        else for (int j = 0; j < 8; j++) {
                            float a = (j + layer * 0.5F) * Mth.PI / 4, far = r * (layer == 0 ? 2.4F : 1.1F);
                            put(g, ink, m, one, cx + Mth.cos(a) * far, cy + Mth.sin(a) * far + r * 0.8F, s, BLACK, BLACK, l.alpha * shadow * (layer == 0 ? 0.11F : 0.2F));
                        }
                    }
                    left += w + air * cap;
                }
                g.flush();
            }
        }

        private void put(GuiGraphics g, Ink ink, Matrix4f m, FormattedCharSequence one, float x, float y, float s, int top, int bottom, float alpha) {
            m.set(g.pose().last().pose()).translate(x, y - CAP * s, 0).scale(s, s, 1);
            ink.set(top, bottom, alpha, m);
            font.drawInBatch(one, 0, 0, -1, false, m, ink, Font.DisplayMode.NORMAL, 0, 15728880);
        }

        private static ResourceLocation file(boolean bold, int size) { return SKM4Intro.id((bold ? "bold_" : "regular_") + size); }
    }

    /** Letters are drawn by the game, but their colour comes from here: it runs from top to bottom, and may be fainter than the game allows. */
    private static final class Ink implements MultiBufferSource, VertexConsumer {
        private static final Map<RenderType, RenderType> SMOOTH = new HashMap<>();
        private final BufferSource to;
        private VertexConsumer vc;
        private int top, bottom;
        private float alpha, high, low, y;

        Ink(BufferSource to) { this.to = to; }

        /** m: where the letter goes. Its colours run from the top of a capital to the line it stands on. */
        void set(int top, int bottom, float alpha, Matrix4f m) {
            this.top = top;
            this.bottom = bottom;
            this.alpha = alpha;
            high = m.m31();
            low = high + CAP * m.m11();
        }

        @Override public VertexConsumer getBuffer(RenderType type) {
            vc = to.getBuffer(Shaders.get("letters") == null ? type : SMOOTH.computeIfAbsent(type, Ink::smooth));
            return this;
        }

        /** The same letters, smooth at any size instead of in hard pixels. */
        private static RenderType smooth(RenderType type) {
            return new RenderType("skm4intro_letters", type.format(), type.mode(), type.bufferSize(), false, false, () -> {
                type.setupRenderState();
                filter(9729);
                RenderSystem.setShader(() -> Shaders.get("letters"));
            }, () -> {
                filter(9728);
                type.clearRenderState();
            }) {};
        }

        private static void filter(int how) {
            RenderSystem.activeTexture(33984);
            RenderSystem.bindTexture(RenderSystem.getShaderTexture(0));
            GlStateManager._texParameter(3553, 10241, how);
            GlStateManager._texParameter(3553, 10240, how);
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { this.y = y; vc.addVertex(x, y, z); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            float k = Ease.clamp((y - high) / Math.max(0.001F, low - high));
            vc.setColor(mix(top, bottom, k, 16), mix(top, bottom, k, 8), mix(top, bottom, k, 0), Math.round(alpha * 255));
            return this;
        }
        @Override public VertexConsumer setUv(float u, float v) { vc.setUv(u, v); return this; }
        @Override public VertexConsumer setUv1(int u, int v) { vc.setUv1(u, v); return this; }
        @Override public VertexConsumer setUv2(int u, int v) { vc.setUv2(u, v); return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { vc.setNormal(x, y, z); return this; }

        private static int mix(int a, int b, float k, int shift) { return Math.round(Mth.lerp(k, a >> shift & 255, b >> shift & 255)); }
    }

    /** The game's letter pages are made anew when it reloads its files. */
    static void close() { Ink.SMOOTH.clear(); }

    // ---- lines and shadows ----

    /** Never thinner than one dot of the screen, and always whole dots. */
    static float px(float size) {
        float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
        return Math.max(1, Math.round(size * scale)) / scale;
    }

    private static float snap(float y) {
        float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
        return Math.round(y * scale) / scale;
    }

    /** A box whose colour runs from left to right. */
    static void fill(GuiGraphics g, float x0, float y0, float x1, float y1, int left, int right) {
        if (x1 <= x0) return;
        y1 = snap(y0) + (y1 - y0);
        y0 = snap(y0);
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        vc.addVertex(m, x0, y0, 0).setColor(left);
        vc.addVertex(m, x0, y1, 0).setColor(left);
        vc.addVertex(m, x1, y1, 0).setColor(right);
        vc.addVertex(m, x1, y0, 0).setColor(right);
        g.flush();
    }

    /** A fine line around a middle, thinning out towards both ends. */
    static void hair(GuiGraphics g, float x, float y, float reach, float thick, int rgb, float alpha) {
        int full = argb(alpha, rgb), none = argb(0, rgb);
        fill(g, x - reach, y, x - reach * 0.35F, y + thick, none, full);
        fill(g, x - reach * 0.35F, y, x + reach * 0.35F, y + thick, full, full);
        fill(g, x + reach * 0.35F, y, x + reach, y + thick, full, none);
    }

    /** A dark band that ends softly on both sides. */
    private static void strip(GuiGraphics g, float x, float top, float bottom, float reach, float alpha) {
        int full = argb(alpha, BLACK), none = argb(0, BLACK);
        fill(g, x - reach * 1.35F, top, x - reach * 0.55F, bottom, none, full);
        fill(g, x - reach * 0.55F, top, x + reach * 0.55F, bottom, full, full);
        fill(g, x + reach * 0.55F, top, x + reach * 1.35F, bottom, full, none);
    }

    /** Darkens the picture softly behind words, so that they can be read on snow too. */
    static void shade(GuiGraphics g, float x, float y, float rx, float ry, float alpha) { disc(g, Fx.SHADE, x, y, rx, ry, 0xFFFFFF, alpha); }

    static void spark(GuiGraphics g, float x, float y, float r, int rgb, float alpha) { disc(g, Fx.LIGHT, x, y, r, r, rgb, alpha); }

    private static void disc(GuiGraphics g, RenderType type, float x, float y, float rx, float ry, int rgb, float alpha) {
        if (alpha <= 0.004F) return;
        g.flush();
        int c = Fx.dim(rgb, alpha);
        VertexConsumer vc = g.bufferSource().getBuffer(type);
        Matrix4f m = g.pose().last().pose();
        vc.addVertex(m, x - rx, y - ry, 0).setUv(0, 0).setColor(c);
        vc.addVertex(m, x - rx, y + ry, 0).setUv(0, 1).setColor(c);
        vc.addVertex(m, x + rx, y + ry, 0).setUv(0.5F, 1).setColor(c);
        vc.addVertex(m, x + rx, y - ry, 0).setUv(0.5F, 0).setColor(c);
        g.flush();
    }
}
