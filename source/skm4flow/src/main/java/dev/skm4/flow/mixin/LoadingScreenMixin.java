package dev.skm4.flow.mixin;

import dev.skm4.flow.Arrival;
import dev.skm4.flow.Pulse;
import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ReceivingLevelScreen.class)
public abstract class LoadingScreenMixin {
    @Shadow @Final private BooleanSupplier levelReceived;

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/ReceivingLevelScreen;onClose()V"), cancellable = true)
    private void skm4flow$settle(CallbackInfo ci) { if (Pulse.hold() || Arrival.tooSoon(levelReceived.getAsBoolean())) ci.cancel(); }
}
