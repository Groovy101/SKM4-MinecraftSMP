package dev.skm4.quick.lists.mixin;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.skm4.quick.lists.BlockStates;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** Reads all blockstate files on all cores (see BlockStates); the results are used block by block in the original order. */
@Mixin(BlockStateModelLoader.class)
abstract class BlockStateLoaderMixin {
    @Shadow @Final private static Logger LOGGER;
    @Shadow @Final private Map<ResourceLocation, List<BlockStateModelLoader.LoadedJson>> blockStateResources;
    @Shadow @Final private BlockColors blockColors;
    @Shadow @Final private BiConsumer<ModelResourceLocation, UnbakedModel> discoveredModelOutput;
    @Shadow @Final private Object2IntMap<BlockState> modelGroups;
    @Shadow private int nextModelGroup;
    @Unique private UnbakedModel skm4quick$missing;
    @Unique private BlockStates skm4quick$prepared;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void skm4quick$keepMissing(Map<?, ?> jsons, ProfilerFiller profiler, UnbakedModel missing, BlockColors colors, BiConsumer<?, ?> output, CallbackInfo ci) {
        skm4quick$missing = missing;
    }

    @Inject(method = "loadAllBlockStates", at = @At("HEAD"))
    private void skm4quick$start(CallbackInfo ci) {
        if (skm4quick$missing == null) return;
        skm4quick$prepared = new BlockStates(blockStateResources, blockColors, skm4quick$missing, LOGGER);
        // nearly every state ends up in this map, so give it its size now instead of growing it many times
        if (modelGroups instanceof Object2IntOpenHashMap<BlockState> map) map.ensureCapacity(Block.BLOCK_STATE_REGISTRY.size());
    }

    // at the first line and not at HEAD: Fabric's hook at HEAD, for blocks that a mod loads itself, has to come first
    @Inject(method = "loadBlockStateDefinitions", cancellable = true, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/model/BlockModelDefinition$Context;setDefinition(Lnet/minecraft/world/level/block/state/StateDefinition;)V"))
    private void skm4quick$usePrepared(ResourceLocation id, StateDefinition<Block, BlockState> definition, CallbackInfo ci) {
        if (skm4quick$prepared == null) return;
        BlockStates.Ready ready = skm4quick$prepared.take(id, definition);
        if (ready == null) return;
        nextModelGroup = BlockStates.replay(ready, discoveredModelOutput, modelGroups, nextModelGroup, LOGGER);
        ci.cancel();
    }

    @Inject(method = "loadAllBlockStates", at = @At("RETURN"))
    private void skm4quick$done(CallbackInfo ci) {
        if (skm4quick$prepared != null) skm4quick$prepared.finished();
        skm4quick$prepared = null;
    }
}
