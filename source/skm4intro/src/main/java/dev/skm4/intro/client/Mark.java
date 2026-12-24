package dev.skm4.intro.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * A place seen from its camera, so that people can be placed by what they are in the picture: x is to the right, z is towards the camera, in blocks from the middle.
 * yaw: the direction in which the camera stands (see Rail.around). Somebody with this yaw faces it.
 */
public record Mark(Stage stage, Stage.Spot spot, float yaw) {
    /** The most even part of a spot: a step in the ground right between two people looks odd, and so does grass up to the neck. */
    private static Stage.Spot even(Stage stage, Stage.Spot s) {
        int far = Math.max(1, Math.round(s.radius()) - 2);
        Vec3 best = s.at();
        double least = Double.MAX_VALUE;
        for (int dx = -far; dx <= far; dx++) for (int dz = -far; dz <= far; dz++) {
            double x = s.at().x + dx, z = s.at().z + dz, y = stage.ground(x, z), cost = (dx * dx + dz * dz) * 0.02;
            if (stage.water(x, z)) continue;
            for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) {
                if (i * i + j * j > 11) continue;
                double g = stage.ground(x + i, z + j);
                cost += Math.min(3, Math.abs(g - y)) * (i * i + j * j < 3 ? 2 : 1);
                if (!stage.level.getBlockState(BlockPos.containing(x + i, g + 0.5, z + j)).isAir()) cost += 0.25;
                if (!stage.level.getBlockState(BlockPos.containing(x + i, g + 1.5, z + j)).isAir()) cost += 0.6;
            }
            if (cost < least) { least = cost; best = new Vec3(x, y, z); }
        }
        return new Stage.Spot(best, s.radius(), false, (float) best.y);
    }

    /** The best middle for a scene: the most even part of the spot, and when it is a deck with a tree in the way, a little higher, so that the tree is under it. */
    public static Stage.Spot free(Stage stage, Stage.Spot s) {
        if (!s.deck()) return even(stage, s);
        float high = (float) s.at().y - 1;
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) if (x * x + z * z < 40) high = Math.max(high, stage.top(s.at().x + x, s.at().z + z));
        return new Stage.Spot(new Vec3(s.at().x, Math.ceil(high) + 1, s.at().z), s.radius(), true, s.floor());
    }

    private Vec3 out() { return Rail.around(Vec3.ZERO, yaw, 1, 0); }

    /** At the height of the middle, plus up. */
    public Vec3 air(double x, double up, double z) {
        Vec3 d = out();
        return spot.at().add(d.z * x + d.x * z, up, -d.x * x + d.z * z);
    }

    /** Feet on the ground. */
    public Vec3 on(double x, double z) {
        Vec3 p = air(x, 0, z);
        return stage.stand(spot, p.x, p.z);
    }

    /** The same for somebody who moves: steps in the ground become little ramps. */
    public Vec3 along(double x, double z) {
        Vec3 p = air(x, 0, z);
        if (spot.deck()) return p;
        double sum = 0;
        for (int i = 0; i < 9; i++) sum += stage.ground(p.x + (i % 3 - 1) * 0.32, p.z + (i / 3 - 1) * 0.32);
        return new Vec3(p.x, Math.max(sum / 9, stage.ground(p.x, p.z) - 0.3), p.z);
    }

    /** The block whose place is nearest to this, resting on the ground: its lower corner. Blocks look wrong anywhere but on the grid. */
    public BlockPos cell(double x, double z) {
        Vec3 p = on(x, z);
        return BlockPos.containing(p.x, Math.ceil(p.y - 0.01), p.z);
    }

    /** A yaw to stand with. 0: to the camera, 90: to the right side of the picture, -90: to the left, 180: away. */
    public float face(float right) { return yaw - right; }

    /** The yaw from one place to another. */
    public static float towards(Vec3 from, Vec3 to) { return View.at(from, to, 0).yaw(); }
}
