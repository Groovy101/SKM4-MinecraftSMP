package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.neoforged.neoforge.client.gui.widget.ModListWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NeoForge fixes the row width and scrollbar of its mod list when the screen opens. On the board they follow the list instead. */
@Mixin(ModListWidget.class)
public abstract class ModRowMixin extends ObjectSelectionList<ModListWidget.ModEntry> {
    private ModRowMixin(Minecraft minecraft, int width, int height, int y, int itemHeight) { super(minecraft, width, height, y, itemHeight); }

    @Inject(method = "getScrollbarPosition", at = @At("HEAD"), cancellable = true)
    private void skm4menu$bar(CallbackInfoReturnable<Integer> info) { if (Menu.listOnBoard()) info.setReturnValue(getRight() - 6); }

    @Inject(method = "getRowWidth", at = @At("HEAD"), cancellable = true)
    private void skm4menu$row(CallbackInfoReturnable<Integer> info) { if (Menu.listOnBoard()) info.setReturnValue(getWidth() - 16); }
}
