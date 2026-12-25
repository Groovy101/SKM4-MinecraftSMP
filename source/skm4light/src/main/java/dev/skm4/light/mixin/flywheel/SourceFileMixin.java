package dev.skm4.light.mixin.flywheel;

import com.llamalad7.mixinextras.sugar.Local;
import dev.skm4.light.client.Shading;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Flywheel draws the moving parts of Create. */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.backend.glsl.SourceFile", remap = false)
public abstract class SourceFileMixin {
    @ModifyVariable(method = "parse", at = @At("HEAD"), argsOnly = true)
    private static String skm4light$machines(String source, @Local(argsOnly = true) ResourceLocation name) {
        return name.getNamespace().equals("flywheel") && name.getPath().equals("internal/common.frag") ? Shading.flywheel(source) : source;
    }
}
