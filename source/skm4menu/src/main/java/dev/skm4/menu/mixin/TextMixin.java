package dev.skm4.menu.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.skm4.menu.Menu;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The boards have a heading of their own. */
@Mixin({SelectWorldScreen.class, JoinMultiplayerScreen.class})
public abstract class TextMixin {
    @WrapWithCondition(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawCenteredString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"), require = 0)
    private boolean skm4menu$title(GuiGraphics g, Font f, Component c, int x, int y, int colour) { return !Menu.listOnBoard(); }
}
