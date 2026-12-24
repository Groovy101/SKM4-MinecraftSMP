package dev.skm4.core.parcel;

import dev.skm4.core.courier.CourierEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The Hahamove rider: walks like Pak Suharto (same code), but steps out of the van and goes back into it.
 * The parcel on his arms is the base class's "letter" flag: shown while he carries one.
 */
public class HahamoveRider extends CourierEntity {
    /** What this visit is for, for his name tag. */
    private boolean delivering;
    private HahamoveVan van;
    /** Leaving: load a parcel through the rear doors before getting in. */
    private boolean loadFirst;
    private int leaveStep, stepTicks;
    /** Hits taken from players; at RETREAT_HITS (or low health) he gives up the visit and runs back to the van. */
    private int hits;
    private boolean fleeing;
    private static final int RETREAT_HITS = 3;

    public HahamoveRider(EntityType<? extends HahamoveRider> type, Level level) {
        super(type, level);
        // Unlike Pak Suharto, players can hurt (and kill) him; nothing else can.
        this.setInvulnerable(false);
    }

    /** Steps out of the van at `at`. Call before adding him to the level. */
    public void setupFromVan(ServerPlayer player, HahamoveVan van, Vec3 at, boolean delivering) {
        this.van = van;
        this.delivering = delivering;
        begin(player);
        moveTo(at.x, at.y, at.z, van.parkedYaw() + 90, 0);
        setOnGround(true);
        facePlayer(player);
        playJingle(1);
    }

    /** No van (indoors, caves, mountains): comes on foot from a few blocks away, like Pak Suharto. */
    public void setupOnFoot(ServerPlayer player, boolean delivering) {
        this.delivering = delivering;
        begin(player);
        if (!startFarAway(player)) appearBeside(player);
        playJingle(0);
    }

    private void begin(ServerPlayer player) {
        this.recipient = player.getUUID();
        this.recipientName = player.getGameProfile().getName();
        setCarrying(delivering);
        setCustomName(label(Phase.APPROACH));
        setCustomNameVisible(true);
    }

