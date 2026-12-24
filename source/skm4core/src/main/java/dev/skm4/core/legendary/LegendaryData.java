package dev.skm4.core.legendary;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** World data: serial counter, running events, winners, and prizes waiting for a free inventory slot. */
public class LegendaryData extends SavedData {
    public static final String NAME = "skm4core_legendary";

    public int nextSerial = 1;
    public final Map<String, Active> active = new LinkedHashMap<>();
    public final List<Winner> winners = new ArrayList<>();
    public final Map<UUID, List<ItemStack>> pending = new HashMap<>();
    /** Event id -> start time (ms) of the last automatic weekly start, so it only fires once per week. */
    public final Map<String, Long> lastScheduled = new HashMap<>();

    public static class Active {
        public long start, end;
        public int drops;
        public final Map<String, Integer> perPlayer = new HashMap<>();
    }

    public record Winner(String event, String reward, String player, int serial, long time) {}

    public static SavedData.Factory<LegendaryData> factory() {
        return new SavedData.Factory<>(LegendaryData::new, LegendaryData::load, null);
    }

    public static LegendaryData load(CompoundTag tag, HolderLookup.Provider provider) {
        LegendaryData d = new LegendaryData();
        d.nextSerial = Math.max(1, tag.getInt("nextSerial"));
        CompoundTag act = tag.getCompound("active");
        for (String id : act.getAllKeys()) {
            CompoundTag a = act.getCompound(id);
            Active x = new Active();
            x.start = a.getLong("start");
            x.end = a.getLong("end");
            x.drops = a.getInt("drops");
            CompoundTag pp = a.getCompound("perPlayer");
            for (String k : pp.getAllKeys()) x.perPlayer.put(k, pp.getInt(k));
            d.active.put(id, x);
        }
        for (Tag t : tag.getList("winners", Tag.TAG_COMPOUND)) {
            CompoundTag w = (CompoundTag) t;
            d.winners.add(new Winner(w.getString("event"), w.getString("reward"), w.getString("player"), w.getInt("serial"), w.getLong("time")));
        }
        CompoundTag pend = tag.getCompound("pending");
        for (String k : pend.getAllKeys()) {
            List<ItemStack> list = new ArrayList<>();
            for (Tag t : pend.getList(k, Tag.TAG_COMPOUND)) {
                ItemStack s = ItemStack.parseOptional(provider, (CompoundTag) t);
                if (!s.isEmpty()) list.add(s);
            }
            if (!list.isEmpty()) d.pending.put(UUID.fromString(k), list);
        }
        CompoundTag ls = tag.getCompound("lastScheduled");
        for (String k : ls.getAllKeys()) d.lastScheduled.put(k, ls.getLong(k));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("nextSerial", nextSerial);
        CompoundTag act = new CompoundTag();
        active.forEach((id, x) -> {
            CompoundTag a = new CompoundTag();
            a.putLong("start", x.start);
            a.putLong("end", x.end);
            a.putInt("drops", x.drops);
            CompoundTag pp = new CompoundTag();
            x.perPlayer.forEach(pp::putInt);
            a.put("perPlayer", pp);
            act.put(id, a);
        });
        tag.put("active", act);
        ListTag ws = new ListTag();
        for (Winner w : winners) {
            CompoundTag c = new CompoundTag();
            c.putString("event", w.event());
            c.putString("reward", w.reward());
            c.putString("player", w.player());
            c.putInt("serial", w.serial());
            c.putLong("time", w.time());
            ws.add(c);
        }
        tag.put("winners", ws);
        CompoundTag pend = new CompoundTag();
        pending.forEach((uuid, list) -> {
            ListTag l = new ListTag();
            for (ItemStack s : list) if (!s.isEmpty()) l.add(s.save(provider));
            pend.put(uuid.toString(), l);
        });
        tag.put("pending", pend);
        CompoundTag ls = new CompoundTag();
        lastScheduled.forEach(ls::putLong);
        tag.put("lastScheduled", ls);
        return tag;
    }
}
