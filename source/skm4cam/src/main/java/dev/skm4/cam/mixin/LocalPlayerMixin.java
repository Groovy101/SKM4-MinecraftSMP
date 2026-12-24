package dev.skm4.cam.mixin;

import dev.skm4.cam.client.CamClient;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
public abstract class LocalPlayerMixin {
    /** The game stops telling the server where you are when you look through something else. The body still needs that, or a push would desync it. */
    @Inject(method = "isControlledCamera", at = @At("HEAD"), cancellable = true)
    private void skm4cam$bodyStaysLive(CallbackInfoReturnable<Boolean> cir) {
        if (CamClient.active()) {
            cir.setReturnValue(true);
        }
    }
}
