package dev.skm4.flags;

import dev.skm4.flags.compat.Craft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Anything that hangs or stands in the world: a line between two or more points, or a single piece. It stands at its first point. The points are kept as
 * seen from there for a yaw of 0; the yaw turns them, which keeps rotated copies (structures, WorldEdit) right.
 */
public class Hung extends HangingEntity {
    private static final EntityDataAccessor<Spec> SPEC = SynchedEntityData.defineId(Hung.class, SKM4Flags.SPEC_DATA.get());
    private static final EntityDataAccessor<List<Point>> POINTS = SynchedEntityData.defineId(Hung.class, SKM4Flags.POINTS_DATA.get());
    /** Where a single piece looks, in degrees. */
    private static final EntityDataAccessor<Float> TURN = SynchedEntityData.defineId(Hung.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<String> OWNER = SynchedEntityData.defineId(Hung.class, EntityDataSerializers.STRING);

    private static final double HALF = 0.05;
    private Vec3 spot;
    @Nullable private UUID owner;
    private String editor = "";
    private long time;
    private int loose;
    /** Where the list has it. */
    private BlockPos listed;
    /** Whoever hits it twice in this time takes it down. */
    @Nullable private UUID hitter;
    private long hitAt;
    /** What the renderer has worked out for this piece. */
    public Object drawn;
    private AABB seen;

    public Hung(EntityType<? extends Hung> type, Level level) { super(type, level); }

    /** points: in the coordinates of the world, the first one is where it stands. */
    public static Hung create(Level level, Spec spec, List<Point> points, float turn, ServerPlayer by) {
        Hung h = new Hung(SKM4Flags.HUNG.get(), level);
        Vec3 at = points.getFirst().at();
        h.direction = points.getFirst().face();
        h.setPos(at.x, at.y, at.z);
        h.entityData.set(SPEC, spec.clean());
        h.entityData.set(POINTS, points.stream().map(p -> p.moved(at.scale(-1))).toList());
        h.entityData.set(TURN, Mth.wrapDegrees(turn));
        h.owner = by.getUUID();
        h.entityData.set(OWNER, by.getGameProfile().getName());
        h.time = System.currentTimeMillis();
        return h;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(SPEC, Spec.of(Kind.CORD));
        b.define(POINTS, List.of());
        b.define(TURN, 0F);
        b.define(OWNER, "");
    }

    public Spec spec() { return entityData.get(SPEC); }
    public String ownerName() { return entityData.get(OWNER); }
    @Nullable public UUID owner() { return owner; }
    public String editor() { return editor; }
    public long time() { return time; }
    private int quarters() { return Math.floorMod(Math.round(getYRot() / 90), 4); }
    public float turn() { return entityData.get(TURN) + quarters() * 90; }

    /** The points as seen from the piece, turned the way it stands in the world. */
    public List<Point> points() {
        List<Point> l = entityData.get(POINTS);
        int q = quarters();
        return q == 0 ? l : l.stream().map(p -> p.turned(q)).toList();
    }
    /** The points in the world. */
    public List<Vec3> places() { Vec3 at = position(); List<Vec3> l = points().stream().map(p -> p.at().add(at)).toList(); return l.isEmpty() ? List.of(at) : l; }

    /** For the log: where players see it. */
    public String where() { return BlockPos.containing(Craft.toWorld(level(), position())).toShortString(); }

    /** The places that count for the rights: all points, and for a single piece also how far its cloth reaches. With this look, or with another. */
    public List<Vec3> span(Spec s) {
        List<Vec3> l = places();
        if (s.kind().line) return l;
        Vec3 at = l.getFirst();
        double yaw = Math.toRadians(turn()), w = s.blocks(Dial.WIDTH);
        Vec3 front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), right = new Vec3(front.z, 0, -front.x);
        return switch (s.kind()) {
            case POLE -> List.of(at, at.add(right.scale(w)));
            // On a wall or under a ceiling a small flag flies forward.
            case SMALL -> List.of(at, at.add(direction == Direction.UP ? right.scale(w) : front.scale(w + s.blocks(Dial.POLE))));
            // A steep pole lets the whole cloth fly forward from its tip.
            case WALL -> List.of(at, at.add(front.scale(Math.cos(Math.toRadians(s.get(Dial.ANGLE))) * s.blocks(Dial.POLE) + (s.get(Dial.ANGLE) > 60 ? w : 0))));
            case HANGING -> List.of(at.add(right.scale(-w / 2)), at, at.add(right.scale(w / 2)));
            default -> l;
        };
    }
    public int sag(Spec s) { return s.kind().line ? s.get(Dial.SLACK) : 0; }

