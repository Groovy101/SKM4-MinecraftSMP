package dev.skm4.core.mixin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Ghasts Update 1.0.5 checks every tick whether a riding player sits on something with a ghast saddle, and throws them off if not.
 * It forgets to check that the mount is one of its own ghasts, so nobody could ride a horse, boat, minecart, dragon or chair.
 * With this, the rule only applies to entities from that mod.
 */
@Pseudo
@Mixin(targets = "net.mcreator.testt.procedures.NoSaddleProcedure", remap = false)
public abstract class GhastsRideFixMixin {
    @Redirect(
        method = "execute(Lnet/neoforged/bus/api/Event;Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;stopRiding()V"), remap = false)
    private static void skm4core$onlyThrowOffGhasts(Entity rider) {
        Entity mount = rider.getVehicle();
        if (mount != null && BuiltInRegistries.ENTITY_TYPE.getKey(mount.getType()).getNamespace().equals("ghasts_update")) rider.stopRiding();
    }
}
