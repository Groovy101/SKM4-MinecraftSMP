package dev.skm4.core.parcel;

import dev.skm4.core.SkmRegistry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;

import java.util.ArrayList;
import java.util.List;

/**
 * The parcel window, opened by clicking the rider. SEND: nine free slots, a receiver and a price. RECEIVE: the nine
 * slots of one parcel, take-only, with "take all" and (for parcels not already on their way back) "return to sender".
 * Everything is decided on the server; the client copy only shows it.
 */
public class ParcelMenu extends AbstractContainerMenu {
    public static final int SEND = 0, RECEIVE = 1;
    /** Window layout, shared with the screen. */
    public static final int WIDTH = 290, HEIGHT = 222, GRID_X = 175, GRID_Y = 30, INV_X = 122, INV_Y = 140;

    /** What the screen shows; filled from the opening packet on the client, by the server on the server. */
    public static final class Info {
        public int mode;
        public int riderId;
        public long price, balance, fee;
        public String otherName = "";
        public boolean returned, canRefuse, blockFilled;
        public int index, total;
        public List<String> names = new ArrayList<>();

        public void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(mode);
            buf.writeVarInt(riderId);
            buf.writeVarLong(price);
            buf.writeVarLong(balance);
            buf.writeVarLong(fee);
            buf.writeUtf(otherName, 64);
            buf.writeBoolean(returned);
            buf.writeBoolean(canRefuse);
            buf.writeBoolean(blockFilled);
            buf.writeVarInt(index);
            buf.writeVarInt(total);
            List<String> some = names.size() > 1000 ? names.subList(0, 1000) : names;
            buf.writeCollection(some, (b, s) -> b.writeUtf(s, 16));
        }

        static Info read(RegistryFriendlyByteBuf buf) {
            Info i = new Info();
            i.mode = buf.readVarInt();
            i.riderId = buf.readVarInt();
            i.price = buf.readVarLong();
            i.balance = buf.readVarLong();
            i.fee = buf.readVarLong();
            i.otherName = buf.readUtf(64);
            i.returned = buf.readBoolean();
            i.canRefuse = buf.readBoolean();
            i.blockFilled = buf.readBoolean();
            i.index = buf.readVarInt();
            i.total = buf.readVarInt();
            i.names = buf.readList(b -> b.readUtf(16));
            return i;
        }
    }

    public final Info info;
    public final Container parcel;
    /** Server: the parcel shown (RECEIVE), and whether the items left the window (SEND, so closing doesn't give them back). */
    int parcelId = -1;
    boolean sent;
    /** RECEIVE: the player pressed "return to sender". */
    boolean refused;
    /** SEND: the player pressed "cancel call" (the fee applies). */
    boolean cancelled;

    /** Client side, from the opening packet. */
    public static ParcelMenu fromNetwork(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        return new ParcelMenu(id, inv, new SimpleContainer(ParcelData.SLOTS), Info.read(buf));
    }

    ParcelMenu(int id, Inventory inv, Container parcel, Info info) {
        super(SkmRegistry.PARCEL_MENU.get(), id);
        this.info = info;
        this.parcel = parcel;
        checkContainerSize(parcel, ParcelData.SLOTS);
        parcel.startOpen(inv.player);
        for (int i = 0; i < ParcelData.SLOTS; i++) {
            addSlot(new Slot(parcel, i, GRID_X + (i % 3) * 18, GRID_Y + (i / 3) * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return info.mode == SEND && allowed(stack, info.blockFilled);
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) addSlot(new Slot(inv, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
        }
        for (int col = 0; col < 9; col++) addSlot(new Slot(inv, col, INV_X + col * 18, INV_Y + 58));
    }

    /** Filled shulker boxes and bundles would carry more than one stack in one slot. */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> FORBIDDEN =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, dev.skm4.core.SKM4Core.id("parcel_forbidden"));

    public static boolean allowed(ItemStack stack, boolean blockFilled) {
        if (!blockFilled) return true;
        // Backpacks and wallets keep their contents elsewhere; they would carry more than one stack too.
        if (stack.is(FORBIDDEN)) return false;
        ItemContainerContents box = stack.get(DataComponents.CONTAINER);
        if (box != null && box.nonEmptyItems().iterator().hasNext()) return false;
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        return bundle == null || bundle.isEmpty();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < ParcelData.SLOTS) {
            if (!moveItemStackTo(stack, ParcelData.SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (info.mode != SEND || !allowed(stack, info.blockFilled)) return ItemStack.EMPTY;
            if (!moveItemStackTo(stack, 0, ParcelData.SLOTS, false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    /** RECEIVE: moves what fits into the player's inventory. */
    void takeAll() {
        for (int i = 0; i < ParcelData.SLOTS; i++) {
            Slot slot = slots.get(i);
            if (!slot.hasItem()) continue;
            ItemStack stack = slot.getItem().copy();
            moveItemStackTo(stack, ParcelData.SLOTS, slots.size(), true);
            slot.set(stack);
        }
        broadcastChanges();
    }

    public boolean parcelEmpty() {
        return parcel.isEmpty();
    }

    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide) return true;
        return player instanceof ServerPlayer sp && HahamoveManager.menuStillValid(sp, this);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        parcel.stopOpen(player);
        if (player instanceof ServerPlayer sp) {
            if (info.mode == SEND && !sent) clearContainer(sp, parcel);
            HahamoveManager.menuClosed(sp, this);
        }
    }

}
