package dev.skm4.core.mixin;

import dev.skm4.core.client.SchoolMenu;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.gui.widget.ModListWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NeoForge fixes the row width and scrollbar of its mod list when the screen opens. On the SKM4 canteen board they follow the list instead. */
@Mixin(ModListWidget.class)
public abstract class ModListWidgetMixin extends ObjectSelectionList<ModListWidget.ModEntry> {
    private ModListWidgetMixin(Minecraft minecraft, int width, int height, int y, int itemHeight) {
        super(minecraft, width, height, y, itemHeight);
    }

    @Inject(method = "getScrollbarPosition", at = @At("HEAD"), cancellable = true)
    private void skm4$scrollbar(CallbackInfoReturnable<Integer> info) {
        if (SchoolMenu.modsOnBoard()) info.setReturnValue(this.getRight() - 6);
    }

    @Inject(method = "getRowWidth", at = @At("HEAD"), cancellable = true)
    private void skm4$rowWidth(CallbackInfoReturnable<Integer> info) {
        if (SchoolMenu.modsOnBoard()) info.setReturnValue(this.getWidth() - 16);
    }
}
