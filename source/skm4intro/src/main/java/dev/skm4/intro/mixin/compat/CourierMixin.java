package dev.skm4.intro.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.skm4.intro.IntroServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Pak Suharto brings the school rules when a player is safe. Somebody watching the film doesn't count as that yet. */
@Pseudo
@Mixin(targets = "dev.skm4.core.courier.CourierManager", remap = false)
public abstract class CourierMixin {
    @ModifyReturnValue(method = "isSafe", at = @At("RETURN"))
    private static boolean skm4intro$afterTheFilm(boolean safe, @Local(argsOnly = true) ServerPlayer p) { return safe && !IntroServer.busy(p); }
}
