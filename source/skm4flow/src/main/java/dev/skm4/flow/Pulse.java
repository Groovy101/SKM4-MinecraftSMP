package dev.skm4.flow;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.FogRenderer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/**
 * Joining is work for the same thread that draws, so the loading picture used to stand still exactly while there was the most to
 * load. Here the work is not moved or changed: whenever a piece of it is done and a new picture is due, one is drawn in between.
 */
public final class Pulse {
    private static final long DUE = 16_000_000L;
    /** At most about one part in seven of the loading time may go into pictures, however slow the computer draws them. */
    private static final int SHARE = 6;

    /** Read from other threads too, where it only ever leads to a look at which thread it is. */
    private static boolean on;
    private static boolean drawing;
    private static long shown, cost;

    private Pulse() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderFrameEvent.Pre e) -> frame = true);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderFrameEvent.Post e) -> { frame = false; on = wanted(); shown = System.nanoTime(); });
        // Behind the loading picture nobody sees the hotbar, the map and the rest: that time goes into loading.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderGuiEvent.Pre e) -> { if (covered()) e.setCanceled(true); });
        // The world is already drawn behind the loading picture, and the first times that takes long. Not inside a shader pack, which has its own idea of the screen.
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> { if (on && covered() && !Glow.shaders()) check(true, false, true); });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> {
            heavy = System.nanoTime();
            holding = 0;
            // A shader pack is prepared when the world is first drawn, in one long piece. Here it happens in small ones.
            if (wanted()) Minecraft.getInstance().tell(() -> { if (Minecraft.getInstance().level != null) Flow.guard("Preparing the shaders", Pulse::shaders); });
        });
    }

    private static void shaders() {
        if (!Glow.shaders()) return;
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            Object id = iris.getMethod("getCurrentDimension").invoke(null), all = iris.getMethod("getPipelineManager").invoke(null);
            all.getClass().getMethod("preparePipeline", id.getClass()).invoke(all, id);
        } catch (ReflectiveOperationException e) {
            Flow.LOG.debug("[SKM4 Flow] The shaders are prepared later, by the game", e);
        }
    }

    /** The world is there, but the loading picture still lies over all of it. */
    public static boolean covered() { return Guest.loading() && Minecraft.getInstance().screen instanceof ReceivingLevelScreen; }

    /** Pop-ups wait until the entrance is over. They would only be seen half, and the first one of a kind takes long to draw. */
    public static boolean quiet() { return Guest.loading() || Arrival.active(); }

    /** How long a piece of work has to be to count as "the game is still busy with joining", and how long it has to be calm. */
    private static final long HEAVY = 80_000_000L, CALM = 200_000_000L, HOLD = 1_500_000_000L;
    private static long heavy, holding;

    /** The loading picture may close. While the game still works through big pieces, closing it would only show a frozen world. */
    public static boolean hold() {
        if (!wanted() || !FlowConfig.arrival()) return false;
        long now = System.nanoTime();
        if (holding == 0) holding = now;
        return now - heavy < CALM && now - holding < HOLD;
    }

    private static int depth;
    private static boolean frame;
    private static long began;

    public static void begin() { if (depth++ == 0) began = System.nanoTime(); }

    public static void end() {
        if (--depth <= 0) {
            depth = 0;
            long now = System.nanoTime();
            if (now - began > HEAVY) heavy = now;
        }
        between();
    }

    /** Between two pieces of work, where nothing has to be put back. */
    public static void between() { if (on && depth == 0 && !frame) check(false, true, false); }

    private static boolean wanted() { return FlowConfig.smooth() && Guest.loading() && !Flow.off("The picture in between"); }

    private static boolean ticking;

    public static void tick(boolean start) {
        ticking = start;
        if (!start) between();
    }

    /** From the middle of a long piece of work. Costs nothing while nobody is joining. */
    public static void beat() { if (on && (depth > 0 || ticking) && !frame) check(true, depth > 0, false); }

    /** keep: put everything back as it was. events: also look after the window. light: the loading picture and nothing else. */
    private static void check(boolean keep, boolean events, boolean light) {
        if (drawing || !RenderSystem.isOnRenderThread()) return;
        long now = System.nanoTime();
        long wait = Math.max(DUE, cost * SHARE);
        if (now - shown < wait) return;
        Minecraft mc = Minecraft.getInstance();
        if (!Guest.loading() || mc.noRender || mc.getOverlay() != null || mc.getWindow().getWidth() < 1) return;
        // Other mods may expect a player wherever there is a world. While the game has only one of the two, they are not told that something is drawn.
        boolean alone = light || (mc.level == null) != (mc.player == null);
        // Somebody is just painting a picture of their own that is not for the screen. Try again two milliseconds later.
        if (keep) {
            int canvas = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            if (canvas != 0 && canvas != mc.getMainRenderTarget().frameBufferId) { shown = now - wait + 2_000_000L; return; }
        }
        drawing = true;
        try {
            Flow.guard("The picture in between", () -> { if (keep) kept(() -> show(events, alone)); else show(events, alone); });
        } finally {
            drawing = false;
            shown = System.nanoTime();
            cost = shown - now;
        }
    }

    private static void kept(Runnable draw) {
        int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), write = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int buffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING), first = RenderSystem.getShaderTexture(0);
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE), texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int[] view = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, view);
        float fogFrom = RenderSystem.getShaderFogStart(), fogTo = RenderSystem.getShaderFogEnd();
        float[] fog = RenderSystem.getShaderFogColor().clone();
        var shader = RenderSystem.getShader();
        try {
            draw.run();
        } finally {
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderFogStart(fogFrom);
            RenderSystem.setShaderFogEnd(fogTo);
            RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
            GlStateManager._glUseProgram(program);
            GlStateManager._glBindVertexArray(vao);
            BufferUploader.invalidate();
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, buffer);
            RenderSystem.setShaderTexture(0, first);
            GlStateManager._activeTexture(unit);
            GlStateManager._bindTexture(texture);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, write);
            GlStateManager._viewport(view[0], view[1], view[2], view[3]);
        }
    }

    private static void show(boolean events, boolean alone) {
        Minecraft mc = Minecraft.getInstance();
        Window w = mc.getWindow();
        // The game remembers which buffer it drew from last. In the middle of the work of others that is not true any more, and the first thing drawn would be lost.
        BufferUploader.invalidate();
        paint(mc.screen, true, alone);
        RenderTarget main = mc.getMainRenderTarget();
        main.unbindWrite();
        main.blitToScreen(w.getWidth(), w.getHeight());
        // With the messages of the window, so that Windows does not call the game "not responding" either.
        if (events) w.updateDisplay(); else GLFW.glfwSwapBuffers(w.getWindow());
    }

    /** One picture of the current screen, as the game itself draws it when no world is shown. alone: other mods do not hear of it. */
    static void paint(Screen screen, boolean everything, boolean alone) {
        Minecraft mc = Minecraft.getInstance();
        Window w = mc.getWindow();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        mc.getMainRenderTarget().bindWrite(true);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        FogRenderer.setupNoFog();
        RenderSystem.enableCull();
        float far = ClientHooks.getGuiFarPlane();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, (float) (w.getWidth() / w.getGuiScale()), (float) (w.getHeight() / w.getGuiScale()), 0, 1000, far),
                VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack view = RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.translation(0, 0, 10000F - far);
        RenderSystem.applyModelViewMatrix();
        try {
            Lighting.setupFor3DItems();
            GuiGraphics g = new GuiGraphics(mc, alone ? Cover.own() : mc.renderBuffers().bufferSource());
            int mx = (int) (mc.mouseHandler.xpos() * w.getGuiScaledWidth() / w.getScreenWidth());
            int my = (int) (mc.mouseHandler.ypos() * w.getGuiScaledHeight() / w.getScreenHeight());
            float passed = mc.getTimer().getGameTimeDeltaTicks();
            if (alone) screen.renderWithTooltip(g, mx, my, passed); else ClientHooks.drawScreen(screen, g, mx, my, passed);
            g.flush();
        } finally {
            view.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
        try {
            if (everything) Cover.layers(alone);
        } finally {
            RenderSystem.setProjectionMatrix(projection, sorting);
        }
    }
}
