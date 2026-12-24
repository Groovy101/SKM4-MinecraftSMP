package dev.skm4.intro.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.skm4.intro.client.Intro;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** No rain in the film. */
@Mixin(Level.class)
public abstract class LevelMixin {
    @ModifyReturnValue(method = "getRainLevel", at = @At("RETURN"))
    private float skm4intro$dry(float real) { return ((Level) (Object) this).isClientSide && Intro.playing() ? 0 : real; }
}
