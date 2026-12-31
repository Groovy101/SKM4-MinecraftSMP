package dev.skm4.intro.mixin;

import dev.skm4.intro.client.Secret;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game writes the last fifty commands into command_history.txt, as they were typed, and brings them back with the arrow key. A password in there would stay on the player's
 * computer in clear text, and one press of a key would show it to everybody who watches a stream.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Inject(method = "addRecentChat", at = @At("HEAD"), cancellable = true)
    private void skm4intro$noPasswords(String message, CallbackInfo ci) { if (Secret.carries(message)) ci.cancel(); }
}
