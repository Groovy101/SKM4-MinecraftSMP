package dev.skm4.sound;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** A device in the hand. Sneak and right-click a placed device to pair it: it then belongs to the same zone. */
public final class DeviceItem extends BlockItem {
    DeviceItem(Block b) { super(b, new Properties().rarity(Rarity.UNCOMMON).fireResistant()); }

    @Override public InteractionResult useOn(UseOnContext c) {
        if (c.getPlayer() instanceof ServerPlayer p && !Rules.may(p)) { p.displayClientMessage(Net.msg("staff"), true); p.inventoryMenu.sendAllDataToRemote(); return InteractionResult.FAIL; }
        return pair(c) ? InteractionResult.sidedSuccess(c.getLevel().isClientSide) : super.useOn(c);
    }

    /** Sneaking at a device: the item takes over its zone. The PA device has none, it talks to all. */
    static boolean pair(UseOnContext c) {
        if (c.getPlayer() == null || !c.getPlayer().isSecondaryUseActive() || !(c.getLevel().getBlockEntity(c.getClickedPos()) instanceof DeviceEntity d) || d.kind() == Kind.PA) return false;
        if (c.getPlayer() instanceof ServerPlayer p) { c.getItemInHand().set(SKM4Sound.ZONE.get(), d.zone()); p.displayClientMessage(Net.msg("paired", d.zone()), true); }
        return true;
    }

    @Override public void appendHoverText(ItemStack s, TooltipContext c, List<Component> lines, TooltipFlag f) {
        super.appendHoverText(s, c, lines, f);
        if (getBlock() != SKM4Sound.PA.get()) zone(s, lines);
        lines.add(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.DARK_GRAY));
    }
    static void zone(ItemStack s, List<Component> lines) {
        String z = s.get(SKM4Sound.ZONE.get());
        lines.add((z == null ? Net.msg("unpaired") : Net.msg("zone", z)).withStyle(z == null ? ChatFormatting.GRAY : ChatFormatting.GOLD));
    }
}
