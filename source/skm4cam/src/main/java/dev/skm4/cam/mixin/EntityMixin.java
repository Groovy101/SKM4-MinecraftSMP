package dev.skm4.cam.mixin;

import dev.skm4.cam.client.CamClient;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void skm4cam$turn(double yaw, double pitch, CallbackInfo ci) {
        if (CamClient.turn((Entity) (Object) this, yaw, pitch)) {
            ci.cancel();
        }
    }

    @Inject(method = "shouldRender(DDD)Z", at = @At("HEAD"), cancellable = true)
    private void skm4cam$ownHead(double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (CamClient.insideOwnHead((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
