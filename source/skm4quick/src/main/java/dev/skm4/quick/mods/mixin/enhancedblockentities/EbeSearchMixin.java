package dev.skm4.quick.mods.mixin.enhancedblockentities;

import java.util.Map;
import java.util.Set;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import dev.skm4.quick.SKM4Quick;
import dev.skm4.quick.mods.FirstById;
import dev.skm4.quick.mods.Workers;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;

/** Enhanced Block Entities looks for each of its parts by walking through all the models of the game. Give it only the entry it would find. */
@Mixin(targets = "foundationgames.enhancedblockentities.client.model.ModelRegistrationHandler$1", remap = false)
abstract class EbeSearchMixin {
    @WrapOperation(
            method = "bake(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/resources/model/ModelState;)Lnet/minecraft/client/resources/model/BakedModel;",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;entrySet()Ljava/util/Set;"))
    private Set<Map.Entry<ModelResourceLocation, BakedModel>> skm4quick$onlyTheRightOne(Map<ModelResourceLocation, BakedModel> models,
            Operation<Set<Map.Entry<ModelResourceLocation, BakedModel>>> all, @Local(argsOnly = true) ResourceLocation id) {
        try {
            Set<Map.Entry<ModelResourceLocation, BakedModel>> found = FirstById.find(models, id);
            Workers.active("Enhanced Block Entities model search");
            return found;
        } catch (Exception e) {
            SKM4Quick.LOG.warn("Quick search for {} failed, using the normal way", id, e);
            return all.call(models);
        }
    }
}
