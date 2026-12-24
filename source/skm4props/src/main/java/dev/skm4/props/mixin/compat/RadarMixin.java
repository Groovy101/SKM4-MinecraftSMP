package dev.skm4.props.mixin.compat;

import dev.skm4.props.Props;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Xaero's radar leaves out sneaking players, but not ones who hide in a low gap without holding the key. */
@Pseudo
@Mixin(targets = "xaero.hud.minimap.radar.state.RadarStateUpdater", remap = false)
public abstract class RadarMixin {
    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void skm4props$offTheMap(Entity entity, Player viewer, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Player p && Props.hidden(p)) {
            cir.setReturnValue(true);
        }
    }
}
