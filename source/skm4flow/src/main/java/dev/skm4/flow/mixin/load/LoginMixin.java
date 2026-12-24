package dev.skm4.flow.mixin.load;

import dev.skm4.flow.Pulse;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The steps of entering a world: the world, the player, and everything other mods hang onto that moment. */
@Mixin(ClientPacketListener.class)
public abstract class LoginMixin {
    @Inject(method = "handleLogin", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setLevel(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/gui/screens/ReceivingLevelScreen$Reason;)V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setLevel(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/gui/screens/ReceivingLevelScreen$Reason;)V", shift = At.Shift.AFTER),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;resetPos()V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;setId(I)V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addEntity(Lnet/minecraft/world/entity/Entity;)V", shift = At.Shift.AFTER),
            @At("RETURN")})
    private void skm4flow$beat(CallbackInfo ci) { Pulse.beat(); }
}
