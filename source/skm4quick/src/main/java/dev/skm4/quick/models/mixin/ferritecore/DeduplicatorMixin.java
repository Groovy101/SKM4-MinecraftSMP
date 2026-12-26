package dev.skm4.quick.models.mixin.ferritecore;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.skm4.quick.models.QuadPool;
import malte0811.ferritecore.impl.Deduplicator;
import malte0811.ferritecore.mixin.accessors.BakedQuadAccess;
import net.minecraft.client.renderer.block.model.BakedQuad;

/** FerriteCore keeps equal faces only once, behind a single lock where all baking threads would queue. Same thing with many locks. */
@Mixin(value = Deduplicator.class, remap = false)
abstract class DeduplicatorMixin {
    @Inject(method = "deduplicate", at = @At("HEAD"), cancellable = true)
    private static void skm4quick$manyLocks(BakedQuad quad, CallbackInfo ci) {
        if (!QuadPool.cleared) return; // DeduplicatorClearMixin is missing: nothing would ever empty our pool
        ((BakedQuadAccess) quad).setVertices(QuadPool.same(quad.getVertices()));
        ci.cancel();
    }
}
