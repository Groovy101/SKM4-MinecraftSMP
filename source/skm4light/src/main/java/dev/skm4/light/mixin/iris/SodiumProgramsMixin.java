package dev.skm4.light.mixin.iris;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.skm4.light.client.Shading;
import java.util.EnumMap;
import java.util.Map;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.sugar.Local;

/** The terrain shaders of a shader pack, after Iris has fitted them to Sodium. Shadows need no light. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.pipeline.programs.SodiumPrograms", remap = false)
public abstract class SodiumProgramsMixin {
    @ModifyReturnValue(method = "transformShaders", at = @At("RETURN"))
    private Map<PatchShaderType, String> skm4light$terrain(Map<PatchShaderType, String> shaders, @Local(argsOnly = true) ProgramSource source) {
        String vertex = shaders.get(PatchShaderType.VERTEX);
        if (vertex == null || source.getName().startsWith("shadow")) return shaders;
        // Iris keeps the map for the next time, so it gets a new one
        Map<PatchShaderType, String> out = new EnumMap<>(shaders);
        out.put(PatchShaderType.VERTEX, Shading.iris(source.getName(), vertex));
        return out;
    }
}
