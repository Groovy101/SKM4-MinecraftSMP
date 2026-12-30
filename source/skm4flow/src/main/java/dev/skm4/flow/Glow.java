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
 * With a shader pack on, that pack already makes bright things bloom, so these are turned down.
 */
final class Glow extends RenderStateShard {
    static final RenderType TYPE = type("glow", true);
    /** For the special entrances: the same light in square steps. */
    static final RenderType PIXEL = type("glow_pixels", false);

    private static RenderType type(String name, boolean smooth) {
        return RenderType.create("skm4flow_" + name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536 * 8,
            false, false, RenderType.CompositeState.builder()
                    .setShaderState(new ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
                    .setTextureState(new TextureStateShard(ResourceLocation.fromNamespaceAndPath(Flow.ID, "textures/fx/" + name + ".png"), smooth, false))
                    .setTransparencyState(ADDITIVE_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));
    }

    static final int WARM = 0xFFE2A0, AMBER = 0xFFA51E;
    private static final Vector3f RIGHT = new Vector3f(1, 0, 0), UP = new Vector3f(0, 1, 0), AT = new Vector3f();

    private Glow() { super("skm4flow", () -> {}, () -> {}); }

    /** How strong the glow is drawn: 0 when switched off. */
    static float strength() {
        if (!FlowConfig.glow()) return 0;
        return (shaders() ? 0.35F : 1) * (0.5F + 0.5F * FlowConfig.flash());
    }

    static boolean shaders() {
        if (!ModList.get().isLoaded("iris")) return false;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            return (Boolean) api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null));
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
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
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        RIGHT.set(cam.getLeftVector()).negate();
        UP.set(cam.getUpVector());
    }

    /** How a card has to be turned round y to be seen from the front. */
    static float yaw() { return (float) net.minecraft.util.Mth.atan2(-RIGHT.z, RIGHT.x); }

    /** For pictures without the game (src/lab). */
    static void face(Vector3f right, Vector3f up) { world = true; RIGHT.set(right); UP.set(up); }

    /** Sprites lie flat on the screen, for menus. */
    static void faceScreen() { world = false; RIGHT.set(1, 0, 0); UP.set(0, 1, 0); }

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
