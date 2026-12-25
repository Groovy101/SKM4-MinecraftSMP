package dev.skm4.light.mixin.sodium;

import dev.skm4.light.client.Shading;
import net.caffeinemc.mods.sodium.client.gl.GlObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Iris puts its own programs in here too, so this covers shader packs as well. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.GlProgram", remap = false)
public abstract class GlProgramMixin {
    @Inject(method = "bind", at = @At("TAIL"))
    private void skm4light$use(CallbackInfo ci) { Shading.use(((GlObject) (Object) this).handle()); }

    @Inject(method = "delete", at = @At("HEAD"))
    private void skm4light$forget(CallbackInfo ci) { Shading.forget(((GlObject) (Object) this).handle()); }
}
