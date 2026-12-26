package dev.skm4.quick.models;

import java.util.Map;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import dev.skm4.quick.SKM4Quick;
import dev.skm4.quick.Switches;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.LoadingModList;

/** Keeps EveryXHotpot's classes away from BakeAhead when that mod is not there. */
public final class Extras {
    private static final boolean HOTPOT = LoadingModList.get().getModFileById("everyxhotpot") != null && Switches.on("SimpleModelBakerMixin");

    @Nullable
    public static Consumer<BakeAhead.Job> start(Map<ResourceLocation, UnbakedModel> unbaked, Map<ModelResourceLocation, UnbakedModel> topLevel, UnbakedModel missing) {
        try {
            return HOTPOT ? HotpotAhead.start(unbaked, topLevel, missing) : null;
        } catch (Throwable e) {
            SKM4Quick.LOG.warn("Models: EveryXHotpot is not baked ahead", e);
            return null;
        }
    }

    public static void stop() { if (HOTPOT) HotpotAhead.stop(); }
}
