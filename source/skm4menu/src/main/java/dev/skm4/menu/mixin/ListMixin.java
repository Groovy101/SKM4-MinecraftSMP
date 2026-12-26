package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The board is the ground of the list. */
@Mixin(AbstractSelectionList.class)
public abstract class ListMixin {
    @Inject(method = {"renderListBackground", "renderListSeparators"}, at = @At("HEAD"), cancellable = true)
    private void skm4menu$board(GuiGraphics g, CallbackInfo ci) { if (Menu.listOnBoard()) ci.cancel(); }

    /** The chosen row: gold frame on a lighter board. */
    @Inject(method = "renderSelection", at = @At("HEAD"), cancellable = true)
    private void skm4menu$chosen(GuiGraphics g, int top, int width, int height, int outer, int inner, CallbackInfo ci) {
        if (!Menu.listOnBoard()) return;
        AbstractSelectionList<?> l = (AbstractSelectionList<?>) (Object) this;
        int x1 = l.getX() + (l.getWidth() - width) / 2, x2 = l.getX() + (l.getWidth() + width) / 2;
        g.fill(x1, top - 2, x2, top + height + 2, 0xfff2b01e);
        g.fill(x1 + 1, top - 1, x2 - 1, top + height + 1, 0xff2b4238);
        ci.cancel();
    }

    @Inject(method = "getScrollbarPosition", at = @At("HEAD"), cancellable = true)
    private void skm4menu$bar(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> info) { if (Menu.listOnBoard()) info.setReturnValue(((AbstractSelectionList<?>) (Object) this).getRight() - 6); }
}
