package dev.skm4.light.mixin.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.skm4.light.client.Shading;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", remap = false)
public abstract class ShaderLoaderMixin {
    @ModifyReturnValue(method = "getShaderSource", at = @At("RETURN"))
    private static String skm4light$terrain(String source, ResourceLocation name) {
        return name.getNamespace().equals("sodium") && name.getPath().equals("blocks/block_layer_opaque.vsh") ? Shading.sodium(source) : source;
    }
}
