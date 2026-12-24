package dev.skm4.flow.mixin.load;

import dev.skm4.flow.Pulse;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Recipes, books and item lists of all mods are made of thousands of these, so this is where their long work can take a breath. */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Inject(method = "<init>(Lnet/minecraft/world/level/ItemLike;ILnet/minecraft/core/component/PatchedDataComponentMap;)V", at = @At("TAIL"))
    private void skm4flow$beat(CallbackInfo ci) { Pulse.beat(); }
}
