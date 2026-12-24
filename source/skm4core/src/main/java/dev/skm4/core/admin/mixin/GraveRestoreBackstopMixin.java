package dev.skm4.core.admin.mixin;

import com.pockyl.inventorybackups.backup.Restorer;
import com.pockyl.inventorybackups.storage.StateView;
import dev.skm4.core.SKM4Core;
import dev.skm4.core.admin.GraveCheck;
import it.unimi.dsi.fastutil.ints.IntCollection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Last line of defence: every inventory restore of Inventory Backups ends in Restorer (window, commands, death alerts, undo).
 * The other two mixins stop the window and "/inventory set" earlier with a clean message; this one also covers undo and any
 * path a later version adds, so a renamed method can't silently let duplicates through.
 */
@Mixin(value = Restorer.class, remap = false)
public abstract class GraveRestoreBackstopMixin {
    @Inject(method = "restore", at = @At("HEAD"), cancellable = true, remap = false)
    private static void skm4core$restore(ServerPlayer player, StateView state, boolean inventory, boolean enderChest, String source, CallbackInfo ci) {
        if (inventory) skm4core$check(player, state, source, ci);
    }

    @Inject(method = "restoreSlots", at = @At("HEAD"), cancellable = true, remap = false)
    private static void skm4core$restoreSlots(ServerPlayer player, StateView state, IntCollection slots, String source, CallbackInfo ci) {
        skm4core$check(player, state, source, ci);
    }

    private static void skm4core$check(ServerPlayer player, StateView state, String source, CallbackInfo ci) {
        if (state == null || player.server == null) return;
        GraveCheck.DeathInfo d = GraveCheck.liveGraveAfter(player.server, player.getUUID(), state.entry().time());
        if (d == null) return;
        Component msg = GraveCheck.stopMessage(d);
        ServerPlayer admin = source == null ? null : player.server.getPlayerList().getPlayerByName(source);
        if (admin != null) admin.sendSystemMessage(msg);
        SKM4Core.LOG.warn("[SKM4 admin] Stopped a restore of {} by {}: grave at {} still holds the items.", player.getGameProfile().getName(), source,
                d.grave().toShortString());
        ci.cancel();
    }
}
