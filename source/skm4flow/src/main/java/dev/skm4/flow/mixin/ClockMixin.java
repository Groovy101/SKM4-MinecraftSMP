package dev.skm4.flow.mixin;

import dev.skm4.flow.Arrival;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server says once a second what time it is. How evenly that comes shows whether the game keeps up with the server. */
@Mixin(ClientPacketListener.class)
public abstract class ClockMixin {
    @Inject(method = "handleSetTime", at = @At("TAIL"))
    private void skm4flow$clock(ClientboundSetTimePacket packet, CallbackInfo ci) { Arrival.clock(packet.getGameTime()); }
}
