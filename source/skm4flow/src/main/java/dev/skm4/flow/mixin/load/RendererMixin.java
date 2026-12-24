package dev.skm4.flow.mixin.load;

import dev.skm4.flow.Pulse;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class RendererMixin {
    @Inject(method = {"setLevel", "allChanged"}, at = {@At("HEAD"), @At("RETURN")})
    private void skm4flow$beat(CallbackInfo ci) { Pulse.beat(); }
}
