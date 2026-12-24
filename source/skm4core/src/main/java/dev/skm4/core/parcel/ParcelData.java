package dev.skm4.core.parcel;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Parcels on their way, every player who ever joined (to send to people who are offline), and news for senders. Saved as skm4core_parcels. */
public final class ParcelData extends SavedData {
    static final String NAME = "skm4core_parcels";
    public static final int SLOTS = 9;

    public static final class Parcel {
        public int id;
        public UUID from, to;
        public String fromName = "", toName = "";
        /** Always SLOTS long; empty stacks for free slots. */
        public final List<ItemStack> items = new ArrayList<>();
        /** Real time in ms. */
        public long sentAt, readyAt;
        /** On its way back to the sender (refused, or nobody collected it in time). Never goes back again. */
        public boolean returned;

        Parcel() {
            for (int i = 0; i < SLOTS; i++) items.add(ItemStack.EMPTY);
        }

        /** Who gets it now. */
        public UUID holder() {
            return returned ? from : to;
        }

        public boolean isEmpty() {
            return items.stream().allMatch(ItemStack::isEmpty);
        }

        public int stacks() {
            return (int) items.stream().filter(s -> !s.isEmpty()).count();
        }
    }

    public int nextId = 1;
    public final Map<Integer, Parcel> parcels = new LinkedHashMap<>();
    /** uuid -> last known name. */
    public final Map<UUID, String> known = new HashMap<>();
    /** Messages for players who were offline when they happened. */
    public final Map<UUID, List<String>> notices = new HashMap<>();
    /** Refunds in sen that could not be paid yet (offline, or a full wallet). */
    public final Map<UUID, Long> refunds = new HashMap<>();

    public static ParcelData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(ParcelData::new, ParcelData::load, null), NAME);
    }

    public Parcel create(UUID from, String fromName, UUID to, String toName, List<ItemStack> items, long readyAt) {
        Parcel p = new Parcel();
        p.id = nextId++;
        p.from = from;
        p.fromName = fromName;
        p.to = to;
        p.toName = toName;
        for (int i = 0; i < SLOTS && i < items.size(); i++) p.items.set(i, items.get(i).copy());
        p.sentAt = System.currentTimeMillis();
        p.readyAt = readyAt;
        parcels.put(p.id, p);
        setDirty();
        return p;
    }

    public void notice(UUID player, String text) {
        List<String> list = notices.computeIfAbsent(player, k -> new ArrayList<>());
        if (list.size() < 50) list.add(text);
        setDirty();
    }

    private static ParcelData load(CompoundTag tag, HolderLookup.Provider provider) {
        ParcelData d = new ParcelData();
        d.nextId = Math.max(1, tag.getInt("nextId"));
        for (Tag t : tag.getList("parcels", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Parcel p = new Parcel();
            p.id = c.getInt("id");
            p.from = c.getUUID("from");
            p.to = c.getUUID("to");
            p.fromName = c.getString("fromName");
            p.toName = c.getString("toName");
            p.sentAt = c.getLong("sentAt");
            p.readyAt = c.getLong("readyAt");
            p.returned = c.getBoolean("returned");
            ListTag items = c.getList("items", Tag.TAG_COMPOUND);
            for (int i = 0; i < items.size(); i++) {
                CompoundTag it = items.getCompound(i);
                int slot = it.getInt("slot");
                if (slot >= 0 && slot < SLOTS) p.items.set(slot, ItemStack.parseOptional(provider, it.getCompound("stack")));
            }
            d.parcels.put(p.id, p);
            d.nextId = Math.max(d.nextId, p.id + 1);
        }
        CompoundTag known = tag.getCompound("known");
        for (String k : known.getAllKeys()) d.known.put(UUID.fromString(k), known.getString(k));
        CompoundTag notices = tag.getCompound("notices");
        for (String k : notices.getAllKeys()) {
            List<String> list = new ArrayList<>();
            for (Tag t : notices.getList(k, Tag.TAG_STRING)) list.add(t.getAsString());
            d.notices.put(UUID.fromString(k), list);
        }
        CompoundTag refunds = tag.getCompound("refunds");
        for (String k : refunds.getAllKeys()) d.refunds.put(UUID.fromString(k), refunds.getLong(k));
        return d;
    }

    /** Writes the parcel file now: player files are saved on logout, so the two must not drift apart in a crash. */
    public static void saveNow(MinecraftServer server) {
        ParcelData d = get(server);
        if (d.isDirty()) server.overworld().getDataStorage().save();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("nextId", nextId);
        ListTag list = new ListTag();
        for (Parcel p : parcels.values()) {
            CompoundTag c = new CompoundTag();
            c.putInt("id", p.id);
            c.putUUID("from", p.from);
            c.putUUID("to", p.to);
            c.putString("fromName", p.fromName);
            c.putString("toName", p.toName);
            c.putLong("sentAt", p.sentAt);
            c.putLong("readyAt", p.readyAt);
            c.putBoolean("returned", p.returned);
            ListTag items = new ListTag();
            for (int i = 0; i < SLOTS; i++) {
                ItemStack s = p.items.get(i);
                if (s.isEmpty()) continue;
                CompoundTag it = new CompoundTag();
                it.putInt("slot", i);
                it.put("stack", s.save(provider));
                items.add(it);
            }
            c.put("items", items);
            list.add(c);
        }
        tag.put("parcels", list);
        CompoundTag known = new CompoundTag();
        this.known.forEach((k, v) -> known.putString(k.toString(), v));
        tag.put("known", known);
        CompoundTag notices = new CompoundTag();
        this.notices.forEach((k, v) -> {
            ListTag l = new ListTag();
            v.forEach(s -> l.add(StringTag.valueOf(s)));
            notices.put(k.toString(), l);
        });
        tag.put("notices", notices);
        CompoundTag refunds = new CompoundTag();
        this.refunds.forEach((k, v) -> refunds.putLong(k.toString(), v));
        tag.put("refunds", refunds);
        return tag;
    }
}
