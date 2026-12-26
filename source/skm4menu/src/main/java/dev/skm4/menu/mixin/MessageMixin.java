package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Saving world" and the like bring their own background. */
@Mixin(GenericMessageScreen.class)
public abstract class MessageMixin {
    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void skm4menu$ground(GuiGraphics g, int x, int y, float t, CallbackInfo ci) { if (Menu.background((GenericMessageScreen) (Object) this, g)) ci.cancel(); }
}
