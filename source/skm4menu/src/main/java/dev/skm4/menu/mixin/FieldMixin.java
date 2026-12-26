package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The board draws the frame of its search field. */
@Mixin(EditBox.class)
public abstract class FieldMixin {
    @WrapWithCondition(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V"), require = 0)
    private boolean skm4menu$frame(GuiGraphics g, ResourceLocation r, int x, int y, int w, int h) { return !Menu.listOnBoard(); }

    /** The hint of the search field stays until something is written: the field has the keyboard from the start, so nobody would see it otherwise. */
    @ModifyExpressionValue(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/EditBox;isFocused()Z", ordinal = 2), require = 0)
    private boolean skm4menu$hint(boolean focused) { return focused && !Menu.listOnBoard(); }
}
