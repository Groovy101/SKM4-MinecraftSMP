package dev.skm4.intro.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** A round wooden floor under the actors, for places on water or on a slope. */
public final class Deck {
    private Deck() {}

    /** Does nothing when the spot has ground of its own, so it can simply be called for every spot. */
    public static void draw(WorldDraw w, Stage.Spot s) {
        if (!w.solid() || !s.deck()) return;
        var blocks = Minecraft.getInstance().getBlockRenderer();
        BlockState plank = Blocks.SPRUCE_PLANKS.defaultBlockState(), rim = Blocks.STRIPPED_DARK_OAK_WOOD.defaultBlockState(), post = Blocks.DARK_OAK_FENCE.defaultBlockState();
        int r = Math.round(s.radius());
        int cx = (int) Math.floor(s.at().x), cz = (int) Math.floor(s.at().z), y = (int) Math.round(s.at().y) - 1;
        int light = LevelRenderer.getLightColor(w.level(), new BlockPos(cx, y + 1, cz));
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > r + 0.4) continue;
            boolean edge = d > r - 0.6;
            block(w, blocks, edge ? rim : plank, cx + x, y, cz + z, light);
            if (edge && (x * 7 + z * 13 & 3) == 0) for (int down = y - 1; down > y - 14 && down >= s.floor() - 1; down--) block(w, blocks, post, cx + x, down, cz + z, light);
        }
    }

    private static void block(WorldDraw w, net.minecraft.client.renderer.block.BlockRenderDispatcher blocks, BlockState s, int x, int y, int z, int light) {
        w.pose().pushPose();
        w.pose().translate(x - w.cam().x, y - w.cam().y, z - w.cam().z);
        blocks.renderSingleBlock(s, w.pose(), w.buffers(), light, OverlayTexture.NO_OVERLAY, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, null);
        w.pose().popPose();
    }
}
