package dev.skm4.tv.mixin;

import com.cinemamod.mcef.MCEF;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * MCEF asks its download server for a checksum at every start of the game, also when it is told not to download. The answer only decides about that download,
 * so with "skip-download" nobody is asked: no player's game talks to that server before PLAY ON THE TV.
 */
@Pseudo
@Mixin(targets = "com.cinemamod.mcef.MCEFDownloader", remap = false)
abstract class McefChecksum {
    @Inject(method = "downloadJavaCefChecksum", at = @At("HEAD"), cancellable = true, remap = false)
    private void skm4tv$quiet(CallbackInfoReturnable<Boolean> ci) { if (MCEF.getSettings().isSkipDownload()) ci.setReturnValue(true); }
}
