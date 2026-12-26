package dev.skm4.flags;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Where something is fastened. at: seen from the piece, held: the place inside the block that carries it, also seen from the piece, face: the side of that block. */
public record Point(Vec3 at, Vec3 held, Direction face) {
    /** The hook stands this far off the wall. Paintings and frames are thinner, so they never touch it. */
    public static final double OUT = 0.125;

    public static final Codec<Point> CODEC = RecordCodecBuilder.create(i -> i.group(
            Vec3.CODEC.fieldOf("at").forGetter(Point::at), Vec3.CODEC.fieldOf("held").forGetter(Point::held), Direction.CODEC.fieldOf("face").forGetter(Point::face)).apply(i, Point::new));
    public static final StreamCodec<FriendlyByteBuf, Point> STREAM = StreamCodec.of((b, p) -> { b.writeVec3(p.at); b.writeVec3(p.held); b.writeEnum(p.face); },
            b -> new Point(b.readVec3(), b.readVec3(), b.readEnum(Direction.class)));

    /** From a click on a block, in the coordinates of the world. middle: go to the middle of the face. */
    public static Point clicked(BlockGetter level, BlockPos pos, Vec3 hit, Direction face, boolean middle) {
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        Vec3 n = Vec3.atLowerCornerOf(face.getNormal());
        if (!shape.isEmpty()) {
            AABB post = post(shape);
            if (post != null) {
                // A fence, wall or chain: the cord goes round its middle, and a pole stands on top of it.
                double x = pos.getX() + (post.minX + post.maxX) / 2, z = pos.getZ() + (post.minZ + post.maxZ) / 2;
                if (face == Direction.UP) { Vec3 top = new Vec3(x, hit.y, z); return new Point(top.add(0, OUT, 0), top.add(0, -0.1, 0), face); }
                if (face == Direction.DOWN) { Vec3 low = new Vec3(x, hit.y, z); return new Point(low.add(0, -OUT, 0), low.add(0, 0.1, 0), face); }
                Vec3 in = new Vec3(x, Mth.clamp(hit.y, pos.getY() + post.minY + 0.05, pos.getY() + post.maxY - 0.05), z);
                return new Point(in, in, face);
            }
        }
        Vec3 at = middle ? middle(shape, pos, hit, face) : hit;
        return new Point(at.add(n.scale(OUT)), at.subtract(n.scale(0.05)), face);
    }

    private static Vec3 middle(VoxelShape shape, BlockPos pos, Vec3 hit, Direction face) {
        AABB b = shape.isEmpty() ? new AABB(pos) : shape.bounds().move(pos);
        Vec3 c = b.getCenter();
        return new Vec3(face.getAxis() == Direction.Axis.X ? hit.x : c.x, face.getAxis() == Direction.Axis.Y ? hit.y : c.y, face.getAxis() == Direction.Axis.Z ? hit.z : c.z);
    }

    /** The upright part of a fence, wall, chain, bar or rod, or null if the block is no such thing. */
    private static AABB post(VoxelShape shape) {
        for (AABB b : shape.toAabbs()) {
            if (b.minX < 0.5 && b.maxX > 0.5 && b.minZ < 0.5 && b.maxZ > 0.5 && b.getYsize() > 0.7 && b.getXsize() <= 0.51 && b.getZsize() <= 0.51 && Math.abs(b.minX + b.maxX - 1) < 0.02 && Math.abs(b.minZ + b.maxZ - 1) < 0.02) return b;
        }
        return null;
    }

    /** Is the block that carries it still there? Places that are not loaded count as there. */
    public boolean holds(Level level, Vec3 from) {
        Vec3 p = from.add(held);
        BlockPos pos = BlockPos.containing(p);
        if (!level.isLoaded(pos)) return true;
        BlockState s = level.getBlockState(pos);
        if (s.isAir() || s.canBeReplaced()) return false;
        VoxelShape shape = s.getShape(level, pos);
        if (shape.isEmpty()) return false;
        // Doors and gates may move away from under it for a while.
        if (s.hasProperty(BlockStateProperties.OPEN)) return true;
        Vec3 in = p.subtract(pos.getX(), pos.getY(), pos.getZ());
        for (AABB b : shape.toAabbs()) if (b.inflate(0.13).contains(in)) return true;
        return false;
    }

    /** Turned around the upright axis in steps of 90 degrees, clockwise seen from above. */
    public Point turned(int quarters) {
        int q = Math.floorMod(quarters, 4);
        if (q == 0) return this;
        Direction f = face;
        if (f.getAxis().isHorizontal()) for (int i = 0; i < q; i++) f = f.getClockWise();
        return new Point(turned(at, q), turned(held, q), f);
    }

    public static Vec3 turned(Vec3 v, int q) {
        return switch (Math.floorMod(q, 4)) { case 1 -> new Vec3(-v.z, v.y, v.x); case 2 -> new Vec3(-v.x, v.y, -v.z); case 3 -> new Vec3(v.z, v.y, -v.x); default -> v; };
    }

    public Point mirrored(boolean x) {
        Vec3 m = new Vec3(x ? -1 : 1, 1, x ? 1 : -1);
        Direction f = face.getAxis() == (x ? Direction.Axis.X : Direction.Axis.Z) ? face.getOpposite() : face;
        return new Point(at.multiply(m), held.multiply(m), f);
    }

    public Point moved(Vec3 by) { return new Point(at.add(by), held.add(by), face); }
}
