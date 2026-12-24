package dev.skm4.intro.mixin;

import dev.skm4.intro.client.Intro;
import net.minecraft.client.renderer.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;

/** Haze where the loaded land ends. */
@Mixin(value = FogRenderer.class, priority = 3000)
public abstract class FogMixin {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private static void skm4intro$haze(CallbackInfo ci, @Local(argsOnly = true) FogRenderer.FogMode mode) {
        if (mode == FogRenderer.FogMode.FOG_TERRAIN) Intro.haze();
    }
}
