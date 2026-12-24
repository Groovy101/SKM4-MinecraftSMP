package dev.skm4.intro.mixin.compat;

import dev.skm4.intro.client.Intro;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SKM4 Flow's entrance is the last shot of the film: it waits, still pending, and starts by itself when the film lets go. */
@Pseudo
@Mixin(targets = "dev.skm4.flow.Arrival", remap = false)
public abstract class FlowArrivalMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private static void skm4intro$filmFirst(CallbackInfo ci) { if (Intro.holdsEntrance()) ci.cancel(); }
}
