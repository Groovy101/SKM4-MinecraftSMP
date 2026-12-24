package dev.skm4.intro.mixin.compat;

import dev.skm4.intro.client.Intro;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same for the core's older entrance, which plays when Flow's is switched off. */
@Pseudo
@Mixin(targets = "dev.skm4.core.client.JoinIntro", remap = false)
public abstract class CoreJoinIntroMixin {
    @Inject(method = "onTick", at = @At("HEAD"), cancellable = true)
    private static void skm4intro$filmFirst(CallbackInfo ci) { if (Intro.holdsEntrance()) ci.cancel(); }
}
