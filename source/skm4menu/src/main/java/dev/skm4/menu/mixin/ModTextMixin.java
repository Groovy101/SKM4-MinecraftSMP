package dev.skm4.menu.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.skm4.menu.Menu;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.gui.ModListScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ModListScreen.class)
public abstract class ModTextMixin {
    @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)I"), require = 0)
    private boolean skm4menu$search(GuiGraphics g, Font f, FormattedCharSequence s, int x, int y, int colour, boolean shadow) { return !Menu.listOnBoard(); }
}
