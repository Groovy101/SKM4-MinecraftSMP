package dev.skm4.props.mixin.compat;

import dev.skm4.props.Props;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * SKM4 Peek shows holograms, typing dots and sounds at players. It leaves out players who are drawn as something else, but
 * only finds that out when it sees them. Somebody who puts the disguise on behind a wall would still give themself away.
 */
@Pseudo
@Mixin(targets = "dev.skm4.peek.client.Peers", remap = false)
public abstract class PeekMixin {
    @Inject(method = "hidden", at = @At("HEAD"), cancellable = true)
    private static void skm4props$disguised(AbstractClientPlayer player, CallbackInfoReturnable<Boolean> cir) {
        if (Props.of(player) != null) {
            cir.setReturnValue(true);
        }
    }
}