    public HahamoveVan van() { return van; }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (level().isClientSide || !(source.getEntity() instanceof ServerPlayer attacker)
                || attacker instanceof net.neoforged.neoforge.common.util.FakePlayer || attacker.isSpectator()) return super.hurt(source, amount);
        if (isDeadOrDying() || isRemoved() || !mobHurt(source, amount)) return false;
        if (isAlive()) {
            hits++;
            sound(SoundEvents.VILLAGER_HURT, 1.0F, voice());
            HahamoveManager.onRiderHurt(this, attacker, hits >= RETREAT_HITS || getHealth() <= getMaxHealth() * 0.4F);
        }
        return true;
    }

    @Override
    public boolean canBeHitByProjectile() {
        return true;
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        setCustomNameVisible(false);
        getNavigation().stop();
        sound(SoundEvents.VILLAGER_DEATH, 1.0F, voice());
        ServerPlayer killer = source.getEntity() instanceof ServerPlayer sp && !(sp instanceof net.neoforged.neoforge.common.util.FakePlayer) ? sp : null;
        HahamoveManager.onRiderKilled(this, killer);
    }

    /** Hurt too much: drops whatever he was doing and hurries back into the van (or off on foot without one). */
    public void retreat() {
        if (fleeing || isDeadOrDying()) return;
        fleeing = true;
        boolean carrying = carrying();
        loadFirst = false;
        leaveStep = 0;
        stepTicks = 0;
        getNavigation().stop();
        super.leave(0);
        entityData.set(LETTER, carrying);
    }

    /** Walks through the van's solid body, so he reaches its rear and sliding doors straight away. */
    @Override
    public boolean canCollideWith(net.minecraft.world.entity.Entity other) {
        if (other instanceof VanPart || other instanceof HahamoveVan) return false;
        return super.canCollideWith(other);
    }

    public void setCarrying(boolean carrying) {
        entityData.set(LETTER, carrying);
    }

    public boolean carrying() {
        return entityData.get(LETTER);
    }

    public void setDelivering(boolean delivering) {
        this.delivering = delivering;
        if (phase() != Phase.LEAVING) setCustomName(label(phase()));
    }

    @Override
    public void setPhase(Phase p) {
        boolean carrying = carrying();
        super.setPhase(p);
        // The base class hands a letter over while reading; the parcel is moved by the window instead.
        entityData.set(LETTER, carrying);
    }

    /**
     * Walks off. loading: he takes the parcel to the van's rear doors first.
     * type 1 happy, 2 disappointed, 0 plain.
     */
    public void leave(int type, boolean loading) {
        boolean carrying = carrying();
        loadFirst = loading && van != null;
        leaveStep = 0;
        stepTicks = 0;
        super.leave(type);
        entityData.set(LETTER, carrying);
    }

    @Override
    protected Component label(Phase p) {
        String key = switch (p) {
            case READING -> "entity.skm4core.hahamove.busy";
            case WAIT -> "entity.skm4core.hahamove.click";
            default -> delivering ? "entity.skm4core.hahamove.parcel" : "entity.skm4core.hahamove.pickup";
        };
        return Component.literal("📦 ").withStyle(ChatFormatting.GOLD)
                .append(Component.translatable(key, recipientName).withStyle(ChatFormatting.YELLOW));
    }

    @Override
    protected void onClicked(ServerPlayer player) {
        HahamoveManager.onRiderClicked(player, this);
    }

    /** Unlike Pak Suharto, the rider is seen and heard by everyone nearby; only his customer can use him. */
    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return true;
    }

    @Override
    public net.minecraft.world.InteractionResult mobInteract(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        if (!level().isClientSide && hand == net.minecraft.world.InteractionHand.MAIN_HAND && player instanceof ServerPlayer sp
                && recipient != null && !recipient.equals(sp.getUUID())) {
            sp.displayClientMessage(Component.translatable("msg.skm4core.hahamove.not_yours", recipientName).withStyle(ChatFormatting.GRAY), true);
            return net.minecraft.world.InteractionResult.CONSUME;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    protected void sound(net.minecraft.sounds.SoundEvent sound, float vol, float pitch) {
        if (!level().isClientSide) level().playSound(null, getX(), getY(), getZ(), sound, net.minecraft.sounds.SoundSource.NEUTRAL, vol, pitch);
    }

    @Override
    protected void puff(net.minecraft.core.particles.ParticleOptions type, int count, double height, double spread, double spreadUp) {
        if (level() instanceof net.minecraft.server.level.ServerLevel sl) sl.sendParticles(type, getX(), getY() + height, getZ(), count, spread, spreadUp, spread, 0.02);
    }

    /** A young man: a bit higher than a villager. */
    @Override
    protected float voice() {
        return 1.12F;
    }

    @Override
    public void remind() {
        sound(SoundEvents.NOTE_BLOCK_BELL.value(), 0.8F, 1.5F);
        sound(SoundEvents.VILLAGER_AMBIENT, 0.8F, voice());
    }

    @Override
    protected void tickLeaving(ServerPlayer player) {
        if (van == null || van.isRemoved() || floating || distanceToSqr(van) > 28 * 28) {
            super.tickLeaving(player);
            return;
        }
        stepTicks++;
        if (phaseTicks <= 10 && !fleeing) {
            facePlayer(player);
            return;
        }
        Vec3 target = leaveStep == 0 && loadFirst ? van.rearSpot() : van.doorSpot();
        double dist = position().distanceTo(target);
        if (leaveStep == 1) {
            // At the rear doors: put the parcel in.
            if (stepTicks == 1) van.openDoors(34);
            if (stepTicks == 14) {
                setCarrying(false);
                sound(SoundEvents.BUNDLE_INSERT, 0.9F, 0.9F);
            }
            if (stepTicks > 22) {
                leaveStep = 2;
                stepTicks = 0;
            }
            return;
        }
        if (dist < 0.7 || stepTicks > 200) {
            if (leaveStep == 0 && loadFirst) {
                getNavigation().stop();
                leaveStep = 1;
                stepTicks = 0;
                return;
            }
            // In through the sliding door.
            sound(SoundEvents.IRON_DOOR_OPEN, 0.5F, 1.4F);
            discard();
            return;
        }
        if (dist < 2) {
            getNavigation().stop();
            getMoveControl().setWantedPosition(target.x, target.y, target.z, fleeing ? 1.4 : 1.0);
        } else if (getNavigation().isDone() || stepTicks % 20 == 1) {
            getNavigation().moveTo(target.x, target.y, target.z, fleeing ? 1.6 : 1.1);
        }
    }

    @Override
    protected void playJingle(int type) {
        jingle = type;
        jingleTick = 0;
    }

    private int jingle = -1, jingleTick;

    @Override
    protected void tickJingle() {
        if (jingle < 0) return;
        int t = jingleTick++;
        switch (jingle) {
            case 0 -> { // on foot, from afar: bike bell
                if (t == 0 || t == 4) sound(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 1.7F);
                if (t > 4) jingle = -1;
            }
            case 1 -> { // arrival
                if (t == 0) sound(SoundEvents.VILLAGER_AMBIENT, 1.0F, voice());
                if (t > 0) jingle = -1;
            }
            case 2 -> { // happy
                if (t == 0) sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.26F);
                if (t == 3) sound(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.5F);
                if (t == 6) sound(SoundEvents.VILLAGER_YES, 1.0F, voice());
                if (t > 6) jingle = -1;
            }
            case 3 -> { // nobody answered
                if (t == 0) sound(SoundEvents.VILLAGER_NO, 1.0F, voice());
                if (t > 0) jingle = -1;
            }
            default -> jingle = -1;
        }
    }

    /** Happy hearts are Pak Suharto's; the rider gives a little wave of smoke-free stars instead. */
    void cheer() {
        puff(ParticleTypes.HAPPY_VILLAGER, 6, 1.8, 0.4, 0.3);
    }
}
