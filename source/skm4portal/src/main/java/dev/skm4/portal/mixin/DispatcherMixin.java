package dev.skm4.portal.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.portal.client.Clip;
import dev.skm4.portal.client.Figure;
import dev.skm4.portal.client.Scenes;
import dev.skm4.portal.client.Show;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class DispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void skm4portal$seen(Entity e, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
        if (Scenes.unseen(e)) cir.setReturnValue(false);
        else if (Scenes.acting(e) != null) cir.setReturnValue(true);
    }

    @WrapMethod(method = "render")
    private void skm4portal$beside(Entity e, double x, double y, double z, float yaw, float partial, PoseStack ps, MultiBufferSource buffers, int light, Operation<Void> draw) {
        Show s = Scenes.acting(e);
        if (s == null) { draw.call(e, x, y, z, yaw, partial, ps, buffers, light); return; }
        Clip clip = Figure.clip(s, e, partial, ps, buffers, x, y, z);
        Vec3 off = Figure.beside(s, e, partial);
        draw.call(e, x + off.x, y, z + off.z, yaw, partial, ps, clip == null ? buffers : clip, light);
        if (clip != null) clip.finish();
    }
}
