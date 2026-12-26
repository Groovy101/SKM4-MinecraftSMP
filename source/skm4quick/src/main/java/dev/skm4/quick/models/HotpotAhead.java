package dev.skm4.quick.models;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.github.argon4w.hotpot.api.client.items.sprites.processors.IHotpotSpriteProcessor;
import com.github.argon4w.hotpot.client.items.sprites.SimpleModelBaker;
import com.github.argon4w.hotpot.client.items.sprites.processors.HotpotSpriteProcessors;

import dev.skm4.quick.SKM4Quick;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.ItemOverride;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

/**
 * EveryXHotpot bakes every flat item again, once per sauce, after the normal bake. That is done here with the mod's own baker,
 * on the same threads as the rest; SimpleModelBakerMixin hands the results over when the mod asks for them.
 */
public final class HotpotAhead {
    private record Key(UnbakedModel model, IHotpotSpriteProcessor sauce) {
        @Override public int hashCode() { return System.identityHashCode(model) * 31 + System.identityHashCode(sauce); }
        @Override public boolean equals(Object o) { return o instanceof Key k && k.model == model && k.sauce == sauce; }
    }

    private static volatile Map<Key, BakeAhead.Done> ready;
    private static int used;

    static Consumer<BakeAhead.Job> start(Map<ResourceLocation, UnbakedModel> unbaked, Map<ModelResourceLocation, UnbakedModel> topLevel, UnbakedModel missing) {
        Map<Key, BakeAhead.Done> done = new ConcurrentHashMap<>();
        ready = done;
        List<IHotpotSpriteProcessor> sauces = HotpotSpriteProcessors.getSpriteProcessorRegistry().stream().toList();
        return job -> {
            // same choice as in the mod's ModelBakeryMixin
            if (!(job.model() instanceof BlockModel b) || b.getRootModel() != ModelBakery.GENERATION_MARKER
                    || b.customData.getCustomGeometry() != null || !safe(b, unbaked, 0)) return;
            for (IHotpotSpriteProcessor sauce : sauces) {
                try {
                    BakeAhead.Sprites sprites = job.ahead().new Sprites();
                    BakedModel m = new SimpleModelBaker(unbaked, topLevel, missing, sprites, sauce).bakeUncached(b, BlockModelRotation.X0_Y0);
                    if (m != null) done.put(new Key(b, sauce), new BakeAhead.Done(m, sprites.missing));
                } catch (Throwable e) {
                    // left for the mod itself
                }
            }
        };
    }

    static void stop() {
        Map<Key, BakeAhead.Done> left = ready;
        ready = null;
        if (left != null) SKM4Quick.LOG.info("Models: EveryXHotpot used {} of {} baked ahead", used, used + left.size());
        used = 0;
    }

    /** The mod's baker also bakes the override models (no cache), so these must be safe kinds too. */
    private static boolean safe(BlockModel model, Map<ResourceLocation, UnbakedModel> unbaked, int depth) {
        if (depth > 8 || !BakeAhead.safe(model)) return false;
        for (ItemOverride o : model.getOverrides())
            if (!(unbaked.get(o.getModel()) instanceof BlockModel b) || b != model && !safe(b, unbaked, depth + 1)) return false;
        return true;
    }

    @Nullable
    public static BakeAhead.Done take(UnbakedModel model, IHotpotSpriteProcessor sauce) {
        Map<Key, BakeAhead.Done> r = ready;
        BakeAhead.Done done = r == null ? null : r.remove(new Key(model, sauce));
        if (done != null) used++;
        return done;
    }
}
