package dev.skm4.flow.mixin;

import dev.skm4.flow.Arrival;
import net.neoforged.neoforge.network.handlers.ClientPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.payload.ClientboundCustomSetTimePayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same as ClockMixin: a NeoForge server tells the time with a message of its own. */
@Mixin(value = ClientPayloadHandler.class, remap = false)
public abstract class NeoClockMixin {
    @Inject(method = "handle(Lnet/neoforged/neoforge/network/payload/ClientboundCustomSetTimePayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V", at = @At("TAIL"))
    private static void skm4flow$clock(ClientboundCustomSetTimePayload payload, IPayloadContext context, CallbackInfo ci) { Arrival.clock(payload.gameTime()); }
}
