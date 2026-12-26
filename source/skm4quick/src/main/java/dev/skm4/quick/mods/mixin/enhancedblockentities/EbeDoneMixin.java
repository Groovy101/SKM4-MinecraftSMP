package dev.skm4.quick.mods.mixin.enhancedblockentities;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.skm4.quick.mods.FirstById;

/** Lets go of the model map after the search, so that the old models can be thrown away at the next reload. */
@Mixin(targets = "foundationgames.enhancedblockentities.client.model.ModelRegistrationHandler", remap = false)
abstract class EbeDoneMixin {
    @Inject(method = "onModifyBakingResult", at = @At("RETURN"))
    private static void skm4quick$forget(CallbackInfo ci) { FirstById.forget(); }
}
