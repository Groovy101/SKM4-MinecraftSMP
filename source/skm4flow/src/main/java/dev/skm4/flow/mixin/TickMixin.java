package dev.skm4.flow.mixin;

import dev.skm4.flow.Pulse;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** After a hiccup up to ten ticks run in a row, and the first ones in a new world take long. */
@Mixin(Minecraft.class)
public abstract class TickMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void skm4flow$tick(CallbackInfo ci) { Pulse.tick(true); }

    @Inject(method = "tick", at = @At("RETURN"))
    private void skm4flow$ticked(CallbackInfo ci) { Pulse.tick(false); }
}
