package dev.skm4.flow.mixin.core;

import dev.skm4.flow.Arrival;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game opens its loading screen twice in a row when joining. The core took the first one closing for "joined" and
 * dropped the school picture 5 seconds later, so slow computers saw the plain loading screen. Only the last one counts.
 */
@Pseudo
@Mixin(targets = "dev.skm4.core.client.SchoolMenu", remap = false)
public abstract class CoreSchoolMenuMixin {
    @Inject(method = "closing", at = @At("HEAD"), cancellable = true)
    private static void skm4flow$stillLoading(ScreenEvent.Closing event, CallbackInfo ci) {
        if (Arrival.replaced(event.getScreen())) ci.cancel();
    }
}
