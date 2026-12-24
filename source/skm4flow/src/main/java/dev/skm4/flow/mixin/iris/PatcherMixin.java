package dev.skm4.flow.mixin.iris;

import dev.skm4.flow.Pulse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.transform.TransformPatcher", remap = false)
public abstract class PatcherMixin {
    @Inject(method = "transform", at = @At("RETURN"))
    private static void skm4flow$beat(CallbackInfoReturnable<?> cir) { Pulse.beat(); }
}
