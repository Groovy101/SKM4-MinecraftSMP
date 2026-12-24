package dev.skm4.core.admin.mixin;

import com.mojang.brigadier.context.CommandContext;
import com.pockyl.inventorybackups.backup.BackupKind;
import com.pockyl.inventorybackups.command.BackupCommands;
import com.pockyl.inventorybackups.storage.StateView;
import com.pockyl.inventorybackups.util.PlayerResolver;
import dev.skm4.core.admin.GraveCheck;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Same stop for "/inventory set" and the restore button of Inventory Backups' death alerts (both end in this lambda of
 * BackupCommands.restore, Inventory Backups 3.2.0).
 */
@Mixin(value = BackupCommands.class, remap = false)
public abstract class GraveRestoreCommandMixin {
    @Inject(method = "lambda$restore$16", at = @At("HEAD"), cancellable = true, remap = false)
    private static void skm4core$stopWhileGraveExists(CommandContext<CommandSourceStack> context, BackupKind kind, PlayerResolver.ResolvedPlayer target,
                                                       StateView state, CallbackInfo ci) {
        if (kind != BackupKind.INVENTORY || state == null) return;
        GraveCheck.DeathInfo d = GraveCheck.liveGraveAfter(context.getSource().getServer(), target.uuid(), state.entry().time());
        if (d == null) return;
        context.getSource().sendFailure(GraveCheck.stopMessage(d));
        ci.cancel();
    }
}
