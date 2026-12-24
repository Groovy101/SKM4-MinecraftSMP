package dev.skm4.core.courier;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** World data: which issue each player signed (and when), plus lifetime courier visits. */
public class NewsletterData extends SavedData {
    public static final String NAME = "skm4core_newsletter";

    public record Signature(String issue, String name, long time) {}

    public final Map<UUID, Signature> signed = new HashMap<>();
    public final Map<UUID, Integer> visits = new HashMap<>();

    public static SavedData.Factory<NewsletterData> factory() {
        return new SavedData.Factory<>(NewsletterData::new, NewsletterData::load, null);
    }

    public static NewsletterData load(CompoundTag tag, HolderLookup.Provider provider) {
        NewsletterData d = new NewsletterData();
        CompoundTag s = tag.getCompound("signed");
        for (String k : s.getAllKeys()) {
            CompoundTag e = s.getCompound(k);
            d.signed.put(UUID.fromString(k), new Signature(e.getString("issue"), e.getString("name"), e.getLong("time")));
        }
        CompoundTag v = tag.getCompound("visits");
        for (String k : v.getAllKeys()) d.visits.put(UUID.fromString(k), v.getInt(k));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag s = new CompoundTag();
        signed.forEach((uuid, sig) -> {
            CompoundTag e = new CompoundTag();
            e.putString("issue", sig.issue());
            e.putString("name", sig.name());
            e.putLong("time", sig.time());
            s.put(uuid.toString(), e);
        });
        tag.put("signed", s);
        CompoundTag v = new CompoundTag();
        visits.forEach((uuid, n) -> v.putInt(uuid.toString(), n));
        tag.put("visits", v);
        return tag;
    }

    public boolean hasSigned(UUID player, String issue) {
        Signature sig = signed.get(player);
        return sig != null && sig.issue().equals(issue);
    }
}
