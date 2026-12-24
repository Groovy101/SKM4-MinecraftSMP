package dev.skm4.flow.mixin;

import dev.skm4.flow.Rig;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs after the other camera mods, so the entrance and the exit own the view while they play. */
@Mixin(value = Camera.class, priority = 2000)
public abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(Vec3 pos);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"))
    private void skm4flow$rig(BlockGetter level, Entity entity, boolean detachedIn, boolean mirror, float partial, CallbackInfo ci) {
        Rig.View v = Rig.view(partial);
        if (v == null) return;
        setRotation(v.yaw(), v.pitch());
        setPosition(v.pos());
        detached = v.showSelf();
    }
}
