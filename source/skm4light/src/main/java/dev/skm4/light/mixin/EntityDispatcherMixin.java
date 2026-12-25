package dev.skm4.light.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.skm4.light.client.Lights;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

/** For entities that are made of blocks and ask for the light of each of them, like the contraptions of Create. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityDispatcherMixin {
    @WrapMethod(method = "render")
    private void skm4light$draw(Entity entity, double x, double y, double z, float yaw, float part, PoseStack pose, MultiBufferSource buffers,
            int light, Operation<Void> draw) {
        boolean was = Lights.drawing;
        Lights.drawing = entity.level() == Minecraft.getInstance().level;
        try {
            draw.call(entity, x, y, z, yaw, part, pose, buffers, light);
        } finally {
            Lights.drawing = was;
        }
    }
}
