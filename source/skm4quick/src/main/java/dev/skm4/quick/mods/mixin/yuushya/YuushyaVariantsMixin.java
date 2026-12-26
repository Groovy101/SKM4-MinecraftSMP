package dev.skm4.quick.mods.mixin.yuushya;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.yuushya.utils.YuushyaModelUtils;

import dev.skm4.quick.mods.Workers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** Yuushya finds the test for a variant under the text "block id#variant", which it puts together anew for every state and variant. Use the block itself. */
@Mixin(value = YuushyaModelUtils.class, remap = false)
abstract class YuushyaVariantsMixin {
    @Unique private static final Map<Block, Map<String, Predicate<BlockState>>> skm4quick$tests = new ConcurrentHashMap<>();

    @Shadow public static Predicate<BlockState> predicateBuilder(StateDefinition<Block, BlockState> definition, String variant) { throw new AssertionError(); }

    @Inject(method = "predicate", at = @At("HEAD"), cancellable = true)
    private static void skm4quick$byBlock(Block block, String variant, CallbackInfoReturnable<Predicate<BlockState>> cir) {
        Map<String, Predicate<BlockState>> tests = skm4quick$tests.get(block);
        if (tests == null) tests = skm4quick$tests.computeIfAbsent(block, b -> new ConcurrentHashMap<>());
        Predicate<BlockState> test = tests.get(variant);
        if (test == null) {
            tests.put(variant, test = predicateBuilder(block.getStateDefinition(), variant));
            Workers.active("Yuushya variants");
        }
        cir.setReturnValue(test);
    }
}
