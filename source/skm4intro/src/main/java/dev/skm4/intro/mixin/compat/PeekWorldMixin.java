package dev.skm4.intro.mixin.compat;

import dev.skm4.intro.client.Intro;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Peek's bubbles and holograms over players that the film hides. */
@Pseudo
@Mixin(targets = "dev.skm4.peek.client.WorldView", remap = false)
public abstract class PeekWorldMixin {
    @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
    private static void skm4intro$notNow(CallbackInfo ci) { if (Intro.playing()) ci.cancel(); }
}
