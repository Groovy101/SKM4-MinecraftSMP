package dev.skm4.flow;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** The layer on top of everything. It never holds the game up: it only covers what is happening underneath anyway. */
final class Cover {
    private enum Mode { NONE, FREEZE, FADE, PICTURE, VEIL, HOLD, SHEET }

    private static final double FADE = 260, FREEZE_MAX = 2500, BREAK = 750, SHEET = 850, HOLD_MAX = 4000;

    private static Mode mode = Mode.NONE;
    private static double since, veilFor;
    private static boolean released;
    private static double releasedAt;
    private static int frames;
    private static Component text;
    private static RenderTarget copy;

    private Cover() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> layers(false));
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> {
            if (mode != Mode.NONE || !FlowConfig.arrival()) return;
            Minecraft mc = Minecraft.getInstance();
            Screen from = e.getCurrentScreen(), to = e.getNewScreen();
            // The game shows a plain screen for a moment before "Joining": keep the menu standing there instead.
            if (to instanceof ProgressScreen && from != null && mc.level == null) Flow.guard("The crossfade", () -> { behind(from); set(Mode.FREEZE); });
            else if (to instanceof ReceivingLevelScreen && from instanceof ConnectScreen) Flow.guard("The crossfade", () -> { behind(from); set(Mode.FADE); });
        });
    }

    /** What lies on top of the screen, in the right order: a crossfade happens behind the figure, which goes on through it. */
    static void layers(boolean alone) {
        apart = alone;
        try { layers(); } finally { apart = false; }
    }

    private static boolean apart;

    private static void layers() {
        Flow.guard("The figure", Guest::step);
        boolean fading = mode == Mode.FREEZE || mode == Mode.FADE;
        if (fading) Flow.guard("The cover", Cover::render);
        if (Guest.busy()) Flow.guard("The figure", () -> layer(Guest::draw));
        if (!fading && mode != Mode.NONE) Flow.guard("The cover", Cover::render);
    }

    private static net.minecraft.client.renderer.MultiBufferSource.BufferSource own;

    /** Buffers of its own: those of the game may be half full at that moment. */
    static net.minecraft.client.renderer.MultiBufferSource.BufferSource own() {
        if (own == null) own = net.minecraft.client.renderer.MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(1536 * 256));
        return own;
    }

    /** Throwing a picture away also unhooks the canvas of the game, and everything drawn after that in the same frame would be lost. */
    private static RenderTarget drop(RenderTarget t) {
        if (t == null) return null;
        t.destroyBuffers();
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        return null;
    }

    /** The old screen without the figure, for a crossfade behind it. */
    private static void behind(Screen from) {
        if (Guest.busy() && RenderSystem.isOnRenderThread()) Pulse.paint(from, false, false);
        take();
    }

    /** How far the breaking picture is, in milliseconds that somebody has seen. After a hiccup it goes on from where it was, like the entrance behind it. */
    private static double broken, shown;
    private static final double PICTURE_STEP = 100;

    private static void set(Mode m) { mode = m; since = shown = Flow.now(); broken = 0; }

    static void clear() {
        mode = Mode.NONE;
        text = null;
        copy = drop(copy);
    }

    /** Takes the last finished frame and lets it fall apart over whatever comes next. */
    static void breakPicture() { take(); set(Mode.PICTURE); }

    private static void take() { copy = blit(copy); }

    private static RenderTarget blit(RenderTarget copy) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (copy != null && (copy.width != main.width || copy.height != main.height)) copy = drop(copy);
        if (copy == null) copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(true);
        return copy;
    }

    static void veil(double millis) { veilFor = millis; text = null; set(Mode.VEIL); }

    /** The exit was called off while the veil was closing (a kick, a death): open it again. */
    static void liftVeil() { if (mode == Mode.VEIL) clear(); }

    static void hold(Component message) { text = message; released = false; frames = 0; set(Mode.HOLD); }

    /** The disconnect is through. The sheet opens as soon as the next screen has really been drawn. */
    static void release() { released = true; releasedAt = Flow.now(); }

    private static boolean ready() {
        if (!released) return false;
        Minecraft mc = Minecraft.getInstance();
        Screen s = mc.screen;
        boolean there = s != null && !(s instanceof GenericMessageScreen) && !(s instanceof ProgressScreen) && mc.getOverlay() == null;
        if (there) frames++;
        return frames > 3 || Flow.now() - releasedAt > HOLD_MAX;
    }

    private static void render() {
        Minecraft mc = Minecraft.getInstance();
        double now = Flow.now();
        broken += Math.min(now - shown, PICTURE_STEP);
        shown = now;
        float t = (float) (mode == Mode.PICTURE ? broken : now - since);
        if (mode == Mode.HOLD && ready()) { set(Mode.SHEET); t = 0; Guest.show(); }
        if (mode == Mode.FREEZE && (!(mc.screen instanceof ProgressScreen) || t > FREEZE_MAX)) { set(Mode.FADE); t = 0; }
        if (mode == Mode.FADE && t > FADE || mode == Mode.PICTURE && t > BREAK || mode == Mode.SHEET && t > SHEET) { clear(); return; }

        float at = t;
        layer(g -> {
            int w = g.guiWidth(), h = g.guiHeight();
            switch (mode) {
                case FREEZE -> picture(w, h, 1);
                case FADE -> picture(w, h, 1 - Flow.smooth(at / (float) FADE));
                case PICTURE -> tiles(w, h, at / (float) BREAK, true);
                case SHEET -> tiles(w, h, at / (float) SHEET, false);
                case VEIL -> g.fill(0, 0, w, h, Flow.argb(Flow.smooth(at / (float) veilFor), Flow.CREAM));
                case HOLD -> {
                    g.fill(0, 0, w, h, 0xFF000000 | Flow.CREAM);
                    float a = Flow.smooth((at - 60) / 260);
                    if (text != null && a > 0.03F) g.drawString(mc.font, text, (w - mc.font.width(text)) / 2, h / 2 - 4, Flow.argb(a, Flow.MAROON), false);
                }
                default -> {}
            }
        });
    }

    private static void layer(java.util.function.Consumer<GuiGraphics> what) { layer(apart ? own() : Minecraft.getInstance().renderBuffers().bufferSource(), what); }

    private static void layer(net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, java.util.function.Consumer<GuiGraphics> what) {
        Minecraft mc = Minecraft.getInstance();
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.translation(0, 0, 10000F - ClientHooks.getGuiFarPlane());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.clear(256, Minecraft.ON_OSX);
        try {
            GuiGraphics g = new GuiGraphics(mc, buffers);
            what.accept(g);
            g.flush();
        } finally {
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void picture(int w, int h, float alpha) {
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        int c = Flow.argb(alpha, 0xFFFFFF);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(0, h, 0).setUv(0, 0).setColor(c);
        b.addVertex(w, h, 0).setUv(1, 0).setColor(c);
        b.addVertex(w, 0, 0).setUv(1, 1).setColor(c);
        b.addVertex(0, 0, 0).setUv(0, 1).setColor(c);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableDepthTest();
    }

    /** Square tiles that let go from the middle outwards, turn, shrink and drop. */
    private static void tiles(int w, int h, float t, boolean picture) {
        int rows = 12, cols = Math.max(1, Math.round(rows * (float) w / h));
        float tw = (float) w / cols, th = (float) h / rows;
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        if (picture) {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        } else {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        }
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
                picture ? DefaultVertexFormat.POSITION_TEX_COLOR : DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < cols; i++) for (int j = 0; j < rows; j++) {
            float cx = (i + 0.5F) * tw, cy = (j + 0.5F) * th;
            float nx = cx / w - 0.5F, ny = cy / h - 0.5F;
            float noise = noise(i, j), far = Math.min(1, (float) Math.sqrt(nx * nx + ny * ny) / 0.7F);
            float k = Flow.clamp((t - far * 0.34F - noise * 0.16F) / 0.5F);
            if (k >= 1) continue;
            float e = Flow.smooth(k), size = 1 - e;
            float turn = e * (noise - 0.5F) * 3.4F, cos = (float) Math.cos(turn) * size, sin = (float) Math.sin(turn) * size;
            float ox = cx + nx * e * w * 0.22F, oy = cy + e * e * h * 0.16F + ny * e * h * 0.1F;
            // A tile catches the light as it lets go.
            float lit = 1 - 0.18F * (float) Math.sin(Math.PI * k) * noise;
            int rgb = picture ? grey(lit) : shade(Flow.CREAM, k > 0 ? lit : 1);
            for (int c = 0; c < 4; c++) {
                float sx = c == 1 || c == 2 ? 1 : -1, sy = c >= 2 ? 1 : -1;
                float px = sx * tw / 2 * 1.002F, py = sy * th / 2 * 1.002F;
                var v = b.addVertex(ox + px * cos - py * sin, oy + px * sin + py * cos, 0);
                if (picture) v.setUv((cx + sx * tw / 2) / w, 1 - (cy + sy * th / 2) / h);
                v.setColor(0xFF000000 | rgb);
            }
        }
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    private static float noise(int i, int j) {
        float f = (float) Math.sin(i * 12.9898 + j * 78.233) * 43758.547F;
        return f - (float) Math.floor(f);
    }

    private static int grey(float f) { int c = (int) (255 * f); return c << 16 | c << 8 | c; }

    private static int shade(int rgb, float f) {
        return (int) ((rgb >> 16 & 255) * f) << 16 | (int) ((rgb >> 8 & 255) * f) << 8 | (int) ((rgb & 255) * f);
    }
}
