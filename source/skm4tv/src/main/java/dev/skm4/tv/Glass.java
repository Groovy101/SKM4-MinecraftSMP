package dev.skm4.tv;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where the glass of a screen is, in sixteenths of a block, as somebody sees it who stands in front of the TV:
 * x from the left edge of the main block to the right, y up, deep from the front of the block to its back.
 */
public record Glass(float x0, float y0, float x1, float y1, float deep) {
    /** The same numbers are in tools/resources.mjs, which draws the models. */
    public static final Glass SMALL = new Glass(2, 3, 13, 11, 2), WALL = new Glass(-14, 5, 30, 30, 13), STAND = new Glass(-14, 5, 30, 30, 6.5F);

    /** The place of a point in the block, 0 to 1, for a TV that faces this way. */
    public static double px(Direction f, double x, double deep) { return switch (f) { case NORTH -> 1 - x / 16; case SOUTH -> x / 16; case EAST -> 1 - deep / 16; default -> deep / 16; }; }
    public static double pz(Direction f, double x, double deep) { return switch (f) { case NORTH -> deep / 16; case SOUTH -> 1 - deep / 16; case EAST -> 1 - x / 16; default -> x / 16; }; }

    /** A box in the same measures, turned to where the TV faces. */
    public static VoxelShape box(Direction f, double x0, double y0, double d0, double x1, double y1, double d1) {
        double ax = px(f, x0, d0) * 16, bx = px(f, x1, d1) * 16, az = pz(f, x0, d0) * 16, bz = pz(f, x1, d1) * 16;
        return Block.box(Math.min(ax, bx), y0, Math.min(az, bz), Math.max(ax, bx), y1, Math.max(az, bz));
    }

    /** Does this click go onto the glass, and not onto the frame, the back or a side? */
    public boolean hit(Direction f, BlockPos main, BlockHitResult hit) {
        if (hit.getDirection() != f) return false;
        Vec3 at = hit.getLocation();
        double lx = at.x - main.getX(), lz = at.z - main.getZ(), y = (at.y - main.getY()) * 16;
        double x = 16 * switch (f) { case NORTH -> 1 - lx; case SOUTH -> lx; case EAST -> 1 - lz; default -> lz; };
        return x >= x0 && x <= x1 && y >= y0 && y <= y1;
    }
}
