package dev.skm4.props.mixin.compat;

import dev.skm4.props.Props;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Better Combat colours the crosshair when a target is in reach, which would make every sword a barrel detector. The list
 * is only for that colour; the attack itself looks for its targets again. The late priority is because the method is one
 * that Better Combat adds to Minecraft.
 */
@Mixin(value = Minecraft.class, priority = 2000)
public abstract class CrosshairTargetsMixin {
    @ModifyVariable(method = "updateTargetsInReach", at = @At("HEAD"), argsOnly = true, remap = false)
    private List<Entity> skm4props$notTheProps(List<Entity> targets) {
        return targets.stream().filter(e -> !(e instanceof Player p && Props.hidden(p))).toList();
    }
}
