package dev.skm4.menu.mixin;

import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin implements dev.skm4.menu.Reload {
    @Shadow @Final private ReloadInstance reload;
    @Shadow private long fadeOutStart;
    @Unique private boolean skm4menu$hurried;

    @Override public ReloadInstance skm4menu$reload() { return reload; }
    @Override public void skm4menu$hurry() { if (!skm4menu$hurried && fadeOutStart > -1) { skm4menu$hurried = true; fadeOutStart -= 1200; } }
}
