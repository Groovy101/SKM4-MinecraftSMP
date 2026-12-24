package dev.skm4.core.courier;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * The newsletter courier: Pak Suharto on foot. He walks in from a few blocks away, stops in front of his one
 * recipient (nobody else can see him) and waits to be clicked. Where nobody can walk (a sealed cave, a tower,
 * a flying or swimming player) he appears next to them instead, standing on a small cloud if there is no floor.
 * Never saved to disk, can't be hurt, moved, leashed or ridden, and sets off nothing in the world.
 */
public class CourierEntity extends Mob {
    public enum Phase { APPROACH, WAIT, READING, LEAVING }

    protected static final EntityDataAccessor<Boolean> LETTER = SynchedEntityData.defineId(CourierEntity.class, EntityDataSerializers.BOOLEAN);

    /** He stops this close to the player, and walks after them again past FOLLOW. */
    private static final double STOP = 2.6, FOLLOW = 5.5, TOO_FAR = 26;

    protected UUID recipient;
    protected String recipientName = "";
    private Phase phase = Phase.APPROACH;
    protected int phaseTicks;
    private int jingle = -1;
    private int jingleType;

    /** Standing on a cloud next to the player because there is nothing to stand on. */
    protected boolean floating;
    private Vec3 anchor;
    /** The spot in front of the player he is walking to, and where the player was when it was picked. */
    private Vec3 spot, spotFor;
    protected boolean walking;
    private int stuckTicks, sinceAppeared;
    private Vec3 lastPos = Vec3.ZERO;

    public CourierEntity(EntityType<? extends CourierEntity> type, Level level) {
        super(type, level);
        this.setInvulnerable(true);
        this.setSilent(true);
        this.getNavigation().setCanFloat(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LETTER, true);
    }

    public boolean hasLetter() {
        return entityData.get(LETTER);
    }

    /** Places him near the player and starts the visit. Call before adding him to the level. */
    public void setup(ServerPlayer player) {
        this.recipient = player.getUUID();
        this.recipientName = player.getGameProfile().getName();
        this.setCustomName(label(Phase.APPROACH));
        this.setCustomNameVisible(true);
        if (!startFarAway(player)) appearBeside(player);
        playJingle(0);
    }

    public UUID recipient() { return recipient; }
    public Phase phase() { return phase; }

    public void setPhase(Phase p) {
        if (phase == p) return;
        phase = p;
        phaseTicks = 0;
        // He hands the letter over to be read, and takes it back when the answer is "later".
        entityData.set(LETTER, p != Phase.READING);
        if (p == Phase.LEAVING) {
            setCustomNameVisible(false);
        } else if (p == Phase.READING || p == Phase.WAIT) {
            setCustomName(label(p));
        }
    }

    /** The name tag over his head in each phase. */
    protected Component label(Phase p) {
        String key = switch (p) {
            case READING -> "entity.skm4core.courier.reading";
            case WAIT -> "entity.skm4core.courier.click";
            default -> "entity.skm4core.courier.incoming";
        };
        return Component.literal("✉ ").withStyle(ChatFormatting.GOLD)
                .append(Component.translatable(key, recipientName).withStyle(ChatFormatting.YELLOW));
    }

    /** The recipient right-clicked him. */
    protected void onClicked(ServerPlayer player) {
        CourierManager.onInteract(player, this);
    }

    /** His voice pitch: an older man's voice, a bit lower than a villager's. */
    protected float voice() {
        return VOICE;
    }

    /** Walk off. type 0 = plain, 1 = happy (signed), 2 = disappointed (later). */
    public void leave(int type) {
        if (phase == Phase.LEAVING) return;
        setPhase(Phase.LEAVING);
        stopWalking();
        if (type == 1) {
            entityData.set(LETTER, false);
            playJingle(2);
            if (level() instanceof ServerLevel sl && recipient != null && sl.getPlayerByUUID(recipient) instanceof ServerPlayer rp) {
                sl.sendParticles(rp, ParticleTypes.HEART, false, getX(), getY() + 1.8, getZ(), 6, 0.4, 0.3, 0.4, 0.05);
            }
        } else if (type == 2) {
            playJingle(3);
        }
    }

