package dev.skm4.intro.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.skm4.intro.SKM4Intro;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.GlStateBackup;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

/** The look of the picture: black bars, colour, glow, soft background. */
public final class Look {
    /** warmth -1 (moonlight) to 1 (gold), light 1 is normal, fade 0 to 1 covers the picture with fadeColor (0xRRGGBB), focus: distance in blocks that is sharp (0: everything is), blur: how soft what lies behind is, 0 to 1. 2 is the lens for a close-up: very soft, and what is nearer than the focus is soft too. */
    public record Grade(float warmth, float light, float bloom, float vignette, float fade, int fadeColor, float focus, float blur) {
        public Grade fade(float k, int color) { return new Grade(warmth, light, bloom, vignette, Ease.clamp(k), color, focus, blur); }
        public Grade focus(float distance, float amount) { return new Grade(warmth, light, bloom, vignette, fade, fadeColor, distance, amount); }
        public Grade warmth(float w) { return new Grade(w, light, bloom, vignette, fade, fadeColor, focus, blur); }
        public Grade bloom(float b) { return new Grade(warmth, light, b, vignette, fade, fadeColor, focus, blur); }
    }

    public static final Grade PLAIN = new Grade(0.15F, 1, 0.35F, 0.5F, 0, 0, 0, 0);
    public static final int CREAM = 0xFFF6DC, GOLD = 0xF2B01E, MAROON = 0x4A1210;

    /** Glow is made at a quarter of the size and four times smaller again each half. */
    private static final int STEPS = 5;
    private static final float GRAIN = 0.022F;

    /** Same size as the window: distances, and the finished picture. */
    private static RenderTarget far, done;
    private static RenderTarget half, soft, rays;
    private static final RenderTarget[] GLOW = new RenderTarget[STEPS];
    private static int width, height;
    /** The distances of this very picture have been kept. */
    private static boolean measured;
    /** Where the sun is on the picture (0 to 1), and how strongly it shines into it. */
    private static float sunX, sunY, sunny;
    private static boolean broken;
    /** Asking the graphics card for errors costs time, so only the first pictures after a change are checked. */
    private static int check;

    private Look() {}

    /** The way to the sun, from anywhere. Below the horizon at night. */
    public static Vec3 sun(ClientLevel level) {
        float a = level.getTimeOfDay(1) * Mth.TWO_PI;
        return new Vec3(-Mth.sin(a), Mth.cos(a), 0);
    }

    /** After the world has been drawn, before anything of the overlay. */
    static void apply(Grade g, float t) {
        boolean deep = measured;
        measured = false;
        if (broken || !IntroConfig.look()) return;
        try {
            RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
            guarded(() -> picture(main, g, t, !pack, !pack && deep));
        } catch (RuntimeException | LinkageError e) {
            fail(e.toString());
        }
    }

    static void close() {
        for (RenderTarget r : new RenderTarget[]{far, done, half, soft, rays}) if (r != null) r.destroyBuffers();
        for (int i = 0; i < STEPS; i++) {
            if (GLOW[i] != null) GLOW[i].destroyBuffers();
            GLOW[i] = null;
        }
        far = done = half = soft = rays = null;
        width = height = 0;
        measured = false;
        Titles.close();
    }

