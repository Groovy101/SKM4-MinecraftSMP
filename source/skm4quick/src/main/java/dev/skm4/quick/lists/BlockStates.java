package dev.skm4.quick.lists;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import com.google.common.base.Splitter;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.slf4j.Logger;

import dev.skm4.quick.SKM4Quick;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BlockModelDefinition;
import net.minecraft.client.renderer.block.model.MultiVariant;
import net.minecraft.client.renderer.block.model.multipart.MultiPart;
import net.minecraft.client.renderer.block.model.multipart.Selector;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * BlockStateModelLoader.loadBlockStateDefinitions in two halves. prepare() is everything that only reads (json, state names, which variant belongs to
 * which state, model groups) and runs for many blocks at once. replay() is what has to stay in order on the loading thread: the log lines, handing the
 * models to the bakery (where other mods hook in) and the group numbers.
 */
public final class BlockStates {
    private static final Splitter COMMA = Splitter.on(',');
    private static final Splitter EQUAL = Splitter.on('=').limit(2);

    private final Map<ResourceLocation, Future<Ready>> waiting = new HashMap<>();
    private final long start = System.nanoTime();
    private int used, redone;

    /** What vanilla keeps in LoadedModel: from tells which of its three ways to make the group key applies. */
    private record Loaded(UnbakedModel model, From from) {}
    private enum From { VARIANT, MULTIPART, MISSING }
    /** Same parts, so the same equals and hashCode, as vanilla's ModelGroupKey. */
    private record Key(List<UnbakedModel> models, List<Object> coloring) {}

    public record Entry(ModelResourceLocation id, UnbakedModel model, boolean missing, Exception keyError) {}
    public record Ready(StateDefinition<Block, BlockState> definition, ResourceLocation file, List<Runnable> warnings, List<Entry> entries, List<List<BlockState>> groups) {}

