package dev.skm4.core.legendary;

import dev.skm4.core.SKM4Core;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Applies the gear ceilings to every item's attributes (armor, toughness, knockback resistance,
 * attack damage) on both sides, and strips recipes whose result is a restricted item.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class GearBalance {
    private GearBalance() {}

    private static final List<Holder<Attribute>> ARMOR_ATTRIBUTES = List.of(Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS, Attributes.KNOCKBACK_RESISTANCE);

    @SubscribeEvent
    public static void onAttributes(ItemAttributeModifierEvent event) {
        // Runs on every attribute look-up of every item (tooltips, combat, equipment checks): leave early, allocate late.
        if (event.getModifiers().isEmpty()) return;
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || Restrictions.isUncapped(stack)) return;
        Restrictions.Caps caps = Restrictions.capsFor(stack);
        List<ItemAttributeModifiers.Entry> entries = new ArrayList<>(event.getModifiers());

        // --- armor: cap per item, by the slot it is worn in -------------------------------------
        EquipmentSlot armorSlot = stack.getItem() instanceof ArmorItem a ? a.getEquipmentSlot() : null;
        for (Holder<Attribute> attr : ARMOR_ATTRIBUTES) {
            List<ItemAttributeModifiers.Entry> worn = null;
            double total = 0;
            EquipmentSlot slot = armorSlot;
            for (ItemAttributeModifiers.Entry e : entries) {
                if (!e.attribute().equals(attr) || !isArmorGroup(e.slot())) continue;
                if (e.modifier().operation() != AttributeModifier.Operation.ADD_VALUE) continue;
                if (worn == null) worn = new ArrayList<>(2);
                worn.add(e);
                total += e.modifier().amount();
                if (slot == null) slot = slotOf(e.slot());
            }
            if (worn == null || slot == null) continue;
            double cap;
            if (attr.equals(Attributes.ARMOR)) {
                cap = switch (slot) {
                    case HEAD -> caps.helmet;
                    case CHEST -> caps.chestplate;
                    case LEGS -> caps.leggings;
                    case FEET -> caps.boots;
                    default -> caps.chestplate;
                };
            } else if (attr.equals(Attributes.ARMOR_TOUGHNESS)) {
                cap = caps.toughness;
            } else {
                cap = caps.knockbackResistance;
            }
            if (total > cap + 1e-6) replace(event, attr, worn, cap);
        }

        // --- weapons: cap attack damage, and damage per second for fast weapons ------------------
        List<ItemAttributeModifiers.Entry> dmg = new ArrayList<>();
        double damage = 1.0, speed = 4.0;
        for (ItemAttributeModifiers.Entry e : entries) {
            if (!isHandGroup(e.slot()) || e.modifier().operation() != AttributeModifier.Operation.ADD_VALUE) continue;
            if (e.attribute().equals(Attributes.ATTACK_DAMAGE)) {
                dmg.add(e);
                damage += e.modifier().amount();
            } else if (e.attribute().equals(Attributes.ATTACK_SPEED)) {
                speed += e.modifier().amount();
            }
        }
        if (!dmg.isEmpty()) {
            double allowed = caps.maxAttackDamage;
            if (speed > 0.1) allowed = Math.min(allowed, caps.maxDamagePerSecond / speed);
            allowed = Math.max(1.0, allowed);
            if (damage > allowed + 1e-6) replace(event, Attributes.ATTACK_DAMAGE, dmg, allowed - 1.0);
        }
    }

    private static void replace(ItemAttributeModifierEvent event, Holder<Attribute> attr, List<ItemAttributeModifiers.Entry> old, double amount) {
        ItemAttributeModifiers.Entry first = old.get(0);
        event.removeIf(e -> old.contains(e));
        event.addModifier(attr, new AttributeModifier(first.modifier().id(), round(amount), AttributeModifier.Operation.ADD_VALUE), first.slot());
    }

    private static double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private static boolean isArmorGroup(EquipmentSlotGroup g) {
        return g == EquipmentSlotGroup.HEAD || g == EquipmentSlotGroup.CHEST || g == EquipmentSlotGroup.LEGS
                || g == EquipmentSlotGroup.FEET || g == EquipmentSlotGroup.ARMOR;
    }

    private static boolean isHandGroup(EquipmentSlotGroup g) {
        return g == EquipmentSlotGroup.MAINHAND || g == EquipmentSlotGroup.HAND || g == EquipmentSlotGroup.ANY;
    }

    private static EquipmentSlot slotOf(EquipmentSlotGroup g) {
        if (g == EquipmentSlotGroup.HEAD) return EquipmentSlot.HEAD;
        if (g == EquipmentSlotGroup.CHEST) return EquipmentSlot.CHEST;
        if (g == EquipmentSlotGroup.LEGS) return EquipmentSlot.LEGS;
        if (g == EquipmentSlotGroup.FEET) return EquipmentSlot.FEET;
        return EquipmentSlot.CHEST;
    }

    /** After every datapack (re)load on the server: drop recipes that make restricted items. */
    @SubscribeEvent
    public static void onTagsUpdated(TagsUpdatedEvent event) {
        if (event.getUpdateCause() != TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) return;
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        stripRecipes(server.getRecipeManager(), event.getRegistryAccess());
    }

    @SubscribeEvent
    public static void onServerStarted(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        // The first data load happens before the server object exists, so strip once more here.
        stripRecipes(event.getServer().getRecipeManager(), event.getServer().registryAccess());
    }

    public static int stripRecipes(RecipeManager manager, RegistryAccess access) {
        List<RecipeHolder<?>> keep = new ArrayList<>();
        int removed = 0;
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            ItemStack result;
            try {
                result = holder.value().getResultItem(access);
            } catch (Exception e) {
                result = ItemStack.EMPTY;
            }
            if (result != null && !result.isEmpty() && Restrictions.isRestricted(result)) {
                removed++;
                continue;
            }
            keep.add(holder);
        }
        if (removed > 0) {
            manager.replaceRecipes(keep);
            SKM4Core.LOG.info("[SKM4] Removed {} recipe(s) that craft restricted (admin/event-only) items.", removed);
        }
        return removed;
    }
}
