package dev.skm4.peek;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The copy of an item that other players get to see: what it looks like, and nothing else.
 * No names, book pages, shulker contents or enchantment lists, and never more than a few hundred bytes.
 */
public final class ShownItem {
    private static final int MAX_BYTES = 400;
    private static final Set<DataComponentType<?>> LOOKS = Set.of(
            DataComponents.CUSTOM_MODEL_DATA, DataComponents.DYED_COLOR, DataComponents.POTION_CONTENTS, DataComponents.ENCHANTMENT_GLINT_OVERRIDE,
            DataComponents.DAMAGE, DataComponents.MAX_DAMAGE, DataComponents.BANNER_PATTERNS, DataComponents.BASE_COLOR, DataComponents.TRIM,
            DataComponents.FIREWORK_EXPLOSION, DataComponents.CHARGED_PROJECTILES);
    /** What other mods store on their items can be a backpack, a bank balance or a hand of cards. Only what is known to be mere looks goes out. */
    private static final Set<String> FOREIGN_LOOKS = Set.of("lightmanscurrency:model_variant", "lightmanscurrency:ancient_coin_type", "jackpot:chip_color", "jackpot:dart_color",
            "quark:rune_color", "kibe:rune_set", "jewelry:item_model", "jewelry:sockets", "pfm:variant", "pfm:color");

    private ShownItem() {}

    public static ItemStack of(ItemStack stack, RegistryAccess access) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack out = plain(stack);
        for (Map.Entry<DataComponentType<?>, Optional<?>> entry : stack.getComponentsPatch().entrySet()) {
            DataComponentType<?> type = entry.getKey();
            if (entry.getValue().isEmpty()) continue;
            boolean looks = LOOKS.contains(type);
            if (!looks) {
                var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type);
                looks = id != null && !type.isTransient() && FOREIGN_LOOKS.contains(id.toString());
            }
            if (looks) put(out, type, entry.getValue().get());
        }
        if (!out.getComponentsPatch().isEmpty() && !small(out, access)) out = plain(stack);
        if (stack.hasFoil() && !out.hasFoil()) out.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return out;
    }

    private static ItemStack plain(ItemStack stack) {
        return new ItemStack(stack.getItem(), stack.getCount());
    }

    @SuppressWarnings("unchecked")
    private static <T> void put(ItemStack out, DataComponentType<T> type, Object value) {
        out.set(type, (T) value);
    }

    private static boolean small(ItemStack stack, RegistryAccess access) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(256), access, ConnectionType.NEOFORGE);
        try {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, stack);
            return buf.readableBytes() <= MAX_BYTES;
        } catch (RuntimeException e) {
            return false;
        } finally {
            buf.release();
        }
    }
}
