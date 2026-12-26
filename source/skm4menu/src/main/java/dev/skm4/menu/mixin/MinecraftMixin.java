package dev.skm4.menu.mixin;

import dev.skm4.menu.Menu;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The menu rests while another window is in front. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true)
    private void skm4menu$rest(CallbackInfoReturnable<Integer> info) { int n = Menu.limit(info.getReturnValueI()); if (n != info.getReturnValueI()) info.setReturnValue(n); }
}
