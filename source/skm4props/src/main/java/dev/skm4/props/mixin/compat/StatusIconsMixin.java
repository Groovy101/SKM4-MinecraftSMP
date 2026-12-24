package dev.skm4.props.mixin.compat;

import com.corosus.watut.PlayerStatusManagerClient;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.skm4.props.Props;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** What Are They Up To floats "idle" and "typing" icons over players. Over a barrel they would give the hider away. */
@Pseudo
@Mixin(value = PlayerStatusManagerClient.class, remap = false)
public abstract class StatusIconsMixin {
    @Inject(method = "tickOtherPlayerClient", at = @At("HEAD"), cancellable = true)
    private void skm4props$noIcons(Player player, CallbackInfo ci) {
        if (Props.hidden(player)) {
            ((PlayerStatusManagerClient) (Object) this).getStatus(player).resetParticles();
            ci.cancel();
        }
    }

    /** It also plays a rustle when somebody opens a screen. */
    @WrapWithCondition(method = "receiveAny", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/Level;playLocalSound(Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"))
    private boolean skm4props$noRustle(Level level, BlockPos pos, SoundEvent sound, SoundSource source, float volume, float pitch, boolean delay,
                                       UUID uuid, CompoundTag data) {
        Player p = level.getPlayerByUUID(uuid);
        return p == null || !Props.hidden(p);
    }
}
