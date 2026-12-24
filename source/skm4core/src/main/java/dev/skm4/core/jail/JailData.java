package dev.skm4.core.jail;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** World data: the cell, who sits in it, how often each player was arrested, and bail money waiting for its owner. */
public class JailData extends SavedData {
    private static final String NAME = "skm4core_jail";

    /** A place to send a player to. */
    public record Spot(ResourceKey<Level> level, Vec3 pos, float yaw) {
        static Spot of(Entity e) {
            return new Spot(e.level().dimension(), e.position(), e.getYRot());
        }

        void send(ServerPlayer player) {
            ServerLevel to = player.server.getLevel(level);
            if (to == null) to = player.server.overworld();
            player.stopRiding();
            sending = true;
            try {
                player.teleportTo(to, pos.x, pos.y, pos.z, yaw, 0);
            } finally {
                sending = false;
            }
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
        }

        private CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("level", level.location().toString());
            t.putDouble("x", pos.x);
            t.putDouble("y", pos.y);
            t.putDouble("z", pos.z);
            t.putFloat("yaw", yaw);
            return t;
        }

        private static Spot load(CompoundTag t) {
            return new Spot(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("level"))),
                    new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z")), t.getFloat("yaw"));
        }
    }

    public static final class Prisoner {
        String name = "", victimName = "";
        /** Null when an admin put them in. */
        UUID victim;
        /** Counts down only while they are online. */
        int ticks;
        long bail;
        Spot back;
        /** Shows the bail window when it reaches 0; not saved, so it also opens after a relog. */
        int windowIn = 40;
    }

    /** How often, and when last (milliseconds). */
    public record Arrests(int count, long last) {}

    /** True while the jail itself moves a player; every other teleport of a held player is refused. */
    static boolean sending;

    Spot cell;
    final Map<UUID, Prisoner> prisoners = new HashMap<>();
    final Map<UUID, Arrests> arrests = new HashMap<>();
    /** Bail shares for victims who were offline or had no room. */
    final Map<UUID, Long> owed = new HashMap<>();
    /** Released while offline: where they go when they join. */
    final Map<UUID, Spot> released = new HashMap<>();
    /** What was taken from each prisoner ({@link Locker}), until they are out and online. */
    final Map<UUID, CompoundTag> held = new HashMap<>();

    public static boolean noCell(MinecraftServer server) {
        return get(server).cell == null;
    }

    private static MinecraftServer cachedServer;
    private static JailData cached;

    /** Asked every tick and on every hit: the storage hands out the same object for a server's whole run, so keep it. */
    public static JailData get(MinecraftServer server) {
        if (server != cachedServer || cached == null) {
            cached = server.overworld().getDataStorage().computeIfAbsent(new Factory<>(JailData::new, JailData::load, null), NAME);
            cachedServer = server;
        }
        return cached;
    }

    private static JailData load(CompoundTag tag, HolderLookup.Provider provider) {
        JailData d = new JailData();
        if (tag.contains("cell")) d.cell = Spot.load(tag.getCompound("cell"));
        read(tag, "prisoners", d.prisoners, t -> {
            Prisoner p = new Prisoner();
            p.name = t.getString("name");
            p.victimName = t.getString("victimName");
            if (t.hasUUID("victim")) p.victim = t.getUUID("victim");
            p.ticks = t.getInt("ticks");
            p.bail = t.getLong("bail");
            p.back = Spot.load(t.getCompound("back"));
            return p;
        });
        read(tag, "arrests", d.arrests, t -> new Arrests(t.getInt("count"), t.getLong("last")));
        read(tag, "owed", d.owed, t -> t.getLong("amount"));
        read(tag, "released", d.released, Spot::load);
        read(tag, "held", d.held, t -> t);
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        if (cell != null) tag.put("cell", cell.save());
        write(tag, "prisoners", prisoners, p -> {
            CompoundTag t = new CompoundTag();
            t.putString("name", p.name);
            t.putString("victimName", p.victimName);
            if (p.victim != null) t.putUUID("victim", p.victim);
            t.putInt("ticks", p.ticks);
            t.putLong("bail", p.bail);
            t.put("back", p.back.save());
            return t;
        });
        write(tag, "arrests", arrests, a -> {
            CompoundTag t = new CompoundTag();
            t.putInt("count", a.count());
            t.putLong("last", a.last());
            return t;
        });
        write(tag, "owed", owed, n -> {
            CompoundTag t = new CompoundTag();
            t.putLong("amount", n);
            return t;
        });
        write(tag, "released", released, Spot::save);
        write(tag, "held", held, t -> t);
        return tag;
    }

    private static <T> void read(CompoundTag tag, String key, Map<UUID, T> into, Function<CompoundTag, T> reader) {
        CompoundTag all = tag.getCompound(key);
        for (String id : all.getAllKeys()) into.put(UUID.fromString(id), reader.apply(all.getCompound(id)));
    }

    private static <T> void write(CompoundTag tag, String key, Map<UUID, T> from, Function<T, CompoundTag> writer) {
        CompoundTag all = new CompoundTag();
        from.forEach((id, value) -> all.put(id.toString(), writer.apply(value)));
        tag.put(key, all);
    }
}
