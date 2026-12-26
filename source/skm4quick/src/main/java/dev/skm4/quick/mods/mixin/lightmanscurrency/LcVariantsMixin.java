package dev.skm4.quick.mods.mixin.lightmanscurrency;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.skm4.quick.mods.SetList;
import dev.skm4.quick.mods.Workers;
import io.github.lightman314.lightmanscurrency.api.variants.VariantProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * Lightman's Currency remembers every block and item that is not one of its own in a plain list and searches that whole list each time.
 * With 25,000 of them that is 8 seconds. Also, the game asks from several threads, which neither the list nor the HashMap can take.
 */
@Mixin(value = VariantProvider.class, remap = false)
abstract class LcVariantsMixin<V> {
    @Shadow @Final @Mutable private List<ResourceLocation> nullValues;
    @Shadow @Final @Mutable private Map<ResourceLocation, V> resultCache;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void skm4quick$fastLists(CallbackInfo ci) {
        nullValues = new SetList<>();
        resultCache = new ConcurrentHashMap<>();
        Workers.active("Lightman's Currency variants");
    }
}
