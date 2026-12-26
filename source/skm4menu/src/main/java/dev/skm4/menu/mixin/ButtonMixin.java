package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** On the boards the school draws the buttons, all of them together at the end. */
@Mixin({AbstractButton.class, AbstractSliderButton.class})
public abstract class ButtonMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void skm4menu$own(GuiGraphics g, int x, int y, float t, CallbackInfo ci) { if (Menu.styled() && Menu.ours((net.minecraft.client.gui.components.AbstractWidget) (Object) this)) ci.cancel(); }
}
