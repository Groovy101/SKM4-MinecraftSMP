package dev.skm4.quick.mods.mixin.pfm;

import java.io.File;
import java.util.List;
import java.util.Vector;

import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.unlikepaladin.pfm.runtime.PFMGenerator;
import dev.skm4.quick.SKM4Quick;
import dev.skm4.quick.mods.PfmFiles;
import dev.skm4.quick.mods.Workers;

/**
 * Paladin's Furniture reads all 7,500 files it made before, one by one, to see if one was changed. Read them on all cores instead.
 * Every byte is still compared, so files are made again exactly when they were before.
 */
@Mixin(value = PFMGenerator.class, remap = false)
abstract class PfmHashMixin {
    @Inject(method = "hashDirectory", at = @At("HEAD"), cancellable = true)
    private static void skm4quick$allCores(File directory, boolean hidden, Logger log, CallbackInfoReturnable<List<String>> cir) {
        if (!directory.isDirectory()) return;
        try {
            cir.setReturnValue(new Vector<>(PfmFiles.get(directory, hidden, log)));
            Workers.active("Paladin's Furniture file check");
        } catch (Exception e) {
            SKM4Quick.LOG.warn("Checking {} on all cores failed, using the normal way", directory, e);
        }
    }
}
