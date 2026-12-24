package dev.skm4.intro.client.scene;

import net.minecraft.sounds.SoundEvents;
import dev.skm4.intro.client.Score;
import dev.skm4.intro.client.Actor;
import dev.skm4.intro.client.Cast;
import dev.skm4.intro.client.Ease;
import dev.skm4.intro.client.Fx;
import dev.skm4.intro.client.Look;
import dev.skm4.intro.client.Rail;
import dev.skm4.intro.client.Scene;
import dev.skm4.intro.client.Stage;
import dev.skm4.intro.client.Titles;
import dev.skm4.intro.client.View;
import dev.skm4.intro.client.WorldDraw;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** The land in the morning: first a flight just above it towards the sun, then from high up, with three who can fly better. */
public final class Land extends Scene {
    /** The cut from the low flight to the high one. The music is full at FULL. */
    private static final float CUT = 7.4F, FULL = 11.74F;
    private static final int PETALS = 26;

    private Rail low;
    private float lowSky;
    private Vec3 middle;
    private float radius, high, side;
    private Air.Horizon horizon;
    private Air.Mist mist;
    private final Actor[] flyers = new Actor[3];
    /** Only when the low flight goes over the sea. */
    private final Dolphin[] dolphins = new Dolphin[3];
    private boolean sea;

