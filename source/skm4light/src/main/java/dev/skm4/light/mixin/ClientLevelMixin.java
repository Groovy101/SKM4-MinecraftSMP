package dev.skm4.light.mixin;

import dev.skm4.light.client.Lights;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A wall was built or a door was closed: the light has to find its way again. */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = "setBlocksDirty", at = @At("HEAD"))
    private void skm4light$changed(BlockPos pos, BlockState was, BlockState now, CallbackInfo ci) {
        Lights.blockChanged((ClientLevel) (Object) this, pos, now);
    }
}
