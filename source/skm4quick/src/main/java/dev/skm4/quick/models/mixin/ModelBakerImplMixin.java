package dev.skm4.quick.models.mixin;

import java.util.function.Function;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import dev.skm4.quick.models.BakeAhead;
import net.minecraft.client.renderer.block.model.multipart.MultiPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;

/** Takes a model that was baked ahead instead of baking it now. This is the innermost step, so caches and hooks around it work as before. */
@Mixin(targets = "net.minecraft.client.resources.model.ModelBakery$ModelBakerImpl")
abstract class ModelBakerImplMixin {
    @Shadow @Final private Function<Material, TextureAtlasSprite> modelTextureGetter;
    @Unique private BakeAhead skm4quick$ahead;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void skm4quick$start(ModelBakery bakery, ModelBakery.TextureGetter getter, ModelResourceLocation id, CallbackInfo ci) {
        BakeAhead a = ((BakeAhead.Bakery) bakery).skm4quick$ahead();
        if (a != null && a.getter == getter) skm4quick$ahead = a; // a mod with its own textures gets nothing from us
    }

    @WrapMethod(method = "bakeUncached(Lnet/minecraft/client/resources/model/UnbakedModel;Lnet/minecraft/client/resources/model/ModelState;Ljava/util/function/Function;)Lnet/minecraft/client/resources/model/BakedModel;")
    private BakedModel skm4quick$take(UnbakedModel model, ModelState state, Function<Material, TextureAtlasSprite> sprites, Operation<BakedModel> original) {
        BakeAhead a = skm4quick$ahead;
        if (a == null || sprites != modelTextureGetter) return original.call(model, state, sprites);
        if (model instanceof MultiPart parts && model.getClass() == MultiPart.class && state == BlockModelRotation.X0_Y0) {
            BakedModel m = a.multiPart(parts);
            if (m == null && (m = original.call(model, state, sprites)) != null) a.multiPart(parts, m);
            return m;
        }
        BakeAhead.Done done = a.take(model, state);
        return done != null ? done.use(sprites) : original.call(model, state, sprites);
    }
}
