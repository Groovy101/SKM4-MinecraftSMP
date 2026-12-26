package dev.skm4.menu.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.skm4.menu.Slots;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
public abstract class SlotMixin {
    @Shadow protected Slot hoveredSlot;
    /** The slot under the mouse in the picture before: the game only finds the new one after drawing it. */
    @Unique private Slot skm4menu$last;

    @Inject(method = "render", at = @At("HEAD"))
    private void skm4menu$remember(GuiGraphics g, int mouseX, int mouseY, float part, CallbackInfo ci) { skm4menu$last = hoveredSlot; }

    @WrapMethod(method = "renderSlot")
    private void skm4menu$pop(GuiGraphics g, Slot s, Operation<Void> call) {
        float k = Slots.size(s, skm4menu$last);
        if (k == 1) { call.call(g, s); return; }
        g.pose().pushPose();
        g.pose().translate(s.x + 8, s.y + 8, 0);
        g.pose().scale(k, k, 1);
        g.pose().translate(-s.x - 8, -s.y - 8, 0);
        call.call(g, s);
        g.pose().popPose();
    }

    @Inject(method = "renderSlotHighlight(Lnet/minecraft/client/gui/GuiGraphics;IIII)V", at = @At("HEAD"), cancellable = true, require = 0)
    private static void skm4menu$gold(GuiGraphics g, int x, int y, int z, int colour, CallbackInfo ci) { if (Slots.highlight(g, x, y, z)) ci.cancel(); }
}
