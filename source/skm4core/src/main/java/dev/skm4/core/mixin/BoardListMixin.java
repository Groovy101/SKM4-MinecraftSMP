package dev.skm4.core.mixin;

import dev.skm4.core.client.SchoolMenu;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** World and server rows have a fixed width. In narrow windows the SKM4 boards are smaller than that, so the rows shrink with them. */
@Mixin({ServerSelectionList.class, WorldSelectionList.class})
public abstract class BoardListMixin {
    @Inject(method = "getRowWidth", at = @At("RETURN"), cancellable = true)
    private void skm4$rowWidth(CallbackInfoReturnable<Integer> info) {
        int room = ((AbstractWidget) (Object) this).getWidth() - 16;
        if (info.getReturnValueI() > room && SchoolMenu.listOnBoard()) info.setReturnValue(room);
    }
}
