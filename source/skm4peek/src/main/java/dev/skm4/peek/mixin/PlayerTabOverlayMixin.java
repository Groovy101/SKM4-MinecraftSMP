package dev.skm4.peek.mixin;

import dev.skm4.peek.client.Overlays;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
    @ModifyConstant(method = "render", constant = @Constant(intValue = 13))
    private int skm4peek$room(int room) {
        return Overlays.tab() ? room + Overlays.TAB_ROOM : room;
    }

    @Inject(method = "renderPingIcon", at = @At("TAIL"))
    private void skm4peek$icon(GuiGraphics g, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
        Overlays.tabIcon(g, x + width - 11 - Overlays.TAB_ROOM + 1, y, info);
    }
}
