package dev.skm4.menu.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.skm4.menu.Wood;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.renderer.texture.SimpleTexture$TextureImage")
public abstract class PageMixin {
    @ModifyExpressionValue(method = "load", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;read(Ljava/io/InputStream;)Lcom/mojang/blaze3d/platform/NativeImage;"), require = 0)
    private static NativeImage skm4menu$wood(NativeImage p, @Local(argsOnly = true) ResourceLocation where) { Wood.page(where, p); return p; }
}