    /** Starts preparing every block. The threads end by themselves when the work is done. */
    public BlockStates(Map<ResourceLocation, List<BlockStateModelLoader.LoadedJson>> jsons, BlockColors colors, UnbakedModel missing, Logger log) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        AtomicInteger number = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Runtime.getRuntime().availableProcessors() - 1), task -> {
            Thread thread = new Thread(task, "SKM4 Quick block states " + number.incrementAndGet());
            thread.setDaemon(true);
            thread.setContextClassLoader(loader);  // NeoForge finds mod classes through it
            return thread;
        });
        // the parser remembers the block it works on, so every thread needs its own
        ThreadLocal<BlockModelDefinition.Context> context = ThreadLocal.withInitial(BlockModelDefinition.Context::new);
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = block.builtInRegistryHolder().key().location();
            waiting.put(id, pool.submit(() -> prepare(id, block.getStateDefinition(), jsons, colors, missing, context.get(), log)));
        }
        pool.shutdown();
    }

    /** The prepared block, or null when the original code has to do it. */
    public Ready take(ResourceLocation id, StateDefinition<Block, BlockState> definition) {
        Future<Ready> future = waiting.remove(id);
        if (future == null) return null;
        try {
            Ready ready = future.get();
            if (ready.definition == definition) {
                used++;
                return ready;
            }
        } catch (Exception e) {
            if (redone == 0) SKM4Quick.LOG.warn("Block states of {} could not be prepared, using the normal way", id, e);
        }
        redone++;
        return null;
    }

    public void finished() {
        SKM4Quick.LOG.info("Block states: {} blocks prepared in parallel, {} done the normal way, {} ms", used, redone, (System.nanoTime() - start) / 1_000_000);
    }

    public static Ready prepare(ResourceLocation id, StateDefinition<Block, BlockState> definition, Map<ResourceLocation, List<BlockStateModelLoader.LoadedJson>> jsons,
            BlockColors colors, UnbakedModel missing, BlockModelDefinition.Context context, Logger log) {
        context.setDefinition(definition);
        List<Property<?>> coloring = List.copyOf(colors.getColoringProperties(definition.getOwner()));
        List<BlockState> states = definition.getPossibleStates();
        // a HashMap like the original: its order decides the order in which models are registered
        Map<ModelResourceLocation, BlockState> ids = new HashMap<>();
        for (BlockState state : states) ids.put(BlockModelShaper.stateToModelLocation(id, state), state);

        Map<BlockState, Loaded> result = new HashMap<>();
        List<Runnable> warnings = new ArrayList<>(0);
        ResourceLocation file = BlockStateModelLoader.BLOCKSTATE_LISTER.idToFile(id);
        for (BlockStateModelLoader.LoadedJson json : jsons.getOrDefault(file, List.of())) {
            BlockModelDefinition parsed;
            try {
                parsed = BlockModelDefinition.fromJsonElement(context, json.data());
            } catch (Exception e) {
                String message = String.format(Locale.ROOT, "Exception loading blockstate definition: '%s' in resourcepack: '%s': %s", id, json.source(), e.getMessage());
                warnings.add(() -> log.warn("{}", message));
                break;
            }
            result.putAll(assign(definition, states, parsed, missing, (variant, message) -> warnings.add(() -> log.warn(
                    "Exception loading blockstate definition: '{}' in resourcepack: '{}' for variant: '{}': {}", file, json.source(), variant, message))));
        }

        List<Entry> entries = new ArrayList<>(ids.size());
        Map<Key, List<BlockState>> groups = new HashMap<>();
        ids.forEach((name, state) -> {
            Loaded loaded = result.get(state);
            boolean none = loaded == null;
            if (none) loaded = new Loaded(missing, From.MISSING);
            Exception error = null;
            try {
                groups.computeIfAbsent(key(state, loaded, coloring), k -> new ArrayList<>()).add(state);
            } catch (Exception e) {
                error = e;
            }
            entries.add(new Entry(name, loaded.model, none, error));
        });
        return new Ready(definition, file, warnings, entries, new ArrayList<>(groups.values()));
    }

    /** Returns the next free group number. */
    public static int replay(Ready ready, BiConsumer<ModelResourceLocation, UnbakedModel> output, Object2IntMap<BlockState> modelGroups, int nextGroup, Logger log) {
        ready.warnings.forEach(Runnable::run);
        for (Entry entry : ready.entries) {
            if (entry.missing) log.warn("Exception loading blockstate definition: '{}' missing model for variant: '{}'", ready.file, entry.id);
            output.accept(entry.id, entry.model);
            if (entry.keyError != null) log.warn("Exception evaluating model definition: '{}'", entry.id, entry.keyError);
        }
        for (List<BlockState> group : ready.groups) {
            group.removeIf(state -> {
                if (state.getRenderShape() == RenderShape.MODEL) return false;
                modelGroups.put(state, 0);
                return true;
            });
            if (group.size() > 1) {
                int number = nextGroup++;
                for (BlockState state : group) modelGroups.put(state, number);
            }
        }
        return nextGroup;
    }

    /** Which state gets which model of one blockstate file. */
    private static Map<BlockState, Loaded> assign(StateDefinition<Block, BlockState> definition, List<BlockState> states, BlockModelDefinition parsed, UnbakedModel missing,
            BiConsumer<String, String> warn) {
        Map<BlockState, Loaded> map = new IdentityHashMap<>();
        MultiPart multipart = parsed.isMultiPart() ? parsed.getMultiPart() : null;
        if (multipart != null) for (BlockState state : states) map.put(state, new Loaded(multipart, From.MULTIPART));
        for (Map.Entry<String, MultiVariant> variant : parsed.getVariants().entrySet()) {
            try {
                Loaded loaded = new Loaded(variant.getValue(), From.VARIANT);
                for (BlockState state : matching(definition, states, wanted(definition, variant.getKey()))) {
                    Loaded old = map.put(state, loaded);
                    if (old != null && old.model != multipart) {
                        map.put(state, new Loaded(missing, From.MISSING));
                        throw new RuntimeException("Overlapping definition with: "
                                + parsed.getVariants().entrySet().stream().filter(e -> e.getValue() == old.model).findFirst().get().getKey());
                    }
                }
            } catch (Exception e) {
                warn.accept(variant.getKey(), e.getMessage());
            }
        }
        return map;
    }

    /** "facing=north,lit=true" as property values. Same checks and messages as BlockStateModelLoader.predicate. */
    private static Map<Property<?>, Comparable<?>> wanted(StateDefinition<Block, BlockState> definition, String variant) {
        Map<Property<?>, Comparable<?>> wanted = new HashMap<>();
        for (String part : COMMA.split(variant)) {
            Iterator<String> pair = EQUAL.split(part).iterator();
            if (!pair.hasNext()) continue;
            String name = pair.next();
            Property<?> property = definition.getProperty(name);
            if (property != null && pair.hasNext()) {
                String text = pair.next();
                Comparable<?> value = property.getValue(text).orElse(null);
                if (value == null) {
                    throw new RuntimeException("Unknown value: '" + text + "' for blockstate property: '" + name + "' " + property.getPossibleValues());
                }
                wanted.put(property, value);
            } else if (!name.isEmpty()) {
                throw new RuntimeException("Unknown blockstate property: '" + name + "'");
            }
        }
        return wanted;
    }

    /**
     * The states with these values, in list order. Vanilla tests every state for every variant. The list holds every combination once, counted up like an
     * odometer with the last property fastest, so the places can be worked out instead. Every hit is still checked, and the number of hits is fixed by that
     * arithmetic, so if all of them fit there cannot be others; if one does not fit, the list is searched the vanilla way.
     */
    private static List<BlockState> matching(StateDefinition<Block, BlockState> definition, List<BlockState> states, Map<Property<?>, Comparable<?>> wanted) {
        Block block = definition.getOwner();
        int step = states.size();
        int[] places = {0};
        for (Property<?> property : definition.getProperties()) {
            List<?> values = List.copyOf(property.getPossibleValues());
            if (step % values.size() != 0) return search(block, states, wanted);
            step /= values.size();
            Comparable<?> value = wanted.get(property);
            if (value != null) {
                int offset = values.indexOf(value) * step;
                if (offset < 0) return search(block, states, wanted);
                for (int i = 0; i < places.length; i++) places[i] += offset;
            } else {
                int[] more = new int[places.length * values.size()];
                for (int i = 0; i < more.length; i++) more[i] = places[i / values.size()] + i % values.size() * step;
                places = more;
            }
        }
        if (step != 1) return search(block, states, wanted);
        List<BlockState> found = new ArrayList<>(places.length);
        for (int place : places) {
            BlockState state = states.get(place);
            if (!fits(block, state, wanted)) return search(block, states, wanted);
            found.add(state);
        }
        return found;
    }

    private static List<BlockState> search(Block block, List<BlockState> states, Map<Property<?>, Comparable<?>> wanted) {
        return states.stream().filter(state -> fits(block, state, wanted)).toList();
    }

    private static boolean fits(Block block, BlockState state, Map<Property<?>, Comparable<?>> wanted) {
        if (!state.is(block)) return false;
        for (Map.Entry<Property<?>, Comparable<?>> entry : wanted.entrySet()) {
            if (!Objects.equals(state.getValue(entry.getKey()), entry.getValue())) return false;
        }
        return true;
    }

    private static Key key(BlockState state, Loaded loaded, List<Property<?>> coloring) {
        if (loaded.from == From.MISSING) return new Key(List.of(loaded.model), List.of());
        List<UnbakedModel> models = List.of(loaded.model);
        if (loaded.from == From.MULTIPART) {
            StateDefinition<Block, BlockState> definition = state.getBlock().getStateDefinition();
            models = ((MultiPart) loaded.model).getSelectors().stream().filter(s -> s.getPredicate(definition).test(state)).map(Selector::getVariant)
                    .collect(Collectors.toUnmodifiableList());
        }
        return new Key(models, coloring.stream().<Object>map(state::getValue).collect(Collectors.toUnmodifiableList()));
    }
}
