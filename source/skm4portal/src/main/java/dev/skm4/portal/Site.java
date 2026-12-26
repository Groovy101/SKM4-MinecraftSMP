package dev.skm4.portal;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * Where a scene happens.
 * gate: the middle of the portal's surface, at the height of its sill. yaw: the way out of it, in degrees like a player's.
 * land: where the player stands afterwards and really stands all the time. tall: how high the portal is, or the height from which somebody falls.
 * block: what the portal is made of. wet: under water. floor: false if there is only water below.
 */
public record Site(Vec3 gate, float yaw, Vec3 land, float tall, BlockState block, boolean wet, boolean floor) {
    /** A player, a little slimmer than in the game so that touching a wall is no obstacle. */
    private static final double HALF = 0.29, HIGH = 1.8;

    /** How far in front of the portal the player lands. */
    public double reach() { return new Vec3(land.x - gate.x, 0, land.z - gate.z).length(); }

    /** How much higher the sill is than the landing place. */
    public double step() { return gate.y - land.y; }

    void write(FriendlyByteBuf b) {
        b.writeVec3(gate); b.writeFloat(yaw); b.writeVec3(land); b.writeFloat(tall); b.writeVarInt(Block.getId(block)); b.writeBoolean(wet); b.writeBoolean(floor);
    }

    static Site read(FriendlyByteBuf b) { return new Site(b.readVec3(), b.readFloat(), b.readVec3(), b.readFloat(), Block.stateById(b.readVarInt()), b.readBoolean(), b.readBoolean()); }

    /** Nothing but air (or water) for somebody to fall out of: straight above the place where they stand. Null if the ceiling is too low. */
    static Site above(ServerLevel l, Vec3 at, float yaw) {
        double high = 0;
        while (high < 3.4 && l.noCollision(box(at.add(0, high + 0.1, 0)))) high += 0.1;
        return high < 1.6 ? null : new Site(at, yaw, at, (float) Math.min(3.3, high + HIGH - 0.35), Blocks.AIR.defaultBlockState(), false, true);
    }

    /** For tests where there is no portal: as if there was one behind the player. */
    static Site made_up(ServerLevel l, Vec3 at, float yaw, Theme theme) {
        Vec3 out = Vec3.directionFromRotation(0, yaw);
        return new Site(at.subtract(out.scale(2.2)), yaw, at, 3, theme.block().defaultBlockState(), !l.getFluidState(BlockPos.containing(at.add(0, 1, 0))).isEmpty(), true);
    }

    /** The portal next to this place. taken: where others are landing right now. Null: no portal, or no safe place in front of it. */
    static Site find(ServerLevel l, Vec3 at, Theme theme, List<Vec3> taken) {
        BlockPos near = near(l, at, theme);
        if (near == null) return null;
        BlockState s = l.getBlockState(near);
        Direction side = theme == Theme.DEEP ? s.getValue(DoorBlock.FACING).getClockWise() : s.getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        BlockPos a = near, b = near, low = near, top = near;
        for (int i = 0; i < 23 && theme != Theme.DEEP; i++) {
            if (gate(l.getBlockState(a.relative(side, -1)), theme)) a = a.relative(side, -1);
            if (gate(l.getBlockState(b.relative(side)), theme)) b = b.relative(side);
        }
        for (int i = 0; i < 23; i++) {
            if (gate(l.getBlockState(low.below()), theme)) low = low.below();
            if (gate(l.getBlockState(top.above()), theme)) top = top.above();
        }
        a = a.atY(low.getY());
        int wide = a.distManhattan(b.atY(low.getY())) + 1, tall = top.getY() - low.getY() + 1;
        Vec3 along = Vec3.atLowerCornerOf(side.getNormal());
        Site found = null;
        double most = 0;
        for (int column = 0; column <= wide; column++) {
            // The middle of the portal first, then the middle of each column. In a large one the traveller comes out where they arrived.
            Vec3 gate = column == 0 ? a.getBottomCenter().add(along.scale((wide - 1) / 2.0)) : a.getBottomCenter().add(along.scale(column - 1));
            double off = Math.abs(gate.subtract(at).dot(along));
            if (wide > 3 && off > 1.6) continue;
            for (Direction way : new Direction[] {side.getClockWise(), side.getCounterClockWise()}) for (double far : new double[] {2.2, 1.8, 2.7, 1.45}) {
                Vec3 out = Vec3.atLowerCornerOf(way.getNormal()), spot = gate.add(out.scale(far));
                Vec3 land = ground(l, gate, out, spot);
                boolean floor = land != null, wet = !l.getFluidState(BlockPos.containing(spot.add(0, 1, 0))).isEmpty();
                if (land == null && wet && l.noCollision(box(spot))) land = spot;
                if (land == null || !harmless(l, land, floor) || !l.getWorldBorder().isWithinBounds(land)) continue;
                double score = 10 - Math.abs(far - 2.2) * 2 - (column == 0 ? 0 : 0.6) - Math.abs(gate.y - land.y) * 1.5 + open(l, land, out) - (edge(l, land) ? 3 : 0);
                for (Vec3 t : taken) if (t.distanceToSqr(land) < 1.3) score -= 6;
                if (found == null || score > most) { most = score; found = new Site(gate, way.toYRot(), land, tall, s, wet, floor); }
            }
        }
        return found;
    }

