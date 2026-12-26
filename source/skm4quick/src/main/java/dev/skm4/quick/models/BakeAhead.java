package dev.skm4.quick.models;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import com.mojang.math.Transformation;

import dev.skm4.quick.SKM4Quick;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemModelGenerator;
import net.minecraft.client.renderer.block.model.ItemOverride;
import net.minecraft.client.renderer.block.model.MultiVariant;
import net.minecraft.client.renderer.block.model.Variant;
import net.minecraft.client.renderer.block.model.multipart.MultiPart;
import net.minecraft.client.renderer.block.model.multipart.Selector;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.AtlasSet;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.MultiPartBakedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.ElementsModel;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;

/**
 * Bakes the simple models on many threads just before the game's own bake loop. The loop then still runs as always, on one
 * thread and in the same order with all the hooks of other mods, but finds the slow part (model file to faces) already done.
 * Only model kinds that were checked to share nothing while baking are done here; everything else, and everything that
 * goes wrong here, is simply left for the loop.
 */
public final class BakeAhead {
    /** Implemented by ModelBakery (BakeryMixin). */
    public interface Bakery {
        void skm4quick$sprites(Map<ResourceLocation, AtlasSet.StitchResult> atlases);
        @Nullable BakeAhead skm4quick$ahead();
    }

    /** Set by FaceBakeryMixin. Without that fix two threads that bake the same face disturb each other. */
    public static volatile boolean facesSafe;

    /** One finished model. The missing textures are reported to the game only when the model is really used. */
    public record Done(BakedModel model, Collection<Material> missing) {
        public BakedModel use(Function<Material, TextureAtlasSprite> sprites) {
            missing.forEach(sprites::apply);
            return model;
        }
    }

    private record Key(BlockModel model, Transformation rotation, boolean uvLock) {
        @Override public int hashCode() { return System.identityHashCode(model) * 31 + rotation.hashCode() + (uvLock ? 1 : 0); }
        @Override public boolean equals(Object o) { return o instanceof Key k && k.model == model && k.uvLock == uvLock && k.rotation.equals(rotation); }
    }

    private static final String DECOCRAFT = "com.razz.decocraft.models.bbmodel.BBModelGeometryLoader$BBGeometry";
    private static final ItemModelGenerator ITEMS = new ItemModelGenerator();

    public final ModelBakery.TextureGetter getter;
    private final Map<ResourceLocation, AtlasSet.StitchResult> atlases;
    private final Map<ResourceLocation, UnbakedModel> unbaked;
    private final Set<Key> claimed = ConcurrentHashMap.newKeySet();
    private final Map<Key, Done> inner = new ConcurrentHashMap<>(), top = new ConcurrentHashMap<>();
    private final Map<MultiPart, BakedModel> multiParts = new IdentityHashMap<>();
    /**
     * A MultiPartBakedModel remembers its parts per block state in a plain map, and in the game many chunk threads ask at once. FerriteCore
     * shares one model between all states too, and its mixin puts a lock around that map. Without that lock every state needs its own model.
     */
    private final boolean shareMultiParts = Arrays.stream(MultiPartBakedModel.class.getDeclaredMethods()).anyMatch(m -> m.getName().contains("redirectCacheGet"));
    private final AtomicInteger failed = new AtomicInteger();
    private boolean closed;
    private int used, repeats;

    private BakeAhead(ModelBakery.TextureGetter getter, Map<ResourceLocation, AtlasSet.StitchResult> atlases, Map<ResourceLocation, UnbakedModel> unbaked) {
        this.getter = getter;
        this.atlases = atlases;
        this.unbaked = unbaked;
    }

