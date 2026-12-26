package dev.skm4.intro.mixin.compat;

import dev.skm4.intro.client.Intro;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Watching the film is not being away, and neither is "Click to play": keeps the AFK camera out of both. */
@Pseudo
@Mixin(targets = "net.zynwro.afkstation.AFKStationCore", remap = false)
public abstract class AfkStationMixin {
    @Inject(method = "detectAnyActivity", at = @At("HEAD"), cancellable = true)
    private static void skm4intro$watching(CallbackInfoReturnable<Boolean> cir) {
        if (Intro.hides()) {
            cir.setReturnValue(true);
        }
    }
}