    /** How far a single piece reaches from its point. */
    public double reach() {
        Spec s = spec();
        if (s.kind().line) return 1;
        return Math.max(s.blocks(Dial.POLE) * (s.kind().range(Dial.POLE) == null ? 0 : 1), s.blocks(Dial.HEIGHT)) + s.blocks(Dial.WIDTH);
    }

    public void look(Spec s, ServerPlayer by) {
        entityData.set(SPEC, s.clean());
        editor = by.getGameProfile().getName();
        time = System.currentTimeMillis();
        SKM4Flags.LOG.info("{} changed a {} of {} at {}: \"{}\"", editor, spec().kind().item, ownerName(), where(), spec().text());
        enter();
    }

    public ItemStack item() { return FlagItem.of(spec()); }

    // ---- being there ----

    @Override public void setPos(double x, double y, double z) {
        spot = new Vec3(x, y, z);
        seen = null;
        super.setPos(x, y, z);
    }
    @Override protected AABB calculateBoundingBox(BlockPos pos, Direction side) { return new AABB(spot.x - HALF, spot.y - HALF, spot.z - HALF, spot.x + HALF, spot.y + HALF, spot.z + HALF); }
    /** The block that carries it. Sable takes the piece along when that block becomes part of a craft. */
    @Override protected AABB calculateSupportBox() {
        List<Point> l = points();
        Vec3 h = l.isEmpty() ? position() : position().add(l.getFirst().held());
        return new AABB(h, h).inflate(0.01);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> d) {
        super.onSyncedDataUpdated(d);
        drawn = null;
        seen = null;
        if (POINTS.equals(d) && !entityData.get(POINTS).isEmpty()) direction = points().getFirst().face();
    }
    @Override public AABB getBoundingBoxForCulling() {
        if (seen == null) {
            Spec s = spec();
            AABB b = null;
            if (s.kind().line) {
                List<Vec3> l = places();
                for (int i = 0; i < l.size(); i++) {
                    Vec3 p = l.get(i);
                    b = b == null ? new AABB(p, p) : b.minmax(new AABB(p, p));
                    if (i > 0) { Vec3 a = l.get(i - 1); for (int k = 1; k < 8; k++) { Vec3 m = Curve.at(a, p, Curve.sag(a, p, s.get(Dial.SLACK)), k / 8.0); b = b.minmax(new AABB(m, m)); } }
                }
                b = b.inflate(0.3).expandTowards(0, -s.blocks(Dial.HEIGHT), 0).inflate(s.blocks(Dial.HEIGHT) * 0.6, 0, s.blocks(Dial.HEIGHT) * 0.6);
            } else b = new AABB(position(), position()).inflate(reach() + 0.2);
            seen = b;
        }
        return seen;
    }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return true; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean survives() { return true; }
    @Override public void playPlacementSound() { sound(true); }

    public void sound(boolean up) {
        Vec3 p = Craft.toWorld(level(), position());
        level().playSound(null, p.x, p.y, p.z, up ? SKM4Flags.PLACE.get() : SKM4Flags.TAKE.get(), SoundSource.BLOCKS, 0.9F, 0.9F + random.nextFloat() * 0.2F);
    }

    // ---- nothing but our own ways takes it away ----

