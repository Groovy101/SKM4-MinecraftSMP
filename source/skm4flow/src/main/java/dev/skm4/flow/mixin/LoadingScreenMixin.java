package dev.skm4.flow.mixin;

import dev.skm4.flow.Pulse;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ReceivingLevelScreen.class)
public abstract class LoadingScreenMixin {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/ReceivingLevelScreen;onClose()V"), cancellable = true)
    private void skm4flow$settle(CallbackInfo ci) { if (Pulse.hold()) ci.cancel(); }
}
