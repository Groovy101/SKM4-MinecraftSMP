package dev.skm4.fair.mixin;

import dev.skm4.fair.client.Checker;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = "allChanged", at = @At("RETURN"))
    private void skm4fair$redrawn(CallbackInfo ci) {
        Checker.chunksRedrawn();
    }
}
