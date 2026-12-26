package dev.skm4.quick.models.mixin.everyxhotpot;

import java.util.function.Function;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.github.argon4w.hotpot.api.client.items.sprites.processors.IHotpotSpriteProcessor;
import com.github.argon4w.hotpot.client.items.sprites.SimpleModelBaker;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import dev.skm4.quick.models.BakeAhead;
import dev.skm4.quick.models.HotpotAhead;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.UnbakedModel;

/** Hands over the items that were already baked on many threads (see HotpotAhead). The mod only calls this one-argument method itself. */
@Mixin(value = SimpleModelBaker.class, remap = false)
abstract class SimpleModelBakerMixin {
    @Shadow @Final private Function<Material, TextureAtlasSprite> spriteGetter;
    @Shadow @Final private IHotpotSpriteProcessor processor;

    @WrapMethod(method = "bakeUncached(Lnet/minecraft/client/resources/model/UnbakedModel;)Lnet/minecraft/client/resources/model/BakedModel;")
    private BakedModel skm4quick$take(UnbakedModel model, Operation<BakedModel> original) {
        BakeAhead.Done done = HotpotAhead.take(model, processor);
        return done != null ? done.use(spriteGetter) : original.call(model);
    }
}
