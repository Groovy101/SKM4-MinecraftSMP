package dev.skm4.quick.culling.mixin.moreculling;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ca.fxco.moreculling.api.blockstate.StateCullingShapeCache;
import dev.skm4.quick.SKM4Quick;
import dev.skm4.quick.culling.CullingPass;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * MoreCulling makes the culling shape of all 886,000 block states at the end of loading, and that also makes ModernFix build its lazy
 * block state caches, which ModernFix throws away again when a world opens. Here a state only gets a mark, and MoreCulling's own code
 * makes its shape the first time a chunk asks for it. That is a few microseconds each, for the few thousand states that are really placed.
 *
 * The lock is the one ModernFix uses for its lazy caches, so there is no second lock that could be taken in another order.
 * Priority above 1000: the two methods come from MoreCulling's mixin, which has to be merged first.
 */
@Mixin(value = BlockBehaviour.BlockStateBase.class, priority = 1500)
abstract class ShapesLaterMixin {
    @Unique private static Boolean skm4quick$works;      // null until tried on the first state
    @Unique private static Thread skm4quick$maker;       // the thread inside skm4quick$make; guarded by the lock
    @Unique private volatile boolean skm4quick$later;    // volatile: a thread that reads false also sees the finished shapes

    @Shadow public abstract Block getBlock();

    @Inject(method = "moreculling$initShapeCache", at = @At("HEAD"), cancellable = true, remap = false)
    private void skm4quick$postpone(CallbackInfo ci) {
        // with the lock a chunk thread that is making this shape from the old models finishes first, and the mark is not lost
        synchronized (BlockBehaviour.BlockStateBase.class) {
            if (skm4quick$maker == Thread.currentThread() || skm4quick$works == Boolean.FALSE) return;
            CullingPass.Work work = CullingPass.workFor(getBlock().getClass());
            if (work == CullingPass.Work.ALL) return;
            if (work == CullingPass.Work.SHAPE_ONLY) {
                try {
                    ((BlockBehaviour.BlockStateBase) (Object) this).getOcclusionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                } catch (Throwable t) {
                    return; // MoreCulling does not call this for a state whose model gives the shape, so an error here must not stop the loading: its own code decides
                }
            }
            skm4quick$later = true;
            if (skm4quick$works == null) {
                ((StateCullingShapeCache) this).moreculling$getFaceCullingShape(Direction.DOWN);
                skm4quick$works = !skm4quick$later;
                if (skm4quick$works) {
                    SKM4Quick.LOG.info("MoreCulling: block shapes are made when they are needed");
                } else { // the second half of this fix is missing: never postpone
                    skm4quick$later = false;
                    SKM4Quick.LOG.warn("MoreCulling: could not postpone block shapes, making them all now");
                    return;
                }
            }
        }
        ci.cancel();
    }

    /** Changes nothing about the argument; unlike an @Inject this makes no garbage in the chunk builder's busiest method. */
    @ModifyVariable(method = "moreculling$getFaceCullingShape", at = @At("HEAD"), argsOnly = true, remap = false)
    private Direction skm4quick$needed(Direction face) {
        if (skm4quick$later) skm4quick$make();
        return face;
    }

    @Unique
    private void skm4quick$make() {
        synchronized (BlockBehaviour.BlockStateBase.class) {
            if (!skm4quick$later) return;
            Thread outer = skm4quick$maker;
            skm4quick$maker = Thread.currentThread();
            try {
                ((StateCullingShapeCache) this).moreculling$initShapeCache();
            } catch (Throwable t) { // keep the shape it had (at first: hides nothing) and do not try again for every face
                SKM4Quick.LOG.error("MoreCulling: no culling shape for {}", this, t);
            } finally {
                skm4quick$maker = outer;
                skm4quick$later = false;
            }
        }
    }
}
