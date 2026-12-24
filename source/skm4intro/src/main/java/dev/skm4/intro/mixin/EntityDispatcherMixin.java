package dev.skm4.intro.mixin;

import dev.skm4.intro.client.Cast;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Real players, monsters and things lying about are not in the film. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityDispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void skm4intro$cast(Entity entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (Cast.offCamera(entity)) cir.setReturnValue(false);
        else if (Cast.onCamera(entity)) cir.setReturnValue(true);
    }
}
