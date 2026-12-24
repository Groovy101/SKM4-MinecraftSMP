package dev.skm4.peek.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** The game's own way of drawing text in the world, except that things stay in the order they were drawn: the game sorts its text by distance. */
final class Ink extends RenderStateShard {
    private Ink() {
        super("", () -> {}, () -> {});
    }

    static RenderType of(ResourceLocation picture) {
        return RenderType.create("skm4peek", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS, 1536, false, false,
                RenderType.CompositeState.builder().setShaderState(RENDERTYPE_TEXT_SHADER).setTextureState(new TextureStateShard(picture, false, false))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setLightmapState(LIGHTMAP).createCompositeState(false));
    }
}
