package dev.skm4.quick.mods.mixin.pfm;

import org.apache.logging.log4j.LogManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.skm4.quick.Switches;
import dev.skm4.quick.mods.PfmFiles;
import net.neoforged.fml.loading.FMLPaths;

/** Lets the file check of PfmHashMixin begin as soon as Paladin's Furniture is there. */
@Mixin(targets = "com.unlikepaladin.pfm.neoforge.PaladinFurnitureModNeoForge", remap = false)
abstract class PfmEarlyMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void skm4quick$start(CallbackInfo ci) {
        // the same way to the folder as in the mod; only useful when the answer is picked up
        if (Switches.on("PfmHashMixin")) PfmFiles.start(FMLPaths.GAMEDIR.relative().normalize().resolve("pfm/cache/pfm-assetpack").toFile(), LogManager.getLogger("PFM-Asset-Generation"));
    }
}
