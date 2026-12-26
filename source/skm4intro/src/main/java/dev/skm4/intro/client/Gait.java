package dev.skm4.intro.client;

import java.util.function.Consumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Steps. The same way of moving as on the loading screen (build/loading/main.js): every leg is one solid block whose sole is locked to the ground
 * while it carries the body, and which slides up into the body when the hips come down. The body climbs for half a step, hangs and drops fast,
 * the arms are held at both ends and whipped through, the chest squashes at every contact, and the head stays level and comes a moment later.
 * Everything follows from the distance, not from the time: whoever stops, stops with the feet where they are.
 * Lengths in sixteenths of a block of the model (a player is drawn a little smaller than its model), heights above the ground.
 */
final class Gait {
    /** So many sixteenths of the model are one block of the world. */
    static final float BLOCK = 16 / 0.9375F;
    /** Blocks in one whole cycle of two steps, and for how much of it a foot stands. */
    static final float WALK = 1.9F, STAND = 0.46F, RUN = 3.1F, TOUCH = 0.22F;
    private static final float TAU = Mth.TWO_PI;

    private Gait() {}

    // ---- curves of the loading screen ----

    /** Goes softly through all points. m0, m1: how steep it starts and ends. */
    private static final class Path {
        final float[] x, y, m;

        Path(float[][] p, float m0, float m1) {
            int n = p.length;
            x = new float[n]; y = new float[n]; m = new float[n];
            for (int i = 0; i < n; i++) { x[i] = p[i][0]; y[i] = p[i][1]; }
            for (int i = 0; i < n; i++) m[i] = i == 0 ? m0 : i == n - 1 ? m1 : (y[i + 1] - y[i - 1]) / (x[i + 1] - x[i - 1]);
        }

        float at(float t) {
            int i = 0;
            while (i < x.length - 2 && t > x[i + 1]) i++;
            float h = x[i + 1] - x[i], u = (t - x[i]) / h, u2 = u * u, u3 = u2 * u;
            return (2 * u3 - 3 * u2 + 1) * y[i] + (u3 - 2 * u2 + u) * h * m[i] + (3 * u2 - 2 * u3) * y[i + 1] + (u3 - u2) * h * m[i + 1];
        }
    }

    private static final Path RISE = new Path(new float[][] {{0, 0}, {0.14F, 0.3F}, {0.26F, 0.6F}, {0.37F, 0.88F}, {0.48F, 1}, {0.58F, 0.97F}, {0.7F, 0.78F}, {0.81F, 0.48F}, {0.92F, 0.07F}, {1, 0}}, 1, 0.6F);

    /** The height of the body through one step, 0 to 1: climbs for half of it, hangs, then drops fast. */
    static float rise(float step) { return RISE.at(step - Mth.floor(step)); }

    /** Swings from 1 to -1 and back once in x = 1, held at both ends and whipped through the middle. */
    static float whip(float x) { return (float) (Math.tanh(1.7 * Math.cos(TAU * x)) / Math.tanh(1.7)); }

    // ---- the parts ----

    /** The upper body on hips of this height, moved to its left and forward. chest: squashed (below 1) or stretched. up, skull: the head higher, and its own squash. */
    static Quaternionf trunk(PlayerModel<?> m, float hip, float left, float fore, float bend, float turn, float side, float chest, float up, float skull) {
        Quaternionf q = new Quaternionf().rotationZYX(side, turn, bend);
        float tall = 12 * chest;
        Vector3f base = new Vector3f(left, 24 - hip, -fore), top = q.transform(new Vector3f(0, -tall, 0)).add(base);
        m.body.setPos(top.x, top.y, top.z);
        m.body.setRotation(bend, turn, side);
        swell(m.body, chest);
        m.head.setPos(top.x, top.y - up, top.z);
        m.head.zRot = side * 0.35F;
        swell(m.head, skull);
        Vector3f a = q.transform(new Vector3f(-5, 2 - tall, 0)).add(base);
        m.rightArm.setPos(a.x, a.y, a.z);
        q.transform(a.set(5, 2 - tall, 0)).add(base);
        m.leftArm.setPos(a.x, a.y, a.z);
        return q;
    }

    static void swell(ModelPart p, float tall) { p.yScale = tall; p.xScale = p.zScale = 1 - (tall - 1) * 0.5F; }

