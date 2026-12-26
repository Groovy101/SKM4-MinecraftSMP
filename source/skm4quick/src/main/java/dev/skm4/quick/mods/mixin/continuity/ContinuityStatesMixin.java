package dev.skm4.quick.mods.mixin.continuity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.Lists;

import dev.skm4.quick.SKM4Quick;
import dev.skm4.quick.mods.Workers;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Before baking, Continuity writes down the model name of every block state in the game. Make the names on all cores, then fill its map in the same order. */
@Mixin(targets = "me.pepperbell.continuity.client.resource.ModelWrappingHandler", remap = false)
abstract class ContinuityStatesMixin {
    @Inject(method = "createBlockStateModelIdMap", at = @At("HEAD"), cancellable = true)
    private static void skm4quick$allCores(CallbackInfoReturnable<ImmutableMap<ModelResourceLocation, BlockState>> cir) {
        try {
            List<Block> blocks = Lists.newArrayList(BuiltInRegistries.BLOCK);
            List<List<Map.Entry<ModelResourceLocation, BlockState>>> parts = Workers.map(blocks, block -> {
                ResourceLocation id = block.builtInRegistryHolder().key().location();
                List<BlockState> states = block.getStateDefinition().getPossibleStates();
                List<Map.Entry<ModelResourceLocation, BlockState>> names = new ArrayList<>(states.size());
                for (BlockState state : states) {
                    ModelResourceLocation name = BlockModelShaper.stateToModelLocation(id, state);
                    name.hashCode();  // the text remembers its hash, so filling the map is quicker
                    names.add(Map.entry(name, state));
                }
                return names;
            });
            ImmutableMap.Builder<ModelResourceLocation, BlockState> map = ImmutableMap.builderWithExpectedSize(parts.stream().mapToInt(List::size).sum());
            parts.forEach(map::putAll);
            cir.setReturnValue(map.build());
            Workers.active("Continuity block state names");
        } catch (Exception e) {
            SKM4Quick.LOG.warn("Continuity block state names on all cores failed, using the normal way", e);
        }
    }
}
