package dev.skm4.flags;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.List;

/** One item for each kind. How it looks is on the item itself; without that it is a plain one. */
public final class FlagItem extends Item {
    public final Kind kind;

    FlagItem(Kind kind, Properties p) { super(p); this.kind = kind; }

    public static Spec spec(ItemStack s) {
        Spec x = s.get(SKM4Flags.LOOK.get());
        Kind k = ((FlagItem) s.getItem()).kind;
        return x != null && x.kind() == k ? x : Presets.plain(k);
    }

    public static ItemStack of(Spec s) {
        ItemStack i = new ItemStack(SKM4Flags.PIECES.get(s.kind()).get());
        // Plain ones stay without it, so that they stack with new ones.
        if (!s.equals(Presets.plain(s.kind()))) i.set(SKM4Flags.LOOK.get(), s);
        return i;
    }

    public static ItemStack named(Spec s, String set) {
        ItemStack i = of(s);
        i.set(DataComponents.ITEM_NAME, Component.translatable("item.skm4flags." + s.kind().item).append(" (" + set + ")"));
        return i;
    }

    /** Before the block gets the click, or a chest would open and a door would swing. */
    @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext c) {
        if (c.getPlayer() == null) return InteractionResult.PASS;
        if (c.getPlayer() instanceof ServerPlayer p) Placing.click(p, stack, c);
        return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack s = player.getItemInHand(hand);
        if (level.isClientSide && FMLEnvironment.dist.isClient()) dev.skm4.flags.client.Hands.open(hand);
        return InteractionResultHolder.sidedSuccess(s, level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack s, TooltipContext c, List<Component> l, TooltipFlag f) {
        Spec x = spec(s);
        if (!x.text().isBlank()) l.add(Component.literal("\"" + (x.text().length() > 40 ? x.text().substring(0, 40) + "..." : x.text()) + "\"").withStyle(ChatFormatting.GOLD));
        for (String k : kind.line ? new String[] {"line", "corner", "air", "take"} : new String[] {"piece", "middle", "air", "take"}) l.add(Component.translatable("tip.skm4flags." + k).withStyle(ChatFormatting.GRAY));
    }
}
