package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Inject(method = "renderWithTooltip", at = @At("HEAD"), cancellable = true)
    private void skm4menu$whole(GuiGraphics g, int x, int y, float t, CallbackInfo ci) { if (Menu.render((Screen) (Object) this, g, x, y)) ci.cancel(); }

    @Inject(method = "renderWithTooltip", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", shift = At.Shift.AFTER))
    private void skm4menu$buttons(GuiGraphics g, int x, int y, float t, CallbackInfo ci) { Menu.after((Screen) (Object) this, g); }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void skm4menu$ground(GuiGraphics g, int x, int y, float t, CallbackInfo ci) { if (Menu.background((Screen) (Object) this, g)) ci.cancel(); }
}
