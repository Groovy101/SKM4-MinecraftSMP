package dev.skm4.light.mixin.flywheel;

import dev.engine_room.flywheel.backend.gl.GlTextureUnit;
import dev.skm4.light.client.Shading;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Right after a program is made, Flywheel tells it where its textures are. Ours goes along with the first one. */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.backend.gl.shader.GlProgram", remap = false)
public abstract class GlProgramMixin {
    @Inject(method = "setSamplerBinding", at = @At("HEAD"))
    private void skm4light$volume(String name, GlTextureUnit unit, CallbackInfo ci) {
        if (!name.equals("flw_lightTex")) return;
        int slot = GL20C.glGetUniformLocation(GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM), "skm4light_Volume");
        if (slot >= 0) GL20C.glUniform1i(slot, Shading.unit());
    }
}
