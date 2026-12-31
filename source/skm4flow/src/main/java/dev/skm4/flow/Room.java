package dev.skm4.flow;

import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** How much room there is around the place of a {@link Scene}, in blocks from the middle of the feet, in the directions of the figure. Measured once, when it begins. */
record Room(float up, float front, float back, float left, float right) {
    /** As far as anybody looks. */
    static final float HIGH = 24, WIDE = 9;
    static final Room OPEN = new Room(HIGH, WIDE, WIDE, WIDE, WIDE);

    /** There is something overhead that one could come out of. */
    boolean roofed() { return up < HIGH - 0.01F; }

    /** The smaller side of both. */
    float sides() { return Math.min(left, right); }

    /** How large something may be that wants this much room: 1, or less, but never below least. */
    static float fit(float has, float wants, float least) { return Mth.clamp(has / wants, least, 1); }

    /** who: may be null, when they have left already. */
    static Room of(Level level, Vec3 at, float yaw, net.minecraft.world.entity.Entity who) {
        float up = Math.min(ray(level, at.add(0, 1, 0), new Vec3(0, 1, 0), HIGH, who) + 1, HIGH);
        return new Room(up, way(level, at, yaw, who), way(level, at, yaw + 180, who), way(level, at, yaw - 90, who), way(level, at, yaw + 90, who));
    }

    /** The shortest of six rays: knee and head high, in the middle and a little to both sides. What is lower than a step does not count. */
    private static float way(Level level, Vec3 at, float yaw, net.minecraft.world.entity.Entity who) {
        Vec3 look = Vec3.directionFromRotation(0, yaw), side = Vec3.directionFromRotation(0, yaw + 90);
        float least = WIDE;
        for (double high : new double[] {0.7, 1.5}) for (double off : new double[] {-0.7, 0, 0.7}) least = Math.min(least, ray(level, at.add(side.scale(off)).add(0, high, 0), look, WIDE, who));
        return least;
    }

    private static float ray(Level level, Vec3 from, Vec3 look, float far, net.minecraft.world.entity.Entity who) {
        HitResult hit = level.clip(new ClipContext(from, from.add(look.scale(far)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, who == null ? net.minecraft.world.phys.shapes.CollisionContext.empty() : net.minecraft.world.phys.shapes.CollisionContext.of(who)));
        return hit.getType() == HitResult.Type.MISS ? far : (float) hit.getLocation().distanceTo(from);
    }
}
