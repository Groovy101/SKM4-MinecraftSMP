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
    @Shadow
    private int vw;
    @Shadow
    private int vh;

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
        // Same numbers as AdminScreen.draw: the panel, its padding, then the header row from the right.
        var font = Minecraft.getInstance().font;
        int w = Math.min(vw - 8, 760);
        int h = Math.min(vh - 8, 430);
        int right = (vw + w) / 2 - 12;
        int search = right - (font.width("Done") + 12) - 4 - (font.width("Full backup window") + 12) - 134;
        String label = PropClient.adminLabel();
        button(g, search - 4 - (font.width(label) + 12), (vh - h) / 2 + 11, label, 0xFFF7EFD6, true, PropClient::adminClick);
    }
}
