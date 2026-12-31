package dev.skm4.sound;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;

/** The wireless microphone. While the use key is held, the game itself tells the server ({@link Net.Talk}); nothing is "used", so walking keeps its speed. */
public final class MicItem extends Item {
    MicItem(Properties p) { super(p); }
    @Override public InteractionResult useOn(UseOnContext c) { return DeviceItem.pair(c) ? InteractionResult.sidedSuccess(c.getLevel().isClientSide) : InteractionResult.PASS; }
    @Override public boolean shouldCauseReequipAnimation(ItemStack a, ItemStack b, boolean slot) { return slot; }
    @Override public void appendHoverText(ItemStack s, TooltipContext c, List<Component> lines, TooltipFlag f) {
        DeviceItem.zone(s, lines);
        lines.add(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