    /** An arm on an upper body that is turned by q. back: like a pendulum, out: away from the body, across: turned in front of it (below 0) or behind. */
    static void arm(PlayerModel<?> m, boolean right, float back, float out, float across, Quaternionf q) {
        int side = right ? 1 : -1;
        Vector3f e = new Quaternionf(q).rotateY(side * across).rotateX(back).rotateZ(side * out).getEulerAnglesZYX(new Vector3f());
        (right ? m.rightArm : m.leftArm).setRotation(e.x, e.y, e.z);
        Stance.JOINTS[right ? 0 : 1] = Stance.JOINTS[right ? 4 : 5] = 0;
    }

    /** Puts the sole of a leg there: forward of the middle, out from where it usually stands, off the ground. The top of the leg goes up into the body as far as it has to. kick: turns the leg further back around its sole. */
    static void sole(PlayerModel<?> m, boolean right, float fore, float out, float lift, float hip, float left, float ahead, float kick) {
        ModelPart leg = right ? m.rightLeg : m.leftLeg;
        int side = right ? -1 : 1;
        float hx = side * 1.9F + left, x = side * (1.9F + out), dx = x - hx, dy = Math.max(3, hip - lift), dz = ahead - fore;
        float back = (float) Math.atan2(dz, Mth.sqrt(dx * dx + dy * dy)) + kick, roll = (float) Math.atan2(-dx, dy);
        // A slanting block stands on its edge.
        float y = 24 - lift - 2 * Math.abs(Mth.sin(back)) - 2 * Math.abs(Mth.sin(roll)), c = Mth.cos(back);
        leg.setPos(x + 12 * Mth.sin(roll) * c, y - 12 * Mth.cos(roll) * c, -fore - 12 * Mth.sin(back));
        leg.setRotation(back, 0, roll);
        Stance.JOINTS[right ? 2 : 3] = 0;
    }

    // ---- walking ----

    /** Where a foot is, in cycles before or behind the body, and how far it is through the air (0 while it stands). */
    private static float foot(float cycle, float stand, float[] air) {
        float p = cycle + stand / 2;
        p -= Mth.floor(p);
        float q = air[0] = p < stand ? 0 : (p - stand) / (1 - stand);
        // From one place on the ground to the next one, seen from a body that moves on all the time.
        return p < stand ? stand / 2 - p : -stand / 2 + q * q * (3 - 2 * q) - (1 - stand) * q;
    }

    private static float high(float q) { return q <= 0 || q >= 1 ? 0 : 3.4F * Mth.sin(Mth.PI * (float) Math.pow(q, 0.8)); }
    private static float kick(float q) { return q <= 0 || q >= 1 ? 0 : 0.42F * Ease.window(q, 0, 0.25F, 0.3F, 0.65F) - 0.22F * Ease.window(q, 0.55F, 0.8F, 0.85F, 1); }

    /** Walks on and on. way: blocks so far, forwards. big: 1 for a lively walk, less for a tired one, more for somebody who is proud of it. */
    static Consumer<PlayerModel<?>> walk(float way, float big) { return walk(way / WALK, big, WALK, STAND); }

    /** For people at work who take one step at a time: whenever way is a whole number of steps both feet are on the ground, one in front of the other. step: blocks. */
    static Consumer<PlayerModel<?>> tread(float way, float step, float big) { return walk(way / step / 2 + 0.25F, big, 2 * step, 0.56F); }

    private static Consumer<PlayerModel<?>> walk(float cycle, float big, float length, float stand) {
        float small = Math.min(1, length / 1.4F);
        return m -> {
            float hip = frame(m, cycle, big);
            float[] air = {0};
            float r = foot(cycle, stand, air) * length * BLOCK;
            sole(m, true, r, 0.1F, small * high(air[0]), hip, 0, 0, small * kick(air[0]));
            float l = foot(cycle - 0.5F, stand, air) * length * BLOCK;
            sole(m, false, l, 0.1F, small * high(air[0]), hip, 0, 0, small * kick(air[0]));
        };
    }

    /** Everything above the legs. Returns how high the hips are. */
    private static float frame(PlayerModel<?> m, float cycle, float big) {
        float step = 2 * (cycle - 0.28F), up = rise(step), late = rise(step - 0.09F), hip = Mth.lerp(big, 11.9F, 10.25F + 1.8F * up);
        float v = whip(cycle + STAND / 2 + 0.05F) * big, vl = whip(cycle + STAND / 2 + 0.03F) * big;
        float chest = 1 + 0.05F * (up - 0.45F) * big;
        Quaternionf q = trunk(m, hip - 0.4F * (1 - up) * big, 0, 0, (0.05F + 0.07F * (1 - up)) * big, 0.14F * vl, 0.06F * vl, chest, 0.8F * (late - up) * big, 1 + 0.04F * (up - 0.5F) * big);
        m.head.xRot += 0.1F * (1 - up) * big - 0.03F;
        m.head.yRot += 0.03F * vl;
        pump(m, v, 0.72F, q);
        return hip;
    }

