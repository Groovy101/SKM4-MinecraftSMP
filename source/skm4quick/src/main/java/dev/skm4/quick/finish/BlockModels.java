package dev.skm4.quick.finish;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinWorkerThread;
import java.util.stream.IntStream;

import dev.skm4.quick.SKM4Quick;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Finds the finished model of every block state. The game does this for all states on one core; only the lookups are spread here. */
public final class BlockModels {
    private BlockModels() {}

    /** Fills {@code out} just like the game's own loop. Returns false, with {@code out} untouched, when the game has to do it itself. */
    public static boolean fill(Iterable<Block> blocks, Map<ModelResourceLocation, BakedModel> models, Map<BlockState, BakedModel> out) {
        // any other kind of map (ModernFix's dynamic models, for example) may not allow reading from several threads
        if (models.getClass() != HashMap.class || !out.isEmpty()) return false;
        long began = System.nanoTime();
        List<Block> list = new ArrayList<>();
        blocks.forEach(list::add);
        BakedModel missing = models.get(ModelBakery.MISSING_MODEL_VARIANT);
        BakedModel[][] found = new BakedModel[list.size()][];
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        ForkJoinPool pool = new ForkJoinPool(Math.max(1, Runtime.getRuntime().availableProcessors() - 1), p -> {
            ForkJoinWorkerThread t = ForkJoinPool.defaultForkJoinWorkerThreadFactory.newThread(p);
            t.setContextClassLoader(loader);
            return t;
        }, null, false);
        try {
            pool.submit(() -> IntStream.range(0, found.length).parallel().forEach(i -> {
                Block block = list.get(i);
                ResourceLocation id = block.builtInRegistryHolder().key().location();
                List<BlockState> states = block.getStateDefinition().getPossibleStates();
                BakedModel[] mine = new BakedModel[states.size()];
                for (int s = 0; s < mine.length; s++) mine[s] = models.getOrDefault(BlockModelShaper.stateToModelLocation(id, states.get(s)), missing);
                found[i] = mine;
            })).get();
        } catch (Exception e) {
            SKM4Quick.LOG.warn("[SKM4 Quick] Block models: back to the game's own way", e);
            return false;
        } finally {
            pool.shutdown();
        }
        // stored one by one in the game's order: this map is not made for several threads
        int n = 0;
        for (int i = 0; i < found.length; i++) {
            List<BlockState> states = list.get(i).getStateDefinition().getPossibleStates();
            for (int s = 0; s < found[i].length; s++, n++) out.put(states.get(s), found[i][s]);
        }
        SKM4Quick.LOG.info("[SKM4 Quick] Matched {} block states to models in {} ms", n, (System.nanoTime() - began) / 1000000);
        return true;
    }
}
