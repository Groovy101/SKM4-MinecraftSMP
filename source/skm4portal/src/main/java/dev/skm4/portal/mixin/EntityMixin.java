package dev.skm4.portal.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.skm4.portal.Arrivals;
import dev.skm4.portal.SKM4Portal;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The one place where the game sends somebody on because they stood in a portal block, its own or a mod's. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @WrapOperation(method = "handlePortal", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;changeDimension(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;"))
    private Entity skm4portal$arrived(Entity self, DimensionTransition to, Operation<Entity> go) {
        Level from = self.level();
        Entity there = go.call(self, to);
        if (there instanceof ServerPlayer p && p.level() != from) try {
            Arrivals.throughPortal(p);
        } catch (RuntimeException | LinkageError e) {
            // A journey must never fail because of a film.
            SKM4Portal.LOG.error("[SKM4 Portal] No scene, something went wrong", e);
        }
        return there;
    }
}
