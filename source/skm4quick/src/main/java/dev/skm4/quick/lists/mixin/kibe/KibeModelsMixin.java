package dev.skm4.quick.lists.mixin.kibe;

import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.skm4.quick.lists.Once;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.UnbakedModel;

/** Kibe builds four names for every block state in the game to see if the model is one of its own. Models of other mods can go straight through. */
@Mixin(remap = false, targets = {"io.github.lucaargolo.kibe.item.ItemCompendium", "io.github.lucaargolo.kibe.block.BlockCompendium"})
abstract class KibeModelsMixin {
    @Inject(method = "initializeClient$lambda$0$0", at = @At("HEAD"), cancellable = true)
    private static void skm4quick$othersPass(UnbakedModel model, ModelModifier.OnLoad.Context context, CallbackInfoReturnable<UnbakedModel> cir) {
        Once.log("Kibe only looks at its own models");
        ModelResourceLocation id = context.topLevelId();
        if (id != null && !id.id().getNamespace().equals("kibe")) cir.setReturnValue(model);
    }
}
