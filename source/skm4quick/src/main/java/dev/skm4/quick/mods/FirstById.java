package dev.skm4.quick.mods;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

/** Remembers, for every model id, the first key with that id in the order of the model map. Used by one thread, only during one event. */
public final class FirstById {
    private static Map<ModelResourceLocation, BakedModel> models;
    private static int size;
    private static Map<ResourceLocation, ModelResourceLocation> first;

    /** The one entry that a search through all entries would stop at, or nothing. */
    public static synchronized Set<Map.Entry<ModelResourceLocation, BakedModel>> find(Map<ModelResourceLocation, BakedModel> map, ResourceLocation id) {
        // replaced models do not matter (the value is read now), a new key can change the order
        if (map != models || map.size() != size) {
            Map<ResourceLocation, ModelResourceLocation> index = new HashMap<>(map.size() * 2);
            for (Map.Entry<ModelResourceLocation, BakedModel> entry : map.entrySet()) index.putIfAbsent(entry.getKey().id(), entry.getKey());
            first = index;
            size = map.size();
            models = map;
        }
        ModelResourceLocation key = first.get(id);
        return key == null ? Set.of() : Collections.singleton(new AbstractMap.SimpleImmutableEntry<>(key, map.get(key)));
    }

    public static synchronized void forget() {
        models = null;
        first = null;
    }
}
