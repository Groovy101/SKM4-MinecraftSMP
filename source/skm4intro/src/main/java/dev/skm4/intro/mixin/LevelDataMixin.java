package dev.skm4.intro.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.skm4.intro.client.Intro;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The sun of the film. Only what the client reads changes; the time that the server sends is kept underneath and comes back at the end. */
@Mixin(ClientLevel.ClientLevelData.class)
public abstract class LevelDataMixin implements dev.skm4.intro.client.RealTime {
    @Shadow private long dayTime;

    @Override public long skm4intro$real() { return dayTime; }

    @ModifyReturnValue(method = "getDayTime", at = @At("RETURN"))
    private long skm4intro$sun(long real) { return Intro.daytime(real); }

    /** The game paints a black floor under the sky for a player who stands low. The camera of the film flies high above them. */
    @ModifyReturnValue(method = "getHorizonHeight", at = @At("RETURN"))
    private double skm4intro$noVoid(double real) { return Intro.playing() ? -4096 : real; }
}
