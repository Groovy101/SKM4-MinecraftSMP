package dev.skm4.flow.mixin;

import dev.skm4.flow.Arrival;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Somebody who is only wind so far has no shadow on the grass either, and nobody stands in front of the camera of a scene. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void skm4flow$onlyWind(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (Arrival.onlyWind(entity) || Arrival.aside(entity)) cir.setReturnValue(false);
    }
}
