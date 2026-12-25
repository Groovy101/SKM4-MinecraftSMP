package dev.skm4.intro.client;

import com.mojang.blaze3d.systems.RenderSystem;

/** The haze of the film instead of the game's, for things that belong to land of its own. */
public final class Haze {
    private Haze() {}

    /** from, to: distances in blocks at which it begins and hides everything. */
    public static void during(float from, float to, int rgb, Runnable what) {
        float a = RenderSystem.getShaderFogStart(), z = RenderSystem.getShaderFogEnd();
        float[] c = RenderSystem.getShaderFogColor().clone();
        try {
            RenderSystem.setShaderFogStart(from);
            RenderSystem.setShaderFogEnd(to);
            RenderSystem.setShaderFogColor((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F);
            what.run();
        } finally {
            RenderSystem.setShaderFogStart(a);
            RenderSystem.setShaderFogEnd(z);
            RenderSystem.setShaderFogColor(c[0], c[1], c[2], c[3]);
        }
    }
}
