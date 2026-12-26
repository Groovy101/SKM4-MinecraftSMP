package dev.skm4.quick.mods.mixin.polytone;

import java.util.zip.ZipFile;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import dev.skm4.quick.mods.Workers;
import net.mehvahdjukaar.polytone.common.struc.MapRegistry;
import net.mehvahdjukaar.polytone.content.config.ConfigsManager;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;

/**
 * Polytone looks for its settings in every resource pack and reads the whole list of files in the zip once per mod folder in it (150 times for one pack).
 * One look through the list is enough to know that a pack has no such settings, then there is nothing to load.
 */
@Mixin(value = ConfigsManager.class, remap = false)
abstract class PolytoneConfigsMixin {
    @WrapOperation(method = "loadCurrentPackConfigs", at = @At(value = "INVOKE",
            target = "Lnet/mehvahdjukaar/polytone/content/config/ConfigsManager;parsePackConfigsInto(Lnet/minecraft/server/packs/PackResources;Lnet/mehvahdjukaar/polytone/common/struc/MapRegistry;)V"))
    private void skm4quick$onlyIfThere(ConfigsManager self, PackResources pack, MapRegistry<?> settings, Operation<Void> load,
            @Local(argsOnly = true, ordinal = 0) PackResources primary) {
        // the second call is for the overlays of the same zip, so the answer is the same
        if (primary.getClass() == FilePackResources.class && primary instanceof ZipOfPackAccessor file && (Object) file.skm4quick$zip() instanceof OpenZipAccessor access) {
            ZipFile zip = access.skm4quick$open();
            if (zip != null && zip.stream().noneMatch(entry -> entry.getName().contains("/polytone/config_entries/"))) {
                Workers.active("Polytone pack settings");
                return;
            }
        }
        load.call(self, pack, settings);
    }
}
