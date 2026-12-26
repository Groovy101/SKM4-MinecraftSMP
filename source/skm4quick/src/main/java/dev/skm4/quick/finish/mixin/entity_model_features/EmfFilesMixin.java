package dev.skm4.quick.finish.mixin.entity_model_features;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import dev.skm4.quick.finish.EmfFiles;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import traben.entity_model_features.utils.EMFResourceCaching;

@Mixin(value = EMFResourceCaching.class, remap = false)
public abstract class EmfFilesMixin {
    @WrapOperation(method = "scanPrefix", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/ResourceManager;listResources(Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Map;"))
    private static Map<ResourceLocation, Resource> skm4quick$keepList(ResourceManager manager, String folder, Predicate<ResourceLocation> all, Operation<Map<ResourceLocation, Resource>> original) {
        List<PackResources> packs = manager.listPacks().toList();
        Map<ResourceLocation, Resource> found = original.call(manager, folder, all);
        EmfFiles.listed(folder, packs, found.keySet());
        return found;
    }

    @WrapOperation(method = "resourceExists", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/packs/resources/ResourceManager;getResource(Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;"))
    private static Optional<Resource> skm4quick$askList(ResourceManager manager, ResourceLocation file, Operation<Optional<Resource>> original) {
        return EmfFiles.absent(manager, file) ? Optional.empty() : original.call(manager, file);
    }
}
