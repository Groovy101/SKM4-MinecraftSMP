package dev.skm4.props.compat;

import dev.skm4.props.PropKind;
import dev.skm4.props.Props;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/** Jade would say the player's name when you look at a hidden prop. Tell it that it is looking at the block. */
@WailaPlugin
public final class JadeProps implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.addRayTraceCallback((hit, accessor, original) -> {
            if (accessor instanceof EntityAccessor e && e.getEntity() instanceof Player p && Props.hidden(p)) {
                BlockState state = Props.of(p) == PropKind.CHEST ? Blocks.CHEST.defaultBlockState()
                    : Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
                // Not connected: otherwise Jade asks the server what is in a chest that isn't there.
                return registration.blockAccessor().serverConnected(false).blockState(state)
                    .hit(new BlockHitResult(hit.getLocation(), Direction.UP, p.blockPosition(), false)).build();
            }
            return accessor;
        });
    }
}