    @Override public void kill() {}
    @Override public boolean hurt(DamageSource s, float f) { return false; }
    @Override public boolean skipAttackInteraction(Entity e) { return true; }
    @Override public void move(MoverType t, Vec3 v) {}
    @Override public void push(double x, double y, double z) {}
    @Override public boolean ignoreExplosion(Explosion e) { return true; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean canUsePortal(boolean b) { return false; }
    @Override public void dropItem(@Nullable Entity e) {}

    @Override public void tick() {
        if (level().isClientSide || (tickCount + getId()) % 10 != 0) return;
        if (Index.of(level().getServer()).doomed(uuid)) { discard(); return; }
        // A craft that is being built moves it without telling anybody.
        if (!BlockPos.containing(position()).equals(listed)) enter();
        List<Point> l = points();
        Vec3 at = position();
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).holds(level(), at)) continue;
            // Something that only moves the block (a craft that is being built) gets a moment to take the piece along.
            if (loose++ < 1) return;
            loose = 0;
            comeOff(i);
            return;
        }
        loose = 0;
    }

    /** The block at one point is gone. */
    private void comeOff(int gone) {
        List<Point> l = new ArrayList<>(entityData.get(POINTS));
        Point lost = l.remove(gone);
        if (l.size() >= 2 && spec().kind().line && longest(l) <= Rules.STRETCH.get() + 0.5 && !trespasses(l)) {
            sound(false);
            if (gone > 0) { entityData.set(POINTS, List.copyOf(l)); return; }
            // It stands at its first point, so it moves to the next one. A new entity, because this one may be in another chunk.
            Vec3 by = l.getFirst().at();
            Hung h = new Hung(SKM4Flags.HUNG.get(), level());
            h.entityData.set(SPEC, spec());
            h.entityData.set(OWNER, ownerName());
            h.owner = owner; h.editor = editor; h.time = time;
            h.setYRot(getYRot());
            Vec3 to = position().add(Point.turned(by, quarters()));
            h.direction = l.getFirst().turned(quarters()).face();
            h.setPos(to.x, to.y, to.z);
            h.entityData.set(POINTS, l.stream().map(p -> p.moved(by.scale(-1))).toList());
            discard();
            level().addFreshEntity(h);
            return;
        }
        takeDown(null, lost.turned(quarters()).at());
    }

    private boolean trespasses(List<Point> l) {
        Vec3 at = position();
        int q = quarters();
        return Rights.trespasses(level(), places(), l.stream().map(p -> p.turned(q).at().add(at)).toList(), sag(spec()));
    }

    private static double longest(List<Point> l) {
        double d = 0;
        for (int i = 1; i < l.size(); i++) d = Math.max(d, l.get(i - 1).at().distanceTo(l.get(i).at()));
        return d;
    }

    /** The first hit only warns, so that nobody loses a long line by accident. */
    public void hit(ServerPlayer by) {
        long now = level().getGameTime();
        // One press of the button can arrive more than once.
        if (by.getUUID().equals(hitter) && now - hitAt < 4) return;
        if (!by.getUUID().equals(hitter) || now - hitAt > 30) {
            hitter = by.getUUID();
            hitAt = now;
            by.displayClientMessage(Rights.msg("hit_again"), true);
            Vec3 p = Craft.toWorld(level(), position());
            level().playSound(null, by.getX(), by.getY(), by.getZ(), SKM4Flags.RUSTLE.get(), SoundSource.BLOCKS, 0.7F, 1.1F);
            return;
        }
        takeDown(by, Vec3.ZERO);
    }

    /** Takes it down once and gives the item back, with its design. */
    public void takeDown(@Nullable ServerPlayer by, Vec3 drop) {
        if (isRemoved()) return;
        ItemStack stack = item();
        sound(false);
        discard();
        gone(by == null ? "came off" : "was taken down by " + by.getGameProfile().getName());
        if (by != null) {
            if (!by.hasInfiniteMaterials() && !by.getInventory().add(stack)) by.drop(stack, false);
            return;
        }
        drop(stack, drop);
    }
    private void gone(String how) { SKM4Flags.LOG.info("{} of {} at {} {}", spec().kind().item, ownerName(), where(), how); }
    private void drop(ItemStack stack, Vec3 drop) {
        if (!level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS)) return;
        Vec3 p = Craft.toWorld(level(), position().add(drop));
        ItemEntity e = new ItemEntity(level(), p.x, p.y, p.z, stack);
        e.setDefaultPickUpDelay();
        level().addFreshEntity(e);
    }

    // ---- the list ----

    private void enter() {
        if (!(level() instanceof ServerLevel l) || isRemoved()) return;
        listed = BlockPos.containing(position());
        String text = spec().text();
        Index.of(l.getServer()).put(new Index.Entry(uuid, l.dimension(), BlockPos.containing(position()), owner, ownerName(), editor, spec().kind(), text.length() > 200 ? text.substring(0, 200) : text, time));
    }
    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        if (level() instanceof ServerLevel l && !Index.of(l.getServer()).doomed(uuid)) enter();
    }
    @Override public void remove(RemovalReason why) {
        // Sable does this when the last block of a craft is gone. The craft still has its place, so the item lands where players saw the piece.
        // WorldEdit does it too when it moves or takes back pieces, and there an item would be one too many.
        if (why == RemovalReason.KILLED && !isRemoved() && level() instanceof ServerLevel && Craft.aboard(level(), position())) { gone("came off with its craft"); drop(item(), Vec3.ZERO); }
        super.remove(why);
        if (level() instanceof ServerLevel l && why.shouldDestroy()) Index.of(l.getServer()).drop(uuid);
    }

    // ---- saving and copying ----

    @Override public void addAdditionalSaveData(CompoundTag t) {
        Spec.CODEC.encodeStart(NbtOps.INSTANCE, spec()).ifSuccess(x -> t.put("look", x));
        Point.CODEC.listOf().encodeStart(NbtOps.INSTANCE, entityData.get(POINTS)).ifSuccess(x -> t.put("points", x));
        t.putFloat("turn", entityData.get(TURN));
        if (owner != null) t.putUUID("owner", owner);
        t.putString("ownerName", ownerName());
        t.putString("editor", editor);
        t.putLong("time", time);
    }
    @Override public void readAdditionalSaveData(CompoundTag t) {
        spot = position();
        pos = blockPosition();
        if (t.contains("look")) Spec.CODEC.parse(NbtOps.INSTANCE, t.get("look")).ifSuccess(s -> entityData.set(SPEC, s));
        if (t.contains("points", Tag.TAG_LIST)) Point.CODEC.listOf().parse(NbtOps.INSTANCE, t.get("points")).ifSuccess(l -> entityData.set(POINTS, l.stream().limit(Rules.POINTS).filter(p -> p.at().lengthSqr() < 200 * 200).toList()));
        entityData.set(TURN, t.getFloat("turn"));
        owner = t.hasUUID("owner") ? t.getUUID("owner") : null;
        entityData.set(OWNER, t.getString("ownerName"));
        editor = t.getString("editor");
        time = t.getLong("time");
        recalculateBoundingBox();
    }
    @Override public void recreateFromPacket(ClientboundAddEntityPacket p) {
        super.recreateFromPacket(p);
        setPos(p.getX(), p.getY(), p.getZ());
    }

    @Override public float rotate(Rotation r) {
        return Mth.wrapDegrees(getYRot()) + switch (r) { case CLOCKWISE_90 -> 90; case CLOCKWISE_180 -> 180; case COUNTERCLOCKWISE_90 -> 270; default -> 0; };
    }
    @Override public float mirror(Mirror m) {
        if (m != Mirror.NONE) {
            int q = quarters();
            boolean x = m == Mirror.FRONT_BACK;
            entityData.set(POINTS, entityData.get(POINTS).stream().map(p -> p.turned(q).mirrored(x).turned(-q)).toList());
            float world = entityData.get(TURN) + q * 90;
            entityData.set(TURN, Mth.wrapDegrees((x ? -world : 180 - world) - q * 90));
        }
        return getYRot();
    }
}
