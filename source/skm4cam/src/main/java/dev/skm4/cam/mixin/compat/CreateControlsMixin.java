package dev.skm4.cam.mixin.compat;

import dev.skm4.cam.client.CamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Train controls and linked controllers read the keyboard themselves. In freecam those keys fly the camera instead. */
@Pseudo
@Mixin(targets = {
    "com.simibubi.create.content.contraptions.actors.trainControls.ControlsHandler",
    "com.simibubi.create.content.redstone.link.controller.LinkedControllerClientHandler"
}, remap = false)
public abstract class CreateControlsMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private static void skm4cam$handsOff(CallbackInfo ci) {
        if (CamClient.active()) {
            ci.cancel();
        }
    }
}
