package dev.skm4.core.ride;

import dev.skm4.core.parcel.VanRoute;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * The Gerak car: drives in along a planned route (same planner as the Hahamove van), parks beside its caller and waits
 * with the driver inside until the caller presses Go. Up to three players sit in it. It then drives off, the riders'
 * screens fade, and GerakManager moves everyone to the destination, where a new car drives in and drops them off.
 * It passes through blocks, can't be hurt, and is never saved.
 */
public class GerakCar extends Entity {
    public enum Phase { ARRIVING, WAITING, DEPARTING, DROPPING, LEAVING }

    public static final int SEATS = 3;
    /**
     * Passenger seats in model pixels (Blockbench space: +X the car's right, Y up, front -Z), hip height.
     * Order: front left, rear left, rear right. The driver sits front right (DRIVER).
     */
    static final float[][] SEAT = {{-6F, 3F, -5F}, {-6F, 3F, 13F}, {6F, 3F, 13F}};
    public static final float[] DRIVER = {6F, 3F, -5F};

    /** Open doors, one bit each: 1 front left, 2 rear left, 4 rear right (the passenger seats 0-2), 8 front right (driver). */
    private static final EntityDataAccessor<Integer> DOORS = SynchedEntityData.defineId(GerakCar.class, EntityDataSerializers.INT);
    /** Who sits in each passenger seat (entity id, -1 free), so every client puts riders in the same seats. */
    @SuppressWarnings("unchecked")
    private static final EntityDataAccessor<Integer>[] SEAT_IDS = new EntityDataAccessor[]{
            SynchedEntityData.defineId(GerakCar.class, EntityDataSerializers.INT),
            SynchedEntityData.defineId(GerakCar.class, EntityDataSerializers.INT),
            SynchedEntityData.defineId(GerakCar.class, EntityDataSerializers.INT)};
    /** Just outside each door (same order as the bits), in model pixels: x, z. */
    private static final float[][] DOOR_AT = {{-27, -9}, {-27, 6.5F}, {27, 6.5F}, {27, -9}};
    private static final double TOP_SPEED = 0.34, ACCEL = 0.014, BRAKE = 0.016;

    UUID caller;
    private Phase phase = Phase.ARRIVING;
    private int phaseTicks;
    private List<Vec3> route;
    private boolean backwards;
    private double along, speed;
    private float parkedYaw;
    private Vec3 stop;
    private Runnable onParked;
    /** Set by GerakManager while it moves riders in or out, so the dismount block lets them go. */
    boolean letGo;
    private float lastYaw;
    private int doorsUntil = -1, secondBeep = -1;
    /** Doors held open for a while (a drop-off), on top of the ones opened by someone walking up. */
    private int forcedDoors, nearDoors;
    /** At the end of its drive in (a drop-off car stays in DROPPING until it leaves). */
    private boolean parked;
    /** Tick to drive off at after a drop-off, or -1. A server TickTask would run at once, not on its tick. */
    private int leaveAt = -1;

    // client
    public float wheelTurn, wheelTurnO;
    private int hmmIn = 30;
    public final float[] doorOpen = new float[4], doorOpenO = new float[4];
    private int lerpSteps;
    private double lerpX, lerpY, lerpZ, lerpYRot, lerpXRot;

