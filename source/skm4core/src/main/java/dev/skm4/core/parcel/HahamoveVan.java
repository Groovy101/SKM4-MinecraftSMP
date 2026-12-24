package dev.skm4.core.parcel;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The Hahamove van. Drives in along a planned route, parks beside its player (everyone nearby sees and hears it), lets the rider
 * out, and drives off ahead (round corners where it can, see VanPathfinder), or reverses out the way it came when there is
 * no room ahead. Players bump into it (three solid VanParts along its length); one that stays in its way while it drives
 * hears a honk, sees it slow down, and then gets run over. It appears and vanishes in a puff of smoke. It passes through
 * blocks, can't be hurt or ridden, and is never saved.
 */
public class HahamoveVan extends Entity {
    public enum Phase { ARRIVING, PARKED, LEAVING }

    private static final EntityDataAccessor<Boolean> DOORS = SynchedEntityData.defineId(HahamoveVan.class, EntityDataSerializers.BOOLEAN);

    private static final double TOP_SPEED = 0.32, ACCEL = 0.012, BRAKE = 0.014;
    /** Speed while someone stands in the way, before it loses patience. */
    private static final double CRAWL = 0.07;
    private static final int PATIENCE = 60;
    private static final net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> RUN_OVER =
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE, dev.skm4.core.SKM4Core.id("hahamove_van"));
    /** Along the van from its middle: tail, middle, nose. */
    private static final double[] PART_AT = {-1.1, 0, 1.1};
    /** Hits it takes before it blows up: a fist takes 1 off, a sword 2, a strong sword 3. */
    private static final int HIT_POINTS = 12;
    private int hitPoints = HIT_POINTS, lastHit = -100, lastHitHonk = -100;
    private boolean wrecked;

    private UUID recipient;
    private Phase phase = Phase.ARRIVING;
    private int phaseTicks;
    private List<Vec3> route;
    private boolean backwards;
    private double along, speed;
    private float parkedYaw;
    private Vec3 stop;
    private int doorsUntil = -1;
    private Runnable onParked;
    HahamoveRider rider;

    private final VanPart[] parts;
    private int blockedTicks, clearTicks, warnedAt = -100;
    private final Map<UUID, Integer> hitUntil = new HashMap<>();

    // client: wheel turn, smooth movement
    public float wheelTurn, wheelTurnO;
    public float doorOpen, doorOpenO;
    private int lerpSteps;
    private double lerpX, lerpY, lerpZ, lerpYRot, lerpXRot;

    public HahamoveVan(EntityType<? extends HahamoveVan> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
        this.parts = new VanPart[PART_AT.length];
        for (int i = 0; i < parts.length; i++) parts[i] = new VanPart(this);
        // Ids for the parts right after the van's own, like the ender dragon.
        this.setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override public boolean isMultipartEntity() { return true; }
    @Override public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() { return parts; }

    /** Lines the solid parts up with the van's heading. Both sides do it, so players collide smoothly. */
    private void placeParts() {
        Vec3 f = VanRoute.forward(getYRot());
        for (int i = 0; i < parts.length; i++) {
            Vec3 at = position().add(f.scale(PART_AT[i]));
            parts[i].setOldPosAndRot();
            parts[i].setPos(at.x, at.y, at.z);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DOORS, false);
    }

    public void setup(ServerPlayer player, VanRoute.Plan plan, Runnable onParked) {
        this.recipient = player.getUUID();
        this.route = plan.in();
        this.parkedYaw = plan.yaw();
        this.stop = plan.stop();
        this.onParked = onParked;
        this.along = 0;
        this.speed = TOP_SPEED * 0.8;
        place();
        poof();
    }

    public Phase phase() { return phase; }
    public float parkedYaw() { return parkedYaw; }
    public Vec3 stop() { return stop; }

    /** Just outside the sliding door, at ground height. */
    public Vec3 doorSpot() {
        return stop.add(VanRoute.left(parkedYaw).scale(1.75)).add(VanRoute.forward(parkedYaw).scale(0.4));
    }

    /** Behind the rear doors. */
    public Vec3 rearSpot() {
        return stop.add(VanRoute.forward(parkedYaw).scale(-2.9));
    }

    public void openDoors(int ticks) {
        if (!entityData.get(DOORS)) sound(SoundEvents.BARREL_OPEN, 0.8F, 0.8F);
        entityData.set(DOORS, true);
        doorsUntil = tickCount + ticks;
    }

    public boolean doorsOpen() {
        return entityData.get(DOORS);
    }

    // ---- server ----------------------------------------------------------------------------------

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            tickClient();
            return;
        }
        if (secondBeep >= 0 && secondBeep-- == 0) horn();
        // Badly dented: smoke from under the bonnet.
        if (hitPoints <= HIT_POINTS / 2 && tickCount % 4 == 0 && level() instanceof ServerLevel sl) {
            Vec3 hood = position().add(VanRoute.forward(getYRot()).scale(1.6));
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, hood.x, hood.y + 1.7, hood.z, 1, 0.3, 0.1, 0.3, 0.01);
        }
        phaseTicks++;
        ServerPlayer player = recipient == null ? null : (ServerPlayer) level().getPlayerByUUID(recipient);
        if (player == null || !player.isAlive() || route == null || player.distanceToSqr(this) > 96 * 96) {
            // Its customer is gone: quietly if nobody sees it, else in a puff.
            dev.skm4.core.SKM4Core.LOG.info("[SKM4 hahamove] van's customer gone or far ({})", unseen() ? "quietly" : "puff");
            if (unseen()) discard();
            else vanish();
            return;
        }
        if (doorsUntil >= 0 && tickCount >= doorsUntil) {
            doorsUntil = -1;
            entityData.set(DOORS, false);
            sound(SoundEvents.BARREL_CLOSE, 0.8F, 0.8F);
        }
        switch (phase) {
            case ARRIVING -> {
                road();
                if (drive()) {
                    phase = Phase.PARKED;
                    phaseTicks = 0;
                    speed = 0;
                    honk();
                    // Starts looking for its road away now, a bit each tick, so it knows the way when the rider is back.
                    if (level() instanceof ServerLevel sl) search = new VanPathfinder.FreeSearch(sl, stop, parkedYaw, eyes(stop), 4, VanPathfinder.FREE_NODES);
                }
            }
            case PARKED -> {
                searching();
                if (phaseTicks == 12 && onParked != null) onParked.run();
                boolean riderGone = rider == null || rider.isRemoved();
                if (phaseTicks > 30 && riderGone && !doorsOpen()) depart();
            }
            case LEAVING -> {
                if (searching() || phaseTicks < 14) return; // a moment for the door to shut and the engine to start
                if (phaseTicks == 14) honk();
                road();
                extendRoad();
                // Its road away ends out of sight where it can: it pulls up there and is gone (no puff) once nobody
                // sees it. Only someone staring at it for two minutes sees it go in a puff.
                if (drive()) {
                    speed = 0;
                    waited++;
                    if (phaseTicks % 5 == 0 && unseen()) {
                        dev.skm4.core.SKM4Core.LOG.info("[SKM4 hahamove] van gone out of sight at {} {} {}", (int) getX(), (int) getY(), (int) getZ());
                        discard();
                    } else if (waited > 2400) vanish();
                }
            }
        }
    }

    private void depart() {
        phase = Phase.LEAVING;
        phaseTicks = 0;
        sound(SoundEvents.IRON_DOOR_CLOSE, 0.7F, 1.3F);
        waited = 0;
        backwards = false;
        // If no road turns up: the old short drive ahead, else back the way it came.
        List<Vec3> ahead = null;
        if (level() instanceof ServerLevel sl) {
            ServerPlayer player = recipient == null ? null : (ServerPlayer) sl.getPlayerByUUID(recipient);
            if (player != null) ahead = VanPathfinder.exit(sl, player, stop, parkedYaw);
            if (ahead == null) ahead = VanRoute.exit(sl, stop, parkedYaw);
            if (search == null) search = new VanPathfinder.FreeSearch(sl, stop, parkedYaw, eyes(stop), 4, VanPathfinder.FREE_NODES);
        }
        fallbackBack = ahead == null && route.size() >= 4;
        if (ahead != null) fallback = ahead;
        else if (fallbackBack) {
            fallback = new java.util.ArrayList<>(route);
            java.util.Collections.reverse(fallback);
        } else fallback = null;
        route = new java.util.ArrayList<>(List.of(stop, stop));
        if (search == null && fallback != null) {
            route = fallback;
            backwards = fallbackBack;
        }
        along = 0;
        speed = 0;
    }

    // ---- the road away (same as the Gerak car) ---------------------------------------------------

    private VanPathfinder.FreeSearch search, nextSearch;
    private List<Vec3> fallback;
    private boolean fallbackBack, placedOnce;
    private int legs, waited;

    /** One tick of the road search; true while it runs and it is leaving (it holds still meanwhile). */
    private boolean searching() {
        if (search == null) return false;
        boolean finished = search.stepBudget(level().getGameTime());
        if (!finished || phase != Phase.LEAVING) return phase == Phase.LEAVING;
        List<Vec3> road = search.result();
        search = null;
        if (road != null) route = road;
        else if (fallback != null) {
            route = fallback;
            backwards = fallbackBack;
        }
        along = 0;
        speed = 0;
        dev.skm4.core.SKM4Core.LOG.info("[SKM4 hahamove] van leaves: {}", road != null ? "road of " + (road.size() / 2) + " blocks"
                : fallback == null ? "boxed in, stays" : fallbackBack ? "backs out" : "straight ahead");
        return false;
    }

    /** A road that ends where someone would still see it gets the next road joined on, so it drives on smoothly. */
    private void extendRoad() {
        if (!(level() instanceof ServerLevel sl) || route.size() < 3) return;
        double left = (route.size() - 1) * VanRoute.STEP - along;
        if (nextSearch == null) {
            if (legs >= 3 || left > 26) return;
            Vec3 end = route.getLast(), prev = route.get(route.size() - 3);
            legs++;
            boolean seen = false;
            for (Vec3 eye : eyes(end)) if (VanRoute.sees(sl, eye, end.add(0, 1.2, 0))) { seen = true; break; }
            if (!seen) return;
            float yaw = (float) (Math.atan2(end.z - prev.z, end.x - prev.x) * Mth.RAD_TO_DEG) - 90F;
            nextSearch = new VanPathfinder.FreeSearch(sl, end, yaw, eyes(end), -1, VanPathfinder.FREE_NODES);
            return;
        }
        if (!nextSearch.stepBudget(level().getGameTime())) return;
        List<Vec3> more = nextSearch.result();
        nextSearch = null;
        if (more == null || more.size() < 2 || backwards) return;
        List<Vec3> joined = new java.util.ArrayList<>(route);
        joined.addAll(more.subList(1, more.size()));
        route = joined;
    }

    /** Where the players near a point look from. */
    private List<Vec3> eyes(Vec3 at) {
        List<Vec3> out = new java.util.ArrayList<>();
        if (level() instanceof ServerLevel sl) for (ServerPlayer p : sl.players())
            if (!p.isSpectator() && p.distanceToSqr(at) < 72 * 72) out.add(p.getEyePosition());
        return out;
    }

    /** No player within 64 blocks has a clear line of sight to it. */
    private boolean unseen() {
        if (!(level() instanceof ServerLevel sl)) return true;
        Vec3 mid = position().add(0, 1.2, 0);
        for (ServerPlayer p : sl.players())
            if (!p.isSpectator() && p.distanceToSqr(this) < 64 * 64 && VanRoute.sees(sl, p.getEyePosition(), mid)) return false;
        return true;
    }

    /** Moves along the route; true at its end. */
    private boolean drive() {
        double length = (route.size() - 1) * VanRoute.STEP;
        double left = length - along;
        double top = backwards ? TOP_SPEED * 0.6 : TOP_SPEED;
        if (phase == Phase.ARRIVING || phase == Phase.LEAVING) top = Math.min(top, Math.sqrt(2 * BRAKE * Math.max(0, left)) + 0.02);
        if (blockedTicks > 0 && blockedTicks <= PATIENCE) top = Math.min(top, CRAWL);
        speed = speed > top ? Math.max(top, speed - BRAKE * 3) : Math.min(top, speed + ACCEL);
        along = Math.min(length, along + speed);
        place();
        return along >= length - 1.0E-3;
    }

    /** Puts the van at `along`: height and tilt from where its axles stand, facing along the route. */
    private void place() {
        Vec3 mid = at(along);
        Vec3 ahead = at(along + 1.25), behind = at(along - 1.25);
        if (backwards) {
            Vec3 t = ahead;
            ahead = behind;
            behind = t;
        }
        Vec3 dir = ahead.subtract(behind);
        float yaw;
        if (dir.horizontalDistanceSqr() < 1.0E-4) {
            yaw = phase == Phase.ARRIVING && route.size() < 2 ? parkedYaw : getYRot();
        } else {
            yaw = (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90F;
        }
        if (phase == Phase.PARKED || phase == Phase.ARRIVING && along >= (route.size() - 1) * VanRoute.STEP - 1.0E-3) yaw = parkedYaw;
        // Eases round: the faster it goes the quicker it turns, never a snap.
        else if (placedOnce) yaw = Mth.approachDegrees(getYRot(), yaw, 3F + (float) speed * 50F);
        placedOnce = true;
        double y = Math.max(mid.y, (ahead.y + behind.y) / 2);
        // Nose up is negative, like a mob looking up.
        float pitch = (float) -(Mth.atan2(ahead.y - behind.y, 2.5) * Mth.RAD_TO_DEG);
        setPos(mid.x, y, mid.z);
        setYRot(yaw);
        setXRot(Mth.clamp(pitch, -30, 30));
        setYHeadRot(yaw);
        placeParts();
    }

    // ---- people in the road ----------------------------------------------------------------------

    /**
     * Someone standing in front of the moving van gets a honk and the van slows to a crawl; if they are still there after
     * PATIENCE ticks it drives on, and whoever it touches with its front is hit and thrown aside.
     */
    private void road() {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 dir = VanRoute.forward(getYRot()).scale(backwards ? -1 : 1);
        Vec3 side = VanRoute.left(getYRot());
        double nose = 2.05 + 0.3;
        boolean blocked = false;
        for (ServerPlayer p : sl.players()) {
            if (p.isSpectator() || !p.isAlive() || p.distanceToSqr(this) > 12 * 12) continue;
            Vec3 rel = p.position().subtract(position());
            if (rel.y < -1.2 || rel.y > 2.2) continue;
            double a = rel.dot(dir), s = rel.dot(side);
            if (Math.abs(s) > 1.0 + 0.3) continue;
            if (a > nose + speed + 0.05 && a < nose + 7) blocked = true;
            else if (a > 0.2 && a <= nose + speed + 0.05 && speed > 0.03) runOver(sl, p, dir, side, s);
        }
        if (blocked) {
            clearTicks = 0;
            blockedTicks++;
            if (tickCount - warnedAt > 30) {
                warnedAt = tickCount;
                honk();
            }
        } else if (++clearTicks > 20) {
            blockedTicks = 0;
        }
    }

    private void runOver(ServerLevel sl, ServerPlayer p, Vec3 dir, Vec3 side, double s) {
        Integer until = hitUntil.get(p.getUUID());
        if (until != null && tickCount < until) return;
        hitUntil.put(p.getUUID(), tickCount + 20);
        float damage = (float) Mth.clamp(3 + speed * 25, 3, 12);
        p.hurt(new DamageSource(sl.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(RUN_OVER), this), damage);
        // Thrown to whichever side they stood on, and a little ahead.
        double away = s >= 0 ? 1 : -1;
        Vec3 push = side.scale(away * 0.9).add(dir.scale(0.35 + speed * 1.5)).add(0, 0.45, 0);
        p.setDeltaMovement(push);
        p.hurtMarked = true;
        sound(SoundEvents.ANVIL_LAND, 0.5F, 0.6F);
        warnedAt = tickCount;
        honk();
    }

    // ---- hits and wrecking --------------------------------------------------------------------------

    /** A player hit one of the parts. Only players dent it; at no hit points left it blows up. */
    boolean hurtPart(VanPart part, net.minecraft.world.damagesource.DamageSource source, float amount) {
        if (!(level() instanceof ServerLevel sl) || wrecked || isRemoved()) return false;
        if (!(source.getEntity() instanceof ServerPlayer attacker) || attacker instanceof net.neoforged.neoforge.common.util.FakePlayer
                || attacker.isSpectator()) return false;
        // Like a mob's hurt time: a hail of clicks or arrows doesn't count as many hits.
        if (tickCount - lastHit < 8) return false;
        lastHit = tickCount;
        hitPoints -= Mth.clamp(Math.round(amount / 3F), 1, 3);
        sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, part.getX(), part.getY() + 1.2, part.getZ(), 8, 0.5, 0.4, 0.5, 0.2);
        sl.playSound(null, part.getX(), part.getY() + 1, part.getZ(), SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.NEUTRAL, 0.7F, 0.9F + random.nextFloat() * 0.3F);
        if (hitPoints <= 0) {
            explode(sl, attacker);
            return true;
        }
        if (tickCount - lastHitHonk > 60) {
            lastHitHonk = tickCount;
            honk();
        }
        HahamoveManager.onVanHit(this, attacker);
        return true;
    }

    /**
     * Blows up: a big bang that knocks back and hurts players close by, never blocks, item frames, animals or other mobs
     * (a real explosion would, even with block damage off).
     */
    private void explode(ServerLevel sl, ServerPlayer attacker) {
        wrecked = true;
        Vec3 c = position().add(0, 1, 0);
        Vec3 f = VanRoute.forward(getYRot());
        sl.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        for (double d : PART_AT) {
            Vec3 at = position().add(f.scale(d));
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, at.x, at.y + 1, at.z, 3, 0.8, 0.6, 0.8, 0);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, at.x, at.y + 1, at.z, 25, 0.9, 0.7, 0.9, 0.05);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME, at.x, at.y + 0.8, at.z, 20, 0.8, 0.5, 0.8, 0.06);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.LAVA, at.x, at.y + 1, at.z, 5, 0.6, 0.4, 0.6, 0);
        }
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.NEUTRAL, 4.0F, 0.9F + random.nextFloat() * 0.2F);
        for (ServerPlayer p : sl.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(6))) {
            double d = p.position().add(0, 1, 0).distanceTo(c);
            if (d > 6 || p.isSpectator()) continue;
            double k = 1 - d / 6;
            p.hurt(damageSources().explosion(this, attacker), (float) (7 * k));
            Vec3 away = p.position().subtract(c).multiply(1, 0, 1);
            if (away.lengthSqr() < 1e-4) away = new Vec3(1, 0, 0);
            p.setDeltaMovement(p.getDeltaMovement().add(away.normalize().scale(1.3 * k)).add(0, 0.5 * k, 0));
            p.hurtMarked = true;
        }
        HahamoveManager.onVanWrecked(this, attacker);
        discard();
    }

    // ---- appearing and vanishing -----------------------------------------------------------------

    /** Gone in a puff of smoke. */
    public void vanish() {
        dev.skm4.core.SKM4Core.LOG.info("[SKM4 hahamove] van gone in a puff at {} {} {}", (int) getX(), (int) getY(), (int) getZ());
        poof();
        discard();
    }

    private void poof() {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 f = VanRoute.forward(getYRot());
        for (double d : PART_AT) {
            Vec3 at = position().add(f.scale(d));
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, at.x, at.y + 1, at.z, 45, 1.0, 0.8, 1.0, 0.08);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, at.x, at.y + 0.9, at.z, 30, 1.0, 0.7, 1.0, 0.03);
            // The big white puff of an explosion, without its sound or damage.
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, at.x, at.y + 1, at.z, 2, 0.6, 0.5, 0.6, 0);
        }
        sl.playSound(null, getX(), getY() + 1, getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.8F, 0.7F);
        sl.playSound(null, getX(), getY() + 1, getZ(), SoundEvents.PUFFER_FISH_BLOW_UP, SoundSource.NEUTRAL, 0.9F, 0.6F);
    }

    private Vec3 at(double d) {
        double i = Mth.clamp(d / VanRoute.STEP, 0, route.size() - 1);
        int a = (int) Math.floor(i);
        int b = Math.min(route.size() - 1, a + 1);
        Vec3 p = route.get(a), q = route.get(b);
        double t = i - a;
        // Past the ends, carry on in a straight line.
        if (d < 0 && route.size() > 1) return route.get(0).add(route.get(0).subtract(route.get(1)).scale(-d / VanRoute.STEP));
        double end = (route.size() - 1) * VanRoute.STEP;
        if (d > end && route.size() > 1) {
            Vec3 last = route.getLast(), prev = route.get(route.size() - 2);
            return last.add(last.subtract(prev).scale((d - end) / VanRoute.STEP));
        }
        return p.lerp(q, t);
    }

    private void honk() {
        // Beep beep: the horn twice, the second 6 ticks later from tick() (a server TickTask runs at once, not on its tick).
        horn();
        secondBeep = 6;
    }

    /** Ticks until the second beep of a honk, or -1. */
    private int secondBeep = -1;

    /**
     * One beep, sent to each player on their own: clear up close, duller and echoing further off (Minecraft by itself only
     * makes a sound quieter with distance). Played at the van, so it comes from the van's direction.
     */
    private void horn() {
        if (isRemoved() || !(level() instanceof ServerLevel sl)) return;
        long seed = sl.getRandom().nextLong();
        for (ServerPlayer p : sl.players()) {
            double d = Math.sqrt(p.distanceToSqr(this));
            if (d > 72) continue;
            SoundEvent horn = d < 14 ? dev.skm4.core.SkmRegistry.VAN_HORN.get()
                    : d < 30 ? dev.skm4.core.SkmRegistry.VAN_HORN_MID.get() : dev.skm4.core.SkmRegistry.VAN_HORN_FAR.get();
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(horn),
                    SoundSource.NEUTRAL, getX(), getY() + 1, getZ(), 1.2F, 1.0F, seed));
        }
    }

    /** Heard by everyone nearby, like any vehicle. */
    private void sound(Holder<SoundEvent> sound, float vol, float pitch) {
        if (!isRemoved() && !level().isClientSide) level().playSound(null, getX(), getY() + 1, getZ(), sound, SoundSource.NEUTRAL, vol, pitch);
    }

    private void sound(SoundEvent sound, float vol, float pitch) {
        sound(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), vol, pitch);
    }

    // ---- client ----------------------------------------------------------------------------------

    private void tickClient() {
        if (lerpSteps > 0) {
            lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, lerpXRot);
            lerpSteps--;
        }
        placeParts();
        wheelTurnO = wheelTurn;
        Vec3 moved = new Vec3(getX() - xo, 0, getZ() - zo);
        double forwardMove = moved.dot(VanRoute.forward(getYRot()));
        // Wheel radius 5 px: one turn every 2 * PI * 5/16 blocks.
        wheelTurn += (float) (forwardMove / (5 / 16.0) * Mth.RAD_TO_DEG);
        // Standing still, the square wheels settle flat on the ground.
        if (Math.abs(forwardMove) < 1.0E-3) wheelTurn = Mth.approach(wheelTurn, Math.round(wheelTurn / 90F) * 90F, 6F);
        doorOpenO = doorOpen;
        doorOpen = Mth.approach(doorOpen, entityData.get(DOORS) ? 1 : 0, 0.12F);
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYRot = yRot;
        lerpXRot = xRot;
        lerpSteps = 3;
    }

    @Override public double lerpTargetX() { return lerpSteps > 0 ? lerpX : getX(); }
    @Override public double lerpTargetY() { return lerpSteps > 0 ? lerpY : getY(); }
    @Override public double lerpTargetZ() { return lerpSteps > 0 ? lerpZ : getZ(); }
    @Override public float lerpTargetXRot() { return lerpSteps > 0 ? (float) lerpXRot : getXRot(); }
    @Override public float lerpTargetYRot() { return lerpSteps > 0 ? (float) lerpYRot : getYRot(); }

    // ---- a pure prop -------------------------------------------------------------------------------

    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean dampensVibrations() { return true; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
    @Override protected boolean canAddPassenger(Entity passenger) { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean displayFireAnimation() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}
