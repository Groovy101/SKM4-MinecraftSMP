package dev.skm4.flow.mixin;

import dev.skm4.flow.Pulse;
import net.minecraft.client.Minecraft;
import net.minecraft.util.thread.ReentrantBlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The game works through everything the server has sent before it draws again. While joining that can be thousands of things at once. */
@Mixin(ReentrantBlockableEventLoop.class)
public abstract class EventLoopMixin {
    @Inject(method = "doRunTask", at = @At("HEAD"))
    private void skm4flow$begin(Runnable task, CallbackInfo ci) {
        if ((Object) this instanceof Minecraft) Pulse.begin();
    }

    @Inject(method = "doRunTask", at = @At("TAIL"))
    private void skm4flow$between(Runnable task, CallbackInfo ci) {
        if ((Object) this instanceof Minecraft) Pulse.end();
    }
}
