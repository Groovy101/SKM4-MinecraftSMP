package dev.skm4.peek.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import dev.skm4.peek.SKM4Peek;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.util.ArrayList;
import java.util.List;

/** A picture we draw ourselves and then hang in the world. There is a small fixed number of them, used again and again. */
final class PanelTexture extends AbstractTexture {
    private static final List<PanelTexture> POOL = new ArrayList<>();
    private static int made;

    final ResourceLocation id;
    final RenderType ink;
    TextureTarget target;
    Object owner;
    /** Size in interface pixels, with the rim. */
    float width, height;
    /** Size of the whole picture; what is outside width and height is not part of the panel. */
    float wide = 1, tall = 1;
    /** Pixels of the picture per interface pixel. */
    int scale;

    PanelTexture(String name) {
        id = ResourceLocation.fromNamespaceAndPath(SKM4Peek.ID, name);
        Minecraft.getInstance().getTextureManager().register(id, this);
        ink = Ink.of(id);
    }

    static PanelTexture take(Figure f) {
        if (f.panel != null) return f.panel;
        PanelTexture free = null;
        for (PanelTexture t : POOL) if (t.owner == null) free = t;
        if (free == null) {
            if (made >= 24) return null;
            free = new PanelTexture("panel/" + made++);
            POOL.add(free);
        }
        free.owner = f;
        f.panel = free;
        f.dirty = true;
        return free;
    }

    static void free(Figure f) {
        if (f.panel != null) {
            f.panel.owner = null;
            f.panel = null;
            f.dirty = true;
        }
    }

    /** After a resource pack change every picture is out of date. */
    static void forgetAll() {
        for (PanelTexture t : POOL) if (t.owner instanceof Figure f) f.dirty = true;
    }

    void size(int w, int h) {
        if (target == null) target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
        else if (target.width != w || target.height != h) target.resize(w, h, Minecraft.ON_OSX);
        else return;
        GlStateManager._bindTexture(target.getColorTextureId());
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 4);
        // Panels are usually seen at an angle, where ordinary filtering turns the slots to mush.
        if (GL.getCapabilities().GL_EXT_texture_filter_anisotropic) GL11.glTexParameterf(GL11.GL_TEXTURE_2D, 0x84FE, Math.min(8F, GL11.glGetFloat(0x84FF)));
        filter();
    }

    /** Smaller copies for looking at it from further away, so that it does not flicker. */
    void finish() {
        GlStateManager._bindTexture(target.getColorTextureId());
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        filter();
    }

    private void filter() {
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }

    @Override
    public int getId() {
        return target == null ? 0 : target.getColorTextureId();
    }

    /** The game would switch to hard pixels on every use. */
    @Override
    public void setFilter(boolean blur, boolean mipmap) {}

    @Override
    public void releaseId() {}

    @Override
    public void load(ResourceManager manager) {}
}
