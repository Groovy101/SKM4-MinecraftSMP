package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers the server for "Try again". */
@Mixin(ConnectScreen.class)
public abstract class ConnectMixin {
    @Inject(method = "startConnecting", at = @At("HEAD"))
    private static void skm4menu$remember(Screen parent, Minecraft mc, ServerAddress a, ServerData d, boolean quick, TransferState t, CallbackInfo ci) { Menu.connecting(a, d); }
}
