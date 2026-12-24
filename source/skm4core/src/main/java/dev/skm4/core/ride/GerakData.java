package dev.skm4.core.ride;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** World data for Gerak: the admin stops, and which overworld cells each player has explored (for map rides). */
public class GerakData extends SavedData {
    public static final String NAME = "skm4core_gerak";

    public record Stop(String name, double x, double y, double z, float yaw) {}

    /** By lower-case name, in the order they were added. */
    public final Map<String, Stop> stops = new LinkedHashMap<>();
    public final Map<UUID, LongOpenHashSet> explored = new HashMap<>();

    public static SavedData.Factory<GerakData> factory() {
        return new SavedData.Factory<>(GerakData::new, GerakData::load, null);
    }

    public static GerakData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), NAME);
    }

    public static GerakData load(CompoundTag tag, HolderLookup.Provider provider) {
        GerakData d = new GerakData();
        ListTag list = tag.getList("stops", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag s = list.getCompound(i);
            Stop stop = new Stop(s.getString("name"), s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), s.getFloat("yaw"));
            d.stops.put(stop.name().toLowerCase(java.util.Locale.ROOT), stop);
        }
        CompoundTag ex = tag.getCompound("explored");
        for (String k : ex.getAllKeys()) {
            try {
                d.explored.put(UUID.fromString(k), new LongOpenHashSet(ex.getLongArray(k)));
            } catch (IllegalArgumentException ignored) {}
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (Stop stop : stops.values()) {
            CompoundTag s = new CompoundTag();
            s.putString("name", stop.name());
            s.putDouble("x", stop.x());
            s.putDouble("y", stop.y());
            s.putDouble("z", stop.z());
            s.putFloat("yaw", stop.yaw());
            list.add(s);
        }
        tag.put("stops", list);
        CompoundTag ex = new CompoundTag();
        explored.forEach((id, cells) -> ex.putLongArray(id.toString(), cells.toLongArray()));
        tag.put("explored", ex);
        return tag;
    }

    static long cell(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xFFFFFFFFL);
    }

    /** Marks the cells around (x, z) as explored by the player; true if any was new. */
    boolean explore(UUID player, double x, double z, int size, int radius) {
        LongOpenHashSet cells = explored.computeIfAbsent(player, k -> new LongOpenHashSet());
        int cx = Math.floorDiv((int) Math.floor(x), size), cz = Math.floorDiv((int) Math.floor(z), size);
        boolean added = false;
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) added |= cells.add(cell(cx + dx, cz + dz));
        if (added) setDirty();
        return added;
    }

    boolean hasExplored(UUID player, double x, double z, int size) {
        LongOpenHashSet cells = explored.get(player);
        return cells != null && cells.contains(cell(Math.floorDiv((int) Math.floor(x), size), Math.floorDiv((int) Math.floor(z), size)));
    }
}