    public Land(float from, float to) {
        super("land", from, to);
        cue(0.1F, () -> Score.sound(SoundEvents.ELYTRA_FLYING, 1.2F, 0.12F));
        // The three flyers come past one after the other.
        for (int i = 0; i < 3; i++) { int n = i; cue(CUT + LATE[i], () -> Score.sound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.9F + n * 0.12F, 0.4F)); }
        cue(FULL, () -> Score.sound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1, 0.45F));
    }

    // ---- where ----

    @Override protected void prepare() {
        Stage s = set.stage;
        mist = new Air.Mist(s);
        horizon = new Air.Horizon(s);
        float len = Mth.clamp(s.reach * 1.25F, 40, 135), most = -1.0e9F;
        for (int dir = -30; dir <= 30; dir += 10) for (int off = -2; off <= 2; off++) for (int bend = -1; bend <= 1; bend += 2) {
            Rail r = glide(dir, off * s.reach * 0.16F, len, bend);
            float score = judge(r);
            if (score > most) { most = score; low = r; }
        }
        lowSky = Math.max(Air.skyline(s, low.at(0.3F), 0), horizon.east(low.at(0.3F)));
        int wetter = 0;
        for (int i = 0; i < 20; i++) { Vec3 p = low.at(i / 16F); if (s.water(p.x, p.z)) wetter++; }
        sea = wetter > 11;
        // From the west, so that the sun is in front.
        radius = Mth.clamp(s.reach * 0.5F, 16, 58);
        middle = s.heart;
        float best = -1.0e9F, chosen = 1, up = 0;
        for (int way = -1; way <= 1; way += 2) {
            side = way;
            high = 0;
            float wet = 0, need = (float) s.heart.y + 26;
            for (float t = CUT; t <= length; t += 0.25F) {
                Vec3 p = perch(t), f = Vec3.directionFromRotation(0, heading(t));
                for (int d = -4; d <= 20; d += 6) for (int x = -8; x <= 8; x += 4) need = Math.max(need, s.top(p.x + f.x * d - f.z * x, p.z + f.z * d + f.x * x) + 11);
                for (int i = 0; i < 3; i++) {
                    Vec3 q = flight(i, t);
                    for (int x = -2; x <= 2; x += 2) for (int z = -2; z <= 2; z += 2) need = Math.max(need, s.top(q.x + x, q.z + z) + 3 - (float) q.y);
                }
                Vec3 far = p.add(f.scale(60));
                if (s.water(far.x, far.z)) wet += 0.03F;
            }
            if (wet - need * 0.05F > best) { best = wet - need * 0.05F; chosen = way; up = need; }
        }
        side = chosen;
        high = up;
    }

    /** An easy bend over the land. dir: degrees to the right of the sun. bend: 1 or -1. */
    private Rail glide(float dir, float off, float len, int bend) {
        double a = dir * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(Math.cos(a), 0, Math.sin(a)), r = new Vec3(-f.z, 0, f.x), m = set.stage.heart.add(r.scale(off));
        Vec3[] p = new Vec3[5];
        double low = 1000;
        for (int i = 0; i < p.length; i++) {
            float k = i / 4F;
            p[i] = m.add(f.scale((k - (len < 100 ? 0.78 : 0.62)) * len)).add(r.scale(bend * len * 0.09 * Math.sin(k * Math.PI * 1.5)));
            low = Math.min(low, set.stage.top(p[i].x, p[i].z));
        }
        for (int i = 0; i < p.length; i++) p[i] = new Vec3(p[i].x, low, p[i].z);
        return Rail.through(p).over(set.stage, 2.3F);
    }

    /** Where the camera looks from there: at the way that lies ahead. */
    private static float ahead(Rail r, float k) { return View.at(r.at(k), r.at(k + 0.10F).add(r.at(k + 0.22F)).add(r.at(k + 0.34F)).scale(1 / 3.0), 0).yaw(); }

    private float judge(Rail r) {
        Stage s = set.stage;
        float wet = 0, last = 0, change = 0, before = Float.NaN, climb = 0, sky = 0;
        for (int i = 0; i <= 48; i++) {
            Vec3 p = r.at(i / 48F);
            if (s.water(p.x, p.z)) wet += 1 / 49F;
            float g = s.top(p.x, p.z);
            if (!Float.isNaN(before)) { change += Math.min(4, Math.abs(g - before)); climb += Math.abs(p.y - r.at((i - 1) / 48F).y); }
            before = g;
            if (i % 12 == 0) sky += Math.max(0, Air.skyline(s, p, 0) - 6) / 5;
        }
        for (int i = 0; i < 20; i++) { Vec3 p = r.at(0.55F + i * 0.05F); if (s.water(p.x, p.z)) last += 0.05F; }
        // The sun stays in the picture, a third from the edge.
        float aside = 0;
        for (int i = 0; i <= 4; i++) {
            float k = i / 4F, off = Math.abs(Mth.wrapDegrees(ahead(r, k) + 90));
            aside += Math.max(0, off - 24) * 0.09F + Math.max(0, 8 - off) * 0.02F;
        }
        // Some water, some trees, but no roller coaster, and the sun not behind a mountain.
        return 6 - 10 * Math.abs(wet - 0.4F) + change * 0.04F - 9 * Math.max(0, last - 0.55F) - climb * 0.09F - sky * 0.35F - aside;
    }

    // ---- light ----

    private float height(float t) {
        if (t < CUT) return Mth.clamp(lowSky, 0, 7) * (1 - 0.4F * t / CUT) + Mth.lerp(t / CUT, 2.6F, 6);
        return Mth.lerp((t - CUT) / (length - CUT), 8, 12.5F);
    }

    @Override protected float sun(float t) { return Air.when(height(t)); }

    @Override protected Look.Grade grade(float t) {
        float k = Ease.span(t, 0, length), burst = 1 - Ease.out(Ease.span(t, 0, 1.6F)), full = Ease.window(t, FULL - 0.5F, FULL, FULL + 0.4F, FULL + 2.5F);
        return new Look.Grade(Mth.lerp(k, 0.75F, 0.45F), Mth.lerp(k, 1.12F, 1.06F) + 0.18F * burst + 0.06F * full, 0.6F + 0.35F * burst + 0.25F * full, 0.4F, 0.22F * burst * burst, 0xFFD79A, 0, 0);
    }

    // ---- camera ----

    private float yaw(float k, float way) { return 90 + way * (34 - 32 * k); }

    /** The high camera without its shaking: the flyers are placed by it. */
    private Vec3 perch(float t) {
        float k = (t - CUT) / (length - CUT);
        Vec3 p = Rail.around(middle, yaw(k, side), radius, 0);
        return new Vec3(p.x + 12 * k, high + 5 - 5 * Ease.glide(k), p.z);
    }

    private float heading(float t) { return -90 + side * Mth.lerp((t - CUT) / (length - CUT), 24, 13); }

    @Override protected View camera(float t) {
        if (t < CUT) {
            float k = 0.92F * t / CUT + 0.08F * Ease.smooth(t / CUT), rise = Ease.in(Ease.span(t, CUT - 3, CUT + 0.8F));
            Vec3 at = low.at(k), a = low.at(k + 0.10F), b = low.at(k + 0.22F), c = low.at(k + 0.34F);
            float yaw = ahead(low, k), turn = Mth.wrapDegrees(View.at(a, c, 0).yaw() - View.at(at, b, 0).yaw());
            // Follows half of every rise and fall, looks a little down so that the ground rushes by.
            double slope = Math.atan2(b.y - at.y, Math.hypot(b.x - at.x, b.z - at.z)) * Mth.RAD_TO_DEG;
            return new View(at.add(0, 7 * rise, 0), yaw, (float) Mth.clamp(3 - slope * 0.45, -5, 12) + 3 * rise, Mth.clamp(turn * 0.3F, -3.5F, 3.5F), 74 - 6 * Ease.smooth(t, 0, 5)).breathe(t, 0.8F);
        }
        float k = (t - CUT) / (length - CUT);
        return new View(perch(t), heading(t), Mth.lerp(Ease.glide(k), 11.5F, 8.5F), 0, Mth.lerp(k, 66, 72)).breathe(t, 0.7F);
    }

    // ---- the three ----

    /** When each one passes the camera, how far to the side, how wide its loop is. */
    private static final float[] LATE = {0.55F, 0.95F, 1.3F}, BESIDE = {-3.2F, 3.4F, 0.5F}, LOOP = {3.7F, 4.2F, 4.7F};

    /** The place of a flyer: right, up and ahead of the high camera. u: seconds since they came from behind it. */
    private static Vec3 local(int i, float u) {
        float loop = turned(i, u), th = loop * Mth.TWO_PI, away = Math.max(0, u - 4.9F);
        // In fast, almost waiting while the loop goes on, then away towards the sun.
        double f = -9 + 25.5 * (1 - Math.exp(-u * 1.2)) + 1.3 * u + 7 * away * away;
        double r = BESIDE[i] * (0.8 + 0.55 * u) * (1 - 0.35 * Ease.smooth(u, 0.8F, 2.6F)) + (i - 1) * -1.6 * away * away + 0.35 * Math.sin(u * 1.7 + i * 2);
        double y = (i == 2 ? -1.6 : -0.4) - (i == 2 ? 2.2 : 3.6) * Ease.smooth(u, 0.3F, 1.7F) + 0.35 * Math.sin(u * 2.3 + i) + 2.0 * away * away;
        return new Vec3(r, y + LOOP[i] * (1 - Math.cos(th)), f + LOOP[i] * Math.sin(th));
    }

    /** 0 before the loop, 1 after it. The top of it is where the music is full. */
    private static float turned(int i, float u) { return Ease.smooth(u, 2.1F - i * 0.1F, 5.1F - i * 0.1F); }

    private Vec3 flight(int i, float t) {
        Vec3 l = local(i, t - CUT - LATE[i] + 0.35F);
        float yaw = heading(CUT + 3) * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), r = new Vec3(-f.z, 0, f.x);
        return perch(t).add(r.scale(l.x)).add(f.scale(l.z)).add(0, l.y, 0);
    }

    /** Which way is up for the flyer: in the loop towards its middle, in a turn to the inside of it, once around in the middle one's roll. */
    private Vec3 upright(int i, float t, Vec3 way) {
        float e = 0.09F, u = t - CUT - LATE[i] + 0.35F;
        Vec3 pull = flight(i, t + e).add(flight(i, t - e)).subtract(flight(i, t).scale(2)).scale(1 / (e * e));
        Vec3 up = pull.scale(0.015 + 0.08 * Math.sin(Math.PI * turned(i, u))).add(0, 1, 0);
        up = up.subtract(way.scale(up.dot(way))).normalize();
        float roll = i == 1 ? Mth.TWO_PI * Ease.smooth(u, 5, 6.1F) : 0;
        return up.scale(Mth.cos(roll)).add(way.cross(up).scale(Mth.sin(roll)));
    }

    private Vec3 way(int i, float t) { return flight(i, t + 0.02F).subtract(flight(i, t - 0.02F)).normalize(); }

    @Override protected void enter() {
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
            if (t < CUT) { flyers[i].put(set.stage.heart.add(0, -300, 0), 0); continue; }
            fly(flyers[i], i, t);
        }
    }

    /** Dolphins race the camera in long jumps. Where there is no water they are out of sight. */
    private void leap(Dolphin d, int i, float t) {
        Vec3 now = dive(i, t), before = dive(i, t - 0.02F);
        if (t >= CUT || !set.stage.water(now.x, now.z)) { Cast.put(d, set.stage.heart.add(0, -300, 0), 0, 0, 0, 0); return; }
        View v = View.at(before, now, 0);
        Cast.put(d, now, v.yaw(), v.pitch(), 0, 0);
    }

    private Vec3 dive(int i, float t) {
        float k = 0.92F * t / CUT + (13 + i * 2.5F) / low.length + 0.01F * Mth.sin(t * 0.8F + i * 2);
        Vec3 p = low.at(k), way = low.at(k + 0.02F).subtract(p).multiply(1, 0, 1).normalize();
        Vec3 at = p.add(new Vec3(-way.z, 0, way.x).scale(new float[]{-4.5F, 3.2F, 6.5F}[i]));
        float jump = Mth.sin(Mth.TWO_PI * (t / 2.2222F + i * 0.21F));
        return new Vec3(at.x, set.stage.ground(at.x, at.z) - 0.9 + (jump > 0 ? 2.9 : 1.2) * jump, at.z);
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
        roll = Mth.clamp(roll, -3.12, 3.12);
        Vec3 view = who.getViewVector(1);
        double c = Math.cos(roll), s = Math.sin(roll), n = 0.1 / Math.max(1.0e-4, Math.hypot(view.x, view.z));
        who.setDeltaMovement((view.x * c + view.z * s) * n, 0, (view.z * c - view.x * s) * n);
        float u = t - CUT - LATE[i] + 0.35F, flex = Mth.sin(t * 7 + i * 2) * 0.05F, pull = Mth.sin(turned(i, u) * Mth.PI), joy = Ease.window(u, 4.8F, 5.2F, 5.9F, 6.4F);
        // The model goes a tenth of the way to the game's own wing pose (20 and -90 degrees) before it is drawn.
        who.elytraRotX = wing(0.35F + 0.25F * pull + flex, 0.349F);
        who.elytraRotY = 0;
        who.elytraRotZ = wing(-1.45F + 0.35F * pull + flex, -1.571F);
        who.gesture(m -> {
            float flutter = Mth.sin(t * 11 + i) * 0.06F;
            m.head.xRot = -0.95F + 0.25F * pull;
            m.head.yRot = 0.35F * Mth.sin(t * 1.4F + i * 2) * (1 - pull);
            m.rightArm.xRot = m.leftArm.xRot = 0.25F + 0.2F * pull;
            m.rightArm.yRot = m.leftArm.yRot = 0;
            m.rightArm.zRot = Mth.lerp(joy, 0.75F - 0.45F * pull, 2.7F + 0.25F * Mth.sin(t * 10 + i)) + flutter;
            m.leftArm.zRot = -(0.75F - 0.45F * pull) - flutter - 1.9F * (i == 0 ? joy : 0);
            m.rightLeg.xRot = 0.08F + flutter * 2 + 0.2F * pull;
            m.leftLeg.xRot = 0.08F - flutter * 2 + 0.2F * pull;
            m.rightLeg.zRot = 0.08F;
            m.leftLeg.zRot = -0.08F;
        });
    }

    private static float wing(float want, float games) { return (want - games * 0.1F) / 0.9F; }

    // ---- drawing ----

    @Override protected void draw(WorldDraw w, float t) {
        float h = Air.height((long) sun(t)), k = t / length;
        Vec3 sun = Air.sun(h);
        if (w.solid()) {
            Air.glow(w, sun, 40, 0xFF9A4C, Mth.lerp(k, 0.3F, 0.2F));
            Air.glow(w, sun, 13, 0xFFE3A6, 0.5F);
            horizon.draw(w);
            return;
        }
        horizon.edge(w);
        mist.draw(w, t + 15.26F, Air.mix(0xF3B58E, 0xFFF1DC, k * 1.4F), Mth.lerp(k, 0.5F, 0.34F));
        Air.glitter(w, set.stage, t, 0xFFE0AC, 0.7F);
        float full = Ease.smooth(t, FULL - 1.6F, FULL);
        if (t < CUT) {
            Air.rays(w, t, sun, low.at(Math.min(1, t / CUT + 0.4F)).add(0, 5, 0), 55, 0xFFC27A, 0.085F);
            // They fly the same way for a while and are slowly overtaken.
            float q = t / CUT;
            Vec3 a = low.at(0.38F + 0.60F * q), way = low.at(0.40F + 0.60F * q).subtract(a);
            Air.birds(w, t, a.add(way.normalize().cross(new Vec3(0, 1, 0)).scale(side * -9)).add(0, 3 + 2 * q, 0), way, 7, 0.55F, 0x2A2030, 0.95F);
            Fx.drift(w, t, 50, 0xF7B7C8);
            return;
        }
        Air.rays(w, t, sun, perch(t).add(45, -10, 0), 75, 0xFFD08A, 0.07F + 0.06F * full);
        Vec3 flock = middle.add(70, high - middle.y - 9, side * (45 - 7 * (t - CUT)));
        Air.birds(w, t, flock, new Vec3(0.3, 0.05, -side), 11, 0.8F, 0x3A3038, 0.85F);
        for (int i = 0; i < 3; i++) trail(w, i, t);
        Fx.drift(w, t, 70, 0xF7B7C8);
        if (t > FULL) Fx.burst(w, flight(1, FULL), 9, Ease.span(t, FULL, FULL + 2.2F), 60, 0xF7B7C8);
    }

    /** Two thin lines of wind from the tips of the wings, and petals that were swept along. */
    private void trail(WorldDraw w, int i, float t) {
        int steps = 20;
        float fresh = Ease.smooth(t - CUT - LATE[i], -0.2F, 0.3F);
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
            if (born < CUT + LATE[i] - 0.3F) continue;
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
