package dev.skm4.portal.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Vector3f;

/** Soft light that is added to the picture. The same idea as in SKM4 Flow. */
final class Glow extends RenderStateShard {
    static final RenderType TYPE = RenderType.create("skm4portal_glow", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536 * 4,
            false, false, RenderType.CompositeState.builder()
                    .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new TextureStateShard(ResourceLocation.fromNamespaceAndPath("skm4portal", "textures/fx/glow.png"), true, false))
                    .setTransparencyState(ADDITIVE_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE)
                    .createCompositeState(false));

    /** The surface of a portal, without any light of the game on it. It hides what is behind it, also the real surface, which some mods draw later. */
    static final RenderType SURFACE = RenderType.create("skm4portal_surface", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 1536 * 4,
            false, false, RenderType.CompositeState.builder()
                    .setShaderState(new ShaderStateShard(GameRenderer::getPositionTexColorShader))
                    .setTextureState(new TextureStateShard(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS, false, false))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_DEPTH_WRITE)
                    .createCompositeState(false));

    private Glow() { super("skm4portal", () -> {}, () -> {}); }

    private static java.lang.reflect.Method asked;
    private static Object iris;
    private static boolean looked;

    static boolean shaders() {
        try {
            if (!looked) {
                looked = true;
                if (!ModList.get().isLoaded("iris")) return false;
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                iris = api.getMethod("getInstance").invoke(null);
                asked = api.getMethod("isShaderPackInUse");
            }
            return asked != null && (Boolean) asked.invoke(iris);
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    /** at: as seen from the camera. The strength goes into the colour, because the shader drops what has little alpha. */
    static void add(VertexConsumer vc, Vec3 at, float half, int rgb, float a) {
        a = Math.max(0, Math.min(1, a)) * (shaders() ? 0.4F : 1);
        if (a < 0.01F) return;
        int c = 0xFF000000 | (int) ((rgb >> 16 & 255) * a) << 16 | (int) ((rgb >> 8 & 255) * a) << 8 | (int) ((rgb & 255) * a);
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f r = cam.getLeftVector(), u = cam.getUpVector();
        for (int i = 0; i < 4; i++) {
            float x = i == 1 || i == 2 ? half : -half, y = i >= 2 ? half : -half;
            vc.addVertex((float) at.x + r.x * x + u.x * y, (float) at.y + r.y * x + u.y * y, (float) at.z + r.z * x + u.z * y).setUv(i == 1 || i == 2 ? 1 : 0, i >= 2 ? 1 : 0).setColor(c);
        }
    }
}
