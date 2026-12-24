package dev.skm4.core.ride;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * One of the three solid blocks of the Gerak car (nose, middle, tail), like the Hahamove van's VanPart: players bump into it,
 * can stand on its roof, hit it, and right-click it to get in.
 */
public class GerakPart extends PartEntity<GerakCar> {
    private static final EntityDimensions SIZE = EntityDimensions.fixed(1.85F, 1.9F);

    public GerakPart(GerakCar car) {
        super(car);
        this.noPhysics = true;
        this.refreshDimensions();
    }

    @Override public EntityDimensions getDimensions(Pose pose) { return SIZE; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean canBeCollidedWith() { return true; }
    @Override public boolean isPickable() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean hurt(DamageSource source, float amount) { return getParent().hurtPart(this, source, amount); }
    @Override public InteractionResult interact(Player player, InteractionHand hand) { return getParent().interact(player, hand); }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean is(net.minecraft.world.entity.Entity other) { return this == other || getParent() == other; }
}
