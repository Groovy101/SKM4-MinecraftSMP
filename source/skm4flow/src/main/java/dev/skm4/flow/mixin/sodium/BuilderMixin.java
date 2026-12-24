package dev.skm4.flow.mixin.sodium;

import dev.skm4.flow.Pulse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** One of these is made for every processor core when a world is entered. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildContext", remap = false)
public abstract class BuilderMixin {
    @Inject(method = "<init>", at = @At("TAIL"))
    private void skm4flow$beat(CallbackInfo ci) { Pulse.beat(); }
}
