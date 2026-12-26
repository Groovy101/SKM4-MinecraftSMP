package dev.skm4.menu.mixin;

import dev.skm4.menu.Blur;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(Screen.class)
public abstract class BlurMixin implements Blur {
    @Shadow protected abstract void renderBlurredBackground(float partial);

    @Override public void skm4menu$blur(float partial) { renderBlurredBackground(partial); }
}