    /** Invisible to everyone but its recipient, so it must never stop other people's arrows or hooks. */
    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    public void remind() {
        sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.2F);
        sound(SoundEvents.VILLAGER_AMBIENT, 0.8F, voice());
    }

    // ---- behaviour -------------------------------------------------------------------------

    @Override
    public void tick() {
        if (!level().isClientSide) {
            this.noPhysics = floating;
            this.setNoGravity(floating);
        }
        super.tick();
        // Dying (a Hahamove rider can be killed): he falls over and nothing else.
        if (level().isClientSide || isRemoved() || isDeadOrDying()) return;
        phaseTicks++;
        sinceAppeared++;
        tickJingle();
        ServerPlayer player = recipient == null ? null : (ServerPlayer) level().getPlayerByUUID(recipient);
        if (player == null || !player.isAlive()) {
            discard();
            return;
        }
        if (phase == Phase.LEAVING) {
            tickLeaving(player);
            return;
        }
        if (floating) tickFloating(player);
        else tickOnFoot(player);
        if (phase == Phase.APPROACH && distanceToSqr(player) < 16 && !walking) {
            setPhase(Phase.WAIT);
            playJingle(1);
        }
    }

    private void tickOnFoot(ServerPlayer player) {
        double dist = distanceTo(player);
        if (phase == Phase.READING) {
            stopWalking();
        } else if (!walking && (dist > FOLLOW || phase == Phase.APPROACH && dist > STOP + 0.8)) {
            walking = true;
            stuckTicks = 0;
            spot = null;
        }
        if (!walking) {
            facePlayer(player);
            return;
        }
        // Lost them (they flew off, rode away, teleported), or a wall, door or drop is in the way.
        stuckTicks = position().distanceToSqr(lastPos) < 0.0016 ? stuckTicks + 1 : Math.max(0, stuckTicks - 2);
        lastPos = position();
        if ((dist > TOO_FAR || stuckTicks > 30) && sinceAppeared > 40) {
            appearBeside(player);
            return;
        }
        // Aim for a spot in front of the player, so he doesn't stop behind their back.
        if (spot == null || spotFor.distanceToSqr(player.position()) > 2.25) {
            spotFor = player.position();
            spot = standingSpot(player, STOP - 0.4, STOP, 3, 60);
            if (spot == null) spot = player.position();
            getNavigation().stop();
        }
        if (position().distanceToSqr(spot) < 0.2 || stuckTicks > 10 && dist < STOP + 0.8) {
            stopWalking();
            return;
        }
        double pace = dist > 15 ? 1.6 : dist > 6 ? 1.2 : 1.0; // 2.6 blocks a second at 1.0, 6.7 at 1.6
        if (position().distanceToSqr(spot) < 4) {
            // Pathfinding only aims for whole blocks; take the last steps straight.
            getNavigation().stop();
            getMoveControl().setWantedPosition(spot.x, spot.y, spot.z, pace);
        } else if (getNavigation().isDone() || phaseTicks % 20 == 0) getNavigation().moveTo(spot.x, spot.y, spot.z, pace);
        if (isInWater()) getJumpControl().jump();
    }

    protected void stopWalking() {
        walking = false;
        getNavigation().stop();
        spot = null;
    }

    /** On his cloud he keeps the same place relative to the player, and steps down as soon as there is a floor. */
    private void tickFloating(ServerPlayer player) {
        if (phase != Phase.READING && phaseTicks % 20 == 0 && player.onGround()) {
            Vec3 floor = standingSpot(player, STOP - 0.6, STOP + 0.6, 3, 180);
            if (floor != null) {
                appearAt(floor, false, player);
                return;
            }
        }
        if (anchor == null || distanceTo(player) > TOO_FAR) {
            appearBeside(player);
            return;
        }
        Vec3 to = player.position().add(anchor).subtract(position());
        setDeltaMovement(to.scale(0.35));
        facePlayer(player);
        if (tickCount % 3 == 0) puff(ParticleTypes.CLOUD, 1, 0.0, 0.25, 0.0);
    }

    protected void tickLeaving(ServerPlayer player) {
        if (floating) {
            setDeltaMovement(Vec3.ZERO);
            facePlayer(player);
            if (phaseTicks > 25) vanish();
            return;
        }
        if (phaseTicks == 10) {
            Vec3 away = reachableSpot(player, 10, 14);
            if (away != null) walking = getNavigation().moveTo(away.x, away.y, away.z, 1.1);
        }
        if (phaseTicks <= 10) facePlayer(player);
        else if (getNavigation().isDone() && phaseTicks > 25 || phaseTicks > 120) vanish();
    }

    protected void vanish() {
        puff(ParticleTypes.POOF, 14, 1.0, 0.3, 0.6);
        discard();
    }

    // ---- where to stand ------------------------------------------------------------------------

    /** Starts 10 to 14 blocks away with a clear way to the player, out of their sight if possible. */
    protected boolean startFarAway(ServerPlayer player) {
        if (!player.onGround()) return false;
        Vec3 at = reachableSpot(player, 10, 14);
        if (at == null) return false;
        moveTo(at.x, at.y, at.z, 0, 0);
        setOnGround(true);
        facePlayer(player);
        return true;
    }

    /** A spot around the player from which the way to them (or to it) is walkable; null if none is found quickly. */
    private Vec3 reachableSpot(ServerPlayer player, double min, double max) {
        Vec3 before = position();
        boolean leaving = phase == Phase.LEAVING;
        int firstSide = random.nextBoolean() ? 1 : -1;
        Vec3 fallback = null;
        int paths = 0;
        for (int i = 0; i < 24 && paths < 6; i++) {
            // Coming: from the side or behind, out of sight, then from the front. Going: ahead of them, so they see him walk off.
            int step = i / 2;
            float turn = (leaving ? step * 15 : step < 8 ? 95 + step * 11 : 85 - (step - 8) * 25) * (i % 2 == 0 ? firstSide : -firstSide);
            Vec3 at = floorAt(player, turn, Mth.lerp(random.nextDouble(), min, max), 5);
            if (at == null) continue;
            paths++;
            boolean ok;
            if (leaving) {
                Path path = getNavigation().createPath(BlockPos.containing(at), 1);
                ok = path != null && path.canReach();
            } else {
                setPos(at);
                setOnGround(true);
                Path path = getNavigation().createPath(player.blockPosition(), 1);
                ok = path != null && path.canReach();
                setPos(before);
            }
            if (!ok) continue;
            if (leaving || Math.abs(Mth.wrapDegrees(turn)) > 70 || !canSee(player, at)) return at;
            if (fallback == null) fallback = at;
        }
        return fallback;
    }

    /** Next to the player: on the floor if there is any, else on a cloud. */
    protected void appearBeside(ServerPlayer player) {
        Vec3 at = standingSpot(player, 1.6, STOP + 0.6, 3, 180);
        if (at != null) {
            appearAt(at, false, player);
            return;
        }
        for (int turn : new int[]{20, -20, 60, -60, 100, -100, 180}) {
            Vec3 offset = around(player, turn, STOP);
            // Over water he stands above the surface, not in it.
            for (int i = 0; i < 8 && level().containsAnyLiquid(boxAt(player.position().add(offset))); i++) offset = offset.add(0, 0.25, 0);
            if (level().noBlockCollision(this, boxAt(player.position().add(offset)))) {
                anchor = offset;
                appearAt(player.position().add(offset), true, player);
                return;
            }
        }
        // Boxed in tighter than a person: right in front of their nose, as the only place left.
        anchor = around(player, 0, 0.9);
        appearAt(player.position().add(anchor), true, player);
    }

    private void appearAt(Vec3 at, boolean onCloud, ServerPlayer player) {
        floating = onCloud;
        noPhysics = onCloud;
        setNoGravity(onCloud);
        stopWalking();
        stuckTicks = 0;
        sinceAppeared = 0;
        setDeltaMovement(Vec3.ZERO);
        if (tickCount > 0) puff(ParticleTypes.POOF, 8, 1.0, 0.3, 0.6);
        moveTo(at.x, at.y, at.z, getYRot(), 0);
        facePlayer(player);
        puff(ParticleTypes.POOF, 14, 1.0, 0.3, 0.6);
    }

    /** The first free spot in view of the player, at most maxTurn degrees away from where they look, on his side if possible. */
    private Vec3 standingSpot(ServerPlayer player, double min, double max, int height, int maxTurn) {
        double toHim = Mth.atan2(getZ() - player.getZ(), getX() - player.getX()) * Mth.RAD_TO_DEG - 90;
        int near = Mth.wrapDegrees(toHim - player.getYRot()) < 0 ? -1 : 1;
        for (int turn = 15; turn <= maxTurn; turn += 15) {
            for (int side = near; side >= -1 && side <= 1; side -= 2 * near) {
                for (double d = max; d >= min - 1.0E-4; d -= 0.4) {
                    Vec3 at = floorAt(player, turn * side, d, height);
                    if (at != null && canSee(player, at)) return at;
                }
            }
        }
        return null;
    }

    /** The floor nearest to the player's own height in that direction, with room for him and nothing wet or hot. */
    private Vec3 floorAt(ServerPlayer player, float turn, double dist, int height) {
        Vec3 at = player.position().add(around(player, turn, dist));
        BlockPos base = BlockPos.containing(at.x, player.getY() + 0.5, at.z);
        if (!level().isLoaded(base)) return null;
        for (int i = 0; i <= height * 2; i++) {
            BlockPos pos = base.above(i % 2 == 0 ? -i / 2 : (i + 1) / 2);
            double floor = level().getBlockFloorHeight(pos);
            if (!DismountHelper.isBlockFloorValid(floor)) continue;
            Vec3 stand = new Vec3(at.x, pos.getY() + floor, at.z);
            AABB box = boxAt(stand);
            if (level().noBlockCollision(this, box) && !level().containsAnyLiquid(box)) return stand;
        }
        return null;
    }

    private AABB boxAt(Vec3 at) {
        return getDimensions(getPose()).makeBoundingBox(at).deflate(1.0E-3);
    }

    private boolean canSee(ServerPlayer player, Vec3 at) {
        return level().clip(new ClipContext(player.getEyePosition(), at.add(0, getEyeHeight(), 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    /** Offset from the player, turned that many degrees from where they look. */
    private static Vec3 around(Player player, float turn, double dist) {
        return Vec3.directionFromRotation(0, player.getYRot() + turn).scale(dist);
    }

    protected void facePlayer(Player p) {
        double dx = p.getX() - getX(), dz = p.getZ() - getZ();
        double dy = p.getEyeY() - getEyeY();
        float yaw = (float) (Mth.atan2(dz, dx) * (180F / Math.PI)) - 90F;
        yBodyRot = tickCount == 0 ? yaw : Mth.approachDegrees(yBodyRot, yaw, 18);
        setYRot(yBodyRot);
        yHeadRot = tickCount == 0 ? yaw : Mth.approachDegrees(yHeadRot, yaw, 30);
        setXRot((float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * (180F / Math.PI)));
    }

    @Override
    public void travel(Vec3 input) {
        if (floating) move(MoverType.SELF, getDeltaMovement());
        else super.travel(input);
    }

    /** Only the recipient sees his clouds and smoke. */
    protected void puff(ParticleOptions type, int count, double height, double spread, double spreadUp) {
        if (level() instanceof ServerLevel sl && sl.getPlayerByUUID(recipient) instanceof ServerPlayer rp) {
            sl.sendParticles(rp, type, false, getX(), getY() + height, getZ(), count, spread, spreadUp, spread, 0.02);
        }
    }

    // ---- sounds (sent only to the recipient) ---------------------------------------------------

    /** An older man's voice, a bit lower than a villager's. */
    private static final float VOICE = 0.85F;

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        SoundType type = state.getSoundType(level(), pos, this);
        sound(type.getStepSound(), type.getVolume() * 0.2F, type.getPitch());
    }

    protected void playJingle(int type) {
        jingleType = type;
        jingle = 0;
    }

    protected void tickJingle() {
        if (jingle < 0) return;
        int t = jingle++;
        switch (jingleType) {
            case 0 -> { // spawn: "ding-dong" from afar
                if (t == 0) note(SoundEvents.NOTE_BLOCK_BELL, 1.19F);
                if (t == 6) note(SoundEvents.NOTE_BLOCK_BELL, 0.94F);
                if (t == 8) sound(SoundEvents.VILLAGER_AMBIENT, 1.0F, voice());
                if (t > 8) jingle = -1;
            }
            case 1 -> { // arrival: rising chime
                if (t == 0) note(SoundEvents.NOTE_BLOCK_CHIME, 1.0F);
                if (t == 3) note(SoundEvents.NOTE_BLOCK_CHIME, 1.26F);
                if (t == 6) note(SoundEvents.NOTE_BLOCK_CHIME, 1.5F);
                if (t == 9) { note(SoundEvents.NOTE_BLOCK_CHIME, 2.0F); sound(SoundEvents.VILLAGER_TRADE, 1.0F, voice()); }
                if (t > 9) jingle = -1;
            }
            case 2 -> { // signed: happy fanfare
                if (t == 0) note(SoundEvents.NOTE_BLOCK_PLING, 1.0F);
                if (t == 3) note(SoundEvents.NOTE_BLOCK_PLING, 1.26F);
                if (t == 6) note(SoundEvents.NOTE_BLOCK_PLING, 1.5F);
                if (t == 10) { sound(SoundEvents.PLAYER_LEVELUP, 0.6F, 1.6F); sound(SoundEvents.VILLAGER_YES, 1.0F, voice()); }
                if (t > 10) jingle = -1;
            }
            case 3 -> { // later: falling notes
                if (t == 0) note(SoundEvents.NOTE_BLOCK_FLUTE, 1.0F);
                if (t == 4) note(SoundEvents.NOTE_BLOCK_FLUTE, 0.84F);
                if (t == 8) sound(SoundEvents.VILLAGER_NO, 1.0F, voice());
                if (t > 8) jingle = -1;
            }
            default -> jingle = -1;
        }
    }

    protected void note(Holder<SoundEvent> sound, float pitch) {
        send(sound, 1.0F, pitch);
    }

    protected void sound(SoundEvent sound, float vol, float pitch) {
        send(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), vol, pitch);
    }

    private void sound(Holder<SoundEvent> sound, float vol, float pitch) {
        send(sound, vol, pitch);
    }

    private void send(Holder<SoundEvent> sound, float vol, float pitch) {
        if (recipient == null || level().isClientSide) return;
        if (level().getPlayerByUUID(recipient) instanceof ServerPlayer sp) {
            sp.connection.send(new ClientboundSoundPacket(sound, SoundSource.NEUTRAL, getX(), getY(), getZ(), vol, pitch, random.nextLong()));
        }
    }

    // ---- make it a pure prop -------------------------------------------------------------------

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide && player instanceof ServerPlayer sp && sp.getUUID().equals(recipient)
                && phase != Phase.LEAVING && hand == InteractionHand.MAIN_HAND) {
            onClicked(sp);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        return false;
    }

    /** Real damage, for a subclass that can be hurt (the Hahamove rider). */
    protected final boolean mobHurt(DamageSource source, float amount) {
        return super.hurt(source, amount);
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return recipient == null || player.getUUID().equals(recipient);
    }

    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void doPush(Entity entity) {}
    @Override public void push(Entity entity) {}
    @Override public boolean canBeLeashed() { return false; }
    @Override protected boolean canRide(Entity vehicle) { return false; }
    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    // Other players can't see him, so he must not press plates, trample crops or wake sculk either.
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean dampensVibrations() { return true; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.SOUNDS; }
    @Override protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) { resetFallDistance(); }
}
