package dev.skm4.core.parcel;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Finds a straight drive for the van: it parks beside the player with its sliding door (left side) towards them,
 * after driving in along a line of ground that is clear of blocks and water and climbs at most a block at a time.
 * Points are the ground under the van's middle, STEP apart. No route means no van fits here (a tunnel, a small room):
 * Hahamove can't be called there, and parcels wait until the player stands somewhere open (a big cave works).
 */
public final class VanRoute {
    private VanRoute() {}

    public static final double STEP = 0.5;
    /** Half the van's length, and a bit: the front and back must be clear at both ends of a route. */
    static final double HALF_LENGTH = 2.2;
    static final double MAX_DRIVE = 34, MIN_DRIVE = 8;

    /** A route to the parking spot. yaw is the way the van faces while parked. */
    public record Plan(List<Vec3> in, float yaw, Vec3 stop) {}

    /** Facing for a Minecraft yaw (0 = south, +Z). */
    public static Vec3 forward(float yaw) {
        return new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
    }

    /** The van's left (kerb) side, where the sliding door is. */
    public static Vec3 left(float yaw) {
        return new Vec3(Mth.cos(yaw * Mth.DEG_TO_RAD), 0, Mth.sin(yaw * Mth.DEG_TO_RAD));
    }

    public static Plan plan(ServerLevel level, ServerPlayer player) {
        if (!player.onGround() || player.isPassenger()) return null;
        return planAt(level, player.position(), player.getRandom().nextFloat() * 360, player.getEyePosition());
    }

    /**
     * A route to park beside a spot on the ground (a Gerak drop-off, where nobody stands yet). eye: where the drive-in
     * is seen from, to prefer one that starts out of sight; null to skip that.
     */
    public static Plan planAt(ServerLevel level, Vec3 target, float start, Vec3 eye) {
        Plan best = null;
        double bestScore = -1;
        for (int i = 0; i < 16; i++) {
            float yaw = start + i * 22.5F;
            Vec3 f = forward(yaw), l = left(yaw);
            for (double side : new double[]{4.4, 5.2, 6.0}) {
                // Player on the van's left: the van stands to the player's right of its own path.
                Vec3 at = target.subtract(l.scale(side));
                // Up to 3 blocks above or below the player: a few blocks across a hillside.
                double y = ground(level, at.x, target.y, at.z, 3.0, 3.0);
                if (!Double.isNaN(y)) y = vanGround(level, at.x, y, at.z);
                if (Double.isNaN(y)) continue;
                Vec3 stop = new Vec3(at.x, y, at.z);
                // The front must be clear past the stop, and the rider needs a floor at the door.
                if (!clearAhead(level, stop, f, HALF_LENGTH + 0.4)) continue;
                Vec3 door = stop.add(l.scale(1.7));
                double doorY = ground(level, door.x, y, door.z, 1.0, 1.5);
                if (Double.isNaN(doorY)) continue;
                // The rider walks from the door (and the rear) to the player: no wall, fence or drop in between.
                // Both start on their own floor: on a hillside it isn't level with the middle of the van.
                Vec3 rear = stop.add(f.scale(-2.9));
                double rearY = ground(level, rear.x, y, rear.z, 2.0, 2.0);
                if (Double.isNaN(rearY) || !walkable(level, new Vec3(door.x, doorY, door.z), target)
                        || !walkable(level, new Vec3(rear.x, rearY, rear.z), target)) continue;
                List<Vec3> back = trace(level, stop, f.scale(-1), MAX_DRIVE + HALF_LENGTH);
                double length = (back.size() - 1) * STEP - HALF_LENGTH;
                if (length < MIN_DRIVE) continue;
                // Drop the last points: the back of the van must be clear there too.
                int keep = back.size() - (int) Math.ceil(HALF_LENGTH / STEP);
                List<Vec3> in = new ArrayList<>(back.subList(0, keep));
                java.util.Collections.reverse(in);
                Vec3 from = in.getFirst();
                boolean hidden = length > 26 || eye != null && !sees(level, eye, from.add(0, 1.2, 0));
                double score = length + (hidden ? 20 : 0) - side * 2;
                if (score > bestScore) {
                    bestScore = score;
                    best = new Plan(in, yaw, stop);
                }
                break;
            }
        }
        return best;
    }

    /** The way out ahead of the parked van, or null if it is too short (then it reverses out the way it came). */
    public static List<Vec3> exit(ServerLevel level, Vec3 stop, float yaw) {
        List<Vec3> ahead = trace(level, stop, forward(yaw), MAX_DRIVE + HALF_LENGTH);
        double length = (ahead.size() - 1) * STEP - HALF_LENGTH;
        if (length < 10) return null;
        return new ArrayList<>(ahead.subList(0, ahead.size() - (int) Math.ceil(HALF_LENGTH / STEP)));
    }

