package dev.skm4.intro.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.skm4.intro.client.RealTime;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The game counts the time of day on by itself, from what it reads. It has to read the real one, or the sun of the film would stay for a moment after the end. */
@Mixin(ClientLevel.class)
public abstract class LevelTimeMixin {
    @ModifyExpressionValue(method = "tickTime", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/WritableLevelData;getDayTime()J"))
    private long skm4intro$real(long time) { return ((ClientLevel) (Object) this).getLevelData() instanceof RealTime r ? r.skm4intro$real() : time; }
}
