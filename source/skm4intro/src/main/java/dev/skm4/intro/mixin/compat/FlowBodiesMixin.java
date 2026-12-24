package dev.skm4.intro.mixin.compat;

import dev.skm4.intro.client.Intro;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flow's figures of players who join or leave during the film. Only the drawing rests, the rest goes on. */
@Pseudo
@Mixin(targets = "dev.skm4.flow.Bodies", remap = false)
public abstract class FlowBodiesMixin {
    @Inject(method = {"render", "shine"}, at = @At("HEAD"), cancellable = true)
    private static void skm4intro$notNow(CallbackInfo ci) { if (Intro.playing()) ci.cancel(); }
}
