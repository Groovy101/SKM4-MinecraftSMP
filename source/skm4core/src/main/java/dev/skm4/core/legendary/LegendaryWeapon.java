package dev.skm4.core.legendary;

import dev.skm4.core.SkmRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * A legendary weapon. No recipe and no loot table points at these: they come only from admins
 * (/legendary give) or from an admin-run event (see LegendaryManager).
 */
public class LegendaryWeapon extends SwordItem {
    /** No repair material: only Mending or an anvil with another copy can fix one. */
    public static final Tier TIER = new Tier() {
        @Override public int getUses() { return 4000; }
        @Override public float getSpeed() { return 10.0F; }
        @Override public float getAttackDamageBonus() { return 0.0F; }
        @Override public TagKey<Block> getIncorrectBlocksForDrops() { return BlockTags.INCORRECT_FOR_NETHERITE_TOOL; }
        @Override public int getEnchantmentValue() { return 15; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }
    };

    public final Legend legend;

    public LegendaryWeapon(Legend legend) {
        // createAttributes adds 1 (base hand damage) + tier bonus (0) to the value given.
        super(TIER, new Properties().fireResistant().rarity(Rarity.EPIC).stacksTo(1)
                .attributes(SwordItem.createAttributes(TIER, legend.damage - 1, legend.speed - 4.0F)));
        this.legend = legend;
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack))
                .withStyle(s -> s.withColor(TextColor.fromRgb(legend.color)).withBold(true));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            // Item cooldowns reset on relog/death, so the real cooldown is kept in the player's saved data too.
            String key = "skm4core_cd_" + legend.key;
            long now = sp.serverLevel().getGameTime();
            long readyAt = sp.getPersistentData().getLong(key);
            if (readyAt > now && readyAt - now <= legend.cooldownTicks) {
                player.getCooldowns().addCooldown(this, (int) (readyAt - now));
                return InteractionResultHolder.fail(stack);
            }
            if (Abilities.activate(legend, (ServerLevel) level, sp)) {
                player.getCooldowns().addCooldown(this, legend.cooldownTicks);
                sp.getPersistentData().putLong(key, now + legend.cooldownTicks);
                stack.hurtAndBreak(4, player, LivingEntity.getSlotForHand(hand));
            } else {
                return InteractionResultHolder.fail(stack);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!attacker.level().isClientSide) Abilities.onHit(legend, target, attacker);
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        // A copy made with vanilla /give or the creative menu gets its serial on first tick.
        if (!level.isClientSide && entity instanceof ServerPlayer sp && !stack.has(SkmRegistry.LEGEND_INFO.get())) {
            LegendaryManager.stamp(sp.server, stack, sp.getGameProfile().getName(), "Granted by an admin");
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        String base = "item.skm4core." + legend.key;
        lines.add(Component.translatable(base + ".lore").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        lines.add(Component.empty());
        lines.add(Component.translatable("tooltip.skm4core.passive").withStyle(ChatFormatting.GRAY)
                .append(Component.translatable(base + ".passive").withStyle(ChatFormatting.WHITE)));
        lines.add(Component.translatable("tooltip.skm4core.ability").withStyle(ChatFormatting.GRAY)
                .append(Component.translatable(base + ".ability").withStyle(ChatFormatting.WHITE)));
        lines.add(Component.translatable("tooltip.skm4core.cooldown", legend.cooldownTicks / 20).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("tooltip.skm4core.mobs_only").withStyle(ChatFormatting.DARK_GRAY));
        LegendInfo info = stack.get(SkmRegistry.LEGEND_INFO.get());
        lines.add(Component.empty());
        if (info != null) {
            String date = new SimpleDateFormat("d MMM yyyy").format(new Date(info.time()));
            lines.add(Component.translatable("tooltip.skm4core.serial", String.format("%03d", info.serial()))
                    .withStyle(s -> s.withColor(TextColor.fromRgb(0xE8C66A))));
            lines.add(Component.translatable("tooltip.skm4core.origin", info.owner(), info.origin(), date)
                    .withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("tooltip.skm4core.unregistered").withStyle(ChatFormatting.GRAY));
        }
    }
}
