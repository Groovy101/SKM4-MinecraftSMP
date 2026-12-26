package dev.skm4.quick.finish.mixin;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import dev.skm4.quick.finish.BlockModels;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.core.DefaultedRegistry;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** The last loop of loadModels, over all blocks: the map is filled at once, then the loop gets nothing left to do. */
@Mixin(ModelManager.class)
public abstract class BlockModelsMixin {
    @WrapOperation(method = "loadModels", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/DefaultedRegistry;iterator()Ljava/util/Iterator;"))
    private Iterator<Block> skm4quick$allAtOnce(DefaultedRegistry<Block> blocks, Operation<Iterator<Block>> original,
            @Local(argsOnly = true) ModelBakery bakery, @Local(ordinal = 2) Map<BlockState, BakedModel> byState) {
        return byState instanceof IdentityHashMap && BlockModels.fill(blocks, bakery.getBakedTopLevelModels(), byState)
            ? Collections.emptyIterator() : original.call(blocks);
    }
}
