package dev.skm4.intro.client.scene;

import net.minecraft.sounds.SoundEvents;
import dev.skm4.intro.client.Score;
import dev.skm4.intro.client.Actor;
import dev.skm4.intro.client.Cast;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Fx;
import dev.skm4.intro.client.Look;
import dev.skm4.intro.client.Moves;
import dev.skm4.intro.client.Rail;
import dev.skm4.intro.client.Scene;
import dev.skm4.intro.client.Stage;
import dev.skm4.intro.client.Titles;
import dev.skm4.intro.client.View;
import dev.skm4.intro.client.WorldDraw;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The land in the morning: first a flight just above it that turns away from the sun, then the whole land, with three who can fly better. */
public final class Land extends Scene {
    /** The cut from the low flight to the high one. The music is full at FULL. */
    private static final float CUT = 7.4F, FULL = 11.74F;
    private static final int PETALS = 26;

    private Stage stage;
    /** The same flight once more, over all the land that has loaded since the film began. */
    private CompletableFuture<Land> wide;
    private Rail low, high;
    /** How far each of the three is lifted in the low flight, every TICK seconds from BEFORE on. The camera's own way is clear of the land, but they fly beside it and far ahead of it. */
    private float[][] lifts;
    private float lowSky;
    /** Where the high camera looks, how much it has to be lifted for the flyers, and the side it drifts to at first: 1 is right. */
    private float heading, lift, side;
    /** Where the high camera begins. */
    private Vec3 middle;
    private Air.Horizon horizon;
    private Air.Mist mist;
    private final Actor[] flyers = new Actor[3];
    /** Only when the low flight goes over the sea. */
    private final Dolphin[] dolphins = new Dolphin[3];
    private boolean sea;

