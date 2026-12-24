package dev.skm4.flow.mixin;

import dev.skm4.flow.Departure;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin {
    @Shadow private void onDisconnect() {}

    /** Plays the exit first, then lets the game's own disconnect run exactly as before. */
    @Inject(method = "onDisconnect", at = @At("HEAD"), cancellable = true)
    private void skm4flow$exit(CallbackInfo ci) {
        if (Departure.begin(this::onDisconnect)) ci.cancel();
    }
}
