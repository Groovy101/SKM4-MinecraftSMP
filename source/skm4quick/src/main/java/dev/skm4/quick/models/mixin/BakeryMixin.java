package dev.skm4.quick.models.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import dev.skm4.quick.models.BakeAhead;
import dev.skm4.quick.models.Extras;
import net.minecraft.client.resources.model.AtlasSet;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

/** Bakes the simple models ahead on many threads. The wrapped method includes what other mods add to it (EveryXHotpot, Balm). */
@Mixin(ModelBakery.class)
abstract class BakeryMixin implements BakeAhead.Bakery {
    @Shadow @Final private Map<ResourceLocation, UnbakedModel> unbakedCache;
    @Shadow @Final private Map<ModelResourceLocation, UnbakedModel> topLevelModels;
    @Shadow @Final private UnbakedModel missingModel;
    @Unique private Map<ResourceLocation, AtlasSet.StitchResult> skm4quick$atlases;
    @Unique private BakeAhead skm4quick$ahead;

    @Override public void skm4quick$sprites(Map<ResourceLocation, AtlasSet.StitchResult> atlases) { skm4quick$atlases = atlases; }
    @Override public BakeAhead skm4quick$ahead() { return skm4quick$ahead; }

    @WrapMethod(method = "bakeModels")
    private void skm4quick$bake(ModelBakery.TextureGetter getter, Operation<Void> original) {
        try {
            skm4quick$ahead = BakeAhead.run(getter, skm4quick$atlases, unbakedCache, topLevelModels, Extras.start(unbakedCache, topLevelModels, missingModel));
            original.call(getter);
            if (skm4quick$ahead != null) skm4quick$ahead.finished();
        } finally {
            if (skm4quick$ahead != null) skm4quick$ahead.close();
            skm4quick$ahead = null; // frees what was not used, and later bakes go the normal way
            skm4quick$atlases = null;
            Extras.stop();
        }
    }
}
