package dev.skm4.tv.mixin;

import dev.skm4.tv.Quit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** MCEF's "taskkill /IM jcef_helper.exe" at the end of the game only runs on Windows: while the game closes, this is not Windows. See {@link Quit}. */
@Pseudo
@Mixin(targets = "com.cinemamod.mcef.MCEFPlatform", remap = false)
abstract class McefPlatform {
    @Inject(method = "isWindows", at = @At("HEAD"), cancellable = true, remap = false)
    private void skm4tv$closing(CallbackInfoReturnable<Boolean> ci) { if (Quit.closing) ci.setReturnValue(false); }
}
