package dev.skm4.peek.mixin;

import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Where a row of a list is right now, drawn or not. */
@Mixin(AbstractSelectionList.class)
public interface ListRows {
    @Invoker("getRowTop")
    int skm4peek$top(int row);
}