    /** v 1: the right arm all the way back, -1: all the way in front. */
    private static void pump(PlayerModel<?> m, float v, float k, Quaternionf q) {
        for (int i = 0; i < 2; i++) {
            float x = (i == 0 ? v : -v) * k, e = Math.abs(x);
            arm(m, i == 0, Mth.lerp(e, 0.04F, x > 0 ? 0.74F : -0.84F), Mth.lerp(e, 0.12F, x > 0 ? 0.5F : -0.3F), 0, q);
        }
    }

    /**
     * Walks from a stand to a stand: both feet together at 0 and again at all. way: blocks so far of all. toward: degrees, 0 forwards, 90 to its left, -90 to its right, 180 backwards.
     * stand: what the body does before and after. The number of steps follows from the distance.
     */
    static Consumer<PlayerModel<?>> steps(float way, float all, float toward, Consumer<PlayerModel<?>> stand) {
        float gone = Mth.clamp(way, 0, all);
        if (gone <= 0.0005F || gone >= all - 0.0005F) return stand;
        int n = Math.max(1, Math.round(all / (WALK / 2)));
        float h = all / n, near = Math.min(gone, all - gone), k = Ease.smooth(near / (0.55F * h)), big = 0.9F * Math.min(1, h / 0.7F);
        float side = Mth.sin(toward * Mth.DEG_TO_RAD), ahead = Mth.cos(toward * Mth.DEG_TO_RAD);
        return m -> {
            float yaw = m.head.yRot, pitch = m.head.xRot;
            Moves.mix(stand, x -> frame(x, (gone / h - 1) / 2, big * (0.35F + 0.65F * Math.abs(ahead))), k).accept(m);
            float hip = Mth.lerp(k, 11.9F, 10.25F + 1.8F * rise(gone / h - 1.56F));
            for (int i = 0; i < 2; i++) {
                float[] q = {0};
                float at = tread(gone / h, n, i, q) - gone / h, z = at * h * BLOCK;
                // The left foot goes first to its left and the right one second, so they never cross.
                sole(m, (i == 0) == (side <= 0), z * ahead, 0.1F + ((i == 0) == (side <= 0) ? -1 : 1) * z * side, high(q[0]) * Math.min(1, h / 0.6F), hip, 0, 0, kick(q[0]) * Math.max(0, ahead));
            }
            if (k <= 0) { m.head.yRot = yaw; m.head.xRot = pitch; }
        };
    }

    /** Where foot i (0 goes first) is after w steps out of n, counted in steps. */
    private static float tread(float w, int n, int i, float[] air) {
        float from = 0;
        while (true) {
            float to = from == 0 ? (i == 0 ? 1 : 2) : from + 2;
            if (to > n) to = n;
            if (from >= n) return n;
            float start = from == 0 && i == 0 ? 0 : from + STAND, end = to - from < 2 && to == n && from > 0 || i == 1 && n == 1 ? n : Math.min(n, to - STAND);
            if (n == 1) { start = i == 0 ? 0 : 0.42F; end = i == 0 ? 0.58F : 1; }
            if (w < start) return from;
            if (w < end) {
                air[0] = (w - start) / (end - start);
                return Mth.lerp(air[0] * air[0] * (3 - 2 * air[0]), from, to);
            }
            from = to;
        }
    }

    /** Turns on the spot, one foot after the other. done: degrees to its right so far, left below 0, all: how many it will be. The actor's yaw has to have turned just as far. */
    static Consumer<PlayerModel<?>> turn(float done, float all, Consumer<PlayerModel<?>> stand) {
        float k = all == 0 ? 1 : done / all;
        if (k <= 0 || k >= 1) return stand;
        return m -> {
            stand.accept(m);
            for (int i = 0; i < 2; i++) {
                // The foot on the side to which it goes is the first.
                boolean right = (i == 0) == (all > 0);
                float q = i == 0 ? Ease.span(k, 0.02F, 0.55F) : Ease.span(k, 0.45F, 0.98F), late = (all * q * q * (3 - 2 * q) - done) * Mth.DEG_TO_RAD, x = right ? -2 : 2;
                sole(m, right, x * Mth.sin(late), (right ? -1 : 1) * x * Mth.cos(late) - 1.9F, 0.7F * high(q), 11.6F, 0, 0, 0);
                (right ? m.rightLeg : m.leftLeg).yRot = late;
            }
            // The head is there first, the shoulders come last.
            float swing = Mth.sin(k * Mth.PI) * Math.signum(all) * Math.min(1, Math.abs(all) / 60);
            m.head.yRot += 0.35F * swing;
            Moves.lean(m, 0.05F * Math.abs(swing), -0.16F * swing, -0.04F * swing);
            Moves.sink(m, 0.5F * Math.abs(swing));
        };
    }

