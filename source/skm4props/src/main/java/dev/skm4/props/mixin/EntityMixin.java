package dev.skm4.props.mixin;

import dev.skm4.props.Props;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** You can't walk through a barrel, and you can stand on one. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "canBeCollidedWith", at = @At("HEAD"), cancellable = true)
    private void skm4props$solid(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player p && p.isAlive() && !p.isSpectator() && Props.hidden(p)) {
            cir.setReturnValue(true);
        }
    }
}
