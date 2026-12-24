package dev.skm4.core.client;

import dev.skm4.core.SKM4Core;
import dev.skm4.core.legendary.LegendaryWeapon;
import dev.skm4.core.legendary.Restrictions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Marks admin/event-only gear in its tooltip so players know why they can't craft it. */
@EventBusSubscriber(modid = SKM4Core.MODID, value = Dist.CLIENT)
public final class TooltipEvents {
    private TooltipEvents() {}

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        if (event.getItemStack().getItem() instanceof LegendaryWeapon) return;
        if (Restrictions.isRestricted(event.getItemStack())) {
            event.getToolTip().add(1, Component.translatable("tooltip.skm4core.restricted").withStyle(ChatFormatting.GOLD));
        }
    }
}
