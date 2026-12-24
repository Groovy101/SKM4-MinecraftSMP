package dev.skm4.intro.mixin;

import dev.skm4.intro.client.Intro;
import dev.skm4.intro.client.View;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Last in line, after SKM4 Flow (2000) and every other camera mod: while the film runs, the view is the film's. */
@Mixin(value = Camera.class, priority = 2200)
public abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(Vec3 pos);
    @Shadow protected abstract void setRotation(float yaw, float pitch, float roll);

    @Inject(method = "setup", at = @At("TAIL"))
    private void skm4intro$film(BlockGetter level, Entity entity, boolean detachedIn, boolean mirror, float partial, CallbackInfo ci) {
        View v = Intro.view();
        if (v == null) return;
        setRotation(v.yaw(), v.pitch(), v.roll());
        setPosition(v.pos());
        detached = true;
    }
}
