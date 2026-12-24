package dev.skm4.core.mixin;

import com.mojang.blaze3d.platform.Monitor;
import com.mojang.blaze3d.platform.ScreenManager;
import com.mojang.blaze3d.platform.VideoMode;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * F11 out of fullscreen. When the game starts in fullscreen, Drippy's early loading window hands the game a window
 * with no windowed size (0x0). F11 then asks for a 0x0 window, Windows refuses ("Invalid window size 0x0" in the log),
 * the picture stays fullscreen and the mouse is read as if the window were small. This gives the window the normal
 * starting size (854x480, centred on the monitor) whenever the stored windowed size is missing.
 */
@Mixin(Window.class)
public abstract class WindowSizeFixMixin {
    @Shadow private int windowedX;
    @Shadow private int windowedY;
    @Shadow private int windowedWidth;
    @Shadow private int windowedHeight;
    @Shadow private boolean fullscreen;
    @Shadow @Final private ScreenManager screenManager;

    @Inject(method = "setMode", at = @At("HEAD"))
    private void skm4core$validWindowedSize(CallbackInfo ci) {
        if (this.fullscreen || (this.windowedWidth > 1 && this.windowedHeight > 1)) return;
        this.windowedWidth = 854;
        this.windowedHeight = 480;
        Monitor monitor = this.screenManager.findBestMonitor((Window) (Object) this);
        if (monitor != null) {
            VideoMode mode = monitor.getCurrentMode();
            this.windowedX = monitor.getX() + Math.max(0, (mode.getWidth() - this.windowedWidth) / 2);
            this.windowedY = monitor.getY() + Math.max(0, (mode.getHeight() - this.windowedHeight) / 2);
        } else {
            this.windowedX = 100;
            this.windowedY = 100;
        }
    }
}
