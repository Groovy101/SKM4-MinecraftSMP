package dev.skm4.core.legendary;

import dev.skm4.core.SKM4Core;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;

import java.util.List;

/**
 * Closes the item sources that aren't recipes or loot tables: gear mobs spawn with,
 * and villager / wandering trader offers.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class RestrictedSources {
    private RestrictedSources() {}

    /** Mobs that spawn already wearing or holding restricted gear lose it, so it can't drop when they die.
     *  Only fresh spawns: a mob that later picks up a player's item keeps it. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof Mob mob)) return;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack worn = mob.getItemBySlot(slot);
            if (!worn.isEmpty() && !(worn.getItem() instanceof LegendaryWeapon) && Restrictions.isRestricted(worn)) {
                mob.setItemSlot(slot, ItemStack.EMPTY);
            }
        }
    }

    @SubscribeEvent
    public static void onVillagerTrades(VillagerTradesEvent event) {
        for (List<VillagerTrades.ItemListing> list : event.getTrades().values()) wrap(list);
    }

    @SubscribeEvent
    public static void onWandererTrades(WandererTradesEvent event) {
        wrap(event.getGenericTrades());
        wrap(event.getRareTrades());
    }

    private static void wrap(List<VillagerTrades.ItemListing> list) {
        list.replaceAll(listing -> (trader, random) -> {
            MerchantOffer offer = listing.getOffer(trader, random);
            return offer != null && Restrictions.isRestricted(offer.getResult()) ? null : offer;
        });
    }
}
