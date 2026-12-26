package dev.skm4.quick.culling.mixin.moreculling;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.platform.NativeImage;
import org.spongepowered.asm.mixin.Mixin;

import ca.fxco.moreculling.utils.SpriteUtils;
import dev.skm4.quick.culling.CullingPass;

/** Many block states use the same texture. MoreCulling reads its pixels again for every one of them; once per texture area is enough. */
@Mixin(value = SpriteUtils.class, remap = false)
abstract class SpriteScanMixin {
    @WrapMethod(method = "doesHaveTranslucency(Lcom/mojang/blaze3d/platform/NativeImage;Ljava/util/List;IIII)Z")
    private static boolean skm4quick$scanOnce(NativeImage image, List<NativeImage> orMatch, int minX, int maxX, int minY, int maxY, Operation<Boolean> original) {
        if (orMatch != null) return original.call(image, orMatch, minX, maxX, minY, maxY);
        return CullingPass.scan(image, minX, maxX, minY, maxY, () -> original.call(image, null, minX, maxX, minY, maxY));
    }
}
