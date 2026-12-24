package dev.skm4.intro.mixin;

import dev.skm4.intro.client.Intro;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "New recipes" and the like wait until the film is over. Their time only starts when they are seen. */
@Mixin(ToastComponent.class)
public abstract class ToastMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void skm4intro$later(GuiGraphics g, CallbackInfo ci) { if (Intro.playing()) ci.cancel(); }
}
