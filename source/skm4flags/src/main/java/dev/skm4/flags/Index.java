package dev.skm4.flags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/** A list of every piece in the world, also in places that are not loaded: for the limits and for the operators. */
public final class Index extends SavedData {
    public record Entry(UUID id, ResourceKey<Level> dim, BlockPos at, UUID owner, String name, String editor, Kind kind, String text, long time) {}

    private final Map<UUID, Entry> all = new LinkedHashMap<>();
    private final Map<UUID, Integer> perPlayer = new HashMap<>();
    private final Map<ResourceKey<Level>, Map<Long, Integer>> perChunk = new HashMap<>();
    /** Pieces in places that were not loaded when an operator removed them. They go when their chunk is loaded. */
    private final Set<UUID> doomed = new HashSet<>();
    private Iterator<Entry> sweep = Collections.emptyIterator();

    public static Index of(MinecraftServer s) {
        return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(Index::new, Index::load), "skm4flags");
    }

    public Collection<Entry> all() { return all.values(); }
    public int count(UUID owner) { return perPlayer.getOrDefault(owner, 0); }
    public int inChunk(ResourceKey<Level> dim, BlockPos at) { return perChunk.getOrDefault(dim, Map.of()).getOrDefault(ChunkPos.asLong(at), 0); }
    public boolean doomed(UUID id) { return doomed.contains(id); }

    public void put(Entry e) {
        Entry old = all.put(e.id, e);
        if (e.equals(old)) return;
        if (old != null) count(old, -1);
        count(e, 1);
        setDirty();
    }

    public void drop(UUID id) {
        Entry old = all.remove(id);
        if (old != null) count(old, -1);
        if (doomed.remove(id) | old != null) setDirty();
    }

    /** Removes a piece without giving the item back, now or as soon as its chunk is loaded. */
    public void doom(MinecraftServer s, Entry e) {
        ServerLevel l = s.getLevel(e.dim);
        if (l != null && l.getEntity(e.id) instanceof Hung h) { h.discard(); return; }
        drop(e.id);
        doomed.add(e.id);
        setDirty();
    }

    private void count(Entry e, int by) {
        if (e.owner != null) perPlayer.merge(e.owner, by, (a, b) -> a + b == 0 ? null : a + b);
        perChunk.computeIfAbsent(e.dim, k -> new HashMap<>()).merge(ChunkPos.asLong(e.at), by, (a, b) -> a + b == 0 ? null : a + b);
    }

    /** After a crash an entry may be left whose piece never got saved. A few are checked at a time, and only where the chunk is loaded. */
    void tick(MinecraftServer s) {
        if (!sweep.hasNext()) sweep = new ArrayList<>(all.values()).iterator();
        for (int i = 0; i < 20 && sweep.hasNext(); i++) {
            Entry e = sweep.next();
            ServerLevel l = s.getLevel(e.dim);
            if (l != null && all.containsKey(e.id) && l.areEntitiesLoaded(ChunkPos.asLong(e.at)) && l.isPositionEntityTicking(e.at) && l.getEntity(e.id) == null) drop(e.id);
        }
    }

    private static Index load(CompoundTag t, HolderLookup.Provider p) {
        Index x = new Index();
        for (Tag g : t.getList("pieces", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) g;
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("dim"));
            if (dim == null) continue;
            Kind k = Arrays.stream(Kind.ALL).filter(v -> v.getSerializedName().equals(c.getString("kind"))).findFirst().orElse(Kind.BUNTING);
            Entry e = new Entry(c.getUUID("id"), ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(c.getLong("at")), c.hasUUID("owner") ? c.getUUID("owner") : null, c.getString("name"), c.getString("editor"), k, c.getString("text"), c.getLong("time"));
            x.all.put(e.id, e);
            x.count(e, 1);
        }
        for (Tag g : t.getList("doomed", Tag.TAG_INT_ARRAY)) x.doomed.add(net.minecraft.nbt.NbtUtils.loadUUID(g));
        return x;
    }

    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
        ListTag l = new ListTag();
        for (Entry e : all.values()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("id", e.id);
            c.putString("dim", e.dim.location().toString());
            c.putLong("at", e.at.asLong());
            if (e.owner != null) c.putUUID("owner", e.owner);
            c.putString("name", e.name);
            c.putString("editor", e.editor);
            c.putString("kind", e.kind.getSerializedName());
            c.putString("text", e.text);
            c.putLong("time", e.time);
            l.add(c);
        }
        t.put("pieces", l);
        ListTag d = new ListTag();
        for (UUID u : doomed) d.add(net.minecraft.nbt.NbtUtils.createUUID(u));
        t.put("doomed", d);
        return t;
    }
}
