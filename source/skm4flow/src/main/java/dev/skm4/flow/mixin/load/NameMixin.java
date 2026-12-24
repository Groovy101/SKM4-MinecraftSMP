package dev.skm4.flow.mixin.load;

import dev.skm4.flow.Pulse;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mods that go through all blocks or items after joining ask each one for its name. */
@Mixin(ResourceLocation.class)
public abstract class NameMixin {
    @Inject(method = "toString", at = @At("RETURN"))
    private void skm4flow$beat(CallbackInfoReturnable<String> cir) { Pulse.beat(); }
}
