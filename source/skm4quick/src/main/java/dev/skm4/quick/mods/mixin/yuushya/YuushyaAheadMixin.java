package dev.skm4.quick.mods.mixin.yuushya;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.yuushya.collision.CollisionFileReader;
import com.yuushya.collision.data.CollisionItem;
import com.yuushya.utils.AddonLoader;
import com.yuushya.utils.GsonTools;

import dev.skm4.quick.SKM4Quick;
import dev.skm4.quick.mods.Workers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.FallbackResourceManager;
import net.minecraft.server.packs.resources.Resource;

/**
 * Builds the shapes (see YuushyaShapesMixin) on all cores just before Yuushya asks for them one by one. The original code then runs as always and finds
 * them ready. If this fails, it simply builds them itself.
 */
@Mixin(value = AddonLoader.class, remap = false)
abstract class YuushyaAheadMixin {
    @Shadow @Final private static Predicate<ResourceLocation> JSON_FILTER;
    @Shadow @Final private static FallbackResourceManager YUUSHYA_MANAGER;
    @Unique private static boolean skm4quick$done;

    @Inject(method = "getCollision", at = @At("HEAD"))
    private static void skm4quick$ahead(CallbackInfo ci) {
        if (skm4quick$done) return;
        skm4quick$done = true;
        try {
            CollisionFileReader.getCollisionMap();  // loads the class here, not in a worker
            if (!Workers.isActive("Yuushya shapes")) return;  // without it nothing is remembered and the tables are not safe for threads
            Gson gson = GsonTools.NormalGSON;
            Workers.map(List.copyOf(YUUSHYA_MANAGER.listResources("collision", JSON_FILTER).values()), file -> skm4quick$build(gson, file));
            Workers.active("Yuushya shapes on all cores");
        } catch (Exception e) {
            SKM4Quick.LOG.warn("Building Yuushya's shapes on all cores failed, using the normal way", e);
        }
    }

    @Unique private static int skm4quick$build(Gson gson, Resource file) {
        try (BufferedReader reader = file.openAsReader()) {
            CollisionItem item = gson.fromJson(JsonParser.parseReader(reader), CollisionItem.class);
            for (CollisionItem.Model model : item.blockstates) CollisionFileReader.restrictShape(CollisionFileReader.getVoxelShape(model));
            return item.blockstates.size();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
