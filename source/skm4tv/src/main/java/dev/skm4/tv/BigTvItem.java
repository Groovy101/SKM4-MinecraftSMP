package dev.skm4.tv;

import net.minecraft.ChatFormatting;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;

/** Says why the big TV does not go there. */
public final class BigTvItem extends BlockItem {
    public BigTvItem(BigTvBlock b, Properties p) { super(b, p); }

    @Override public InteractionResult place(BlockPlaceContext c) {
        InteractionResult r = super.place(c);
        if (r == InteractionResult.FAIL && c.getPlayer() != null && c.canPlace()) c.getPlayer().displayClientMessage(Net.msg("no_room").withStyle(ChatFormatting.RED), true);
        return r;
    }
}
