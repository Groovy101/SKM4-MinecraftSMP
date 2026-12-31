package dev.skm4.flags;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Changes, copies and pastes the look of what already hangs. The clicks are worked out in the game, see client.Hands. */
public final class KitItem extends Item {
    KitItem(Properties p) { super(p); }

    @Override public void appendHoverText(ItemStack s, TooltipContext c, List<Component> l, TooltipFlag f) {
        for (String k : new String[] {"edit", "copy", "paste"}) l.add(Component.translatable("tip.skm4flags." + k).withStyle(ChatFormatting.GRAY));
    }
}
