package dev.skm4.fair.mixin.xaero;

import dev.skm4.fair.SKM4Fair;
import dev.skm4.fair.server.FairServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.lib.common.config.channel.ConfigChannel;
import xaero.lib.common.config.server.sync.ServerPlayerConfigSynchronizer;
import xaero.lib.common.player.ServerPlayerData;

/**
 * The server's map rules, such as "no cave view on the big map", are profiles that admins can edit from the game. XaeroLib 1.7.3 asks
 * for that right when a profile is edited or deleted, but not when one is created, and creating one that exists overwrites it. So any
 * player with a changed game could switch the rules off for everybody. This asks the same question there, and for all of them also
 * whether the password is in: until then, anybody can stand on this server under the name of an admin with an offline account.
 */
@Pseudo
@Mixin(value = ServerPlayerConfigSynchronizer.class, remap = false)
abstract class ServerPlayerConfigSynchronizerMixin {
    @Unique
    private static long skm4fair$told;

    @Shadow
    @Final
    private ServerPlayerData playerData;
    @Shadow
    private ConfigChannel currentInputChannel;

    @Inject(method = {"onCreateConfigProfilePacket", "onEditProfilePacket", "onConfigProfileInfoPacket", "onDeleteConfigProfilePacket"},
        at = @At("HEAD"), cancellable = true)
    private void skm4fair$adminsOnly(CallbackInfo ci) {
        if (currentInputChannel == null) {
            return;
        }
        ServerPlayer sp = playerData.getPlayer();
        // Somebody who is already gone can't be asked for a password any more, so what they sent last doesn't count.
        if (!sp.hasDisconnected() && FairServer.isReallyThem(sp) && currentInputChannel.getServerConfigManager().hasServerProfileEditPermission(playerData)) {
            return;
        }
        ci.cancel();
        // The unchanged game doesn't offer this to players. One line a minute, or it would be a way to fill the log.
        long now = System.currentTimeMillis();
        if (now - skm4fair$told > 60_000) {
            skm4fair$told = now;
            SKM4Fair.LOG.warn("[SKM4 fair play] Stopped {} from changing the server's rules for Xaero's maps ({}). The normal game doesn't do that.",
                sp.getGameProfile().getName(), currentInputChannel.getId());
        }
    }
}
