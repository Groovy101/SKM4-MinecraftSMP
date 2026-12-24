package dev.skm4.flow.mixin.load;

import dev.skm4.flow.Pulse;
import net.neoforged.neoforge.registries.RegistryManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The numbers of all blocks, items and so on are lined up with those of the server. */
@Mixin(value = RegistryManager.class, remap = false)
public abstract class SnapshotMixin {
    @Inject(method = "applySnapshot(Lnet/minecraft/core/MappedRegistry;Lnet/neoforged/neoforge/registries/RegistrySnapshot;Ljava/util/Set;)V", at = @At("TAIL"))
    private static void skm4flow$beat(CallbackInfo ci) { Pulse.beat(); }
}
