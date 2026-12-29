package dev.skm4.intro.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** What lies on the whole picture: the black card at the start, the black bars, fades. */
final class Overlay {
    /** Height of one bar, as a part of the picture. */
    static final float BARS = 0.1F;
    /** The ring of the waiting card looks the same after a twelfth of a turn, so nobody notices where the film takes it over. */
    private static final int PETALS = 12;
    private static final float TURN = Mth.TWO_PI / PETALS;

    private Overlay() {}

    /** The land is still loading, or the film waits for the player's click. t: seconds so far. asks: how much of the request to click is to be seen. */
    static void waiting(GuiGraphics g, float t, float asks, int width, int height) {
        g.fill(0, 0, width, height, 0xFF000000);
        ring(g, t, Ease.smooth(t, 0.15F, 1.1F), 0, width, height);
        begin(g, t, asks, width, height);
    }

    /** "Left click to begin", below the petals. It breathes with them, so that nobody takes it for a loading screen. */
    private static void begin(GuiGraphics g, float t, float shown, int width, int height) {
        if (shown <= 0) return;
        Titles.prompt(g, Component.translatable("skm4intro.begin"), shown * (0.62F + 0.38F * beat(t)), width, height);
    }

    /**
     * "Click to play", or the place for the password. t, named: seconds the card and the name on it are there. spin: seconds the flower is ahead. burst, out: seconds since the flower may
     * burst and since the words go, below 0 before. words, wait: how much of the request to click and of the line about loading is to be seen. looks: somebody is looking at the window; if not, that is what it waits for. bump: 0 to 1, a key was pressed.
     * leanX, leanY: where the mouse is, -1 to 1.
     */
    static void play(GuiGraphics g, String name, float t, float named, float spin, float burst, float out, float words, float wait, boolean looks, float bump, float leanX, float leanY, int width, int height) {
        g.fill(0, 0, width, height, 0xFF000000);
        // Under the finger the flower gives way a little, then it bursts.
        float size = 1 + bump - 0.2F * Ease.window(burst, 0, 0.08F, 0.08F, 0.2F), x = width / 2F, y = height / 2F, far = height * 0.016F;
        g.pose().pushPose();
        g.pose().translate(x + leanX * far, y + leanY * far, 0);
        g.pose().scale(size, size, 1);
        g.pose().translate(-x, -y, 0);
        ring(g, t + spin, Ease.smooth(t, 0, 0.7F), Ease.span(burst, 0.08F, 0.65F), width, height);
        g.pose().popPose();
        float gone = 1 - Ease.smooth(out, 0, 0.2F), a = Ease.smooth(named, 0.1F, 0.6F) * gone;
        Titles.name(g, name, a, width, height);
        if (words > 0) Titles.prompt(g, Component.translatable("skm4intro.play"), a * words * (0.62F + 0.38F * beat(t)), 0.755F, width, height);
        if (wait > 0) Titles.prompt(g, Component.translatable(looks ? "skm4intro.wait" : "skm4intro.window"), wait * (0.42F + 0.2F * beat(t)), 0.755F, width, height);
    }

    /** One petal, golden or cream in turn, for a letter that nobody should read. */
    static void letter(GuiGraphics g, float x, float y, float s, float turn, int which, float alpha) {
        g.flush();
        petal(g.bufferSource().getBuffer(Fx.FLAT_PETAL), g.pose().last().pose(), x, y, s, turn, which & 3, Titles.argb(alpha, which % 3 == 1 ? Look.CREAM : which % 3 == 2 ? 0xFFE3A0 : Look.GOLD));
        g.flush();
    }

    /** 1 on the first beat of every bar, and 0 between them. */
    private static float beat(float t) { return (float) Math.pow(0.5 + 0.5 * Math.cos(t * Mth.TWO_PI / Film.BAR), 3); }

    static void bars(GuiGraphics g, Look.Grade grade, float t, int width, int height) {
        if (grade.fade() > 0) g.fill(0, 0, width, height, Titles.argb(grade.fade(), grade.fadeColor()));
        // The picture opens like an eye at the start, and the bars leave with the last breath of the film.
        float bar = Mth.lerp(Ease.smooth(t, 0.25F, 2.6F), 0.5F, BARS) * (1 - Ease.smooth(t, Film.end - 1.1F, Film.end - 0.1F));
        int high = Mth.ceil(height * bar);
        g.fill(0, 0, width, high, 0xFF000000);
        g.fill(0, height - high, width, height, 0xFF000000);
        if (t < 1.4F) ring(g, 0, 1, t / 1.4F, width, height);
        // The words go while everything is still black.
        begin(g, 0, 1 - Ease.smooth(t, 0, 0.45F), width, height);
    }

    /** A small flower of golden petals that breathes and turns. away: 0 to 1, it blows apart. */
    private static void ring(GuiGraphics g, float t, float shown, float away, int width, int height) {
        float x = width / 2F, y = height / 2F, r = height * 0.042F, beat = beat(t);
        float gone = 1 - Ease.smooth(away), fly = Ease.out(away);
        Titles.spark(g, x, y, r * (3.4F + 0.5F * beat + fly * 6), Look.GOLD, shown * gone * (0.16F + 0.12F * beat));
        g.flush();
        VertexConsumer vc = g.bufferSource().getBuffer(Fx.FLAT_PETAL);
        Matrix4f m = g.pose().last().pose();
        for (int layer = 0; layer < 2; layer++) for (int i = 0; i < PETALS; i++) {
            // They open one after the other, and a wave of light runs around the ring.
            float open = Ease.pop(Ease.span(shown, i / (float) PETALS * 0.6F, i / (float) PETALS * 0.6F + 0.4F));
            float a = (i + layer * 0.5F) * TURN + t * 0.22F * (layer == 0 ? 1 : -1) + fly * (layer == 0 ? 1.6F : -1.2F);
            float wave = 0.5F + 0.5F * Mth.cos(t * 1.9F - i * TURN), far = r * (layer == 0 ? 1.25F : 0.72F) * (1 + 0.06F * beat) * open + r * fly * (4 + 5 * Ease.noise(i, layer));
            float s = r * (layer == 0 ? 0.46F : 0.32F) * open * (0.92F + 0.12F * wave), turn = a + fly * 5 * (Ease.noise(i, 7) - 0.5F);
            int rgb = Fx.blend(layer == 0 ? Look.GOLD : Look.CREAM, layer == 0 ? 0xFFE3A0 : Look.GOLD, wave * 0.7F);
            petal(vc, m, x + Mth.sin(a) * far, y - Mth.cos(a) * far, s, turn, i & 3, Titles.argb(shown * gone * (0.62F + 0.38F * wave), rgb));
        }
        g.flush();
    }

    /** Its tip points outwards at the angle, 0 is up. */
    private static void petal(VertexConsumer vc, Matrix4f m, float x, float y, float s, float a, int kind, int argb) {
        float ux = Mth.cos(a) * s, uy = Mth.sin(a) * s, vx = Mth.sin(a) * s, vy = -Mth.cos(a) * s, u = (kind & 1) * 0.5F, v = (kind >> 1) * 0.5F;
        vc.addVertex(m, x - ux + vx, y - uy + vy, 0).setUv(u, v).setColor(argb);
        vc.addVertex(m, x - ux - vx, y - uy - vy, 0).setUv(u, v + 0.5F).setColor(argb);
        vc.addVertex(m, x + ux - vx, y + uy - vy, 0).setUv(u + 0.5F, v + 0.5F).setColor(argb);
        vc.addVertex(m, x + ux + vx, y + uy + vy, 0).setUv(u + 0.5F, v).setColor(argb);
    }
}
