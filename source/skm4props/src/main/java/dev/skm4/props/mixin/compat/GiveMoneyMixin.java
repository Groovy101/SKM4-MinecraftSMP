package dev.skm4.props.mixin.compat;

import dev.skm4.props.Props;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The core offers "Give money to (name)" when you look at a player. Not when that player is a barrel. */
@Pseudo
@Mixin(targets = "dev.skm4.core.money.client.GiveMoneyClient", remap = false)
public abstract class GiveMoneyMixin {
    @Shadow
    private static int lookId;
    @Shadow
    private static int lookTicks;
    @Shadow
    private static boolean allowed;

    @Inject(method = "look", at = @At("HEAD"), cancellable = true)
    private static void skm4props$notABarrel(Minecraft mc, CallbackInfo ci) {
        if (mc.crosshairPickEntity instanceof Player p && Props.hidden(p)) {
            lookId = -1;
            lookTicks = 0;
            allowed = false;
            ci.cancel();
        }
    }
}
