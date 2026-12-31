package dev.skm4.sound;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** All zones and devices of the server, also those in land that is not loaded, and the names of the staff. Main thread only. */
public final class Zones extends SavedData {
    static final int LONGEST = 24, MOST = 16, ALL = -1;

    /** Volumes in percent; range: how many blocks away its speakers can be heard. The number stays the same for good: saved devices and running sounds carry it. */
    public static final class Zone { final int id; final String name; int mic = 100, music = 60, range; Zone(int id, String name) { this.id = id; this.name = name; range = name.equals("Arena") ? 64 : 36; } }
    record Device(Kind kind, int zone, int volume, boolean on) {}

    final Map<Integer, Zone> zones = new LinkedHashMap<>();
    final Map<GlobalPos, Device> devices = new LinkedHashMap<>();
    final Map<UUID, String> allowed = new LinkedHashMap<>();
    /** /sound off: every microphone and song is silent, voices work as without this mod. */
    boolean off;
    /** /sound microphones staff: only staff may talk through the speakers. */
    boolean staffOnly;
    private boolean changed;

    Zones() { for (String n : List.of("Arena", "Dewan", "School")) add(n); }

    static Zones of(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(Zones::new, Zones::load), "skm4sound"); }

    Zone add(String name) {
        Zone z = find(name);
        if (z != null) return z;
        int id = 0;
        while (zones.containsKey(id)) id++;
        zones.put(id, z = new Zone(id, name));
        touch();
        return z;
    }
    Zone find(String name) { for (Zone z : zones.values()) if (z.name.equalsIgnoreCase(name)) return z; return null; }
    /** The zone with this name, or the first one. */
    Zone or(String name) { Zone z = name == null ? null : find(name); return z != null ? z : zones.values().iterator().next(); }

    void put(GlobalPos at, Device d) { if (!d.equals(devices.put(at, d))) touch(); }
    void remove(GlobalPos at) { if (devices.remove(at) != null) touch(); }
    void touch() { changed = true; setDirty(); }

    /** Does this player stand within this part of the range of a speaker of this zone (or of any, {@link #ALL}), or so many blocks further away? A zone with silent microphones does not count for part < 1. */
    boolean hears(ServerPlayer p, int zone, double part, double more) {
        for (var e : devices.entrySet()) {
            Device d = e.getValue();
            Zone z = d.kind == Kind.SPEAKER && d.volume > 0 && (zone == ALL || d.zone == zone) ? zones.get(d.zone) : null;
            if (z != null && (part == 1 || z.mic > 0) && e.getKey().dimension() == p.level().dimension() && e.getKey().pos().closerToCenterThan(p.position(), z.range * part + more)) return true;
        }
        return false;
    }

    private Net.Plan plan() {
        List<Net.ZoneInfo> z = new ArrayList<>();
        for (Zone q : zones.values()) z.add(new Net.ZoneInfo(q.id, q.name, q.mic, q.music, q.range));
        List<Net.Speaker> s = new ArrayList<>();
        devices.forEach((at, d) -> { if (d.kind == Kind.SPEAKER && d.volume > 0) s.add(new Net.Speaker(at.dimension().location(), at.pos(), d.zone, d.volume)); });
        return new Net.Plan(z, s);
    }

    static void greet(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, of(p.server).plan());
        boolean may = Rules.may(p);
        Rules.told.put(p.getUUID(), may);
        PacketDistributor.sendToPlayer(p, new Net.Staff(may));
    }

    static void tick(MinecraftServer s) {
        if (s.getTickCount() % 10 != 0) return;
        Zones z = of(s);
        if (z.changed) { z.changed = false; PacketDistributor.sendToAllPlayers(z.plan()); }
        for (ServerPlayer p : s.getPlayerList().getPlayers()) {
            boolean may = Rules.may(p);
            if (!Boolean.valueOf(may).equals(Rules.told.put(p.getUUID(), may))) PacketDistributor.sendToPlayer(p, new Net.Staff(may));
        }
    }

    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        ListTag zs = new ListTag(), ds = new ListTag(), as = new ListTag();
        for (Zone z : zones.values()) { CompoundTag c = new CompoundTag(); c.putInt("id", z.id); c.putString("name", z.name); c.putInt("mic", z.mic); c.putInt("music", z.music); c.putInt("range", z.range); zs.add(c); }
        devices.forEach((at, d) -> { CompoundTag c = new CompoundTag(); c.putString("dim", at.dimension().location().toString()); c.putLong("pos", at.pos().asLong()); c.putString("kind", d.kind.name()); c.putInt("zone", d.zone); c.putInt("volume", d.volume); c.putBoolean("on", d.on); ds.add(c); });
        allowed.forEach((id, n) -> { CompoundTag c = new CompoundTag(); c.putUUID("id", id); c.putString("name", n); as.add(c); });
        t.put("zones", zs); t.put("devices", ds); t.put("allowed", as); t.putBoolean("off", off); t.putBoolean("staffOnly", staffOnly);
        return t;
    }
    private static Zones load(CompoundTag t, HolderLookup.Provider r) {
        Zones z = new Zones();
        ListTag zs = t.getList("zones", Tag.TAG_COMPOUND);
        if (!zs.isEmpty()) z.zones.clear();
        for (Tag q : zs) { CompoundTag c = (CompoundTag) q; Zone n = new Zone(c.getInt("id"), c.getString("name")); n.mic = c.getInt("mic"); n.music = c.getInt("music"); if (c.contains("range")) n.range = c.getInt("range"); z.zones.put(n.id, n); }
        for (Tag q : t.getList("devices", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) q;
            ResourceLocation dim = ResourceLocation.tryParse(c.getString("dim"));
            if (dim == null) continue;
            try { z.devices.put(GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(c.getLong("pos"))), new Device(Kind.valueOf(c.getString("kind")), c.getInt("zone"), c.getInt("volume"), c.getBoolean("on"))); }
            catch (IllegalArgumentException x) { SKM4Sound.LOG.warn("[SKM4 sound] A saved device is not readable: {}", c); }
        }
        for (Tag q : t.getList("allowed", Tag.TAG_COMPOUND)) { CompoundTag c = (CompoundTag) q; z.allowed.put(c.getUUID("id"), c.getString("name")); }
        z.off = t.getBoolean("off"); z.staffOnly = t.getBoolean("staffOnly");
        return z;
    }
}
