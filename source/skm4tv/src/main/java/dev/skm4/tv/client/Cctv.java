package dev.skm4.tv.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.cctv.api.Feeds;
import dev.skm4.tv.SKM4Tv;
import dev.skm4.tv.TvEntity;
import net.minecraft.client.renderer.MultiBufferSource;

/** The cameras of the mod skm4cctv on the glass. Only called when that mod is there. */
final class Cctv {
    private Cctv() {}
    private static boolean broken;

    /** false: nothing to see (not allowed, or nothing paired). */
    static boolean draw(TvEntity tv, PoseStack pose, MultiBufferSource buffers, float wide, float high, double distance) {
        if (broken) return false;
        try {
            Feeds.Wall wall = Feeds.wall(tv.getLevel().dimension(), tv.getBlockPos());
            if (wall == null) return false;
            wall.draw(pose, buffers, 0, 0, wide, high, distance);
            return true;
        } catch (LinkageError e) {
            // A version of the cameras that does not fit must not stop the game.
            broken = true;
            SKM4Tv.LOG.warn("[SKM4 TV] The cameras do not fit this TV", e);
            return false;
        }
    }
}
