package dev.skm4.cam.mixin.compat;

import dev.skm4.cam.client.CamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Watching somebody without pressing a key is not being away: keeps the AFK camera out of freecam. */
@Pseudo
@Mixin(targets = "net.zynwro.afkstation.AFKStationCore", remap = false)
public abstract class AfkStationMixin {
    @Inject(method = "detectAnyActivity", at = @At("HEAD"), cancellable = true)
    private static void skm4cam$watching(CallbackInfoReturnable<Boolean> cir) {
        if (CamClient.active()) {
            cir.setReturnValue(true);
        }
    }
}
