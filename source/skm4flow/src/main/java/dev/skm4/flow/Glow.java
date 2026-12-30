package dev.skm4.flow;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Light that needs no shader pack: soft round sprites that are added to the picture, so where they overlap it gets brighter.
 * With a shader pack on, the same light takes another way, see {@link Hot}. Whoever draws light in the world asks {@link #light} for it, in menus the types here are used.
 */
final class Glow extends RenderStateShard {
    static final RenderType TYPE = type("glow", true);
    /** For the special entrances: the same light in square steps. */
    static final RenderType PIXEL = type("glow_pixels", false);
    /** Streaks that are drawn as walls and shafts of light. The picture repeats, sixteen pixels to a block. */
    static final RenderType RAY = type("glow_ray", false);
    /** The same streaks as something that is seen through: against a bright sky, added light alone would only be white. */
    static final RenderType TINT = type("glow_ray", false, TRANSLUCENT_TRANSPARENCY);

    private static RenderType type(String name, boolean smooth) { return type(name, smooth, ADDITIVE_TRANSPARENCY); }

    private static RenderType type(String name, boolean smooth, TransparencyStateShard blend) {
        return RenderType.create("skm4flow_" + name + (blend == ADDITIVE_TRANSPARENCY ? "" : "_tint"), DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536 * 8,
            false, false, RenderType.CompositeState.builder()
                    .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
                    .setTextureState(new TextureStateShard(picture(name), smooth, false))
                    .setTransparencyState(blend)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
    }

    static ResourceLocation picture(String name) { return ResourceLocation.fromNamespaceAndPath(Flow.ID, "textures/fx/" + name + ".png"); }

    static final int WARM = 0xFFE2A0, AMBER = 0xFFA51E;
    private static final Vector3f RIGHT = new Vector3f(1, 0, 0), UP = new Vector3f(0, 1, 0), AT = new Vector3f();

    private Glow() { super("skm4flow", () -> {}, () -> {}); }

    /** How strong the glow is drawn: 0 when switched off. */
    static float strength() { return FlowConfig.glow() ? 0.5F + 0.5F * FlowConfig.flash() : 0; }

    private static boolean asked;
    private static java.lang.invoke.MethodHandle inUse;

    /** Is a shader pack of Iris on? */
    static boolean shaders() {
        if (!asked) {
            asked = true;
            if (ModList.get().isLoaded("iris")) try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                var look = java.lang.invoke.MethodHandles.publicLookup();
                inUse = look.findVirtual(api, "isShaderPackInUse", java.lang.invoke.MethodType.methodType(boolean.class)).bindTo(api.getMethod("getInstance").invoke(null));
            } catch (ReflectiveOperationException | LinkageError e) {
                Flow.LOG.warn("[SKM4 Flow] Iris is there, but does not say whether a shader pack is on", e);
            }
        }
        try {
            return inUse != null && (boolean) inUse.invokeExact();
        } catch (Throwable e) {
            inUse = null;
            return false;
        }
    }

    /** In the world, with a shader pack on. */
    private static boolean hot;

    static boolean hot() { return hot; }

    /** With a shader pack: 0 at night and under a roof, 1 at noon in the open. The sun washes out whatever one sees through. */
    static float noon;

    /** Where to draw light in the world to. */
    static VertexConsumer light(net.minecraft.client.renderer.MultiBufferSource buffers, RenderType type) {
        if (!hot || type == TINT) return buffers.getBuffer(type);
        return new Hot.Light(buffers.getBuffer(type == TYPE ? HotTypes.SMOOTH : type == PIXEL ? HotTypes.PIXEL : HotTypes.RAY));
    }

    /**
     * The strength goes into the colour and not into alpha: the shader drops everything below a tenth of alpha, which cut
     * the soft edge off and left a visible disc.
     */
    static int shade(int rgb, float a) {
        a = Flow.clamp(a);
        return 0xFF000000 | (int) ((rgb >> 16 & 255) * a) << 16 | (int) ((rgb >> 8 & 255) * a) << 8 | (int) ((rgb & 255) * a);
    }

    private static boolean world;

    static boolean inWorld() { return world; }

    /** 0 right in front of the lens, 1 from a good step away: nothing small may fill the whole picture. */
    static float clear(PoseStack ps) { return clear(ps, 0.7F, 1.1F); }

    static float clear(PoseStack ps, float from, float over) { return world ? Flow.smooth((ps.last().pose().getTranslation(AT).length() - from) / over) : 1; }

    /** Sprites face the camera of the world. */
    static void faceCamera() {
        world = true;
        hot = shaders();
        var mc = Minecraft.getInstance();
        var cam = mc.gameRenderer.getMainCamera();
        noon = !hot || mc.level == null ? 0 : Flow.clamp((mc.level.getSkyDarken(1) - 0.3F) / 0.6F) * mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, cam.getBlockPosition()) / 15F;
        RIGHT.set(cam.getLeftVector()).negate();
        UP.set(cam.getUpVector());
    }

    /** How a card has to be turned round y to be seen from the front. */
    static float yaw() { return (float) net.minecraft.util.Mth.atan2(-RIGHT.z, RIGHT.x); }

    /** For pictures without the game (src/lab). */
    static void face(Vector3f right, Vector3f up) { world = true; RIGHT.set(right); UP.set(up); }

    /** Sprites lie flat on the screen, for menus. */
    static void faceScreen() { world = hot = false; RIGHT.set(1, 0, 0); UP.set(0, 1, 0); }

    private static final float[] CARD = new float[12];

    /** The corners of a card that faces whoever looks, around the origin of the pose; left above, right above, right below, left below. half: in the units of the pose. */
    static float[] card(PoseStack ps, float half) {
        Matrix4f m = ps.last().pose();
        m.getTranslation(AT);
        float k = half * m.getScale(SIDE).x;
        for (int i = 0; i < 4; i++) {
            // A screen counts downwards.
            float x = i == 1 || i == 2 ? k : -k, y = i >= 2 == world ? -k : k;
            CARD[i * 3] = AT.x + RIGHT.x * x + UP.x * y;
            CARD[i * 3 + 1] = AT.y + RIGHT.y * x + UP.y * y;
            CARD[i * 3 + 2] = AT.z + RIGHT.z * x + UP.z * y;
        }
        return CARD;
    }

    static void add(PoseStack ps, VertexConsumer vc, float half, int rgb, float alpha) { add(ps, vc, half, half, rgb, alpha); }

    /** Around the origin of the pose. Sizes are in the units outside of it: blocks in the world, gui pixels in menus. */
    static void add(PoseStack ps, VertexConsumer vc, float w, float h, int rgb, float alpha) {
        if (alpha < 0.008F || w <= 0) return;
        int c = shade(rgb, alpha);
        Matrix4f m = ps.last().pose();
        m.getTranslation(AT);
        for (int i = 0; i < 4; i++) {
            float x = i == 1 || i == 2 ? w : -w, y = i >= 2 ? h : -h;
            vc.addVertex(AT.x + RIGHT.x * x + UP.x * y, AT.y + RIGHT.y * x + UP.y * y, AT.z + RIGHT.z * x + UP.z * y)
                    .setUv(i == 1 || i == 2 ? 1 : 0, i >= 2 ? 1 : 0).setColor(c);
        }
    }

    private static final Vector3f A = new Vector3f(), B = new Vector3f(), SIDE = new Vector3f(), AHEAD = new Vector3f();

    /** A band of light between two places of the pose, as wide from every side. half is in the units of the pose. */
    static void line(PoseStack ps, VertexConsumer vc, Vector3f from, Vector3f to, float half, int rgb, float alpha) {
        if (alpha < 0.008F) return;
        Matrix4f m = ps.last().pose();
        m.transformPosition(from, A);
        m.transformPosition(to, B);
        float unit = m.getScale(SIDE).x;
        RIGHT.cross(UP, AHEAD);
        B.sub(A, SIDE).cross(AHEAD);
        if (SIDE.lengthSquared() < 1.0e-9F) return;
        SIDE.normalize(half * unit);
        int c = shade(rgb, alpha);
        vc.addVertex(A.x - SIDE.x, A.y - SIDE.y, A.z - SIDE.z).setUv(0.5F, 0).setColor(c);
        vc.addVertex(B.x - SIDE.x, B.y - SIDE.y, B.z - SIDE.z).setUv(0.5F, 0).setColor(c);
        vc.addVertex(B.x + SIDE.x, B.y + SIDE.y, B.z + SIDE.z).setUv(0.5F, 1).setColor(c);
        vc.addVertex(A.x + SIDE.x, A.y + SIDE.y, A.z + SIDE.z).setUv(0.5F, 1).setColor(c);
    }

    /** While {@link #TINT} is drawn: the strength is how much one sees of it. Below a tenth the game leaves it out. */
    static boolean tint;

    private static int streak(int rgb, float a) { return tint ? a < 0.1F ? 0 : (int) (255 * Math.min(1, a)) << 24 | rgb & 0xFFFFFF : shade(rgb, a); }

    /**
     * A shaft of light from one place of the pose to another, for {@link #RAY}: it faces whoever looks, gets wider (half0 to half1, blocks) and weaker (a0 to a1), in steps like pixels.
     * run: how many blocks its streaks have moved on.
     */
    static void shaft(PoseStack ps, VertexConsumer vc, Vector3f from, Vector3f to, float half0, float half1, int rgb0, int rgb1, float a0, float a1, int steps, float run) {
        Matrix4f m = ps.last().pose();
        m.transformPosition(from, A);
        m.transformPosition(to, B);
        float unit = m.getScale(SIDE).x, far = from.distance(to);
        RIGHT.cross(UP, AHEAD);
        B.sub(A, SIDE).cross(AHEAD);
        if (SIDE.lengthSquared() < 1.0e-9F) return;
        SIDE.normalize(unit);
        for (int i = 0; i < steps; i++) {
            float k = (float) i / steps, l = (i + 1F) / steps, mid = (k + l) / 2, h = half0 + (half1 - half0) * mid, a = a0 + (a1 - a0) * mid;
            if (a < 0.008F || h < 0.004F) continue;
            int c = streak(Parts.mix(rgb0, rgb1, mid), a);
            if (c == 0) continue;
            float x0 = A.x + (B.x - A.x) * k, y0 = A.y + (B.y - A.y) * k, z0 = A.z + (B.z - A.z) * k, x1 = A.x + (B.x - A.x) * l, y1 = A.y + (B.y - A.y) * l, z1 = A.z + (B.z - A.z) * l;
            // As many whole pixels as fit, so that they stay square.
            float u = Math.max(1, Math.round(h * 32)) / 16F, v0 = k * far - run, v1 = l * far - run;
            vc.addVertex(x0 - SIDE.x * h, y0 - SIDE.y * h, z0 - SIDE.z * h).setUv(0, -v0 / 4).setColor(c);
            vc.addVertex(x1 - SIDE.x * h, y1 - SIDE.y * h, z1 - SIDE.z * h).setUv(0, -v1 / 4).setColor(c);
            vc.addVertex(x1 + SIDE.x * h, y1 + SIDE.y * h, z1 + SIDE.z * h).setUv(u, -v1 / 4).setColor(c);
            vc.addVertex(x0 + SIDE.x * h, y0 + SIDE.y * h, z0 + SIDE.z * h).setUv(u, -v0 / 4).setColor(c);
        }
    }

    /** One flat piece of a wall of light in the pose, for {@link #RAY}: from a to b below, c to d above. u, v: blocks on the picture. */
    static void wall(PoseStack ps, VertexConsumer vc, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float u0, float u1, float v0, float v1, int rgb, float alpha) {
        if (alpha < 0.008F) return;
        Matrix4f m = ps.last().pose();
        int c = streak(rgb, alpha);
        if (c == 0) return;
        vc.addVertex(m, ax, ay, az).setUv(u0, -v0 / 4).setColor(c);
        vc.addVertex(m, bx, by, bz).setUv(u1, -v0 / 4).setColor(c);
        vc.addVertex(m, cx, cy, cz).setUv(u1, -v1 / 4).setColor(c);
        vc.addVertex(m, dx, dy, dz).setUv(u0, -v1 / 4).setColor(c);
    }

    /** A column of light that stands upright whatever way the camera looks. It starts a little below the origin of the pose. */
    static void beam(PoseStack ps, VertexConsumer vc, float half, float high, int rgb, float alpha) {
        if (alpha < 0.008F) return;
        int c = shade(rgb, alpha);
        ps.last().pose().getTranslation(AT);
        for (int i = 0; i < 4; i++) {
            float x = i == 1 || i == 2 ? half : -half, y = i >= 2 ? high : -high * 0.28F;
            vc.addVertex(AT.x + RIGHT.x * x, AT.y + y, AT.z + RIGHT.z * x).setUv(i == 1 || i == 2 ? 1 : 0, i >= 2 ? 1 : 0).setColor(c);
        }
    }

    /** A pool of light on the ground around the origin of the pose. */
    static void pool(PoseStack ps, VertexConsumer vc, float half, int rgb, float alpha) {
        if (alpha < 0.008F) return;
        int c = shade(rgb, alpha);
        Matrix4f m = ps.last().pose();
        for (int i = 0; i < 4; i++) {
            float x = i == 1 || i == 2 ? half : -half, z = i >= 2 ? half : -half;
            vc.addVertex(m, x, 0.04F, z).setUv(i == 1 || i == 2 ? 1 : 0, i >= 2 ? 1 : 0).setColor(c);
        }
    }
}
