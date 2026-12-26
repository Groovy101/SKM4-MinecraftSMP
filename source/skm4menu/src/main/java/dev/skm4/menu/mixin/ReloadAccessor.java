package dev.skm4.menu.mixin;

import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

/** The parts of the loading: how many there are, how many are prepared, how many are in place. */
@Mixin(SimpleReloadInstance.class)
public interface ReloadAccessor {
    @Accessor("listenerCount") int skm4menu$all();
    @Accessor("preparingListeners") Set<PreparableReloadListener> skm4menu$preparing();
    @Accessor("finishedReloads") int skm4menu$finished();
}