    // ---- solid parts, hits, people in the road (as the Hahamove van) ----
    /** Along the car from its middle: tail, middle, nose. */
    private static final double[] PART_AT = {-1.55, 0, 1.55};
    private static final double CRAWL = 0.07;
    private static final int PATIENCE = 60;
    /** Hits it takes before it blows up: a fist takes 1 off, a sword 2, a strong sword 3. */
    private static final int HIT_POINTS = 12;
    private static final net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> RUN_OVER =
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE, dev.skm4.core.SKM4Core.id("gerak_car"));
    private final GerakPart[] parts;
    private int hitPoints = HIT_POINTS, lastHit = -100, lastHitHonk = -100;
    private boolean wrecked;
    private int blockedTicks, clearTicks, warnedAt = -100;
    private final java.util.Map<UUID, Integer> hitUntil = new java.util.HashMap<>();

    public GerakCar(EntityType<? extends GerakCar> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvulnerable(true);
        this.parts = new GerakPart[PART_AT.length];
        for (int i = 0; i < parts.length; i++) parts[i] = new GerakPart(this);
        // Ids for the parts right after the car's own, like the ender dragon.
        this.setId(ENTITY_COUNTER.getAndAdd(parts.length + 1) + 1);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) parts[i].setId(id + i + 1);
    }

    @Override public boolean isMultipartEntity() { return true; }
    @Override public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() { return parts; }

    /** Lines the solid parts up with the car's heading, on both sides so players collide smoothly. */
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
        builder.define(DOORS, 0);
        for (EntityDataAccessor<Integer> a : SEAT_IDS) builder.define(a, -1);
    }

    /** Drives in along plan.in() and parks at plan.stop(). */
    void setup(UUID caller, VanRoute.Plan plan, Phase phase, Runnable onParked) {
        this.caller = caller;
        this.route = plan.in();
        this.parkedYaw = plan.yaw();
        this.stop = plan.stop();
        this.phase = phase;
        this.onParked = onParked;
        this.along = 0;
        this.speed = TOP_SPEED * 0.8;
        this.parked = false;
        place();
        lastYaw = getYRot();
    }

    /** Stands parked at pos (no drive in): a drop-off where no route fits, or a ride that stopped on its way out. */
    void park(Vec3 pos, float yaw, Phase phase) {
        this.route = new ArrayList<>(List.of(pos));
        this.stop = pos;
        this.parkedYaw = yaw;
        this.phase = phase;
        this.phaseTicks = 0;
        this.along = 0;
        this.speed = 0;
        this.parked = true;
        setPos(pos.x, pos.y, pos.z);
        setYRot(yaw);
        setXRot(0);
        lastYaw = yaw;
        placeParts();
    }

    public Phase phase() { return phase; }
    public Vec3 stop() { return stop; }
    public float parkedYaw() { return parkedYaw; }
    int phaseTicks() { return phaseTicks; }

    /** Holds these doors open (bits as DOORS) for a while. */
    void openDoors(int mask, int ticks) {
        forcedDoors = mask;
        doorsUntil = tickCount + ticks;
        updateDoors();
    }

    public int doors() { return entityData.get(DOORS); }

    /** The doors of the seats someone sits in. */
    int occupiedDoors() {
        int mask = 0;
        for (int i = 0; i < SEATS; i++) if (seatTaken(i)) mask |= 1 << i;
        return mask;
    }

    private Vec3 doorPoint(int door) {
        Vec3 f = VanRoute.forward(getYRot()), right = VanRoute.left(getYRot()).scale(-1);
        return position().add(f.scale(-DOOR_AT[door][1] / 16.0)).add(right.scale(DOOR_AT[door][0] / 16.0));
    }

    /**
     * While it waits, a passenger door opens for someone allowed in who walks up to it, if nobody sits behind it; it shuts
     * when they walk off or sit down. The driver's door stays shut.
     */
    private void tickDoors() {
        if (phase != Phase.WAITING || !(level() instanceof ServerLevel sl)) {
            nearDoors = 0;
        } else if (tickCount % 2 == 0) {
            int mask = 0;
            for (int door = 0; door < SEATS; door++) {
                if (seatTaken(door)) continue;
                Vec3 at = doorPoint(door);
                double reach = (nearDoors & (1 << door)) != 0 ? 2.6 : 1.9;
                for (ServerPlayer p : sl.players()) {
                    if (p.isSpectator() || !p.isAlive() || p.isPassenger() || Math.abs(p.getY() - getY()) > 1.5) continue;
                    if (Math.hypot(p.getX() - at.x, p.getZ() - at.z) > reach || !GerakManager.mayBoard(this, p)) continue;
                    mask |= 1 << door;
                    break;
                }
            }
            nearDoors = mask;
        }
        if (doorsUntil >= 0 && tickCount >= doorsUntil) {
            doorsUntil = -1;
            forcedDoors = 0;
        }
        updateDoors();
    }

    private void updateDoors() {
        int was = entityData.get(DOORS), now = forcedDoors | nearDoors;
        if (was == now) return;
        if ((now & ~was) != 0) sound(SoundEvents.IRON_DOOR_OPEN, 0.6F, 1.4F);
        if ((was & ~now) != 0) sound(SoundEvents.IRON_DOOR_CLOSE, 0.6F, 1.4F);
        entityData.set(DOORS, now);
    }

    // ---- seats -----------------------------------------------------------------------------------

    private boolean seatTaken(int seat) {
        int id = entityData.get(SEAT_IDS[seat]);
        if (id < 0) return false;
        for (Entity e : getPassengers()) if (e.getId() == id) return true;
        return false;
    }

    /** The free seat whose door is closest to pos, or -1 if the car is full. */
    int freeSeatNear(Vec3 pos) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < SEATS; i++) {
            if (seatTaken(i)) continue;
            double d = doorPoint(i).distanceToSqr(pos.x, getY(), pos.z);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    void claimSeat(int seat, Entity e) {
        if (seat >= 0 && seat < SEATS) entityData.set(SEAT_IDS[seat], e.getId());
    }

    /** The seat a rider sits in; their place in the passenger list if none is set yet (a client before the data arrives). */
    int seatOf(Entity e) {
        for (int i = 0; i < SEATS; i++) if (entityData.get(SEAT_IDS[i]) == e.getId()) return i;
        return Mth.clamp(getPassengers().indexOf(e), 0, SEATS - 1);
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!level().isClientSide) for (EntityDataAccessor<Integer> a : SEAT_IDS) if (entityData.get(a) == passenger.getId()) entityData.set(a, -1);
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
        if (leaveAt >= 0 && tickCount >= leaveAt) {
            leaveAt = -1;
            depart(Phase.LEAVING);
        }
        if (route == null) {
            vanish();
            return;
        }
        phaseTicks++;
        // Badly dented: smoke from under the bonnet.
        if (hitPoints <= HIT_POINTS / 2 && tickCount % 4 == 0 && level() instanceof ServerLevel sl) {
            Vec3 hood = position().add(VanRoute.forward(getYRot()).scale(1.9));
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, hood.x, hood.y + 1.0, hood.z, 1, 0.3, 0.1, 0.3, 0.01);
        }
        tickDoors();
        switch (phase) {
            case ARRIVING, DROPPING -> {
                if (parked) searching(); // the road away, while the riders get out
                if (!parked) road();
                if (!parked && drive()) {
                    parked = true;
                    Phase was = phase;
                    phase = was == Phase.ARRIVING ? Phase.WAITING : Phase.DROPPING;
                    speed = 0;
                    honk();
                    if (onParked != null) {
                        Runnable r = onParked;
                        onParked = null;
                        r.run();
                    }
                }
            }
            case WAITING -> {
                // The driver asks "where to?" now and then until the caller presses Go or cancels.
                if (GerakManager.awaitingCaller(this) && --hmmIn <= 0) {
                    driverSay(random.nextInt(3) == 0 ? SoundEvents.VILLAGER_AMBIENT : SoundEvents.VILLAGER_TRADE);
                    hmmIn = 60 + random.nextInt(60);
                }
            }
            case DEPARTING -> {
                if (searching()) break;
                if (phaseTicks >= 10) {
                    road();
                    drive();
                }
            }
            case LEAVING -> {
                if (searching() || phaseTicks < 14) return;
                if (phaseTicks == 14) honk();
                road();
                extendRoad();
                // Its road away ends out of sight where it can: it pulls up there, engine running, and is gone (no puff)
                // once nobody sees it. Only someone staring at it for two minutes sees it go in a puff.
                if (drive()) {
                    speed = 0;
                    waited++;
                    if (phaseTicks % 5 == 0 && unseen()) {
                        dev.skm4.core.SKM4Core.LOG.info("[SKM4 gerak] car gone out of sight at {} {} {}", (int) getX(), (int) getY(), (int) getZ());
                        discard();
                    } else if (waited > 2400) {
                        dev.skm4.core.SKM4Core.LOG.info("[SKM4 gerak] car stared at for 2 min: gone in a puff at {} {} {}", (int) getX(), (int) getY(), (int) getZ());
                        vanish();
                    }
                    else if (waited == 20 && legs < 3 && level() instanceof ServerLevel sl) {
                        // Still in someone's sight at the end of its road: on to another road from here.
                        legs++;
                        stop = position();
                        parkedYaw = getYRot();
                        fallback = null;
                        search = new dev.skm4.core.parcel.VanPathfinder.FreeSearch(sl, stop, parkedYaw, eyes(), -1, dev.skm4.core.parcel.VanPathfinder.FREE_NODES);
                        route = new ArrayList<>(List.of(stop, stop));
                        along = 0;
                        waited = 0;
                    }
                }
            }
        }
        // Riders turn with the car, like in a boat.
        float turned = Mth.wrapDegrees(getYRot() - lastYaw);
        lastYaw = getYRot();
        if (turned != 0) for (Entity p : getPassengers()) {
            p.setYRot(p.getYRot() + turned);
            p.setYHeadRot(p.getYHeadRot() + turned);
        }
    }

    /** For a car parked with park(): runs once on its next ticks. */
    void whenParked(Runnable r) {
        onParked = r;
        parked = false;
        route = new ArrayList<>(List.of(stop, stop));
        along = 0;
    }

    /** Who it just dropped off: wrecking it on its way out costs them only insurance care (GerakManager.onCarWrecked). */
    final java.util.Set<java.util.UUID> served = new java.util.HashSet<>();

    /** Ticks it has stood at the end of its road away, still seen. */
    private int waited;
    /** Turns towards its road instead of snapping (false until it has been placed once). */
    private boolean placedOnce;

    /** Where the players near its stop look from: its road away should end out of their sight. */
    private List<Vec3> eyes() {
        List<Vec3> out = new ArrayList<>();
        if (level() instanceof ServerLevel sl) for (ServerPlayer p : sl.players())
            if (!p.isSpectator() && p.distanceToSqr(stop) < 64 * 64) out.add(p.getEyePosition());
        return out;
    }

    /** Drives off empty after this many ticks (the riders got out). */
    void leaveIn(int ticks) {
        leaveAt = tickCount + ticks;
        // Starts looking for its road away now, a bit each tick, so it knows the way by the time it pulls off.
        if (level() instanceof ServerLevel sl) search = new dev.skm4.core.parcel.VanPathfinder.FreeSearch(sl, stop, parkedYaw, eyes(), 4, dev.skm4.core.parcel.VanPathfinder.FREE_NODES);
    }

    /** The road away being searched (a few cells a tick), and what it drives if none turns up. */
    private dev.skm4.core.parcel.VanPathfinder.FreeSearch search;
    private List<Vec3> fallback;
    private boolean fallbackBack;
    private long searchNanos;
    /** Roads driven while leaving (it tries a few to get out of sight). */
    private int legs;
    /** The next road, searched while it drives the last stretch of this one if that ends in someone's sight. */
    private dev.skm4.core.parcel.VanPathfinder.FreeSearch nextSearch;

    /** Leaving: a road that ends where someone would still see it gets the next road joined on, so it drives on smoothly. */
    private void extendRoad() {
        if (!(level() instanceof ServerLevel sl) || route.size() < 3) return;
        double left = (route.size() - 1) * VanRoute.STEP - along;
        if (nextSearch == null) {
            if (legs >= 3 || left > 26) return;
            Vec3 end = route.getLast(), prev = route.get(route.size() - 3);
            boolean seen = false;
            for (Vec3 eye : eyes(end)) if (VanRoute.sees(sl, eye, end.add(0, 1.2, 0))) { seen = true; break; }
            legs++; // counted even when not needed, so this is decided once per road
            if (!seen) return;
            float yaw = (float) (Math.atan2(end.z - prev.z, end.x - prev.x) * Mth.RAD_TO_DEG) - 90F;
            nextSearch = new dev.skm4.core.parcel.VanPathfinder.FreeSearch(sl, end, yaw, eyes(end), -1, dev.skm4.core.parcel.VanPathfinder.FREE_NODES);
            return;
        }
        if (!nextSearch.stepBudget(level().getGameTime())) return;
        List<Vec3> more = nextSearch.result();
        nextSearch = null;
        if (more == null || more.size() < 2) return;
        List<Vec3> joined = new ArrayList<>(route);
        joined.addAll(more.subList(1, more.size()));
        route = joined;
        dev.skm4.core.SKM4Core.LOG.info("[SKM4 gerak] car drives on: road of {} more blocks", more.size() / 2);
    }

    /** eyes() around another point. */
    private List<Vec3> eyes(Vec3 at) {
        List<Vec3> out = new ArrayList<>();
        if (level() instanceof ServerLevel sl) for (ServerPlayer p : sl.players())
            if (!p.isSpectator() && p.distanceToSqr(at) < 72 * 72) out.add(p.getEyePosition());
        return out;
    }
    private int searchTicks;

    /** One tick of the road search; true while it still runs (the car holds still meanwhile). */
    private boolean searching() {
        if (search == null) return false;
        long t = System.nanoTime();
        boolean finished = search.stepBudget(level().getGameTime());
        searchNanos += System.nanoTime() - t;
        searchTicks++;
        if (!finished || phase != Phase.LEAVING && phase != Phase.DEPARTING) return phase == Phase.LEAVING || phase == Phase.DEPARTING;
        List<Vec3> road = search.result();
        search = null;
        if (road != null) {
            route = road;
            backwards = false;
        } else if (fallback != null) {
            route = fallback;
            backwards = fallbackBack;
        }
        along = 0;
        speed = 0;
        dev.skm4.core.SKM4Core.LOG.info("[SKM4 gerak] car {}: {} (searched {} ms over {} ticks)", phase == Phase.LEAVING ? "leaves" : "sets off",
                road != null ? "road of " + (road.size() / 2) + " blocks" : fallback == null ? "boxed in, stays" : fallbackBack ? "backs out" : "straight ahead",
                searchNanos / 1_000_000, searchTicks);
        searchNanos = 0;
        searchTicks = 0;
        return false;
    }

    /** No player within 64 blocks, or none of those has a clear line of sight to it. */
    private boolean unseen() {
        if (!(level() instanceof ServerLevel sl)) return true;
        Vec3 mid = position().add(0, 1, 0);
        for (ServerPlayer p : sl.players()) {
            if (p.isSpectator() || p.distanceToSqr(this) > 64 * 64) continue;
            if (level().clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), mid, net.minecraft.world.level.ClipContext.Block.VISUAL,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, p)).getType() == net.minecraft.world.phys.HitResult.Type.MISS) return false;
        }
        return true;
    }

    /** Drives off ahead (or back the way it came when there is no room): with riders on a ride, empty when leaving. */
    void depart(Phase next) {
        phase = next;
        phaseTicks = 0;
        waited = 0;
        sound(SoundEvents.IRON_DOOR_CLOSE, 0.7F, 1.3F);
        backwards = false;
        ServerLevel sl = level() instanceof ServerLevel l ? l : null;
        List<Vec3> ahead = sl != null ? VanRoute.exit(sl, stop, parkedYaw) : null;
        // If no road turns up: straight ahead, else back the way it came, else (boxed in) it stays and goes unseen.
        fallbackBack = false;
        if (ahead != null) fallback = ahead;
        else if (route.size() >= 4) {
            fallback = new ArrayList<>(route);
            Collections.reverse(fallback);
            fallbackBack = true;
        } else fallback = null;
        if (next == Phase.DEPARTING && ahead != null) {
            // With riders the straight run ahead is enough (the fade comes after a second or two).
            search = null;
            route = ahead;
        } else {
            // A real road round whatever is in the way, to somewhere out of sight, searched a bit each tick.
            if (search == null && sl != null) search = new dev.skm4.core.parcel.VanPathfinder.FreeSearch(sl, stop, parkedYaw, eyes(), 4, dev.skm4.core.parcel.VanPathfinder.FREE_NODES);
            route = new ArrayList<>(List.of(stop, stop));
            if (search == null) {
                route = fallback != null ? fallback : route;
                backwards = fallbackBack;
            }
        }
        along = 0;
        speed = 0;
    }

    /** Moves along the route; true at its end. */
    private boolean drive() {
        double length = (route.size() - 1) * VanRoute.STEP;
        double left = length - along;
        double top = backwards ? TOP_SPEED * 0.6 : TOP_SPEED;
        if (phase != Phase.DEPARTING) top = Math.min(top, Math.sqrt(2 * BRAKE * Math.max(0, left)) + 0.02);
        if (blockedTicks > 0 && blockedTicks <= PATIENCE) top = Math.min(top, CRAWL);
        speed = speed > top ? Math.max(top, speed - BRAKE * 3) : Math.min(top, speed + ACCEL);
        along = Math.min(length, along + speed);
        place();
        return along >= length - 1.0E-3;
    }

    private void place() {
        Vec3 mid = at(along);
        Vec3 ahead = at(along + 1.2), behind = at(along - 1.2);
        if (backwards) {
            Vec3 t = ahead;
            ahead = behind;
            behind = t;
        }
        Vec3 dir = ahead.subtract(behind);
        float yaw = dir.horizontalDistanceSqr() < 1.0E-4 ? (route.size() < 2 ? parkedYaw : getYRot())
                : (float) (Mth.atan2(dir.z, dir.x) * Mth.RAD_TO_DEG) - 90F;
        boolean parked = (phase == Phase.ARRIVING || phase == Phase.DROPPING) && along >= (route.size() - 1) * VanRoute.STEP - 1.0E-3;
        if (phase == Phase.WAITING || parked) yaw = parkedYaw;
        // Eases round: the faster it goes the quicker it turns, never a snap.
        else if (placedOnce) yaw = Mth.approachDegrees(getYRot(), yaw, 3F + (float) speed * 50F);
        placedOnce = true;
        double y = Math.max(mid.y, (ahead.y + behind.y) / 2);
        float pitch = (float) -(Mth.atan2(ahead.y - behind.y, 2.4) * Mth.RAD_TO_DEG);
        setPos(mid.x, y, mid.z);
        setYRot(yaw);
        setXRot(Mth.clamp(pitch, -30, 30));
        setYHeadRot(yaw);
        placeParts();
    }

    private Vec3 at(double d) {
        if (route.size() < 2) return route.getFirst();
        if (d < 0) return route.get(0).add(route.get(0).subtract(route.get(1)).scale(-d / VanRoute.STEP));
        double end = (route.size() - 1) * VanRoute.STEP;
        if (d > end) {
            Vec3 last = route.getLast(), prev = route.get(route.size() - 2);
            return last.add(last.subtract(prev).scale((d - end) / VanRoute.STEP));
        }
        double i = d / VanRoute.STEP;
        int a = (int) Math.floor(i);
        int b = Math.min(route.size() - 1, a + 1);
        return route.get(a).lerp(route.get(b), i - a);
    }

    // ---- riders ----------------------------------------------------------------------------------

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive() || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!level().isClientSide && player instanceof ServerPlayer sp) GerakManager.onCarClicked(sp, this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && getPassengers().size() < SEATS;
    }

    /** Seat in world space, relative to the car's position. */
    static Vec3 seatOffset(int seat, float yaw) {
        float[] s = SEAT[Mth.clamp(seat, 0, SEATS - 1)];
        Vec3 f = VanRoute.forward(yaw), right = VanRoute.left(yaw).scale(-1);
        return f.scale(-s[2] / 16.0).add(right.scale(s[0] / 16.0)).add(0, s[1] / 16.0, 0);
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float partialTick) {
        int seat = seatOf(passenger);
        return seatOffset(seat, getYRot());
    }

    @Override
    public void onPassengerTurned(Entity passenger) {
        float rel = Mth.wrapDegrees(passenger.getYRot() - getYRot());
        float clamped = Mth.clamp(rel, -120F, 120F);
        passenger.yRotO += clamped - rel;
        passenger.setYRot(passenger.getYRot() + clamped - rel);
        passenger.setYHeadRot(passenger.getYRot());
        if (passenger instanceof LivingEntity le) le.setYBodyRot(getYRot());
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        super.positionRider(passenger, move);
        if (passenger instanceof LivingEntity le) le.setYBodyRot(getYRot());
    }

    /** Out on the side of their seat, on the ground. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        int seat = seatOf(passenger);
        float[] s = SEAT[Mth.clamp(seat, 0, SEATS - 1)];
        Vec3 side = VanRoute.left(getYRot()).scale(s[0] < 0 ? 1 : -1);
        Vec3 f = VanRoute.forward(getYRot());
        for (double out : new double[]{1.7, 2.3}) {
            for (double fw : new double[]{-s[2] / 16.0, 0, 1.2, -1.2}) {
                Vec3 at = position().add(side.scale(out)).add(f.scale(fw));
                double y = VanRoute.ground(level(), at.x, getY(), at.z, 1.5, 2.5);
                if (!Double.isNaN(y)) return new Vec3(at.x, y, at.z);
            }
        }
        Vec3 other = position().add(side.scale(-1.7));
        double y = VanRoute.ground(level(), other.x, getY(), other.z, 1.5, 2.5);
        if (!Double.isNaN(y)) return new Vec3(other.x, y, other.z);
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override public boolean shouldRiderSit() { return true; }

    // ---- appearing, vanishing, sounds --------------------------------------------------------------

    public void vanish() {
        poof();
        letGo = true;
        ejectPassengers();
        discard();
    }

    // ---- people in the road ----------------------------------------------------------------------

    /**
     * Someone standing in front of the moving car gets a honk and the car slows to a crawl; if they are still there after
     * PATIENCE ticks it drives on, and whoever its front touches is hit and thrown aside (as the Hahamove van).
     */
    private void road() {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 dir = VanRoute.forward(getYRot()).scale(backwards ? -1 : 1);
        Vec3 side = VanRoute.left(getYRot());
        double nose = 2.55 + 0.3;
        boolean blocked = false;
        for (ServerPlayer p : sl.players()) {
            if (p.isSpectator() || !p.isAlive() || hasPassenger(p) || p.distanceToSqr(this) > 12 * 12) continue;
            Vec3 rel = p.position().subtract(position());
            if (rel.y < -1.2 || rel.y > 2.0) continue;
            double a = rel.dot(dir), sd = rel.dot(side);
            if (Math.abs(sd) > 0.95 + 0.3) continue;
            if (a > nose + speed + 0.05 && a < nose + 7) blocked = true;
            else if (a > 0.2 && a <= nose + speed + 0.05 && speed > 0.03) runOver(sl, p, dir, side, sd);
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

    private void runOver(ServerLevel sl, ServerPlayer p, Vec3 dir, Vec3 side, double sd) {
        Integer until = hitUntil.get(p.getUUID());
        if (until != null && tickCount < until) return;
        hitUntil.put(p.getUUID(), tickCount + 20);
        float damage = (float) Mth.clamp(3 + speed * 25, 3, 12);
        p.hurt(new DamageSource(sl.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(RUN_OVER), this), damage);
        double away = sd >= 0 ? 1 : -1;
        Vec3 push = side.scale(away * 0.9).add(dir.scale(0.35 + speed * 1.5)).add(0, 0.45, 0);
        p.setDeltaMovement(push);
        p.hurtMarked = true;
        sound(SoundEvents.ANVIL_LAND, 0.5F, 0.6F);
        warnedAt = tickCount;
        honk();
    }

    // ---- hits and wrecking --------------------------------------------------------------------------

    /** While it carries riders on a ride (driving off, dropping off) it can't be hurt: nobody is thrown out mid-ride. */
    private boolean protectedNow() {
        return phase == Phase.DEPARTING || phase == Phase.DROPPING && !getPassengers().isEmpty();
    }

    /** A player hit one of the parts. Only players dent it, never its own riders; at no hit points left it blows up. */
    boolean hurtPart(GerakPart part, DamageSource source, float amount) {
        if (!(level() instanceof ServerLevel sl) || wrecked || isRemoved() || protectedNow()) return false;
        if (!(source.getEntity() instanceof ServerPlayer attacker) || attacker instanceof net.neoforged.neoforge.common.util.FakePlayer
                || attacker.isSpectator() || hasPassenger(attacker)) return false;
        if (tickCount - lastHit < 8) return false;
        lastHit = tickCount;
        hitPoints -= Mth.clamp(Math.round(amount / 3F), 1, 3);
        dev.skm4.core.SKM4Core.LOG.info("[SKM4 gerak] {} hit a car ({}, {} of {} hit points left)", attacker.getGameProfile().getName(), source.getMsgId(), Math.max(0, hitPoints), HIT_POINTS);
        sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, part.getX(), part.getY() + 1.1, part.getZ(), 8, 0.5, 0.4, 0.5, 0.2);
        sl.playSound(null, part.getX(), part.getY() + 1, part.getZ(), SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.NEUTRAL, 0.7F, 1.0F + random.nextFloat() * 0.3F);
        if (hitPoints <= 0) {
            explode(sl, attacker);
            return true;
        }
        if (tickCount - lastHitHonk > 60) {
            lastHitHonk = tickCount;
            honk();
        }
        GerakManager.onCarHit(this, attacker);
        return true;
    }

    /** A big bang: riders get out, players close by are hurt and knocked back; never blocks, frames or mobs. */
    private void explode(ServerLevel sl, ServerPlayer attacker) {
        wrecked = true;
        letGo = true;
        ejectPassengers();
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
        GerakManager.onCarWrecked(this, attacker);
        discard();
    }

    void poof() {
        if (!(level() instanceof ServerLevel sl)) return;
        Vec3 f = VanRoute.forward(getYRot());
        for (double d : new double[]{-1, 0, 1}) {
            Vec3 at = position().add(f.scale(d));
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, at.x, at.y + 0.9, at.z, 35, 0.9, 0.6, 0.9, 0.08);
            sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, at.x, at.y + 0.8, at.z, 20, 0.9, 0.5, 0.9, 0.03);
        }
        sl.playSound(null, getX(), getY() + 1, getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.NEUTRAL, 0.8F, 0.7F);
    }

    /** A villager noise from the driver's seat. */
    public void driverSay(SoundEvent sound) {
        if (isRemoved() || level().isClientSide) return;
        Vec3 at = position().add(VanRoute.forward(getYRot()).scale(-DRIVER[2] / 16.0))
                .add(VanRoute.left(getYRot()).scale(-DRIVER[0] / 16.0)).add(0, 1.1, 0);
        level().playSound(null, at.x, at.y, at.z, sound, SoundSource.NEUTRAL, 1F, 0.9F + random.nextFloat() * 0.2F);
    }

    void honk() {
        horn();
        secondBeep = 7;
    }

    /** The Hahamove horn, clearer close by and duller far off. */
    private void horn() {
        if (isRemoved() || !(level() instanceof ServerLevel sl)) return;
        long seed = sl.getRandom().nextLong();
        for (ServerPlayer p : sl.players()) {
            double d = Math.sqrt(p.distanceToSqr(this));
            if (d > 72) continue;
            SoundEvent horn = d < 14 ? dev.skm4.core.SkmRegistry.VAN_HORN.get()
                    : d < 30 ? dev.skm4.core.SkmRegistry.VAN_HORN_MID.get() : dev.skm4.core.SkmRegistry.VAN_HORN_FAR.get();
            p.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(horn),
                    SoundSource.NEUTRAL, getX(), getY() + 1, getZ(), 1.1F, 1.12F, seed));
        }
    }

    private void sound(SoundEvent sound, float vol, float pitch) {
        if (!isRemoved() && !level().isClientSide)
            level().playSound(null, getX(), getY() + 1, getZ(), BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.NEUTRAL, vol, pitch);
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
        wheelTurn += (float) (forwardMove / (6.5 / 16.0) * Mth.RAD_TO_DEG);
        if (Math.abs(forwardMove) < 1.0E-3) wheelTurn = Mth.approach(wheelTurn, Math.round(wheelTurn / 90F) * 90F, 6F);
        int doors = entityData.get(DOORS);
        for (int i = 0; i < 4; i++) {
            doorOpenO[i] = doorOpen[i];
            doorOpen[i] = Mth.approach(doorOpen[i], (doors & (1 << i)) != 0 ? 1 : 0, 0.15F);
        }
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

    // ---- a prop you can sit in -------------------------------------------------------------------

    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    /** Its riders don't collide with its own solid parts. */
    @Override public boolean canCollideWith(Entity other) { return !hasPassenger(other) && super.canCollideWith(other); }
    /** Its three GerakParts are what players click and hit. */
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean dampensVibrations() { return true; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean displayFireAnimation() { return false; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}

    BlockPos blockStop() { return BlockPos.containing(stop); }
}
