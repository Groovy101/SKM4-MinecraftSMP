package dev.skm4.light.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.skm4.light.client.Lights;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;

/** Entities, and with them the hands of the player. Around the whole method, because Polytone answers early for the own player. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @WrapMethod(method = "getPackedLightCoords")
    private int skm4light$mix(Entity entity, float part, Operation<Integer> light) {
        Vec3 at = entity.getLightProbePosition(part);
        return Lights.mix(light.call(entity, part), entity.level(), at.x, at.y, at.z);
    }
}
