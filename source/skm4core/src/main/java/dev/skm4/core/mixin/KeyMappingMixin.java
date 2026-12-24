package dev.skm4.core.mixin;

import dev.skm4.core.client.KeyGuide;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The red marks in the game's own key list. The game marks every two actions with the same letter, also when one of them is
 * Ctrl + that letter inside a quest book. This uses the same rule as the keyboard guide, so both screens agree.
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {
    @Inject(method = "same", at = @At("HEAD"), cancellable = true)
    private void skm4core$realClashOnly(KeyMapping other, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(KeyGuide.clash((KeyMapping) (Object) this, other));
    }

    /** NeoForge default: Left Ctrl counts as clashing with every Ctrl + key shortcut. Only used to colour the list. */
    public boolean hasKeyModifierConflict(KeyMapping other) {
        return false;
    }
}
