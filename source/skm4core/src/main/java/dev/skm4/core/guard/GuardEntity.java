package dev.skm4.core.guard;

import dev.skm4.core.SKM4Core;
import net.minecraft.ChatFormatting;
import dev.skm4.core.jail.JailData;
import dev.skm4.core.jail.JailManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The gate guard: Pak Suharto with his rifle. He keeps to his post, shoots hostile mobs that come near, and
 * warns players who punch him before he shoots them too. A player who survives that shot is hunted until they
 * are dead or far enough away. Nothing hurts, moves or removes him except /guard remove. Settings: guard.json.
 */
public class GuardEntity extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> AIMING = SynchedEntityData.defineId(GuardEntity.class, EntityDataSerializers.BOOLEAN);
    private static final ResourceKey<DamageType> RIFLE = ResourceKey.create(Registries.DAMAGE_TYPE, SKM4Core.id("guard_rifle"));
    /** Ignores armour, enchantments and effects, but not a Totem of Undying. */
    private static final ResourceKey<DamageType> LAST_WARNING = ResourceKey.create(Registries.DAMAGE_TYPE, SKM4Core.id("guard_last_warning"));

    private static final byte SHOT_EVENT = 70;
    private static final byte SHAKE_EVENT = 71;
    private static final int SHAKE_TICKS = 40; // vanilla Villager.setUnhappy() length
    private static final int RECOIL_TICKS = 8;
    /** He turns to the target for this long before the first shot. */
    private static final int AIM_TICKS = 8;
    /** The rifle stays up this long after a threat is gone, so it doesn't flicker when a mob steps behind a tree. */
    private static final int LINGER_TICKS = 20;
    /** Someone who shot at him from afar can be answered from this far. */
    private static final double FIRST_SHOT_RANGE = 64;

    /** Hits this soon after a fight with a mob were probably meant for the mob. */
    private static final int FIGHT_TICKS = 40;
    /** Lingering spells and fire hit many times by themselves, so they count far less often than punches. */
    private static final double SECONDS_BETWEEN_AREA_HITS = 3;

    private static final class Offence {
        int punches;
        long last;
    }

    private Vec3 post;
    private float postYaw;

    private final Map<UUID, Offence> offences = new HashMap<>();
    /** Players who started a fight in front of him. */
    private final Map<UUID, Offence> fights = new HashMap<>();
    /** The player he is arresting, where he leads them, and where the victim stood. */
    private UUID arresting;
    private Vec3 leadTo, awayFrom;
    private int arrestTicks;
    private long suspectUntil, noCellToldAt = -100000;
    /** The player he is pointing the rifle at, and the one he is going to shoot. */
    private UUID suspect, hunted;
    private boolean huntedShotAt;
    private Mob threat;
    private LivingEntity lookAt;
    private int lookTicks;

    private int sinceThreat = FIGHT_TICKS, sinceShot;
    private int cooldown, aimTicks, linger, idleTicks = 200, returnTicks = -1;
    private int recoil, shake;

    /** Players who keep right-clicking him: how many clicks in a row, the last one, and whether he has stopped answering. */
    private static final class Pester {
        int clicks;
        long last;
        boolean ignoring;
        int lastLine = -1;
        /** Lines already said in this run, so he doesn't repeat himself until he has used them all. */
        final java.util.Set<String> said = new java.util.HashSet<>();
    }
    private final Map<UUID, Pester> pesters = new HashMap<>();

    public GuardEntity(EntityType<? extends GuardEntity> type, Level level) {
        super(type, level);
        setInvulnerable(true); // also keeps mobs from choosing him as a target
        setPersistenceRequired();
        if (getNavigation() instanceof GroundPathNavigation nav) nav.setCanOpenDoors(true);
        getNavigation().setCanFloat(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 48).add(Attributes.STEP_HEIGHT, 1.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(AIMING, false);
    }

    /** Arms up with the rifle; otherwise his arms are crossed and there is no rifle. */
    public boolean isAiming() {
        return entityData.get(AIMING);
    }

    /** 1 at the shot, down to 0 when the rifle has settled. Client only. */
    public float recoil(float partialTicks) {
        return Math.max(0, recoil - partialTicks) / RECOIL_TICKS;
    }

    private void setPost(Vec3 at, float yaw) {
        post = at;
        postYaw = yaw;
    }

    /** Where people he lets go are put: his post. */
    public JailData.Spot post() {
        return new JailData.Spot(level().dimension(), post == null ? position() : post, postYaw);
    }

    /** For /guard place: facing the way the admin looks. */
    void standAt(Vec3 at, float yaw) {
        moveTo(at.x, at.y, at.z, yaw, 0);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
        setPost(at, yaw);
    }

    // ---- what he does ----------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && recoil > 0) recoil--;
        if (level().isClientSide && shake > 0) shake--;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        GuardConfig cfg = GuardConfig.get();
        if (post == null) setPost(position(), getYRot());
        // Saved while away from the gate, for example after a hunt.
        if (tickCount == 1 && position().distanceTo(post) > cfg.wanderBlocks + 3) goHome();
        if (cooldown > 0) cooldown--;
        if (tickCount % 200 == 0) {
            long now = level().getGameTime();
            offences.values().removeIf(o -> now - o.last > cfg.forgetAfterSeconds * 20);
            fights.values().removeIf(o -> now - o.last > cfg.forgetFightsAfterSeconds * 20);
        }
        if (tickCount % 5 == 0 || threat != null && !isThreat(threat, cfg)) threat = findThreat(cfg);
        sinceThreat = threat != null ? 0 : sinceThreat + 1;
        // Checked every tick: someone who died, left or calmed down while he was busy with a mob must not be shot afterwards.
        if (hunted != null && (findPlayer(hunted) == null || !huntedShotAt && calm(hunted, cfg))) endHunt();
        if (arresting != null) {
            entityData.set(AIMING, tickArrest(cfg));
            linger = 0;
            aimTicks = 0;
            return;
        }

        boolean busy;
        if (hunted != null && (huntedShotAt || threat == null)) busy = tickHunt(cfg);
        else if (threat != null) busy = tickThreat(cfg);
        else busy = tickSuspect(cfg);

        if (busy) {
            linger = LINGER_TICKS;
            aimTicks++;
            // On his way back, mobs may hold him up but not for ever.
            if (hunted != null || returnTicks < 0) returnTicks = -1;
            else if (++returnTicks > 600 && position().distanceTo(post) > cfg.wanderBlocks + 3) goHome();
        } else if (linger > 0) {
            linger--;
            getNavigation().stop();
        } else {
            aimTicks = 0;
            tickPost(cfg);
        }
        entityData.set(AIMING, busy || linger > 0);
    }

    private boolean tickThreat(GuardConfig cfg) {
        getNavigation().stop();
        face(threat);
        if (ready()) shoot(threat, RIFLE, cfg.mobDamage, cfg);
        return true;
    }

    /** Rifle out after the warnings, pointed at the player who keeps punching. */
    private boolean tickSuspect(GuardConfig cfg) {
        if (suspect == null) return false;
        ServerPlayer player = findPlayer(suspect);
        if (player == null || distanceTo(player) > cfg.escapeBlocks || level().getGameTime() > suspectUntil) {
            suspect = null;
            return false;
        }
        getNavigation().stop();
        face(player);
        return true;
    }

    // ---- fights between players ------------------------------------------------------------------

    /** attacker started a fight with victim in front of him. A kill goes straight to the arrest. */
    public void sawFight(ServerPlayer attacker, ServerPlayer victim, boolean killed) {
        UUID id = attacker.getUUID();
        if (attacker.isCreative() || attacker.isSpectator() || id.equals(hunted) || id.equals(arresting)) return;
        if (!killed && (threat != null || sinceThreat < FIGHT_TICKS)) return; // swings at the mobs he is shooting
        GuardConfig cfg = GuardConfig.get();
        long now = level().getGameTime();
        Offence fight = fights.computeIfAbsent(id, k -> new Offence());
        if (now - fight.last > cfg.forgetFightsAfterSeconds * 20) fight.punches = 0;
        else if (!killed && fight.punches > 0 && now - fight.last < cfg.secondsBetweenFightWarnings * 20) return;
        fight.last = now;
        fight.punches = killed ? Math.max(3, fight.punches + 1) : fight.punches + 1;
        lookAt = attacker;
        lookTicks = 60;
        if (fight.punches == 1) {
            say(attacker, cfg.fightWarningLine);
            return;
        }
        if (fight.punches >= 3 && arresting == null && hunted == null && JailManager.begin(attacker, victim, this)) {
            arresting = id;
            arrestTicks = 0;
            awayFrom = victim.position();
            if (id.equals(suspect)) suspect = null;
            fights.remove(id);
            getNavigation().stop();
            say(attacker, cfg.arrestLine);
            return;
        }
        // Second hit, or he can't arrest right now: rifle on them.
        suspect = id;
        suspectUntil = now + (long) (cfg.lowerRifleAfterSeconds * 20);
        say(attacker, cfg.fightAimLine);
        if (fight.punches >= 3 && JailData.noCell(level().getServer()) && now - noCellToldAt > 12000) {
            noCellToldAt = now;
            for (ServerPlayer p : level().getServer().getPlayerList().getPlayers()) {
                if (p.hasPermissions(2)) p.sendSystemMessage(Component.literal("[SKM4] Pak Suharto wanted to arrest "
                        + attacker.getGameProfile().getName() + " but there is no jail cell. Stand in one and use /guard jail set.").withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    /** Rifle on them until he stands next to them, then cuffs, then he walks them off before the cell. */
    private boolean tickArrest(GuardConfig cfg) {
        ServerPlayer player = level().getPlayerByUUID(arresting) instanceof ServerPlayer p ? p : null;
        JailManager.Phase phase = JailManager.phase(arresting);
        if (player == null || phase == null || phase == JailManager.Phase.FADE) {
            arresting = null;
            leadTo = null;
            getNavigation().stop();
            returnTicks = 0;
            return false;
        }
        arrestTicks++;
        double dist = distanceTo(player);
        switch (phase) {
            case HANDS_UP -> {
                face(player);
                if (dist < 1.9) {
                    getNavigation().stop();
                    JailManager.setPhase(player, JailManager.Phase.CUFFED);
                    arrestTicks = 0;
                    playSound(SoundEvents.CHAIN_PLACE, 1.0F, 1.0F);
                    playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.6F, 1.5F);
                    say(player, cfg.cuffLine);
                } else if (arrestTicks > 100) {
                    JailManager.setPhase(player, JailManager.Phase.FADE); // couldn't get to them
                } else if (arrestTicks % 10 == 1) {
                    getNavigation().moveTo(player, Math.sqrt(cfg.huntBlocksPerSecond / 2.6));
                }
                return true;
            }
            case CUFFED -> {
                getLookControl().setLookAt(player, 30, 30);
                if (arrestTicks > 25) {
                    leadTo = leadTarget(player);
                    JailManager.setPhase(player, JailManager.Phase.LED);
                    arrestTicks = 0;
                }
                return false;
            }
            case LED -> {
                if (arrestTicks > 90 || leadTo == null || position().distanceTo(leadTo) < 1.5) {
                    getNavigation().stop();
                    JailManager.setPhase(player, JailManager.Phase.FADE);
                } else if (dist > 3.5) {
                    getNavigation().stop(); // waits for them to catch up
                    getLookControl().setLookAt(player, 30, 30);
                } else if (getNavigation().isDone() || arrestTicks % 20 == 1) {
                    getNavigation().moveTo(leadTo.x, leadTo.y, leadTo.z, 0.9);
                }
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    /** About ten blocks away from where the victim stood, along a way he can walk. */
    private Vec3 leadTarget(ServerPlayer player) {
        Vec3 from = awayFrom == null ? player.position() : awayFrom;
        float away = (float) (Mth.atan2(getZ() - from.z, getX() - from.x) * Mth.RAD_TO_DEG) - 90;
        for (int turn : new int[]{0, 40, -40, 80, -80, 130, -130, 180}) {
            Vec3 at = position().add(Vec3.directionFromRotation(0, away + turn).scale(10));
            BlockPos spot = BlockPos.containing(at.x, getY() + 3, at.z);
            for (int down = 0; down < 7; down++, spot = spot.below()) {
                if (!level().getBlockState(spot.below()).isFaceSturdy(level(), spot.below(), net.minecraft.core.Direction.UP)
                        || !level().noCollision(this, getBoundingBox().move(Vec3.atBottomCenterOf(spot).subtract(position())))) continue;
                Path path = getNavigation().createPath(spot, 1);
                if (path != null && path.canReach()) return Vec3.atBottomCenterOf(spot);
                break;
            }
        }
        return null;
    }

    private boolean calm(UUID player, GuardConfig cfg) {
        Offence offence = offences.get(player);
        return offence == null || level().getGameTime() - offence.last > cfg.lowerRifleAfterSeconds * 20;
    }

    private boolean tickHunt(GuardConfig cfg) {
        ServerPlayer player = findPlayer(hunted);
        if (player == null) return endHunt();
        double dist = distanceTo(player);
        boolean sees = hasLineOfSight(player);
        if (dist > cfg.escapeBlocks && (huntedShotAt || !sees || dist > FIRST_SHOT_RANGE)
                || position().distanceTo(post) > cfg.maxBlocksFromPost || ++sinceShot > cfg.giveUpAfterSeconds * 20) return endHunt();
        face(player);
        if (sees && dist <= (huntedShotAt ? cfg.shootRange : FIRST_SHOT_RANGE)) {
            if (ready()) {
                huntedShotAt = true;
                sinceShot = 0;
                // Far more than any health or golden hearts in the pack.
                shoot(player, LAST_WARNING, 100000, cfg);
                if (!player.isAlive()) return endHunt();
            }
            if (!huntedShotAt || dist < 5) {
                getNavigation().stop();
                return true;
            }
        }
        // Speed grows with the square of the pace; 1.0 is 2.6 blocks a second.
        if (tickCount % 10 == 0) getNavigation().moveTo(player, Math.sqrt(cfg.huntBlocksPerSecond / 2.6));
        return true;
    }

    private boolean endHunt() {
        offences.remove(hunted);
        if (hunted.equals(suspect)) suspect = null;
        hunted = null;
        huntedShotAt = false;
        getNavigation().stop();
        returnTicks = 0; // straight back to the gate
        return false;
    }

    /** Nothing going on: stands at his post facing out, strolls a few steps now and then, looks at who comes by. */
    private void tickPost(GuardConfig cfg) {
        double away = position().distanceTo(post);
        if (returnTicks < 0 && away > cfg.wanderBlocks + 3) returnTicks = 0;
        if (returnTicks >= 0) {
            if (away < 1.5) {
                returnTicks = -1;
                idleTicks = 200;
            } else {
                returnTicks++;
                if (returnTicks > 600) {
                    goHome();
                } else if ((getNavigation().isDone() || returnTicks % 40 == 1) && (onGround() || isInWater())) {
                    Path path = getNavigation().createPath(BlockPos.containing(post), 0);
                    // From far away the search ends early; walk that part and look again from there.
                    boolean closer = path != null && path.getEndNode() != null && path.getEndNode().asVec3().distanceTo(post) < away - 4;
                    if (path == null || !path.canReach() && !closer) goHome();
                    else getNavigation().moveTo(path, 1.0);
                }
                return;
            }
        }
        if (--idleTicks <= 0) {
            idleTicks = 160 + random.nextInt(240);
            if (away > 1) {
                // Fenced in, or down a hole he can't climb out of.
                Path path = getNavigation().createPath(BlockPos.containing(post), 0);
                if (path == null || !path.canReach()) goHome();
                else getNavigation().moveTo(path, 0.9);
            } else if (cfg.wanderBlocks >= 1) {
                Vec3 at = LandRandomPos.getPos(this, (int) Math.ceil(cfg.wanderBlocks), 2);
                if (at != null && at.distanceTo(post) <= cfg.wanderBlocks) getNavigation().moveTo(at.x, at.y, at.z, 0.9);
            }
        }
        if (lookTicks > 0) lookTicks--;
        else if (tickCount % 10 == 0) lookAt = level().getNearestPlayer(this, 8);
        if (lookAt != null && lookAt.isAlive() && lookAt.level() == level() && hasLineOfSight(lookAt)) {
            getLookControl().setLookAt(lookAt, 20, 30);
        } else if (getNavigation().isDone() && away < 1.5) {
            Vec3 out = getEyePosition().add(Vec3.directionFromRotation(0, postYaw).scale(8));
            getLookControl().setLookAt(out.x, out.y, out.z, 10, 30);
        }
    }

    private void goHome() {
        if (post == null) return;
        getNavigation().stop();
        puff();
        teleportTo(post.x, post.y, post.z);
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        setYRot(postYaw);
        setYHeadRot(postYaw);
        puff();
        returnTicks = -1;
        idleTicks = 200;
    }

    private void puff() {
        if (level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.POOF, getX(), getY() + 1, getZ(), 14, 0.3, 0.6, 0.3, 0.02);
    }

    // ---- shooting --------------------------------------------------------------------------------

    private Mob findThreat(GuardConfig cfg) {
        Mob best = null;
        double bestScore = Double.MAX_VALUE;
        for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(cfg.shootRange))) {
            // Whoever is after a player goes first, then the nearest.
            double score = distanceToSqr(mob) + (mob.getTarget() instanceof Player ? 0 : 10000);
            if (score < bestScore && isThreat(mob, cfg)) {
                best = mob;
                bestScore = score;
            }
        }
        return best;
    }

    private boolean isThreat(Mob mob, GuardConfig cfg) {
        if (!mob.isAlive() || mob.level() != level() || mob.isInvulnerable() || mob.isNoAi() || distanceTo(mob) > cfg.shootRange) return false;
        if (mob instanceof OwnableEntity pet && pet.getOwnerUUID() != null) return false;
        // Endermen, zombified piglins and the like are only a threat while they are after a player.
        boolean hostile = mob.getTarget() instanceof Player ? !(mob instanceof AbstractGolem) : mob instanceof Enemy && !(mob instanceof NeutralMob);
        return hostile && !cfg.neverShoot.contains(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString()) && hasLineOfSight(mob);
    }

    private boolean ready() {
        return cooldown <= 0 && aimTicks >= AIM_TICKS;
    }

    private void face(LivingEntity target) {
        getLookControl().setLookAt(target, 45, 45);
    }

    /** Hits only the target, never someone in between. */
    private void shoot(LivingEntity target, ResourceKey<DamageType> type, float damage, GuardConfig cfg) {
        cooldown = (int) Math.round(cfg.secondsBetweenShots * 20);
        level().broadcastEntityEvent(this, SHOT_EVENT);
        playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 2.0F, 0.6F);
        playSound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 0.6F);
        if (level() instanceof ServerLevel sl) {
            Vec3 muzzle = getEyePosition().subtract(0, 0.3, 0);
            Vec3 way = target.getBoundingBox().getCenter().subtract(muzzle);
            double length = way.length();
            way = way.normalize();
            for (double d = 1.8; d < length; d += 0.8) {
                Vec3 at = muzzle.add(way.scale(d));
                sl.sendParticles(d < 3 ? ParticleTypes.SMOKE : ParticleTypes.CRIT, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            }
        }
        target.hurt(new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), this), damage);
    }

    // ---- players who hit him ---------------------------------------------------------------------

    /** Every direct hit by a player ends here, before the game looks at whether he can be hurt. */
    @Override
    public boolean skipAttackInteraction(Entity attacker) {
        if (attacker instanceof ServerPlayer player) {
            flinch(damageSources().playerAttack(player), player);
            punched(player, GuardConfig.get().secondsBetweenPunches);
        }
        return true;
    }

    /** Arrows and spells of players count as punches. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof ServerPlayer player) {
            boolean swordSweep = source.is(DamageTypes.PLAYER_ATTACK) && source.getDirectEntity() == player;
            if (!swordSweep) {
                flinch(source, source.getDirectEntity() != null ? source.getDirectEntity() : player);
                punched(player, source.getDirectEntity() instanceof Projectile ? GuardConfig.get().secondsBetweenPunches : SECONDS_BETWEEN_AREA_HITS);
            }
        }
        return false;
    }

    private int lastFlinch = -100;

    /**
     * A hit looks and sounds like one (red flash, hurt sound) and nudges him back a little, but takes no health:
     * the game still thinks he can't be hurt. As often as a normal mob can be hurt (every 10 ticks).
     */
    private void flinch(DamageSource source, Entity from) {
        if (tickCount - lastFlinch < 10) return;
        lastFlinch = tickCount;
        level().broadcastDamageEvent(this, source);
        Vec3 away = new Vec3(getX() - from.getX(), 0, getZ() - from.getZ());
        if (away.lengthSqr() < 1.0E-4) away = Vec3.directionFromRotation(0, from.getYRot());
        away = away.normalize().scale(0.18);
        setDeltaMovement(getDeltaMovement().add(away.x, onGround() ? 0.08 : 0, away.z));
        hurtMarked = true;
    }

    /** Explosions don't reach hurt(), but one set off by a player counts as well. */
    @Override
    public boolean ignoreExplosion(Explosion explosion) {
        if (explosion.getIndirectSourceEntity() instanceof ServerPlayer player) punched(player, SECONDS_BETWEEN_AREA_HITS);
        return true;
    }

    private void punched(ServerPlayer player, double secondsBetween) {
        UUID id = player.getUUID();
        // Wide swings at a mob beside him also hit him.
        if (id.equals(hunted) || id.equals(arresting) || threat != null || sinceThreat < FIGHT_TICKS) return;
        GuardConfig cfg = GuardConfig.get();
        long now = level().getGameTime();
        Offence offence = offences.computeIfAbsent(id, k -> new Offence());
        if (now - offence.last > cfg.forgetAfterSeconds * 20) offence.punches = 0;
        else if (offence.punches > 0 && now - offence.last < secondsBetween * 20) return;
        offence.last = now;
        offence.punches++;
        int warnings = cfg.warnings.size();
        if (player.isCreative() || player.isSpectator()) {
            offence.punches = Math.min(offence.punches, warnings);
            if (warnings == 0) return;
        }
        lookAt = player;
        lookTicks = 60;
        if (offence.punches <= warnings) {
            say(player, cfg.warnings.get(offence.punches - 1));
            return;
        }
        suspect = id;
        suspectUntil = now + (long) (cfg.lowerRifleAfterSeconds * 20);
        if (offence.punches == warnings + 1) say(player, cfg.rifleOutLine);
        else if (offence.punches == warnings + 2) say(player, cfg.finalLine);
        else if (hunted == null) { // one at a time; the next punch counts again
            hunted = id;
            huntedShotAt = false;
            sinceShot = 0;
        }
    }

    // ---- right-click: a chat, then annoyed, then only a shake of the head -------------------------

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        return clicked(player, hand);
    }

    /** Called from {@link GuardEvents#interact}, which stops name tags, leads and the like before they reach him. */
    public InteractionResult clicked(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        // Busy with a fight, a hunt or an arrest: no time to chat.
        if (isAiming() || arresting != null || hunted != null || threat != null || sp.isSpectator()) return InteractionResult.CONSUME;
        GuardConfig cfg = GuardConfig.get();
        long now = level().getGameTime();
        Pester p = pesters.computeIfAbsent(sp.getUUID(), k -> new Pester());
        double gap = p.ignoring ? cfg.calmDownSeconds : cfg.pesterSeconds;
        if (p.clicks > 0 && now - p.last > gap * 20) { p.clicks = 0; p.ignoring = false; p.said.clear(); }
        // Spam guard: clicks closer together than clickCooldownSeconds do nothing (no line, not counted).
        if (p.clicks > 0 && now - p.last < Math.round(cfg.clickCooldownSeconds * 20)) return InteractionResult.CONSUME;
        p.clicks++;
        p.last = now;
        if (pesters.size() > 64) pesters.entrySet().removeIf(e -> now - e.getValue().last > 20L * 3600);
        getNavigation().stop();
        // He stays put while someone talks to him, instead of strolling off mid-sentence.
        idleTicks = Math.max(idleTicks, 240);
        int friendly = cfg.friendlyClicks, annoyed = cfg.annoyedClicks;
        if (p.ignoring || p.clicks > friendly + annoyed + (cfg.lastStrawLine.isBlank() ? 0 : 1)) {
            p.ignoring = true;
            // No words any more: he looks at them and shakes his head.
            lookAt = sp;
            lookTicks = 40;
            shakeHead();
            return InteractionResult.CONSUME;
        }
        lookAt = sp;
        lookTicks = 80;
        if (p.clicks <= friendly && !cfg.chatLines.isEmpty()) {
            say(sp, pickLine(cfg.chatLines, p).replace("{greeting}", greeting()), SoundEvents.VILLAGER_AMBIENT, 0.85F);
        } else if (p.clicks <= friendly + annoyed && !cfg.annoyedLines.isEmpty()) {
            say(sp, pickLine(cfg.annoyedLines, p), SoundEvents.VILLAGER_NO, 0.8F);
        } else {
            p.ignoring = true;
            say(sp, cfg.lastStrawLine, SoundEvents.VILLAGER_NO, 0.7F);
        }
        return InteractionResult.CONSUME;
    }

    /** Never the same line twice in a row. */
    private String pickLine(List<String> lines, Pester p) {
        List<String> fresh = lines.stream().filter(l -> !p.said.contains(l)).toList();
        if (fresh.isEmpty()) {
            p.said.removeAll(lines);
            fresh = lines;
        }
        String line = fresh.get(random.nextInt(fresh.size()));
        p.said.add(line);
        return line;
    }

    private String greeting() {
        long t = level().getDayTime() % 24000L;
        String g = t < 6000 ? "Selamat pagi" : t < 9000 ? "Selamat siang" : t < 12000 ? "Selamat sore" : "Selamat malam";
        return g;
    }

    private void shakeHead() {
        level().broadcastEntityEvent(this, SHAKE_EVENT);
        double near = GuardConfig.get().talkBlocks;
        for (ServerPlayer p : ((ServerLevel) level()).players()) {
            if (p.distanceTo(this) > Math.max(near, 6)) continue;
            p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.VILLAGER_NO), SoundSource.NEUTRAL, getX(), getEyeY(), getZ(), 0.6F, 0.85F, random.nextLong()));
        }
    }

    /** True while the vanilla "unhappy villager" head sway runs. Client only. */
    public boolean isShakingHead() {
        return shake > 0;
    }

    /** Only to the player it is for and whoever stands close by, not to everyone roaming around. */
    private void say(ServerPlayer to, String line) {
        say(to, line, SoundEvents.VILLAGER_NO, 0.85F);
    }

    private void say(ServerPlayer to, String line, SoundEvent sound, float pitch) {
        Component text = Component.empty().append(getDisplayName().copy().withStyle(ChatFormatting.GOLD))
                .append(Component.literal(": " + line.replace("{player}", to.getGameProfile().getName())));
        double near = GuardConfig.get().talkBlocks;
        for (ServerPlayer p : ((ServerLevel) level()).players()) {
            if (p != to && p.distanceTo(this) > near) continue;
            p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.NEUTRAL, getX(), getEyeY(), getZ(), 1.0F, pitch, random.nextLong()));
            if (!line.isBlank()) p.sendSystemMessage(text);
        }
    }

    /** Null when there is no longer anyone to shoot: gone, dead, in another dimension, or in creative. */
    private ServerPlayer findPlayer(UUID id) {
        return level().getPlayerByUUID(id) instanceof ServerPlayer p && p.isAlive() && !p.isCreative() && !p.isSpectator() ? p : null;
    }

    // ---- client ----------------------------------------------------------------------------------

    @Override
    public void handleEntityEvent(byte id) {
        if (id == SHOT_EVENT) recoil = RECOIL_TICKS;
        else if (id == SHAKE_EVENT) shake = SHAKE_TICKS;
        else super.handleEntityEvent(id);
    }

    /** Square to the target while aiming, like a pillager. */
    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                if (isAiming()) yBodyRot = yHeadRot;
                else super.clientTick();
            }
        };
    }

    // ---- saving ----------------------------------------------------------------------------------

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (post == null) return;
        tag.putString("PostDimension", level().dimension().location().toString());
        tag.putDouble("PostX", post.x);
        tag.putDouble("PostY", post.y);
        tag.putDouble("PostZ", post.z);
        tag.putFloat("PostYaw", postYaw);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // Taken to another dimension by a command: his post is wherever he ends up.
        if (tag.getString("PostDimension").equals(level().dimension().location().toString())) setPost(new Vec3(tag.getDouble("PostX"), tag.getDouble("PostY"), tag.getDouble("PostZ")), tag.getFloat("PostYaw"));
    }

    // ---- nothing hurts, moves or removes him -----------------------------------------------------

    @Override public void kill() {}
    @Override protected void onBelowWorld() { goHome(); }
    @Override public boolean isInvulnerableTo(DamageSource source) { return true; }
    @Override public boolean canBeAffected(MobEffectInstance effect) { return false; }
    @Override public boolean isAffectedByPotions() { return false; }
    @Override public boolean canFreeze() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public void push(Entity entity) {}
    @Override protected void doPush(Entity entity) {}
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override protected boolean canRide(Entity vehicle) { return false; }
    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) { resetFallDistance(); }
}