    public Land(float from, float to) {
        super("land", from, to);
        cue(-5, () -> { Stage more = set.stage.wider(); wide = more == set.stage ? CompletableFuture.completedFuture(this) : CompletableFuture.supplyAsync(() -> over(more), Util.backgroundExecutor()); });
        cue(0.1F, () -> Score.sound(SoundEvents.ELYTRA_FLYING, 1.2F, 0.12F));
        // The three flyers come past one after the other.
        for (int i = 0; i < 3; i++) { int n = i; cue(PASS[i] + 0.5F, () -> Score.sound(SoundEvents.ELYTRA_FLYING, 1.7F + 0.1F * n, 0.2F)); cue(CUT + LATE[i], () -> Score.sound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.9F + n * 0.12F, 0.4F)); }
        cue(FULL, () -> Score.sound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1, 0.45F));
    }

    // ---- where ----

    @Override protected void prepare() { plan(set.stage); }

    private Land over(Stage more) {
        Land l = new Land(from, from + length);
        l.plan(more);
        return l;
    }

    private void take(Land o) {
        stage = o.stage;
        low = o.low;
        high = o.high;
        lifts = o.lifts;
        lowSky = o.lowSky;
        heading = o.heading;
        lift = o.lift;
        side = o.side;
        middle = o.middle;
        horizon = o.horizon;
        mist = o.mist;
        sea = o.sea;
    }

    private void plan(Stage s) {
        stage = s;
        mist = new Air.Mist(s);
        horizon = new Air.Horizon(s);
        float len = Mth.clamp(s.reach * 1.2F, 40, 125), most = -1.0e9F;
        Rail way = null;
        for (int dir = -22; dir <= 22; dir += 22) for (int turn = -85; turn <= 85; turn += turn == -60 ? 120 : 25) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
            low = glide(dir, turn, x * s.reach * 0.28F, z * s.reach * 0.28F, len);
            float[][] up = climb();
            float highest = 0;
            for (float[] one : up) for (float y : one) highest = Math.max(highest, y);
            // Rather a way on which the three can stay low, too.
            float score = judge(low) - 0.1F * highest;
            if (score > most) { most = score; way = low; lifts = up; }
        }
        low = way;
        lowSky = Math.max(Air.skyline(s, low.at(0.1F), 0), horizon.east(low.at(0.1F)));
        int wetter = 0;
        for (int i = 0; i < 20; i++) { Vec3 p = low.at(i / 16F); if (s.water(p.x, p.z)) wetter++; }
        sea = wetter > 11;
        // The grandest view. The sun stays beside the picture or behind the camera.
        List<Seat> seats = new ArrayList<>();
        for (int yaw = 0; yaw < 360; yaw += 15) for (int back = 0; back <= 2; back++) for (int off = -1; off <= 1; off++) {
            float sunward = Math.abs(Mth.wrapDegrees(yaw + 90));
            if (sunward < 70) continue;
            Vec3 f = Vec3.directionFromRotation(0, yaw), p = s.heart.add(f.scale(s.reach * (-0.15 - 0.25 * back))).add(f.z * -off * s.reach * 0.3, 0, f.x * off * s.reach * 0.3);
            seats.add(new Seat(p, yaw, worth(new Vec3(p.x, Math.max(s.top(p.x, p.z), s.heart.y) + 16, p.z), yaw, 160) + (sunward < 125 ? 0.3F : 0)));
        }
        seats.sort(Comparator.comparingDouble(Seat::score).reversed());
        Seat best = null;
        Rail path = null;
        float need = 0, to = 1;
        most = -1.0e9F;
        // It should stay close to the land, but the flyers must not touch a tree.
        for (Seat seat : seats.subList(0, 16)) for (side = -1; side <= 1; side += 2) {
            middle = seat.at;
            heading = seat.yaw;
            high = sweep();
            lift = 0;
            float up = 0, score = seat.score;
            // At the end they do a block and more in a twentieth of a second.
            for (float t = CUT; t <= length; t += 0.05F) for (int i = 0; i < 3; i++) {
                Vec3 q = flight(i, t);
                for (int x = -2; x <= 2; x += 2) for (int z = -2; z <= 2; z += 2) up = Math.max(up, s.top(q.x + x, q.z + z) + 2.5F - (float) q.y);
            }
            for (float t = CUT; t <= length; t += 1) { Vec3 p = perch(t); score -= Math.max(0, (float) p.y + up - s.top(p.x, p.z) - 12) * 0.02F; }
            if (score > most) { most = score; best = seat; path = high; need = up; to = side; }
        }
        middle = best.at;
        heading = best.yaw;
        high = path;
        lift = need;
        side = to;
    }

    /** Where the high camera could begin, and where it would look. */
    private record Seat(Vec3 at, float yaw, float score) {}

    /** A long bend just above the land. dir: degrees to the right of the sun at the start, turn: how far it turns to the right. */
    private Rail glide(float dir, float turn, float east, float south, float len) {
        Vec3[] p = new Vec3[9];
        Vec3 at = Vec3.ZERO, sum = Vec3.ZERO;
        for (int i = 0; i < p.length; i++) {
            p[i] = at;
            sum = sum.add(at.scale(1.0 / p.length));
            double a = (dir + turn * Ease.smooth((i + 0.5F) / 8, 0, 0.95F)) * Mth.DEG_TO_RAD;
            at = at.add(Math.cos(a) * len / 8, 0, Math.sin(a) * len / 8);
        }
        double floor = 1000;
        for (int i = 0; i < p.length; i++) {
            p[i] = p[i].subtract(sum).add(stage.heart).add(east, 0, south);
            floor = Math.min(floor, stage.top(p[i].x, p[i].z));
        }
        for (int i = 0; i < p.length; i++) p[i] = new Vec3(p[i].x, floor, p[i].z);
        return Rail.through(p).over(stage, 1.9F, 0.45);
    }

    /** The way of the high camera: first sideways along the view, then into it. */
    private Rail sweep() {
        Vec3[] p = new Vec3[8];
        Vec3 at = middle;
        double floor = 1000;
        for (int i = 0; i < p.length; i++) {
            p[i] = at;
            floor = Math.min(floor, stage.ground(at.x, at.z));
            at = at.add(Vec3.directionFromRotation(0, heading + side * 72 * (1 - Ease.smooth(i / 7F, 0.2F, 0.75F))).scale(8.5));
        }
        for (int i = 0; i < p.length; i++) p[i] = new Vec3(p[i].x, floor, p[i].z);
        return Rail.through(p).over(stage, 9, 0.3);
    }

    /** Where the camera looks from there: at the way that lies ahead. */
    private static float ahead(Rail r, float k) { return View.at(r.at(k), r.at(k + 0.10F).add(r.at(k + 0.22F)).add(r.at(k + 0.34F)).scale(1 / 3.0), 0).yaw(); }

    /** How much there is to see from here: many kinds of land, ups and downs, and no end of the loaded land close by. */
    private float worth(Vec3 eye, float yaw, float far) {
        Stage s = stage;
        float[] kinds = new float[66];
        int all = 0;
        float seen = 0, relief = 0, lost = 0, wall = 0;
        for (int b = -39; b <= 39; b += 13) {
            Vec3 f = Vec3.directionFromRotation(0, yaw + b);
            double steepest = -9, before = Double.NaN, cx = eye.x - s.heart.x, cz = eye.z - s.heart.z, along = cx * f.x + cz * f.z, end = Math.sqrt(Math.max(1, along * along + s.land * s.land - cx * cx - cz * cz)) - along;
            for (double d = 8; d < far; d += 5, all++) {
                double x = eye.x + f.x * d, z = eye.z + f.z * d;
                if (Math.hypot(x - s.heart.x, z - s.heart.z) > s.land - 8) { lost++; continue; }
                double top = s.top(x, z), slope = (top - eye.y) / d;
                if (slope <= steepest) continue;
                steepest = slope;
                // What lies far off in the haze counts less.
                float clear = Ease.clamp((float) (1.8 * (1 - d / end)));
                seen += clear;
                if (!Double.isNaN(before)) relief += clear * (float) Math.min(7, Math.abs(top - before));
                before = top;
                BlockPos p = BlockPos.containing(x, top - 0.5, z);
                kinds[s.water(x, z) ? 0 : top - s.ground(x, z) > 1.5 ? 1 : 2 + s.level.getBlockState(p).getMapColor(s.level, p).id] += clear;
            }
            wall += (float) Math.max(0, steepest - 0.2) * 3;
        }
        float mix = 0, n = Math.max(1, seen);
        for (float k : kinds) if (k > 0) mix -= k / n * (float) Math.log(k / n);
        return 2.4F * mix + 1.1F * relief / n + 3 * seen / all - 3.5F * lost / all - wall - 4 * Math.max(0, kinds[0] / n - 0.35F);
    }

    private float judge(Rail r) {
        Stage s = stage;
        float score = 0, climb = 0, wet = 0;
        for (int i = 1; i <= 48; i++) {
            Vec3 p = r.at(i / 48F);
            climb += (float) Math.abs(p.y - r.at((i - 1) / 48F).y);
            if (s.water(p.x, p.z)) wet += 1 / 48F;
            // Close over the ground is what makes it fast.
            score -= (float) Math.max(0, p.y - s.top(p.x, p.z) - 4) * 0.012F;
            if (Math.hypot(p.x - s.heart.x, p.z - s.heart.z) > s.reach) score -= 0.4F;
        }
        for (int i = 0; i < 4; i++) score += worth(r.at(0.05F + 0.28F * i).add(0, 2, 0), ahead(r, 0.05F + 0.28F * i), 90) * 0.5F;
        // The sun is in the first picture, and later beside it.
        score -= Math.max(0, Air.skyline(s, r.at(0), 0) - 8) * 0.1F;
        score -= Math.max(0, 62 - Math.abs(Mth.wrapDegrees(ahead(r, 0.5F) + 90))) * 0.04F;
        return score - climb * 0.05F - 3 * Math.max(0, wet - 0.6F);
    }

    // ---- light ----

    /** Out of the golden dawn into a clear morning. */
    private float height(float t) {
        if (t < CUT) return Mth.lerp(Ease.smooth(t / CUT), Mth.clamp(lowSky, 0, 7) + 2.6F, 19);
        return Mth.lerp((t - CUT) / (length - CUT), 25, 29);
    }

    @Override protected float sun(float t) { return Air.when(height(t)); }

    @Override protected Look.Grade grade(float t) {
        float k = Ease.smooth(t, 0.5F, 6), burst = 1 - Ease.out(Ease.span(t, 0, 1.4F)), full = Ease.window(t, FULL - 0.5F, FULL, FULL + 0.4F, FULL + 2.5F);
        return new Look.Grade(Mth.lerp(k, 0.6F, 0.35F), Mth.lerp(k, 1.04F, 1.0F) + 0.12F * burst + 0.04F * full, Mth.lerp(k, 0.4F, 0.2F) + 0.2F * burst + 0.12F * full, 0.4F, 0.2F * burst * burst, 0xFFD79A, 0, 0);
    }

    // ---- camera ----

    /** The high camera without its shaking: the flyers are placed by it. */
    private Vec3 perch(float t) {
        float k = (t - CUT) / (length - CUT);
        // It rises while the land opens up.
        return high.at(0.93F * k).add(0, lift + 5 * Ease.smooth(k, 0.25F, 1), 0);
    }

    @Override protected View camera(float t) {
        if (t < CUT) {
            float k = 0.92F * t / CUT + 0.08F * Ease.smooth(t / CUT), rise = Ease.in(Ease.span(t, CUT - 3, CUT + 0.8F));
            Vec3 at = low.at(k), a = low.at(k + 0.10F), b = low.at(k + 0.22F), c = low.at(k + 0.34F);
            float yaw = ahead(low, k), turn = Mth.wrapDegrees(View.at(a, c, 0).yaw() - View.at(at, b, 0).yaw());
            // Follows half of every rise and fall, looks down enough that the ground rushes by.
            double slope = Math.atan2(b.y - at.y, Math.hypot(b.x - at.x, b.z - at.z)) * Mth.RAD_TO_DEG;
            return new View(at.add(0, 5 * rise, 0), yaw, (float) Mth.clamp(Mth.lerp(Ease.smooth(t, 0, 3), 4, 8) - slope * 0.5, -4, 17) + 2 * rise, Mth.clamp(turn * 0.25F, -4.5F, 4.5F), 74 - 4 * Ease.smooth(t, 0, 5)).breathe(t, 0.8F);
        }
        float k = (t - CUT) / (length - CUT);
        return new View(perch(t), heading + side * Mth.lerp(Ease.glide(k), -7, 3), Mth.lerp(Ease.glide(k), 16, 18.5F), side * 2.5F * (1 - Ease.smooth(k, 0.1F, 0.7F)), Mth.lerp(k, 64, 70)).breathe(t, 0.6F);
    }

    // ---- the three ----

    /** When each one passes the camera, how high its loop is. */
    private static final float[] LATE = {0.3F, 1.3F, 1.7F}, LOOP = {3.6F, 4.0F, 4.4F};
    private static final float STEP = 0.6F;
    /** Where they fly, every STEP seconds from one step before the cut on: towards the side the camera drifts to, up, ahead of it. Smoothed, so nobody is ever exactly there.
     *  The first comes very close, says hello and turns away over the land, the others catch up behind and below. Then a loop, and each goes a way of their own. */
    private static final float[][][] WAY = {
        {{-9.5F, -1.2F, 2.0F}, {-6.6F, -0.8F, 2.4F}, {-3.4F, -0.35F, 2.7F}, {-1.7F, -0.15F, 2.8F}, {-0.9F, -0.05F, 2.8F}, {0.2F, 0, 3.4F}, {3.0F, -1.2F, 7.5F}, {5.2F, -3.8F, 11.5F}, {5.6F, -5.8F, 14.5F}, {5.8F, -6.0F, 16}, {6.8F, -3.4F, 19.5F}, {10.5F, -0.4F, 27}, {17, 2.4F, 38}, {26, 5, 52}, {37, 9, 68}},
        {{-26, 4.2F, 10}, {-20, 3.8F, 9.5F}, {-14.5F, 3.0F, 9}, {-9.5F, 2.2F, 8.5F}, {-6.0F, 1.2F, 9}, {-4.2F, -0.6F, 11}, {-3.8F, -3.2F, 12.5F}, {-4.2F, -5.2F, 14}, {-4.6F, -6.0F, 15.5F}, {-5, -6.0F, 17}, {-6, -3.4F, 20.5F}, {-10, -0.2F, 28}, {-16, 2.8F, 39}, {-25, 5.5F, 52}, {-36, 10, 68}},
        {{-30, -6, 7}, {-24, -5.2F, 6.5F}, {-18, -4.2F, 6.5F}, {-11.5F, -3.2F, 6.5F}, {-6, -2.6F, 7}, {-2, -2.8F, 9.5F}, {0.2F, -4.4F, 13}, {0.7F, -5.8F, 15.5F}, {0.7F, -6.6F, 17}, {0.7F, -6.4F, 18.5F}, {0.8F, -3.2F, 22}, {1.0F, 1, 30}, {1.4F, 5, 41}, {2, 9.5F, 54}, {3, 15, 70}}};

    /** The place of a flyer: to the side, up and ahead of the high camera. u: seconds since the cut. */
    private static Vec3 local(int i, float u) {
        float f = Mth.clamp(u / STEP, 0, 11.99F), k = f - (int) f, th = turned(i, u) * Mth.TWO_PI;
        double[] at = new double[3], w = {(1 - k) * (1 - k) * (1 - k) / 6, (3 * k * k * k - 6 * k * k + 4) / 6, (-3 * k * k * k + 3 * k * k + 3 * k + 1) / 6, k * k * k / 6};
        for (int j = 0; j < 4; j++) for (int c = 0; c < 3; c++) at[c] += w[j] * WAY[i][(int) f + j][c];
        return new Vec3(at[0] + 0.12 * Math.sin(u * 1.7 + i * 2), at[1] - 0.65 - 0.6 * Ease.smooth(u, 2, 3.4F) + 0.1 * Math.sin(u * 2.3 + i) + LOOP[i] * (1 - Math.cos(th)), at[2] + LOOP[i] * Math.sin(th));
    }

    /** 0 before the loop, 1 after it. The top of it is where the music is full. */
    private static float turned(int i, float u) { return Ease.smooth(u, FULL - CUT - 1.5F + 0.12F * i, FULL - CUT + 1.5F + 0.12F * i); }

    /** They come from behind and race ahead of the low camera, close above the ground. */
    private static final float[] PASS = {3.3F, 4.1F, 4.5F}, LANE = {2.6F, -3.6F, 5.2F};
    private static final float TICK = 0.04F, BEFORE = 2.7F;

    private Vec3 race(int i, float t) {
        float f = Mth.clamp((t - BEFORE) / TICK, 0, lifts[i].length - 1.001F);
        return lane(i, t).add(0, Mth.lerp(f - (int) f, lifts[i][(int) f], lifts[i][(int) f + 1]), 0);
    }

    /** Works out the lifts for the way in low: gently up before everything that stands in the way of a flyer, and down behind it. The same idea as in Rail.over. */
    private float[][] climb() {
        int n = Math.round((CUT - BEFORE) / TICK) + 10, soft = 10;
        float[][] out = new float[3][n + 1];
        for (int i = 0; i < 3; i++) {
            float[] need = new float[n + 1], far = new float[n + 1], y = new float[n + 1];
            Vec3 before = null;
            for (int k = 0; k <= n; k++) {
                Vec3 q = lane(i, BEFORE + k * TICK);
                for (int x = -2; x <= 2; x += 2) for (int z = -2; z <= 2; z += 2) need[k] = Math.max(need[k], stage.top(q.x + x, q.z + z) + 2 - (float) q.y);
                if (k > 0) far[k] = (float) Math.hypot(q.x - before.x, q.z - before.z);
                before = q;
            }
            for (int k = 0; k <= n; k++) for (int d = -soft; d <= soft; d++) y[k] = Math.max(y[k], need[Mth.clamp(k + d, 0, n)]);
            // At most this steep, so they begin to climb long before a wall.
            for (int k = 1; k <= n; k++) y[k] = Math.max(y[k], y[k - 1] - 0.8F * far[k]);
            for (int k = n - 1; k >= 0; k--) y[k] = Math.max(y[k], y[k + 1] - 0.8F * far[k + 1]);
            for (int k = 0; k <= n; k++) {
                double sum = 0, weight = 0;
                for (int d = -soft; d <= soft; d++) {
                    double w = 1 + Math.cos(Math.PI * d / (soft + 1));
                    sum += y[Mth.clamp(k + d, 0, n)] * w;
                    weight += w;
                }
                out[i][k] = (float) (sum / weight);
            }
        }
        return out;
    }

    /** Their way without the lift. */
    private Vec3 lane(int i, float t) {
        float u = t - PASS[i], k = 0.92F * t / CUT + 0.08F * Ease.smooth(t / CUT);
        double ahead = -5 + 6.5 * u + 0.9 * u * u;
        Vec3 p = low.at((float) (k + ahead / low.length)), q = low.at((float) (k + (ahead + 3) / low.length)), way = q.subtract(p).multiply(1, 0, 1).normalize();
        return p.add(new Vec3(-way.z, 0, way.x).scale(LANE[i] * (1 - 0.35 * Ease.smooth(u, 0, 2)) + 0.8 * Math.sin(u * 2.1 + i))).add(0, 0.9 + 0.5 * i - 0.9 * Ease.smooth(u, 0.6F, 1.8F) + 2.5 * Ease.in(Ease.span(u, 1.8F, 4.2F)), 0);
    }

    private Vec3 flight(int i, float t) {
        if (t < CUT) return race(i, t);
        Vec3 l = local(i, t - CUT), f = Vec3.directionFromRotation(0, heading), r = new Vec3(-f.z, 0, f.x);
        return perch(t).add(r.scale(l.x * side)).add(f.scale(l.z)).add(0, l.y, 0);
    }

    /** Which way is up for the flyer: leaning into every bend like a plane, and once around on the way out. */
    private Vec3 upright(int i, float t, Vec3 way) {
        float e = 0.09F, u = t - CUT;
        Vec3 pull = flight(i, t + e).add(flight(i, t - e)).subtract(flight(i, t).scale(2)).scale(1 / (e * e));
        Vec3 up = pull.scale(0.05 + 0.05 * Math.sin(Math.PI * turned(i, u))).add(0, 1, 0);
        // The first one shows a little more of themselves while greeting.
        if (i == 0) up = up.add(Vec3.directionFromRotation(0, heading).scale(0.55 * hello(u)));
        up = up.subtract(way.scale(up.dot(way))).normalize();
        float roll = i == 1 ? Mth.TWO_PI * Ease.smooth(u, 5.75F, 6.65F) : 0;
        return up.scale(Mth.cos(roll)).add(way.cross(up).scale(Mth.sin(roll)));
    }

    private static float hello(float u) { return Ease.window(u, 0.4F, 1.0F, 1.9F, 2.5F); }

    private Vec3 way(int i, float t) { return flight(i, t + 0.02F).subtract(flight(i, t - 0.02F)).normalize(); }

    @Override protected void enter() {
        if (wide == null) {
            Stage more = stage.wider();
            if (more != stage) take(over(more));
        } else if (wide.isDone() && !wide.isCompletedExceptionally()) take(wide.join());
        String[] skin = {"pupil_a", "pupil_b", "pupil_c"};
        for (int i = 0; i < 3; i++) {
            Actor a = flyers[i] = set.cast.actor(skin[i], i == 1);
            a.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            a.setSharedFlag(7, true);
            a.fallFlyTicks = 100;
            dolphins[i] = sea ? set.cast.extra(EntityType.DOLPHIN) : null;
        }
    }

    @Override protected void leave() { java.util.Arrays.fill(flyers, null); java.util.Arrays.fill(dolphins, null); }

    @Override protected void pose(float t) {
        if (sea) for (int i = 0; i < 3; i++) leap(dolphins[i], i, t);
        for (int i = 0; i < 3; i++) {
            if (t < PASS[i] - 0.4F) { flyers[i].put(stage.heart.add(0, -300, 0), 0); continue; }
            fly(flyers[i], i, t);
        }
    }

    /** Dolphins race the camera in long jumps. Where there is no water they are out of sight. */
    private void leap(Dolphin d, int i, float t) {
        Vec3 now = dive(i, t), before = dive(i, t - 0.02F);
        if (t >= CUT || !stage.water(now.x, now.z)) { Cast.put(d, stage.heart.add(0, -300, 0), 0, 0, 0, 0); return; }
        View v = View.at(before, now, 0);
        Cast.put(d, now, v.yaw(), v.pitch(), 0, 0);
    }

    private Vec3 dive(int i, float t) {
        float k = 0.92F * t / CUT + (13 + i * 2.5F) / low.length + 0.01F * Mth.sin(t * 0.8F + i * 2);
        Vec3 p = low.at(k), way = low.at(k + 0.02F).subtract(p).multiply(1, 0, 1).normalize();
        Vec3 at = p.add(new Vec3(-way.z, 0, way.x).scale(new float[]{-4.5F, 3.2F, 6.5F}[i]));
        float jump = Mth.sin(Mth.TWO_PI * (t / 2.2222F + i * 0.21F));
        return new Vec3(at.x, stage.ground(at.x, at.z) - 0.9 + (jump > 0 ? 2.9 : 1.2) * jump, at.z);
    }

    private void fly(Actor who, int i, float t) {
        Vec3 way = way(i, t), up = upright(i, t, way);
        View v = View.at(Vec3.ZERO, way, 0);
        who.put(flight(i, t).subtract(way.scale(0.9)), v.yaw()).look(v.yaw(), v.pitch());
        // The game rolls a flying player by the angle between where they look and where they drift to, so the drift is chosen for the roll that is wanted.
        Vec3 right = new Vec3(0, 1, 0).cross(way), flat = way.cross(right);
        double roll = Math.atan2(flat.cross(up).dot(way), flat.dot(up));
        // Exactly straight would make the game divide itself into nothing.
        if (Math.abs(roll) < 0.02) roll = 0.02;
        double tipped = Mth.clamp(roll, -3.12, 3.12);
        Vec3 view = who.getViewVector(1);
        double c = Math.cos(tipped), s = Math.sin(tipped), n = 0.1 / Math.max(1.0e-4, Math.hypot(view.x, view.z));
        who.setDeltaMovement((view.x * c + view.z * s) * n, 0, (view.z * c - view.x * s) * n);
        float u = t - CUT, flex = Mth.sin(t * 7 + i * 2) * 0.05F, pull = Mth.sin(turned(i, u) * Mth.PI), joy = Ease.window(u, 5.2F, 5.6F, 6.5F, 7), hello = i == 0 ? hello(u) : 0;
        // The head turns to the camera to say hello, and stays upright while the body lies in the air.
        Vec3 to = perch(t).subtract(flight(i, t)).normalize();
        float nod = (float) Math.asin(Mth.clamp(to.dot(up), -0.5, 0.5)), aside = Mth.clamp((float) Math.atan2(to.dot(way.cross(up)), to.dot(way)), -1.7F, 1.7F);
        boolean near = side > 0;
        // The model goes a tenth of the way to the game's own wing pose (20 and -90 degrees) before it is drawn.
        who.elytraRotX = wing(0.35F + 0.25F * pull + flex, 0.349F);
        who.elytraRotY = 0;
        who.elytraRotZ = wing(-1.45F + 0.35F * pull + flex, -1.571F);
        float lean = Mth.clamp((float) tipped * 0.5F, -0.4F, 0.4F) + 0.12F * Mth.sin(t * 1.4F + i * 2);
        who.gesture(m -> {
            float flutter = Mth.sin(t * 11 + i) * 0.06F;
            m.head.xRot = Mth.lerp(hello, -0.95F + 0.25F * pull, -Mth.HALF_PI - nod);
            m.head.yRot = 0.35F * Mth.sin(t * 1.4F + i * 2) * (1 - pull) * (1 - hello);
            m.head.zRot = -aside * hello;
            // Stretched out of the shoulders, or the near one would hide the face.
            m.head.y -= 4 * hello;
            m.head.z -= 1.5F * hello;
            m.rightArm.xRot = m.leftArm.xRot = 0.25F + 0.2F * pull;
            m.rightArm.yRot = m.leftArm.yRot = 0;
            m.rightArm.zRot = Mth.lerp(joy, 0.75F - 0.45F * pull, 2.7F + 0.25F * Mth.sin(t * 10 + i)) + flutter;
            m.leftArm.zRot = -(0.75F - 0.45F * pull) - flutter - 1.9F * (i == 0 ? joy : 0);
            if (hello > 0) {
                // The arm on the side of the camera hangs down and waves.
                var arm = near ? m.rightArm : m.leftArm;
                arm.xRot = Mth.lerp(hello, arm.xRot, -1.75F + 0.4F * Mth.sin(t * 9));
                arm.zRot = Mth.lerp(hello, arm.zRot, near ? 0.45F : -0.45F);
            }
            // The legs trail behind like a tail: after every bend, and one after the other.
            float trail = 0.16F * Mth.sin(t * 2.6F + i * 2), paddle = 0.2F * Moves.whip(t * 1.1F + i * 0.4F) * (1 - pull);
            m.rightLeg.xRot = 0.1F + paddle + 0.3F * pull + flutter;
            m.leftLeg.xRot = 0.1F - paddle + 0.3F * pull - flutter;
            m.rightLeg.zRot = 0.08F + trail - 0.05F * pull;
            m.leftLeg.zRot = -0.08F + trail + 0.05F * pull;
            // The back is never a board: hollow in the glide, round in the bend. The hips go with it, and the legs with them.
            float arch = (0.2F + 0.1F * Mth.sin(t * 2.6F + i * 2 + 0.8F)) * (1 - pull) - 0.16F * pull, hips = 0.14F * Mth.sin(t * 2.6F + i * 2 + 0.6F);
            m.body.xRot = arch;
            m.body.zRot = hips;
            for (var leg : new net.minecraft.client.model.geom.ModelPart[] {m.rightLeg, m.leftLeg}) leg.setPos((leg == m.rightLeg ? -1.9F : 1.9F) - 12 * Mth.sin(hips), 12 * Mth.cos(arch), 12 * Mth.sin(arch));
            // Into the bend the arm on the inside goes in, the other one out.
            m.rightArm.zRot += lean * (1 - hello) * (1 - joy);
            m.leftArm.zRot += lean * (1 - hello) * (1 - joy);
        });
    }

    private static float wing(float want, float games) { return (want - games * 0.1F) / 0.9F; }

    // ---- drawing ----

    @Override protected void draw(WorldDraw w, float t) {
        float h = Air.height((long) sun(t)), k = Ease.smooth(t, 0.5F, 6);
        Vec3 sun = Air.sun(h);
        if (w.solid()) {
            Air.glow(w, sun, 34, 0xFF9A4C, Mth.lerp(k, 0.22F, 0.05F));
            Air.glow(w, sun, 12, 0xFFE3A6, Mth.lerp(k, 0.4F, 0.25F));
            horizon.draw(w);
            return;
        }
        horizon.edge(w, 0.8F);
        mist.draw(w, t + 15.26F, Air.mix(0xF3B58E, 0xEAF1FA, k * 1.2F), t < CUT ? Mth.lerp(k, 0.42F, 0.16F) : 0.07F);
        Air.glitter(w, stage, t, 0xFFE9C8, 0.7F);
        float full = Ease.smooth(t, FULL - 1.6F, FULL);
        if (t < CUT) {
            Air.rays(w, t, sun, low.at(Math.min(1, t / CUT + 0.4F)).add(0, 5, 0), 55, 0xFFD29A, Mth.lerp(k, 0.075F, 0.05F));
            // They fly the same way for a while and are slowly overtaken.
            float q = t / CUT;
            Vec3 a = low.at(0.30F + 0.67F * q), way = low.at(0.32F + 0.67F * q).subtract(a);
            Air.birds(w, t, a.add(way.normalize().cross(new Vec3(0, 1, 0)).scale(7)).add(0, 3.5 + 3 * q, 0), way, 9, 0.5F, 0x2A2030, 0.95F);
            Fx.drift(w, t, 50, 0xF7B7C8);
            return;
        }
        Vec3 f = Vec3.directionFromRotation(0, heading), r = new Vec3(-f.z, 0, f.x);
        Air.rays(w, t, sun, perch(t).add(f.scale(50)).add(0, -10, 0), 60, 0xFFE2AE, 0.02F + 0.025F * full);
        // White birds far below, over the land.
        Air.birds(w, t, middle.add(f.scale(46)).add(r.scale(side * (30 - 5 * (t - CUT)))).add(0, perch(t).y - middle.y - 9, 0), r.scale(-side).add(f.scale(0.4)), 11, 0.8F, 0xF4F1EA, 0.9F);
        for (int i = 0; i < 3; i++) trail(w, i, t);
        Fx.drift(w, t, 70, 0xF7B7C8);
        if (t > FULL) Fx.burst(w, flight(1, FULL), 9, Ease.span(t, FULL, FULL + 2.2F), 60, 0xF7B7C8);
    }

    /** Two thin lines of wind from the tips of the wings, and petals that were swept along. */
    private void trail(WorldDraw w, int i, float t) {
        int steps = 20;
        float fresh = Ease.smooth(t - CUT, 0.1F, 0.8F);
        Vec3[][] tip = new Vec3[2][steps + 1];
        for (int j = 0; j <= steps; j++) {
            float at = t - j * 0.045F;
            Vec3 p = flight(i, at), f = way(i, at), up = upright(i, at, f), r = f.cross(up);
            for (int s = 0; s < 2; s++) tip[s][j] = p.add(r.scale(s == 0 ? -1.45 : 1.45)).add(f.scale(-0.7)).add(up.scale(0.25));
        }
        for (Vec3[] line : tip) for (int j = 0; j < steps; j++) {
            float a = 0.6F * fresh * (1 - (float) j / steps), b = 0.6F * fresh * (1 - (j + 1F) / steps);
            Air.streak(w, line[j], line[j + 1], 0.06, 0xFFF6DC, a, b);
        }
        for (int n = 0; n < PETALS; n++) {
            // Each petal has its own moment in which it was left behind, again and again.
            float every = PETALS * 0.06F, since = Mth.positiveModulo(t - n * 0.06F, every), born = t - since;
            if (born < CUT) continue;
            float a = Ease.noise(n, i + 31) - 0.5F, b = Ease.noise(n, i + 41) - 0.5F, c = Ease.noise(n, i + 51) - 0.5F;
            Vec3 p = flight(i, born).add(way(i, born).scale(since * 1.5)).add(a * (0.6 + 2.4 * since), b * (0.6 + 1.6 * since) - 0.8 * since * since, c * (0.6 + 2.4 * since));
            Air.petal(w, p, since * (4 + 4 * a) + n, 0.13F, n % 3 == 0 ? 0xFFF6DC : 0xF7AFC4, Ease.window(since / every, 0, 0.08F, 0.6F, 1));
        }
    }

    @Override protected void overlay(GuiGraphics g, float t, int width, int height) {
        Titles.line(g, Component.translatable("skm4intro.land.1"), t, 1.75F, 5.3F, width, height);
        Titles.line(g, Component.translatable("skm4intro.land.2"), t, 8.25F, 12.25F, width, height);
    }
}
