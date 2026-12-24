package dev.skm4.core.admin.mixin;

import com.pockyl.inventorybackups.network.Payloads;
import com.pockyl.inventorybackups.network.ServerRequests;
import com.pockyl.inventorybackups.storage.StateView;
import dev.skm4.core.admin.GraveCheck;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Inventory Backups' own window: a restore of a state from before a death whose grave is still in the world would give the
 * items twice. Stop it and say where the grave is. The SKM4 admin panel has a "restore anyway" for when it is really wanted.
 */
@Mixin(value = ServerRequests.class, remap = false)
public abstract class GraveRestoreWindowMixin {
    @Inject(method = "act", at = @At("HEAD"), cancellable = true, remap = false)
    private static void skm4core$stopWhileGraveExists(ServerPlayer admin, Payloads.ActionRequest request, StateView state, IntArrayList slots, CallbackInfo ci) {
        if (state == null) return;
        Payloads.Action action = request.action();
        if (action != Payloads.Action.RESTORE_ALL && action != Payloads.Action.RESTORE_INVENTORY && action != Payloads.Action.RESTORE_SLOTS) return;
        GraveCheck.DeathInfo d = GraveCheck.liveGraveAfter(admin.server, request.player(), state.entry().time());
        if (d == null) return;
        Component msg = GraveCheck.stopMessage(d);
        admin.sendSystemMessage(msg);
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(admin, new Payloads.Notice(request.id(), false, msg));
        ci.cancel();
    }
}
