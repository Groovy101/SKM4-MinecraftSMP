package dev.skm4.tv.mixin;

import dev.skm4.tv.Quit;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class GameClose {
    @Inject(method = "close", at = @At("HEAD"))
    private void skm4tv$closing(CallbackInfo ci) { Quit.closing = true; }

    @Inject(method = "close", at = @At("TAIL"))
    private void skm4tv$helpers(CallbackInfo ci) { Quit.endOwnHelpers(); }
}
