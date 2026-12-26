package dev.skm4.portal.mixin;

import dev.skm4.portal.client.Scenes;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** After all other camera mods. */
@Mixin(value = Camera.class, priority = 2100)
public abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(Vec3 pos);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"))
    private void skm4portal$view(BlockGetter level, Entity entity, boolean detachedIn, boolean mirror, float partial, CallbackInfo ci) {
        Scenes.View v = Scenes.view(partial);
        if (v == null) return;
        setRotation(v.yaw(), v.pitch());
        setPosition(v.pos());
        detached = v.self();
    }
}
