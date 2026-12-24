package dev.skm4.flow.mixin.load;

import dev.skm4.flow.Pulse;
import net.minecraft.core.IdMapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every state of every block gets its number again: hundreds of thousands in a big pack. */
@Mixin(IdMapper.class)
public abstract class NumbersMixin {
    @Inject(method = "addMapping", at = @At("TAIL"))
    private void skm4flow$beat(CallbackInfo ci) { Pulse.beat(); }
}
