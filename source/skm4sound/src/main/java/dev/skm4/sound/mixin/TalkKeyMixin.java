package dev.skm4.sound.mixin;

import dev.skm4.sound.client.Talk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** While a wireless microphone is at the mouth or an announcement is on, the voice chat's own talk key counts as pressed. Muted stays muted. */
@Pseudo
@Mixin(targets = "de.maxhenkel.voicechat.voice.client.PTTKeyHandler", remap = false)
public abstract class TalkKeyMixin {
    @Inject(method = {"isPTTDown", "isAnyDown"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void skm4sound$talk(CallbackInfoReturnable<Boolean> back) { if (Talk.open) back.setReturnValue(true); }
}
