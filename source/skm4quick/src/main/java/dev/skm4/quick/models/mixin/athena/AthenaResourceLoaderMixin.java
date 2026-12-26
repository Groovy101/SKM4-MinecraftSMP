package dev.skm4.quick.models.mixin.athena;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.skm4.quick.SKM4Quick;
import earth.terrarium.athena.impl.loading.AthenaResourceLoader;
import net.minecraft.client.resources.model.BlockStateModelLoader;
import net.minecraft.resources.ResourceLocation;

/** Athena searches the files of a block again for every block state and every Athena model type. Remember the blocks that have nothing for Athena at all. */
@Mixin(value = AthenaResourceLoader.class, remap = false)
abstract class AthenaResourceLoaderMixin {
    @Shadow private static Function<ResourceLocation, List<BlockStateModelLoader.LoadedJson>> getter;
    @Shadow @Final private static Map<ResourceLocation, JsonElement> data;
    @Unique private static volatile Map<ResourceLocation, Boolean> skm4quick$nothing = new ConcurrentHashMap<>();

    @Shadow private static ResourceLocation convertModelIdToBlockStatePath(ResourceLocation id) { throw new AssertionError(); }

    // new files: forget everything (a new map, so a search that is still running cannot write old answers into it)
    @Inject(method = {"setGetter", "reload"}, at = @At("RETURN"))
    private static void skm4quick$forget(CallbackInfo ci) { skm4quick$nothing = new ConcurrentHashMap<>(); }

    @Inject(method = "getData", at = @At("HEAD"), cancellable = true)
    private static void skm4quick$skip(ResourceLocation type, ResourceLocation id, CallbackInfoReturnable<JsonObject> ci) {
        Map<ResourceLocation, Boolean> known = skm4quick$nothing;
        Boolean nothing = known.get(id);
        if (nothing == null) {
            if (known.isEmpty()) SKM4Quick.LOG.info("Models: Athena lookup shortcut active");
            known.put(id, nothing = skm4quick$search(id));
        }
        if (nothing) ci.setReturnValue(null);
    }

    @Unique private static boolean skm4quick$search(ResourceLocation id) {
        JsonElement own = data.get(id);
        if (own != null) return !skm4quick$forAthena(own);
        List<BlockStateModelLoader.LoadedJson> files = getter.apply(convertModelIdToBlockStatePath(id));
        if (files != null) for (BlockStateModelLoader.LoadedJson f : files) if (skm4quick$forAthena(f.data())) return false;
        return true;
    }

    @Unique private static boolean skm4quick$forAthena(JsonElement e) { return e instanceof JsonObject o && o.has("athena:loader"); }
}
