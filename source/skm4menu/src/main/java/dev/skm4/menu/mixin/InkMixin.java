package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** The small grey lines of worlds and servers are hard to read on the dark board. */
@Mixin(targets = {"net.minecraft.client.gui.screens.worldselection.WorldSelectionList$WorldListEntry", "net.minecraft.client.gui.screens.multiplayer.ServerSelectionList$OnlineServerEntry"})
public abstract class InkMixin {
    @ModifyConstant(method = "render", constant = @Constant(intValue = -8355712), require = 0)
    private int skm4menu$ink(int grey) { return Menu.listOnBoard() ? 0xffb9cabd : grey; }
}