    /** The nearest block of a portal that stands upright. */
    static BlockPos near(ServerLevel l, Vec3 at, Theme theme) {
        BlockPos near = null;
        double best = 1.0e9;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(at.add(-4, -3, -4)), BlockPos.containing(at.add(4, 4, 4)))) {
            if (!l.hasChunkAt(p) || !gate(l.getBlockState(p), theme)) continue;
            double d = p.getBottomCenter().distanceToSqr(at);
            if (d < best) { best = d; near = p.immutable(); }
        }
        return near;
    }

    private static boolean gate(BlockState s, Theme theme) {
        if (theme == Theme.DEEP) return s.getBlock() instanceof DoorBlock && s.is(COPPER);
        return s.getBlock() instanceof Portal && s.hasProperty(BlockStateProperties.HORIZONTAL_AXIS);
    }

    private static final net.minecraft.tags.TagKey<Block> COPPER = BlockTags.create(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("kattersstructures", "portal_door"));

    static BlockPos door(ServerLevel l, Vec3 at) {
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(at.add(-1, -1, -1)), BlockPos.containing(at.add(1, 2, 1)))) {
            BlockState s = l.getBlockState(p);
            if (gate(s, Theme.DEEP) && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) return p.immutable();
        }
        return null;
    }

    private static AABB box(Vec3 feet) { return new AABB(feet.x - HALF, feet.y + 0.01, feet.z - HALF, feet.x + HALF, feet.y + HIGH, feet.z + HALF); }

    /** The floor in front of the portal, at most two blocks below the sill, and the way there is clear. */
    private static Vec3 ground(ServerLevel l, Vec3 gate, Vec3 out, Vec3 spot) {
        for (double d = 0.4; d < spot.subtract(gate).horizontalDistance(); d += 0.3) if (!l.noCollision(box(gate.add(out.scale(d))))) return null;
        double top = Double.NEGATIVE_INFINITY;
        AABB under = new AABB(spot.x - HALF, gate.y - 2.1, spot.z - HALF, spot.x + HALF, gate.y + 0.01, spot.z + HALF);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(under.minX, under.minY, under.minZ), BlockPos.containing(under.maxX, under.maxY, under.maxZ))) {
            for (AABB b : l.getBlockState(p).getCollisionShape(l, p, CollisionContext.empty()).toAabbs()) {
                AABB w = b.move(p);
                if (w.maxX > under.minX && w.minX < under.maxX && w.maxZ > under.minZ && w.minZ < under.maxZ && w.maxY <= gate.y + 0.02) top = Math.max(top, w.maxY);
            }
        }
        Vec3 land = new Vec3(spot.x, top, spot.z);
        return top < gate.y - 2.05 || !l.noCollision(box(land)) ? null : land;
    }

    /** Nothing burns, stings or drowns them there, and no lava is next to it. */
    private static boolean harmless(ServerLevel l, Vec3 land, boolean floor) {
        BlockPos feet = BlockPos.containing(land.add(0, 0.1, 0));
        for (BlockPos p : BlockPos.betweenClosed(feet.offset(-1, -1, -1), feet.offset(1, 2, 1))) {
            BlockState s = l.getBlockState(p);
            if (l.getFluidState(p).is(FluidTags.LAVA) || s.is(BlockTags.FIRE)) return false;
        }
        for (BlockPos p : List.of(feet, feet.above(), feet.below())) {
            BlockState s = l.getBlockState(p);
            if (s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.CACTUS) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.WITHER_ROSE) || CampfireBlock.isLitCampfire(s)) return false;
            if (p != feet.below() && s.getBlock() instanceof Portal) return false;
        }
        return true;
    }

    /** How much room there is around and beyond the landing place, for the camera: 0 to 3. */
    private static double open(ServerLevel l, Vec3 land, Vec3 out) {
        Vec3 left = new Vec3(out.z, 0, -out.x);
        int free = 0, all = 0;
        for (int f = 0; f <= 4; f++) for (int s = -3; s <= 3; s++) for (int u = 0; u <= 2; u++, all++) {
            BlockPos p = BlockPos.containing(land.add(out.scale(f)).add(left.scale(s)).add(0, u + 0.5, 0));
            if (l.hasChunkAt(p) && l.getBlockState(p).getCollisionShape(l, p).isEmpty()) free++;
        }
        return 3.0 * free / all;
    }

    /** A deep drop right next to it. */
    private static boolean edge(ServerLevel l, Vec3 land) {
        BlockPos feet = BlockPos.containing(land.add(0, 0.1, 0));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            boolean ground = false;
            for (int i = 0; i <= 3 && !ground; i++) { BlockPos p = feet.relative(d).below(i); ground = !l.getBlockState(p).getCollisionShape(l, p).isEmpty(); }
            if (!ground) return true;
        }
        return false;
    }

    static boolean fits(Player p) { return p.isAlive() && !p.isSpectator() && !p.isPassenger() && !p.isVehicle() && !p.isFallFlying() && !p.isSleeping(); }
}