    /** Null when it is not safe or fails: then the game does everything itself, as without this mod. */
    @Nullable
    public static BakeAhead run(ModelBakery.TextureGetter getter, @Nullable Map<ResourceLocation, AtlasSet.StitchResult> atlases,
            Map<ResourceLocation, UnbakedModel> unbaked, Map<ModelResourceLocation, UnbakedModel> topLevel, @Nullable Consumer<Job> extra) {
        try {
            if (atlases == null || !facesAreSafe(atlases)) {
                SKM4Quick.LOG.warn("Models: not baking ahead (atlases {}, face fix {})", atlases != null, facesSafe);
                return null;
            }
            // these fill in some fields on first use, so do that before the threads start
            for (BlockModelRotation r : BlockModelRotation.values()) {
                r.getRotation().hashCode();
                r.getRotation().getTranslation();
                r.getRotation().getNormalMatrix();
            }
            long t = System.nanoTime();
            BakeAhead ahead = new BakeAhead(getter, atlases, unbaked);
            List<Map.Entry<ModelResourceLocation, UnbakedModel>> all = new ArrayList<>(topLevel.entrySet());
            Consumer<Job> work = job -> {
                try {
                    ahead.collect(job.id, job.model);
                    if (extra != null) extra.accept(job);
                } catch (Throwable e) {
                    ahead.failed(job.id, e); // an odd model of a mod: left for the game
                }
            };
            int threads = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
            inParallel(all.size(), threads, i -> work.accept(new Job(ahead, all.get(i).getKey(), all.get(i).getValue())));
            ahead.claimed.clear();
            SKM4Quick.LOG.info("Models: baked {} ahead on {} threads in {} ms", ahead.inner.size() + ahead.top.size(), threads, (System.nanoTime() - t) / 1_000_000);
            return ahead;
        } catch (Throwable e) {
            SKM4Quick.LOG.warn("Models: baking ahead failed, the game bakes everything itself", e);
            return null;
        }
    }

    /** Only the first one in full, so a broken pack does not fill the log. */
    private void failed(Object what, Throwable e) {
        if (failed.incrementAndGet() == 1) SKM4Quick.LOG.warn("Models: {} could not be baked ahead, left for the game", what, e);
    }

    /** One entry of the game's list of models. */
    public record Job(BakeAhead ahead, ModelResourceLocation id, UnbakedModel model) {}

    public void finished() {
        SKM4Quick.LOG.info("Models: used {} of {} baked ahead, {} multipart repeats skipped, {} failed and left for the game", used, used + inner.size() + top.size(), repeats, failed.get());
    }

    /** Some mods (Fabric's model hooks too) keep the last baker, and that one keeps this object: let go of the models, and answer nothing any more. */
    public void close() {
        closed = true;
        inner.clear();
        top.clear();
        multiParts.clear();
    }

    /** The finished model, once, or null. Only for the plain rotations of block states and items. */
    @Nullable
    public Done take(UnbakedModel model, ModelState state) {
        if (closed || model.getClass() != BlockModel.class || state.getClass() != Variant.class && state.getClass() != BlockModelRotation.class) return null;
        Key key = new Key((BlockModel) model, state.getRotation(), state.isUvLocked());
        Done done = inner.remove(key);
        if (done == null) done = top.remove(key);
        if (done != null) used++;
        return done;
    }

    /** All states of a block share one MultiPart, and the game bakes it again for every state with the same result. */
    @Nullable
    public BakedModel multiPart(MultiPart model) {
        BakedModel m = multiParts.get(model);
        if (m != null) repeats++;
        return m;
    }

    public void multiPart(MultiPart model, BakedModel baked) { if (shareMultiParts && !closed) multiParts.put(model, baked); }

    // ---- below: runs on the worker threads, only reads the game's data

    private void collect(ModelResourceLocation id, UnbakedModel model) {
        if (model instanceof MultiVariant v) {
            variants(v);
        } else if (model instanceof MultiPart p) {
            for (Selector s : p.getSelectors()) variants(s.getVariant());
        } else if (model instanceof BlockModel b) {
            // an item bakes its own copy, a "fabric_resource" one goes through the shared cache
            if (id.variant().equals("fabric_resource")) inner(b, BlockModelRotation.X0_Y0, 0);
            else {
                overrides(b, 0);
                Done done = bake(b, BlockModelRotation.X0_Y0);
                if (done != null) top.put(new Key(b, Transformation.identity(), false), done);
            }
        }
    }

    private void variants(MultiVariant model) {
        for (Variant v : model.getVariants()) if (unbaked.get(v.getModelLocation()) instanceof BlockModel b) inner(b, v, 0);
    }

    private void inner(BlockModel model, ModelState state, int depth) {
        Key key = new Key(model, state.getRotation(), state.isUvLocked());
        if (!claimed.add(key)) return;
        overrides(model, depth);
        Done done = bake(model, state);
        if (done != null) inner.put(key, done);
    }

    private void overrides(BlockModel model, int depth) {
        if (depth < 8) for (ItemOverride o : model.getOverrides())
            if (unbaked.get(o.getModel()) instanceof BlockModel b && b != model) inner(b, BlockModelRotation.X0_Y0, depth + 1);
    }

