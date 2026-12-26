package dev.skm4.menu.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.skm4.menu.Slots;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Gui.class)
public abstract class HotbarMixin {
    @WrapOperation(method = "renderItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 1), require = 0)
    private void skm4menu$glide(GuiGraphics g, ResourceLocation r, int x, int y, int w, int h, Operation<Void> call, @Local Player player) {
        Slots.bar(player.getInventory().selected);
        g.pose().pushPose();
        g.pose().translate(Slots.away(), 0, 0);
        call.call(g, r, x, y, w, h);
        g.pose().popPose();
    }

    /** seed: 1 to 9 for the places of the bar, 10 for the other hand. */
    @WrapOperation(method = "renderItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;renderSlot(Lnet/minecraft/client/gui/GuiGraphics;IILnet/minecraft/client/DeltaTracker;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;I)V"), require = 0)
    private void skm4menu$lift(Gui gui, GuiGraphics g, int x, int y, DeltaTracker t, Player p, ItemStack s, int seed, Operation<Void> call) {
        g.pose().pushPose();
        g.pose().translate(0, -Slots.lift(seed - 1), 0);
        call.call(gui, g, x, y, t, p, s, seed);
        g.pose().popPose();
    }
}
