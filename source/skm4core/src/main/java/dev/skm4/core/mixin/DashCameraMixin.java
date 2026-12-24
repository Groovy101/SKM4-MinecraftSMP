package dev.skm4.core.mixin;

import dev.skm4.core.client.DashCam;
import dev.skm4.core.client.JoinIntro;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** After the normal camera is placed: the join entrance (JoinIntro) or the Gerak dashboard view (DashCam) may move it. */
@Mixin(Camera.class)
public abstract class DashCameraMixin {
    @Shadow private boolean detached;

    @Shadow protected abstract void setPosition(Vec3 pos);

    @Shadow protected abstract void setRotation(float yRot, float xRot);

    @Shadow public abstract Vec3 getPosition();

    @Shadow public abstract float getXRot();

    @Shadow public abstract float getYRot();

    @Inject(method = "setup", at = @At("TAIL"))
    private void skm4core$dashCam(BlockGetter level, Entity entity, boolean detachedIn, boolean mirror, float partial, CallbackInfo ci) {
        DashCam.Pose p = JoinIntro.pose(getPosition(), getYRot(), getXRot(), partial);
        if (p == null) p = DashCam.pose(getPosition(), getYRot(), getXRot(), partial);
        if (p == null) return;
        setRotation(p.yaw(), p.pitch());
        setPosition(p.pos());
        if (p.detached() != null) this.detached = p.detached();
    }
}
