package dev.skm4.core.parcel;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * One of the three solid blocks of the van (nose, middle, tail), so players bump into it, can stand on its roof and hit it.
 * An entity's own box can't turn with it; three squares along the van follow its heading closely enough.
 */
public class VanPart extends PartEntity<HahamoveVan> {
    private static final EntityDimensions SIZE = EntityDimensions.fixed(2.0F, 2.0F);

    public VanPart(HahamoveVan van) {
        super(van);
        this.noPhysics = true;
        this.refreshDimensions();
    }

    @Override public EntityDimensions getDimensions(Pose pose) { return SIZE; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean canBeCollidedWith() { return true; }
    /** Pickable so players can hit the van (and arrows stick in it). */
    @Override public boolean isPickable() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) { return getParent().hurtPart(this, source, amount); }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean is(net.minecraft.world.entity.Entity other) { return this == other || getParent() == other; }
}
