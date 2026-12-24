package dev.skm4.flow.mixin.iris;

import dev.skm4.flow.Pulse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.gl.shader.ProgramCreator", remap = false)
public abstract class ProgramMixin {
    @Inject(method = "create", at = @At("RETURN"))
    private static void skm4flow$beat(CallbackInfoReturnable<Integer> cir) { Pulse.beat(); }
}
