package dev.skm4.portal.mixin;

import dev.skm4.portal.client.Scenes;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class KeysMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
    private void skm4portal$watching(CallbackInfo ci) { if (Scenes.keys((Minecraft) (Object) this)) ci.cancel(); }
}
