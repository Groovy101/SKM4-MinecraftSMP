package dev.skm4.cctv.api;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Stand-in for the class of the mod skm4cctv, only to compile against. */
public final class Feeds {
    private Feeds() {}
    public static Wall wall(ResourceKey<Level> dimension, BlockPos display) { throw new AssertionError(); }
    public interface Wall {
        void draw(PoseStack pose, MultiBufferSource buffers, float x, float y, float w, float h, double distance);
        void blit(GuiGraphics g, int x, int y, int w, int h);
    }
}
