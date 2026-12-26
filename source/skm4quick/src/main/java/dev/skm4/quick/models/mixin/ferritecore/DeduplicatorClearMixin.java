package dev.skm4.quick.models.mixin.ferritecore;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.skm4.quick.models.QuadPool;
import net.minecraft.server.packs.resources.ResourceManager;
import com.mojang.datafixers.util.Unit;
import net.minecraft.util.profiling.ProfilerFiller;

/** FerriteCore's reload listener: empties its caches after loading, so empty ours too. */
@Mixin(targets = "malte0811.ferritecore.impl.Deduplicator$1", remap = false)
abstract class DeduplicatorClearMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void skm4quick$here(CallbackInfo ci) { QuadPool.ready(); }

    @Inject(method = "apply(Lcom/mojang/datafixers/util/Unit;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V", at = @At("TAIL"))
    private void skm4quick$clear(Unit u, ResourceManager m, ProfilerFiller p, CallbackInfo ci) { QuadPool.clear(); }
}
