package dev.skm4.sound;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The settings of one device. {@link Zones} has a copy of them, so that a speaker in unloaded land still counts. */
public final class DeviceEntity extends BlockEntity {
    private String zone = "";
    private int volume = 100;

    public DeviceEntity(BlockPos at, BlockState s) { super(SKM4Sound.DEVICE.get(), at, s); }

    Kind kind() { return ((DeviceBlock) getBlockState().getBlock()).kind; }
    boolean on() { return getBlockState().getValue(DeviceBlock.LIT); }
    String zone() { return zone; }
    int volume() { return volume; }
    void zone(String z) { zone = z; note(); }
    void volume(int v) { volume = Mth.clamp(v, 0, 100); note(); }

    /** Tells the server's list about every change, also after /setblock with settings. */
    void note() {
        if (!(level instanceof ServerLevel l)) return;
        Zones z = Zones.of(l.getServer());
        Zones.Zone q = z.or(zone);
        zone = q.name;
        z.put(GlobalPos.of(l.dimension(), worldPosition), new Zones.Device(kind(), q.id, volume, on()));
        setChanged();
    }
    @Override public void onLoad() { super.onLoad(); note(); }

    @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) { super.saveAdditional(t, r); t.putString("zone", zone); t.putInt("volume", volume); }
    @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
        super.loadAdditional(t, r);
        zone = t.getString("zone");
        volume = t.contains("volume") ? Mth.clamp(t.getInt("volume"), 0, 100) : 100;
        note();
    }
    @Override protected void applyImplicitComponents(DataComponentInput in) { super.applyImplicitComponents(in); zone = in.getOrDefault(SKM4Sound.ZONE.get(), zone); note(); }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder b) { super.collectImplicitComponents(b); if (!zone.isEmpty()) b.set(SKM4Sound.ZONE.get(), zone); }
    @Override public void removeComponentsFromTag(CompoundTag t) { t.remove("zone"); }
}
