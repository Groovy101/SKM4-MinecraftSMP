package dev.skm4.intro.mixin;

import dev.skm4.intro.client.Intro;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game takes its loading screen away from a spectator at once. Whoever still has to type a password is one, and would see the bare world until the card is there. */
@Mixin(ReceivingLevelScreen.class)
public abstract class LoadingScreenMixin {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/ReceivingLevelScreen;onClose()V"), cancellable = true)
    private void skm4intro$notYet(CallbackInfo ci) { if (Intro.keepsLoading()) ci.cancel(); }
}
