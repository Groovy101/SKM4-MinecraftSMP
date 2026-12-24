package dev.skm4.core.legendary;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.skm4.core.SKM4Core;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * /skm4core dump: writes config/skm4core/dump/gear.json and bosses.json describing every weapon,
 * tool and armor piece (raw and balanced stats, craftable or not, restricted or not) and every boss.
 */
@EventBusSubscriber(modid = SKM4Core.MODID)
public final class DumpCommand {
    private DumpCommand() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("skm4core").requires(s -> s.hasPermission(2))
                .then(Commands.literal("dump").executes(c -> {
                    try {
                        Path dir = dump(c.getSource().getServer());
                        c.getSource().sendSuccess(() -> Component.literal("Wrote " + dir), false);
                        return 1;
                    } catch (Exception e) {
                        SKM4Core.LOG.error("[SKM4] dump failed", e);
                        c.getSource().sendFailure(Component.literal("Dump failed: " + e));
                        return 0;
                    }
                })));
    }

    private static double sum(ItemAttributeModifiers mods, Holder<Attribute> attr) {
        double total = 0;
        for (ItemAttributeModifiers.Entry e : mods.modifiers()) {
            if (e.attribute().equals(attr) && e.modifier().operation() == AttributeModifier.Operation.ADD_VALUE) total += e.modifier().amount();
        }
        return total;
    }

    private static String modName(String ns) {
        return ModList.get().getModContainerById(ns).map(m -> m.getModInfo().getDisplayName()).orElse(ns);
    }

    public static Path dump(MinecraftServer server) throws Exception {
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Set<Item> craftable = new HashSet<>();
        for (RecipeHolder<?> h : server.getRecipeManager().getRecipes()) {
            try {
                ItemStack out = h.value().getResultItem(server.registryAccess());
                if (out != null && !out.isEmpty()) craftable.add(out.getItem());
            } catch (Exception ignored) {
            }
        }
        JsonArray gear = new JsonArray();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            ItemAttributeModifiers raw = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            if (raw.modifiers().isEmpty()) raw = item.getDefaultAttributeModifiers(stack);
            ItemAttributeModifiers bal = stack.getAttributeModifiers();
            double rawDmg = sum(raw, Attributes.ATTACK_DAMAGE), rawArmor = sum(raw, Attributes.ARMOR);
            boolean ranged = item instanceof ProjectileWeaponItem;
            boolean isArmor = item instanceof ArmorItem || rawArmor > 0;
            if (rawDmg <= 0 && !isArmor && !ranged && !(item instanceof ShieldItem)) continue;
            JsonObject o = new JsonObject();
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            o.addProperty("id", id.toString());
            o.addProperty("name", stack.getHoverName().getString());
            o.addProperty("mod", modName(id.getNamespace()));
            String kind = isArmor ? "armor" : ranged ? "ranged" : item instanceof ShieldItem ? "shield"
                    : item instanceof DiggerItem ? "tool" : "weapon";
            o.addProperty("kind", kind);
            if (item instanceof ArmorItem a) o.addProperty("slot", a.getEquipmentSlot().getName());
            o.addProperty("rawDamage", rawDmg > 0 ? rawDmg + 1 : 0);
            o.addProperty("damage", sum(bal, Attributes.ATTACK_DAMAGE) > 0 ? sum(bal, Attributes.ATTACK_DAMAGE) + 1 : 0);
            o.addProperty("speed", 4 + sum(bal, Attributes.ATTACK_SPEED));
            o.addProperty("rawArmor", rawArmor);
            o.addProperty("armor", sum(bal, Attributes.ARMOR));
            o.addProperty("rawToughness", sum(raw, Attributes.ARMOR_TOUGHNESS));
            o.addProperty("toughness", sum(bal, Attributes.ARMOR_TOUGHNESS));
            o.addProperty("craftable", craftable.contains(item));
            o.addProperty("restricted", Restrictions.isRestricted(stack));
            o.addProperty("capped", Math.abs(sum(raw, Attributes.ATTACK_DAMAGE) - sum(bal, Attributes.ATTACK_DAMAGE)) > 0.01
                    || Math.abs(rawArmor - sum(bal, Attributes.ARMOR)) > 0.01
                    || Math.abs(sum(raw, Attributes.ARMOR_TOUGHNESS) - sum(bal, Attributes.ARMOR_TOUGHNESS)) > 0.01);
            gear.add(o);
        }
        TagKey<EntityType<?>> bossTag = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("c", "bosses"));
        JsonArray bosses = new JsonArray();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            boolean boss = type.is(bossTag);
            if (!boss) {
                for (var tag : type.builtInRegistryHolder().tags().toList()) {
                    String p = tag.location().getPath();
                    if (p.equals("bosses") || p.endsWith("/bosses") || p.equals("boss")) { boss = true; break; }
                }
            }
            Double hp = null;
            try {
                @SuppressWarnings("unchecked")
                EntityType<? extends LivingEntity> lt0 = (EntityType<? extends LivingEntity>) type;
                if (DefaultAttributes.hasSupplier(lt0)) hp = DefaultAttributes.getSupplier(lt0).getBaseValue(Attributes.MAX_HEALTH);
            } catch (Exception ignored) {
            }
            boolean big = hp != null && hp >= 150 && type.getCategory() != net.minecraft.world.entity.MobCategory.MISC;
            if (!boss && !big) continue;
            JsonObject o = new JsonObject();
            o.addProperty("id", id.toString());
            o.addProperty("name", type.getDescription().getString());
            o.addProperty("mod", modName(id.getNamespace()));
            o.addProperty("tagged", boss);
            @SuppressWarnings("unchecked")
            EntityType<? extends LivingEntity> lt = (EntityType<? extends LivingEntity>) type;
            try {
                if (DefaultAttributes.hasSupplier(lt)) {
                    o.addProperty("health", DefaultAttributes.getSupplier(lt).getBaseValue(Attributes.MAX_HEALTH));
                }
            } catch (Exception ignored) {
            }
            bosses.add(o);
        }
        Path dir = FMLPaths.CONFIGDIR.get().resolve("skm4core").resolve("dump");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("gear.json"), gson.toJson(gear), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("bosses.json"), gson.toJson(bosses), StandardCharsets.UTF_8);
        return dir;
    }
}
