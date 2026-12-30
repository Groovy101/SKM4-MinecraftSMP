package dev.skm4.flow;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** The kinds of drawing for {@link Hot}: like the eyes of a spider, but added to the picture and seen from both sides. */
final class HotTypes extends RenderStateShard {
    static final RenderType SMOOTH = type("glow", Glow.picture("glow"), true), PIXEL = type("glow_pixels", Glow.picture("glow_pixels"), false), RAY = type("glow_ray", Glow.picture("glow_ray"), false),
            SHEET = type("sheet", Sheet.ID, false);

    private HotTypes() { super("skm4flow_hot", () -> {}, () -> {}); }

    private static RenderType type(String name, ResourceLocation picture, boolean smooth) {
        return RenderType.create("skm4flow_hot_" + name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 1536 * 8, false, false, RenderType.CompositeState.builder()
                .setShaderState(RENDERTYPE_EYES_SHADER)
                .setTextureState(new TextureStateShard(picture, smooth, false))
                .setTransparencyState(ADDITIVE_TRANSPARENCY)
                .setCullState(NO_CULL)
                .setWriteMaskState(COLOR_WRITE)
                .createCompositeState(false));
    }
}
