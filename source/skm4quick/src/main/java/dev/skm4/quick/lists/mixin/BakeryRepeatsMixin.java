package dev.skm4.quick.lists.mixin;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import dev.skm4.quick.SKM4Quick;
import net.minecraft.client.renderer.block.model.MultiVariant;
import net.minecraft.client.renderer.block.model.multipart.MultiPart;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;

/** One blockstate entry is shared by many states, and vanilla loads and links the models behind it again for every one of them. Once is enough. */
@Mixin(ModelBakery.class)
abstract class BakeryRepeatsMixin {
    @Unique private Set<UnbakedModel> skm4quick$loaded;

    /** Only the two vanilla kinds: nothing changes in them after reading. A model of a mod may answer differently next time. */
    @Unique
    private static boolean skm4quick$plain(UnbakedModel model) {
        return model.getClass() == MultiPart.class || model.getClass() == MultiVariant.class;
    }

    // after the first time every one of these models is in the cache for good, so asking for it again does nothing
    @WrapOperation(method = "registerModelAndLoadDependencies", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/model/UnbakedModel;getDependencies()Ljava/util/Collection;"))
    private Collection<ResourceLocation> skm4quick$loadOnce(UnbakedModel model, Operation<Collection<ResourceLocation>> original) {
        if (skm4quick$loaded == null) skm4quick$loaded = new ReferenceOpenHashSet<>();
        return skm4quick$plain(model) && !skm4quick$loaded.add(model) ? List.of() : original.call(model);
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/Collection;forEach(Ljava/util/function/Consumer;)V"))
    private Consumer<UnbakedModel> skm4quick$resolveOnce(Consumer<UnbakedModel> resolve) {
        SKM4Quick.LOG.info("Models: {} shared blockstate entries loaded once each", skm4quick$loaded == null ? 0 : skm4quick$loaded.size());
        skm4quick$loaded = null;  // the bakery lives on, this list need not
        Set<UnbakedModel> seen = new ReferenceOpenHashSet<>();
        return model -> {
            if (!skm4quick$plain(model) || seen.add(model)) resolve.accept(model);
        };
    }
}
