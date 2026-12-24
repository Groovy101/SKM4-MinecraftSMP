package dev.skm4.flow.mixin.core;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.skm4.flow.Arrival;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** The core's own entrance steps aside for this one. Its on/off option still decides whether an entrance plays. */
@Pseudo
@Mixin(targets = "dev.skm4.core.client.ClientConfig", remap = false)
public abstract class CoreJoinIntroMixin {
    @ModifyReturnValue(method = "joinIntro", at = @At("RETURN"))
    private static boolean skm4flow$takeOver(boolean wanted) {
        return wanted && !Arrival.replacesCore();
    }
}