    /** Ground points from `from` along dir, as far as the van fits (from itself included). */
    static List<Vec3> trace(Level level, Vec3 from, Vec3 dir, double max) {
        List<Vec3> out = new ArrayList<>();
        out.add(from);
        double y = from.y;
        for (double d = STEP; d <= max; d += STEP) {
            Vec3 at = from.add(dir.scale(d));
            double ny = vanGround(level, at.x, y, at.z);
            if (Double.isNaN(ny)) break;
            // No climbing over a block and straight back down within a step: walls and fences fail on the clearance.
            y = ny;
            out.add(new Vec3(at.x, y, at.z));
        }
        return out;
    }

    private static boolean clearAhead(Level level, Vec3 stop, Vec3 f, double length) {
        double y = stop.y;
        for (double d = 0; d <= length; d += STEP) {
            Vec3 at = stop.add(f.scale(d));
            double ny = vanGround(level, at.x, y, at.z);
            if (Double.isNaN(ny)) return false;
            y = ny;
        }
        return true;
    }

    /**
     * A van-wide, van-high space above the ground there, dry and loaded. On a slope the ground under the van's sides
     * may be up to a block higher than under its middle (it rides over it), so only the middle must be clear from the
     * ground up; the full width must be clear from a block up. Fences and walls (1.5 high) still block.
     */
    static boolean fits(Level level, double x, double y, double z) {
        AABB box = new AABB(x - 1.05, y + 0.05, z - 1.05, x + 1.05, y + 2.05, z + 1.05);
        if (!level.hasChunksAt(BlockPos.containing(box.minX, y, box.minZ), BlockPos.containing(box.maxX, y, box.maxZ))) return false;
        AABB core = new AABB(x - 0.45, y + 0.05, z - 0.45, x + 0.45, y + 2.05, z + 0.45);
        AABB body = new AABB(x - 1.05, y + 1.05, z - 1.05, x + 1.05, y + 2.55, z + 1.05);
        return level.noBlockCollision(null, core) && level.noBlockCollision(null, body)
                && !level.containsAnyLiquid(box.inflate(0, 0.05, 0));
    }

    /**
     * Where the van rides near y: the floor under its middle, raised to the highest floor under its middle's width
     * (so it climbs a step as soon as its nose reaches it), or NaN if the van doesn't fit there.
     */
    public static double vanGround(Level level, double x, double y, double z) {
        double ny = ground(level, x, y, z, 1.05, 1.05);
        if (Double.isNaN(ny)) return Double.NaN;
        double top = ny;
        for (double dx = -0.45; dx <= 0.46; dx += 0.45) {
            for (double dz = -0.45; dz <= 0.46; dz += 0.45) {
                if (dx == 0 && dz == 0) continue;
                double g = ground(level, x + dx, ny, z + dz, 1.05, 0);
                if (!Double.isNaN(g) && g > top) top = g;
            }
        }
        return fits(level, x, top, z) ? top : Double.NaN;
    }

    /** The floor closest to y within up/down, or NaN. */
    public static double ground(Level level, double x, double y, double z, double up, double down) {
        BlockPos base = BlockPos.containing(x, y + 0.5, z);
        if (!level.isLoaded(base)) return Double.NaN;
        double best = Double.NaN;
        for (int dy = (int) Math.ceil(up); dy >= -(int) Math.ceil(down) - 1; dy--) {
            BlockPos pos = base.above(dy);
            double floor = level.getBlockFloorHeight(pos);
            if (!DismountHelper.isBlockFloorValid(floor)) continue;
            double at = pos.getY() + floor;
            if (at > y + up + 1.0E-3 || at < y - down - 1.0E-3) continue;
            // A thin headroom column: a wide one fails on the low side right next to a step up, so routes over slopes broke.
            if (!level.containsAnyLiquid(new AABB(x - 0.3, at + 0.01, z - 0.3, x + 0.3, at + 1.0, z + 0.3))
                    && level.noBlockCollision(null, new AABB(x - 0.15, at + 0.01, z - 0.15, x + 0.15, at + 1.8, z + 0.15))
                    && (Double.isNaN(best) || Math.abs(at - y) < Math.abs(best - y))) best = at;
        }
        return best;
    }

    /** A straight walk on the ground from a to b, a person wide and high, at most a block up or down per step. */
    static boolean walkable(Level level, Vec3 a, Vec3 b) {
        Vec3 d = b.subtract(a);
        double len = Math.sqrt(d.x * d.x + d.z * d.z);
        double y = a.y;
        for (double t = 0; t <= len; t += 0.4) {
            Vec3 at = a.add(d.scale(t / Math.max(len, 1.0E-4)));
            double ny = ground(level, at.x, y, at.z, 1.05, 1.05);
            if (Double.isNaN(ny)) return false;
            y = ny;
        }
        return Math.abs(y - b.y) < 1.1;
    }

    static boolean sees(Level level, ServerPlayer player, Vec3 at) {
        return level.clip(new ClipContext(player.getEyePosition(), at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                .getType() == HitResult.Type.MISS;
    }

    public static boolean sees(Level level, Vec3 eye, Vec3 at) {
        return level.clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty())).getType() == HitResult.Type.MISS;
    }
}
