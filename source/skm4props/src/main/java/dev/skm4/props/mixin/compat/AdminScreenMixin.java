package dev.skm4.props.mixin.compat;

import dev.skm4.props.client.PropClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The disguise button in the header of the core's /admin panel. Drawn before the pages, so pop-up cards cover it. */
@Pseudo
@Mixin(targets = "dev.skm4.core.admin.client.AdminScreen", remap = false)
public abstract class AdminScreenMixin {
    /** Left end of the row of buttons in the header, and its height. */
    @Shadow
    private int headerX;
    @Shadow
    private int headerY;

    @Shadow
    private int button(GuiGraphics g, int x, int y, String label, int face, boolean enabled, Runnable run) {
        throw new AssertionError();
    }

    @Inject(
        method = "draw",
        at = @At(value = "INVOKE", target = "Ldev/skm4/core/admin/client/AdminScreen;drawLeft(Lnet/minecraft/client/gui/GuiGraphics;IIII)V"),
        require = 0
    )
    private void skm4props$button(GuiGraphics g, CallbackInfo ci) {
        String label = PropClient.adminLabel();
        button(g, headerX - 4 - (Minecraft.getInstance().font.width(label) + 12), headerY, label, 0xFFF4ECD2, true, PropClient::adminClick);
    }
}
