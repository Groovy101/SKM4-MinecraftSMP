package dev.skm4.flow.mixin.load;

import dev.skm4.flow.Pulse;
import net.minecraft.core.Registry;
import net.minecraft.tags.TagNetworkSerialization;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TagNetworkSerialization.NetworkPayload.class)
public abstract class TagsMixin {
    @Inject(method = "applyToRegistry", at = @At("TAIL"))
    private void skm4flow$beat(Registry<?> registry, CallbackInfo ci) { Pulse.beat(); }
}