    /** Same as ModelBakerImpl.bakeUncached for the safe kinds, null for the others. */
    @Nullable
    private Done bake(BlockModel model, ModelState state) {
        // overrides make the game bake other models from inside this one, that stays with the game
        if (!model.getOverrides().isEmpty() || !safe(model)) return null;
        try {
            Sprites sprites = new Sprites();
            BakedModel baked = model.getRootModel() == ModelBakery.GENERATION_MARKER
                    ? ITEMS.generateBlockModel(sprites, model).bake(NoBaker.INSTANCE, model, sprites, state, false)
                    : model.bake(NoBaker.INSTANCE, sprites, state);
            return baked == null ? null : new Done(baked, sprites.missing);
        } catch (Throwable e) {
            failed(model.name, e);
            return null; // the game tries it again and reports it
        }
    }

    /** Model kinds that were read line by line: no data shared between two bakes apart from what FaceBakeryMixin fixes. */
    public static boolean safe(BlockModel model) {
        if (model.getClass() != BlockModel.class || !model.isResolved()) return false;
        IUnbakedGeometry<?> g = model.customData.getCustomGeometry();
        return g == null || g.getClass() == ElementsModel.class || g.getClass().getName().equals(DECOCRAFT);
    }

    /** Same lookup as in ModelManager.loadModels, but keeps the missing ones aside. One per model, so no locking. */
    public final class Sprites implements Function<Material, TextureAtlasSprite> {
        public final List<Material> missing = new ArrayList<>(0);

        @Override public TextureAtlasSprite apply(Material m) {
            AtlasSet.StitchResult atlas = atlases.get(m.atlasLocation());
            TextureAtlasSprite s = atlas.getSprite(m.texture());
            if (s != null) return s;
            missing.add(m);
            return atlas.missing();
        }
    }

    /** The safe kinds never ask for another model. If one does, this stops it and the game bakes that model itself. */
    private enum NoBaker implements ModelBaker {
        INSTANCE;

        private static UnsupportedOperationException no() { return new UnsupportedOperationException("not while baking ahead"); }
        @Override public UnbakedModel getModel(ResourceLocation id) { throw no(); }
        @Override public BakedModel bake(ResourceLocation id, ModelState state) { throw no(); }
        @Override public UnbakedModel getTopLevelModel(ModelResourceLocation id) { throw no(); }
        @Override public Function<Material, TextureAtlasSprite> getModelTextureGetter() { throw no(); }
        @Override public BakedModel bake(ResourceLocation id, ModelState state, Function<Material, TextureAtlasSprite> sprites) { throw no(); }
        @Override public BakedModel bakeUncached(UnbakedModel model, ModelState state, Function<Material, TextureAtlasSprite> sprites) { throw no(); }
    }

    private static boolean facesAreSafe(Map<ResourceLocation, AtlasSet.StitchResult> atlases) {
        // bake one test face: FaceBakeryMixin sets the flag if it is really in place
        new FaceBakery().bakeQuad(new Vector3f(), new Vector3f(16, 16, 16),
                new BlockElementFace(null, 0, "", new BlockFaceUV(new float[] {0, 0, 16, 16}, 0)),
                atlases.get(TextureAtlas.LOCATION_BLOCKS).missing(), Direction.UP, BlockModelRotation.X0_Y0, null, true);
        return facesSafe;
    }

    interface Task { void run(int index) throws Exception; }

    static void inParallel(int count, int threads, Task task) throws Exception {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        AtomicInteger names = new AtomicInteger(), next = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "SKM4 model bake " + names.incrementAndGet());
            t.setDaemon(true);
            t.setContextClassLoader(loader);
            return t;
        });
        try {
            List<Future<?>> running = new ArrayList<>();
            for (int i = 0; i < threads; i++) running.add(pool.submit(() -> {
                try {
                    for (int from; (from = next.getAndAdd(32)) < count;)
                        for (int k = from; k < Math.min(count, from + 32); k++) task.run(k);
                } finally {
                    next.set(count); // finished, or failed: then the others stop too
                }
                return null;
            }));
            for (Future<?> f : running) f.get(); // also makes everything the workers wrote visible here
        } finally {
            next.set(count);
            pool.shutdown();
            // after a failure too: nobody may still be reading when the game goes on
            while (!pool.awaitTermination(1, TimeUnit.MINUTES)) SKM4Quick.LOG.warn("Models: still waiting for the bake threads");
        }
    }
}
