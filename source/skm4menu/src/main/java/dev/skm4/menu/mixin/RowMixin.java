package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** World and server rows have a fixed width. On the boards they are as wide as the board. */
@Mixin({ServerSelectionList.class, WorldSelectionList.class})
public abstract class RowMixin {
    @Inject(method = "getRowWidth", at = @At("RETURN"), cancellable = true)
    private void skm4menu$row(CallbackInfoReturnable<Integer> info) {
        int room = ((AbstractWidget) (Object) this).getWidth() - 16;
        if (Menu.listOnBoard()) info.setReturnValue(room);
    }
}
