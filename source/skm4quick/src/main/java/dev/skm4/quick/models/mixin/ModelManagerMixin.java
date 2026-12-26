package dev.skm4.quick.models.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.skm4.quick.models.BakeAhead;
import net.minecraft.client.resources.model.AtlasSet;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.profiling.ProfilerFiller;

/** Hands the finished atlases to the bakery: the game's own texture lookup writes a list of missing textures and so cannot be used from many threads. */
@Mixin(ModelManager.class)
abstract class ModelManagerMixin {
    @Inject(method = "loadModels", at = @At("HEAD"))
    private void skm4quick$atlases(ProfilerFiller profiler, Map<ResourceLocation, AtlasSet.StitchResult> atlases, ModelBakery bakery, CallbackInfoReturnable<?> ci) {
        if (bakery instanceof BakeAhead.Bakery b) b.skm4quick$sprites(atlases);
    }
}