    // ---- running ----

    private static final float LOW = 9.9F, BOB = 4.1F, FRONT = 4.7F, TRAVEL = RUN * TOUCH * BLOCK;
    /** One leg through the air: how far it is swung back, and how far its top is moved forward and up out of the hip. */
    private static final float[][] SWING = {{0.265F, 0.84F}, {0.345F, 1.3F}, {0.43F, 1.47F}, {0.515F, 1.34F}, {0.595F, 0.78F}, {0.68F, 0.02F}, {0.765F, -0.36F}, {0.845F, -0.58F}, {0.93F, -0.56F}},
            AHEAD = {{0.265F, -0.5F}, {0.345F, -1.2F}, {0.43F, -1.5F}, {0.515F, -0.3F}, {0.595F, 2.4F}, {0.68F, 1.6F}, {0.765F, 0.9F}, {0.845F, 0.4F}, {0.93F, 0.1F}},
            ABOVE = {{0.265F, -1.2F}, {0.345F, -0.5F}, {0.43F, -0.1F}, {0.515F, 1.4F}, {0.595F, 3.9F}, {0.68F, 3.3F}, {0.765F, 1.5F}, {0.845F, 0.5F}, {0.93F, 0.1F}};
    private static final Path[] AIR = {air(SWING, 0), air(AHEAD, 1), air(ABOVE, 2)};

    static float hips(float cycle) { return LOW + BOB * rise(2 * cycle - 0.16F); }

    /** While the foot is on the ground. p: since it landed, in cycles. */
    private static float[] planted(float p) {
        float z = FRONT - TRAVEL * p / TOUCH, back = (float) Math.asin(-z / 12);
        return new float[] {back, 0, 12 * Mth.cos(back) + 2 * Math.abs(Mth.sin(back)) - hips(p)};
    }

    private static Path air(float[][] keys, int i) {
        float e = 0.001F;
        float[][] all = new float[keys.length + 2][];
        System.arraycopy(keys, 0, all, 1, keys.length);
        all[0] = new float[] {TOUCH, planted(TOUCH)[i]};
        all[all.length - 1] = new float[] {1, planted(0)[i]};
        return new Path(all, (planted(TOUCH)[i] - planted(TOUCH - e)[i]) / e, (planted(e)[i] - planted(0)[i]) / e);
    }

    /** Swung back, ahead, above: see AIR. cycle 0 is when this foot lands. */
    static float[] leg(float cycle) {
        float p = cycle - Mth.floor(cycle);
        return p <= TOUCH ? planted(p) : new float[] {AIR[0].at(p), AIR[1].at(p), AIR[2].at(p)};
    }

    /** Runs. way: blocks so far. lean: how far the body bends forward, about 0.17. */
    static Consumer<PlayerModel<?>> run(float way, float lean) {
        float cycle = way / RUN;
        return m -> {
            float step = 2 * cycle - 0.16F, up = rise(step), late = rise(step - 0.09F), hip = hips(cycle), v = whip(cycle - 0.805F), vl = whip(cycle - 0.82F);
            Quaternionf q = trunk(m, hip + Mth.lerp(up, -0.8F, 1.35F), 0, 0, lean + 0.13F * (1 - up), 0.2F * vl, 0.1F * vl, 1 + 0.085F * (up - 0.5F), 1.1F * (late - up), 1 + 0.07F * (up - 0.5F));
            m.head.xRot += 0.15F * (1 - up);
            m.head.zRot += 0.05F * Mth.sin(TAU * cycle - 0.5F);
            for (int i = 0; i < 2; i++) {
                float[] l = leg(cycle + 0.5F * i);
                ModelPart leg = i == 0 ? m.rightLeg : m.leftLeg;
                leg.setPos(i == 0 ? -1.9F : 1.9F, 24 - hip - l[2], -l[1]);
                leg.setRotation(l[0], 0, i == 0 ? 0.03F : -0.03F);
                Stance.JOINTS[2 + i] = 0;
            }
            pump(m, v, 1, q);
        };
    }
}
