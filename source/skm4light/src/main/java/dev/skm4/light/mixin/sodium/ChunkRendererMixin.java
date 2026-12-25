package dev.skm4.light.mixin.sodium;

import dev.skm4.light.client.Shading;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;

@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer", remap = false)
public abstract class ChunkRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void skm4light$from(CallbackInfo ci, @Local(argsOnly = true) CameraTransform camera) { Shading.view(new Vec3(camera.x, camera.y, camera.z)); }

    @Inject(method = "render", at = @At("RETURN"))
    private void skm4light$done(CallbackInfo ci) { Shading.view(null); }
}
