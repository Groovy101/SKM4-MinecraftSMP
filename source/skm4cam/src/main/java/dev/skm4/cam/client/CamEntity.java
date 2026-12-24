package dev.skm4.cam.client;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/** What the game looks through. It is never added to the world, so nothing but this client knows it exists. */
final class CamEntity extends Entity {
    private static final double SPEED = 0.5, FAST = 1.5;
    private EntityDimensions size;
    private Vec3 velocity = Vec3.ZERO;

    CamEntity(LocalPlayer body) {
        super(EntityType.MARKER, body.level());
        noPhysics = true;
        // Same eyes as the body, so the view doesn't jump when you leave it.
        size = body.getDimensions(body.getPose());
        refreshDimensions();
        moveTo(body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot());
        setOldPosAndRot();
    }

    /** One tick of flying, through walls. Returns false at the edge of the chunks the server sends. */
    boolean fly(float right, float up, float forward, boolean fast) {
        setOldPosAndRot();
        Vec3 wish = new Vec3(-right, up, forward);
        wish = wish.lengthSqr() > 1 ? wish.normalize() : wish;
        velocity = velocity.scale(0.6).add(wish.yRot(-getYRot() * ((float) Math.PI / 180F)).scale(0.4 * (fast ? FAST : SPEED)));
        Vec3 to = position().add(velocity);
        if (!loaded(to)) {
            velocity = Vec3.ZERO;
            return false;
        }
        setPos(to);
        return true;
    }

    boolean loaded(Vec3 at) {
        return level().getChunkSource().hasChunk((int) Math.floor(at.x) >> 4, (int) Math.floor(at.z) >> 4);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size == null ? super.getDimensions(pose) : size;
    }

    /** Counts as carrying a player, so /tick freeze doesn't make the view stutter. */
    @Override
    public int countPlayerPassengers() {
        return 1;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
