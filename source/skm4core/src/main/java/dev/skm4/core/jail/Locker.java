package dev.skm4.core.jail;

import com.mrcrayfish.backpacked.BackpackHelper;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.fml.ModList;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

/**
 * Everything a prisoner carries goes into the guard's locker until they are free: inventory, armour, off-hand,
 * Curios slots (the backpack on their back too) and Backpacked's backpacks. Only the coin wallet stays, so they can
 * pay bail. Their game mode goes from survival to adventure for the same time.
 */
final class Locker {
    private static final boolean CURIOS = ModList.get().isLoaded("curios");
    private static final boolean BACKPACKED = ModList.get().isLoaded("backpacked");

    private Locker() {}

    /** Empties the player. The tag goes into {@link JailData#held}. */
    static CompoundTag take(ServerPlayer player) {
        HolderLookup.Provider reg = player.registryAccess();
        player.closeContainer(); // puts what is on the cursor and in the crafting grid back first
        CompoundTag tag = new CompoundTag();
        ListTag inv = new ListTag();
        Inventory in = player.getInventory();
        for (int i = 0; i < in.getContainerSize(); i++) {
            ItemStack s = in.getItem(i);
            if (s.isEmpty()) continue;
            inv.add(entry(i, s, reg));
            in.setItem(i, ItemStack.EMPTY);
        }
        tag.put("inv", inv);
        if (CURIOS) tag.put("curios", Curios.take(player, reg));
        if (BACKPACKED) tag.put("backpacks", Backpacks.take(player, reg));
        player.containerMenu.broadcastChanges();
        adventure(player, tag);
        return tag;
    }

    /** Survival players can't break or place anything while they are held. Admins in creative stay as they are. */
    static void adventure(ServerPlayer player, CompoundTag tag) {
        if (player.gameMode.getGameModeForPlayer() != GameType.SURVIVAL) return;
        player.setGameMode(GameType.ADVENTURE);
        tag.putString("mode", GameType.SURVIVAL.getName());
    }

    /** Puts everything back where it was. What no longer fits goes into the inventory, or on the ground at their feet. */
    static void giveBack(ServerPlayer player, CompoundTag tag) {
        HolderLookup.Provider reg = player.registryAccess();
        if (tag.contains("mode") && player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE) {
            player.setGameMode(GameType.byName(tag.getString("mode"), GameType.SURVIVAL));
        }
        Inventory in = player.getInventory();
        for (Tag t : tag.getList("inv", Tag.TAG_COMPOUND)) {
            CompoundTag e = (CompoundTag) t;
            ItemStack s = item(e, reg);
            int slot = e.getInt("slot");
            if (slot >= 0 && slot < in.getContainerSize() && in.getItem(slot).isEmpty()) in.setItem(slot, s);
            else hand(player, s);
        }
        if (tag.contains("curios")) {
            ListTag list = tag.getList("curios", Tag.TAG_COMPOUND);
            if (CURIOS) Curios.giveBack(player, list, reg);
            else list.forEach(t -> hand(player, item((CompoundTag) t, reg)));
        }
        if (tag.contains("backpacks")) {
            ListTag list = tag.getList("backpacks", Tag.TAG_COMPOUND);
            if (BACKPACKED) Backpacks.giveBack(player, list, reg);
            else list.forEach(t -> hand(player, item((CompoundTag) t, reg)));
        }
        player.containerMenu.broadcastChanges();
    }

    private static void hand(ServerPlayer player, ItemStack s) {
        if (!s.isEmpty() && !player.getInventory().add(s)) player.drop(s, false);
    }

    private static CompoundTag entry(int slot, ItemStack s, HolderLookup.Provider reg) {
        CompoundTag t = new CompoundTag();
        t.putInt("slot", slot);
        t.put("item", s.save(reg));
        return t;
    }

    private static ItemStack item(CompoundTag e, HolderLookup.Provider reg) {
        return ItemStack.parse(reg, e.getCompound("item")).orElse(ItemStack.EMPTY);
    }

    /** Apart, so Curios' classes are only loaded when it is there. */
    private static final class Curios {
        static ListTag take(ServerPlayer player, HolderLookup.Provider reg) {
            ListTag out = new ListTag();
            CuriosApi.getCuriosInventory(player).ifPresent(h -> h.getCurios().forEach((id, slots) -> {
                if (id.equals("wallet")) return; // bail is paid from it
                take(out, id, false, slots.getStacks(), reg);
                take(out, id, true, slots.getCosmeticStacks(), reg);
            }));
            return out;
        }

        private static void take(ListTag out, String id, boolean cosmetic, IDynamicStackHandler stacks, HolderLookup.Provider reg) {
            for (int i = 0; i < stacks.getSlots(); i++) {
                ItemStack s = stacks.getStackInSlot(i);
                if (s.isEmpty()) continue;
                CompoundTag t = entry(i, s, reg);
                t.putString("id", id);
                t.putBoolean("cosmetic", cosmetic);
                out.add(t);
                stacks.setStackInSlot(i, ItemStack.EMPTY);
            }
        }

        static void giveBack(ServerPlayer player, ListTag list, HolderLookup.Provider reg) {
            var handler = CuriosApi.getCuriosInventory(player);
            for (Tag t : list) {
                CompoundTag e = (CompoundTag) t;
                ItemStack s = item(e, reg);
                var slots = handler.flatMap(h -> h.getStacksHandler(e.getString("id")));
                IDynamicStackHandler stacks = slots.map(h -> e.getBoolean("cosmetic") ? h.getCosmeticStacks() : h.getStacks()).orElse(null);
                int i = e.getInt("slot");
                if (stacks != null && i < stacks.getSlots() && stacks.getStackInSlot(i).isEmpty()) stacks.setStackInSlot(i, s);
                else hand(player, s);
            }
        }
    }

    /** Apart, so Backpacked's classes are only loaded when it is there. */
    private static final class Backpacks {
        static ListTag take(ServerPlayer player, HolderLookup.Provider reg) {
            ListTag out = new ListTag();
            int n = BackpackHelper.getBackpacks(player).size();
            for (int i = 0; i < n; i++) {
                ItemStack s = BackpackHelper.getBackpackStack(player, i);
                if (s.isEmpty()) continue;
                ItemStack copy = s.copy();
                if (BackpackHelper.setBackpackStack(player, ItemStack.EMPTY, i)) out.add(entry(i, copy, reg));
            }
            return out;
        }

        static void giveBack(ServerPlayer player, ListTag list, HolderLookup.Provider reg) {
            for (Tag t : list) {
                CompoundTag e = (CompoundTag) t;
                ItemStack s = item(e, reg);
                int i = e.getInt("slot");
                if (!(BackpackHelper.getBackpackStack(player, i).isEmpty() && BackpackHelper.setBackpackStack(player, s, i))) hand(player, s);
            }
        }
    }
}
