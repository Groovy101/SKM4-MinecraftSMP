package dev.skm4.tv.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import dev.skm4.tv.SKM4Tv;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL30;

/** One picture on the graphics card. Only touched by the render thread. There is a fixed number of them, and each keeps its name for good. */
final class Shot extends AbstractTexture {
    private static final int GL_TEXTURE_2D = 3553, LEVELS = 3;
    private final ResourceLocation name;
    /** The type of the maps in item frames: a flat picture in full light, which every graphics mod knows. */
    final RenderType type;
    /** Far away the picture is made smaller softly. Off for hard pixels. */
    private final boolean soft;
    private int wide, high;

    Shot(String name, boolean soft) {
        this.name = SKM4Tv.id("screen/" + name);
        this.soft = soft;
        type = RenderType.text(this.name);
    }
    boolean ready() { return wide > 0; }

    /** Puts a picture up: 4 bytes for each pixel (red, green, blue, alpha), row by row. The memory still belongs to the caller. */
    void put(long pixels, int w, int h) {
        if (w != wide || h != high) {
            if (wide == 0) Minecraft.getInstance().getTextureManager().register(name, this);
            TextureUtil.prepareImage(getId(), soft ? LEVELS : 0, w, h);
            wide = w; high = h;
            setFilter(soft, soft);
        }
        GlStateManager._bindTexture(getId());
        GlStateManager._pixelStore(3314, 0);
        GlStateManager._pixelStore(3315, 0);
        GlStateManager._pixelStore(3316, 0);
        GlStateManager._pixelStore(3317, 4);
        GlStateManager._texSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w, h, 6408, 5121, pixels);
        if (soft) GL30.glGenerateMipmap(GL_TEXTURE_2D);
    }
    /** Gives the memory of the graphics card back. The next put() starts over. */
    void free() {
        if (wide == 0) return;
        wide = high = 0;
        Minecraft.getInstance().getTextureManager().release(name);
    }

    @Override public void load(ResourceManager m) {}
    /** The game asks for hard pixels each time it draws. */
    @Override public void setFilter(boolean blur, boolean mipmap) { super.setFilter(soft, soft); }
}