    private static void fail(String why) {
        broken = true;
        SKM4Intro.LOG.warn("[SKM4 Intro] The film goes on without its colours: {}", why);
        try { close(); } catch (RuntimeException ignored) { }
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** With a shader pack only the colours are changed: the pack has its own light, and its own idea of depth. */
    private static Method packs;
    private static Object iris;

    /** Packs draw a face in one flat colour, so everything that fades out by its corners becomes hard triangles there. They bring a sky, a sun and haze of their own. */
    private static boolean pack;

    /** Soft colours over sky and land are left out while a shader pack is on. */
    public static boolean packed() { return pack; }

    /** Before every picture, because a pack can be switched on and off, and also when the film's own colours are off. */
    static void ask() { pack = shaderPack(); }

    private static boolean shaderPack() {
        if (!ModList.get().isLoaded("iris")) return false;
        try {
            if (packs == null) {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                iris = api.getMethod("getInstance").invoke(null);
                packs = api.getMethod("isShaderPackInUse");
            }
            return (Boolean) packs.invoke(iris);
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    // ---- the passes ----

    private static void guarded(Runnable r) {
        GlStateBackup before = new GlStateBackup();
        RenderSystem.backupGlState(before);
        boolean ask = check > 0;
        // Somebody else's old errors are not ours.
        if (ask) for (int i = 0; i < 8 && GL11.glGetError() != 0; i++) { }
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            GlStateManager._disableScissorTest();
            RenderSystem.colorMask(true, true, true, true);
            r.run();
        } finally {
            RenderSystem.activeTexture(33984);
            RenderSystem.restoreGlState(before);
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
        if (!ask) return;
        check--;
        int error = GL11.glGetError();
        if (error != 0) throw new IllegalStateException("graphics error " + error);
    }

    private static void sizes(RenderTarget main) {
        if (done != null && width == main.width && height == main.height) return;
        close();
        width = main.width;
        height = main.height;
        done = new TextureTarget(width, height, false, Minecraft.ON_OSX);
        far = new TextureTarget(width, height, false, Minecraft.ON_OSX);
        half = target(2);
        soft = target(2);
        rays = target(4);
        for (int i = 0; i < STEPS; i++) GLOW[i] = target(4 << i);
        check = 4;
    }

    private static RenderTarget target(int part) {
        RenderTarget t = new TextureTarget(Math.max(1, width / part), Math.max(1, height / part), false, Minecraft.ON_OSX);
        t.setFilterMode(GL11.GL_LINEAR);
        return t;
    }

    /** Fills the target with what the program makes of its textures. */
    private static void pass(ShaderInstance s, RenderTarget to) {
        to.bindWrite(true);
        s.apply();
        BufferBuilder b = RenderSystem.renderThreadTesselator().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLIT_SCREEN);
        b.addVertex(0, 0, 0);
        b.addVertex(1, 0, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(0, 1, 0);
        BufferUploader.draw(b.buildOrThrow());
        s.clear();
    }

    private static ShaderInstance with(String name, RenderTarget src) {
        ShaderInstance s = Shaders.get("film_" + name);
        s.setSampler("Src", src.getColorTextureId());
        s.safeGetUniform("Texel").set(1F / src.width, 1F / src.height);
        return s;
    }

    /** glow: with a shader pack it stays off, and its light is warm enough already. deep: the distances are known, so there can be a soft background and sunbeams. */
    private static void picture(RenderTarget main, Grade g, float t, boolean glow, boolean deep) {
        ShaderInstance grade = Shaders.get("film_grade");
        if (grade == null) return;
        sizes(main);
        for (String s : new String[]{"half", "bright", "down", "up", "bokeh", "rays"}) if (Shaders.get("film_" + s) == null) glow = deep = false;
        float bloom = glow ? g.bloom : 0, blur = deep && g.focus > 0 && IntroConfig.blur() ? Ease.clamp(g.blur) : 0, beams = deep ? sunny : 0;
        float near = blur > 0 ? Ease.clamp(g.blur - 1) : 0;
        if (glow) {
            ShaderInstance s = Shaders.get("film_half");
            s.setSampler("Scene", main.getColorTextureId());
            s.setSampler("Far", far.getColorTextureId());
            s.safeGetUniform("Texel").set(1F / main.width, 1F / main.height);
            s.safeGetUniform("Focus").set(g.focus, blur);
            s.safeGetUniform("Near").set(near);
            pass(s, half);
        }
        if (blur > 0) {
            ShaderInstance s = with("bokeh", half);
            s.safeGetUniform("Radius").set(half.height * (0.021F + 0.012F * near));
            s.safeGetUniform("Near").set(near);
            pass(s, soft);
        }
        if (beams > 0) {
            ShaderInstance s = with("rays", half);
            s.setSampler("Far", far.getColorTextureId());
            s.safeGetUniform("Sun").set(sunX, sunY);
            s.safeGetUniform("Aspect").set((float) width / height);
            pass(s, rays);
        }
        if (bloom > 0) {
            pass(with("bright", half), GLOW[0]);
            for (int i = 1; i < STEPS; i++) pass(with("down", GLOW[i - 1]), GLOW[i]);
            RenderSystem.enableBlend();
            RenderSystem.blendEquation(32774);
            RenderSystem.blendFuncSeparate(1, 1, 1, 1);
            for (int i = STEPS - 1; i > 0; i--) {
                ShaderInstance s = with("up", GLOW[i]);
                s.safeGetUniform("Amount").set(0.85F);
                pass(s, GLOW[i - 1]);
            }
            RenderSystem.disableBlend();
        }
        grade.setSampler("Scene", main.getColorTextureId());
        grade.setSampler("Far", far.getColorTextureId());
        grade.setSampler("Soft", soft.getColorTextureId());
        grade.setSampler("Bloom", GLOW[0].getColorTextureId());
        grade.setSampler("Rays", rays.getColorTextureId());
        grade.safeGetUniform("Texel").set(1F / width, 1F / height);
        grade.safeGetUniform("Focus").set(g.focus, blur);
        grade.safeGetUniform("Near").set(near);
        grade.safeGetUniform("Mix").set(bloom * 0.8F, beams, GRAIN, 0F);
        grade.safeGetUniform("Warmth").set(Mth.clamp(g.warmth, -1, 1) * (pack ? 0.3F : 1));
        grade.safeGetUniform("Light").set(Math.max(0, g.light));
        grade.safeGetUniform("Vignette").set(Mth.clamp(g.vignette, 0, 1));
        // Film runs at 24 pictures a second, and so does its grain.
        grade.safeGetUniform("Time").set((float) Math.floor(t * 24) % 1000);
        grade.safeGetUniform("Aspect").set((float) width / height);
        pass(grade, done);
        GlStateManager._glBindFramebuffer(36008, done.frameBufferId);
        GlStateManager._glBindFramebuffer(36009, main.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, width, height, 0, 0, main.width, main.height, 16384, 9728);
    }

    /** Right after the world is finished. Later the game clears its depth, so what is needed of it is kept here. */
    @EventBusSubscriber(modid = SKM4Intro.ID, value = Dist.CLIENT)
    static final class Measure {
        @SubscribeEvent
        static void after(RenderLevelStageEvent e) {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || !Intro.playing() || Intro.time() < 0 || broken || !IntroConfig.look() || Minecraft.useShaderTransparency()) return;
            try {
                ShaderInstance s = Shaders.get("film_far");
                RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
                if (s == null || !main.useDepth || pack) return;
                guarded(() -> {
                    sizes(main);
                    s.setSampler("Depth", main.getDepthTextureId());
                    s.safeGetUniform("Planes").set(e.getProjectionMatrix().m22(), e.getProjectionMatrix().m32());
                    pass(s, far);
                });
                aim(e);
                measured = true;
            } catch (RuntimeException | LinkageError x) {
                fail(x.toString());
            }
        }

        private static void aim(RenderLevelStageEvent e) {
            sunny = 0;
            ClientLevel level = Minecraft.getInstance().level;
            Vec3 sun = sun(level);
            Vector4f p = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix()).transform(new Vector4f((float) sun.x, (float) sun.y, (float) sun.z, 0));
            if (p.w <= 0.05F) return;
            sunX = p.x / p.w * 0.5F + 0.5F;
            sunY = p.y / p.w * 0.5F + 0.5F;
            float off = Math.max(Math.abs(sunX - 0.5F), Math.abs(sunY - 0.5F));
            // Strongest while it is low; and it may stand a little outside of the picture.
            sunny = 1.5F * (1 - Ease.smooth(off, 0.5F, 0.85F)) * Ease.smooth((float) sun.y, -0.1F, 0.06F) * (1 - 0.55F * Ease.smooth((float) sun.y, 0.3F, 0.9F));
        }
    }
}
