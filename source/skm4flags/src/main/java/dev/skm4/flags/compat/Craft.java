package dev.skm4.flags.compat;

import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** The blocks of a flying craft (Sable) are kept far away and only shown where players see them. These turn one place into the other. */
public final class Craft {
    private static final boolean SABLE = ModList.get().isLoaded("sable");
    private Craft() {}

    /** Where players see this place. */
    public static Vec3 toWorld(Level level, Vec3 at) { return SABLE ? Hook.out(level, at) : at; }
    /** The box that holds this box where players see it, however the craft is turned. */
    public static AABB toWorld(Level level, Vec3 of, AABB b) { return SABLE && Hook.aboard(level, of) ? Hook.box(level, b) : b; }
    /** A place that players see, in the coordinates of the craft that this other place belongs to. */
    public static Vec3 into(Level level, Vec3 of, Vec3 at) { return SABLE ? Hook.in(level, of, at) : at; }
    /** Are both on the same craft, or both on no craft? */
    public static boolean together(Level level, Vec3 a, Vec3 b) { return !SABLE || Hook.together(level, a, b); }
    public static boolean aboard(Level level, Vec3 a) { return SABLE && Hook.aboard(level, a); }

    private static final class Hook {
        static boolean aboard(Level l, Vec3 a) { return dev.ryanhcode.sable.Sable.HELPER.getContaining(l, a) != null; }
        static Vec3 out(Level l, Vec3 a) { return aboard(l, a) ? dev.ryanhcode.sable.Sable.HELPER.projectOutOfSubLevel(l, a) : a; }
        static AABB box(Level l, AABB b) {
            AABB r = null;
            var pose = dev.ryanhcode.sable.Sable.HELPER.getContaining(l, b.getCenter());
            if (pose == null) return b;
            for (int i = 0; i < 8; i++) {
                Vec3 c = pose.logicalPose().transformPosition(new Vec3((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ));
                AABB one = new AABB(c, c);
                r = r == null ? one : r.minmax(one);
            }
            // The craft moves a little between two ticks.
            return r.inflate(1);
        }
        static Vec3 in(Level l, Vec3 of, Vec3 a) {
            var s = dev.ryanhcode.sable.Sable.HELPER.getContaining(l, of);
            return s == null ? a : s.logicalPose().transformPositionInverse(a);
        }
        static boolean together(Level l, Vec3 a, Vec3 b) { return dev.ryanhcode.sable.Sable.HELPER.getContaining(l, a) == dev.ryanhcode.sable.Sable.HELPER.getContaining(l, b); }
    }
}
