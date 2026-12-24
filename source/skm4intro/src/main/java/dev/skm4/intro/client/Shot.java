package dev.skm4.intro.client;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** A camera move that has been tried out on the real land first: from the side, the distance and the height from which nothing is in the way. */
public final class Shot {
    /** eye and aim as the move is meant on open ground. */
    public record Frame(Vec3 eye, Vec3 aim, float roll, float fov) {
        public Frame(Vec3 eye, Vec3 aim, float fov) { this(eye, aim, 0, fov); }
    }

    /** t: seconds since this shot began. It may ask the mark for places. */
    public interface Move { Frame at(Mark m, float t); }

    /** Where everybody has to stand. */
    public final Mark mark;
    private final Move move;
    private final float closer, lift;

    private Shot(Mark mark, Move move, float closer, float lift) { this.mark = mark; this.move = move; this.closer = closer; this.lift = lift; }

    /** wanted: the best direction for the camera, range: how many degrees it may be off. seen: places (right, up, towards the camera) that must be in view, faces above all. */
    public static Shot find(Stage stage, Stage.Spot spot, float wanted, float range, float length, Move move, Vec3... seen) {
        Shot best = null;
        float least = Float.MAX_VALUE;
        for (float closer : new float[] {1, 0.86F, 0.72F, 0.58F}) for (float lift : new float[] {0, 0.45F, 1.1F}) for (int i = 0; i * 7.5F <= range; i++) {
            float off = (i + 1) / 2 * 15 * ((i & 1) == 0 ? 1 : -1);
            Shot s = new Shot(new Mark(stage, spot, Mth.wrapDegrees(wanted + off)), move, closer, lift);
            float cost = (1 - closer) * 3 + lift * 1.5F + Math.abs(off) / 75;
            if (cost < least) cost += s.steps(seen);
            if (cost < least) cost += s.trouble(length, seen, least - cost);
            if (cost < least) { least = cost; best = s; }
        }
        return best;
    }

    /** People in one picture should stand on one height. */
    private float steps(Vec3[] seen) {
        double sum = 0;
        for (Vec3 s : seen) if (s.y > 1.3 && s.y < 2) sum += Math.min(2, Math.abs(mark.on(s.x, s.z).y - mark.spot().at().y));
        return (float) sum * 0.5F;
    }

    /** enough: more than this is not interesting. */
    private float trouble(float length, Vec3[] seen, float enough) {
        float sum = 0;
        for (int j = 0; j <= 4 && sum < enough; j++) {
            Frame f = frame(length * j / 4);
            Vec3 e = f.eye;
            Stage st = mark.stage();
            Stage.Spot spot = mark.spot();
            double dx = e.x - spot.at().x, dz = e.z - spot.at().z;
            if (e.y < st.ground(e.x, e.z) + 0.3) sum += 5;
            if (spot.deck() && dx * dx + dz * dz < 6 * 6 && e.y < spot.at().y + 0.3) sum += 5;
            if (!clear(st, e)) sum += 3;
            // Grass right before the lens hides everything.
            Vec3 near = e.add(f.aim.subtract(e).normalize().scale(0.8));
            if (!clear(st, near)) sum += 2;
            // Nor may a wall fill one side of the picture.
            Vec3 look = f.aim.subtract(e).normalize(), side = new Vec3(-look.z, 0, look.x).normalize();
            for (int i = 0; i < 6; i++) if (!st.sees(e, e.add(look.add(side.scale(i % 2 == 0 ? 0.62 : -0.62)).add(0, (i / 2 - 1) * 0.3, 0).scale(2.8)))) sum += 0.35F;
            if (!st.sees(e, f.aim)) sum += 1;
            // A view behind them is worth a lot, a wall is not.
            Vec3 far = e.add(f.aim.subtract(e).multiply(1, 0, 1).normalize().scale(40)).add(0, 4, 0);
            sum += 0.3F * (1 - Math.min(1, (float) st.level.clip(new ClipContext(e, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getLocation().distanceTo(e) / 30));
            for (Vec3 s : seen) {
                Vec3 p = mark.air(s.x, s.y, s.z);
                if (!st.sees(e, p)) sum += 2.5F / seen.length;
                else if (st.level.clip(new ClipContext(e, p, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() != HitResult.Type.MISS) sum += 0.5F / seen.length;
            }
        }
        return sum;
    }

    private static boolean clear(Stage s, Vec3 p) { return s.level.getBlockState(BlockPos.containing(p)).isAir(); }

    private Frame frame(float t) {
        Frame f = move.at(mark, t);
        return new Frame(f.aim.add(f.eye.subtract(f.aim).scale(closer)).add(0, lift, 0), f.aim, f.roll, f.fov);
    }

    public View at(float t) {
        Frame f = frame(t);
        // Closer up it needs a wider lens to have the same in the picture.
        float fov = 2 * (float) Math.atan(Math.tan(f.fov * Mth.DEG_TO_RAD / 2) / closer) * Mth.RAD_TO_DEG;
        return View.at(f.eye, f.aim, f.roll, Math.min(fov, 95));
    }
}
