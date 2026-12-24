package dev.skm4.flow.mixin;

import dev.skm4.flow.Pulse;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "New recipes" and the like come after the entrance, not across the loading picture. Their time only starts when they are seen. */
@Mixin(ToastComponent.class)
public abstract class ToastMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void skm4flow$later(GuiGraphics g, CallbackInfo ci) { if (Pulse.quiet()) ci.cancel(); }
}
