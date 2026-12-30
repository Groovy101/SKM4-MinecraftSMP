package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

/**
 * Through a golden portal that is too small for anybody: it has to be stretched like rubber. In the upgrade it blows up into a window on a beach, somebody very relaxed strolls
 * out of it, and in the end the sea takes the whole holiday back, the crab last.
 */
final class ScenePortal extends Scene {
    private final boolean big;

    /** Both begin the same: a ring of pixels draws itself and snaps open. */
    private static final int DRAWN = 8, SNAP = 10;
    /** The small one: a leg, the head, stuck, out like a cork, and two steps to catch oneself. */
    private static final int LEG = 14, HEAD = 25, STUCK = 33, CORK = 43, DOWN = 49;
    /** The large one: the ball is squeezed out, and the portal is pushed open twice. */
    private static final int BALL = 23, KICK = 29, BURST = 35;
    /** From here on the figure walks, stands there, throws the coconut away, and the sea comes to fetch everything. */
    private static final int WALK = 49, THERE = 81, SIP = 82, THROW = 91, FETCH = 90;
    /** The crab lets go, and it closes. */
    private static final int LETS_GO = 118, SHUT = 122;

    ScenePortal(boolean big) {
        super(big ? "holiday" : "portal", big ? 104 : 60, big ? 34 : 22);
        this.big = big;
    }

    /** One pixel of a block. */
    private static final float PX = 1 / 16F;
    private static final int[] GOLD = {0xB8660C, 0xE08F14, 0xF6B428, 0xFFD54A, 0xFFF0A0};
    private static final int RED = 0xE23A30, BLUE = 0x2F86E0, YELLOW = 0xFFCF33, PINK = 0xFF7FBC, WOOD = 0xB08450;

    /** The numbers of 40 pieces that fly. Always the same ones. */
    private static final float[][] BITS = new float[40][6];
    static {
        RandomSource r = RandomSource.create(77);
        for (int i = 0; i < BITS.length; i++) {
            BITS[i][0] = (i + r.nextFloat() * 0.8F) / BITS.length * Mth.TWO_PI * 7;
            for (int j = 1; j < 6; j++) BITS[i][j] = r.nextFloat();
        }
    }

    @Override float lamp(float t, Room room, org.joml.Vector3f at) { return super.lamp(t, room, at) * 1.2F; }

    @Override float far() { return big ? 4.7F : 4; }

    @Override float wide() { return big ? 6.5F : 5; }

    @Override int stay() { return big ? 40 : 24; }

    // ---- the opening ------------------------------------------------------------------------------

    /** An oval of pixels, two pixels of a block each: what is inside of it, and the ring of them round it, in the order in which one draws a circle. */
    private static final class Oval {
        final int w, h;
        final boolean[][] in;
        /** x and y of the middle of each in pixels from the middle, and its direction, 0 to 1 from the top. */
        final float[][] ring;

        Oval(int w, int h) {
            this.w = w; this.h = h;
            in = new boolean[h][w];
            for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) in[j][i] = inside(i, j);
            List<float[]> all = new ArrayList<>();
            for (int j = -1; j <= h; j++) for (int i = -1; i <= w; i++) {
                if (inside(i, j) || !(inside(i - 1, j) || inside(i + 1, j) || inside(i, j - 1) || inside(i, j + 1))) continue;
                float x = i + 0.5F - w / 2F, y = j + 0.5F - h / 2F;
                all.add(new float[] {x, y, ((float) Mth.atan2(x, y) / Mth.TWO_PI + 1) % 1});
            }
            all.sort((a, b) -> Float.compare(a[2], b[2]));
            ring = all.toArray(float[][]::new);
        }

        private boolean inside(int i, int j) {
            float x = (i + 0.5F - w / 2F) / (w / 2F), y = (j + 0.5F - h / 2F) / (h / 2F);
            return i >= 0 && j >= 0 && i < w && j < h && x * x + y * y < 1;
        }
    }

    private static final Oval SMALL = new Oval(12, 18), LARGE = new Oval(28, 24);

    /** The portal at one moment. x, y: how large one of its pixels is; mid: how high its middle is; z: where it stands; back: how far behind it there is room. */
    private static final class Gate {
        Oval oval;
        float x, y, mid, z, back;
        /** Pushed out of shape towards a direction, 0 to 1 round. */
        float push, to;

        float halfX() { return oval.w / 2F * x; }
        float halfY() { return oval.h / 2F * y; }
        float bump(float dir) { float d = Mth.abs(dir - to) % 1; d = Math.min(d, 1 - d); return push == 0 ? 1 : 1 + push * (float) Math.exp(-d * d * 60); }
    }

    /** Where it stands. With a wall right behind, it stands at that. */
    private static float plane(Room room) { return -Mth.clamp(room.back() - 0.14F, 0.3F, 0.72F); }

    /** The numbers of the opening come a little earlier in the large one, it has more to tell. */
    private float clock(float t) { return big ? t * 1.15F : t; }

    private static float over(float k, float a, float b) { return a + (b - a) * k; }

    private Gate gate(float t, Room room) {
        Gate g = new Gate();
        float o = clock(t), one = PX * 2, k, e;
        g.oval = big && t >= KICK ? LARGE : SMALL;
        g.z = plane(room);
        g.back = Math.max(-room.back() + 0.1F, g.z - 1.25F);
        // A small ring, that takes a breath and snaps open. Too small.
        k = o < SNAP ? 0.34F * (1 - 0.35F * ease(o, DRAWN, SNAP)) : over(Flow.pop(part(o, SNAP, SNAP + 6)), 0.22F, 0.5F);
        e = o < SNAP ? 0 : 0.1F * wobble(o, SNAP + 3, 1.2F, 0.3F);
        float wide = k * (1 + e), high = k * (1 - e);
        g.mid = 1.02F;
        if (big) {
            float fitX = Math.min(1, (room.sides() - 0.05F) / 1.85F), fitY = Math.min(1, (room.up() - 0.25F) / 3.3F);
            if (t < KICK) {
                float ball = ease(t, BALL, KICK - 1);
                wide += 0.4F * ball + 0.02F * ball * Mth.sin(t * 2.4F);
                high += 0.16F * ball;
            } else {
                // Two pushes from inside: once half as large, and then as large as it gets.
                float first = Flow.pop(part(t, KICK, KICK + 5)), second = Flow.pop(part(t, BURST, BURST + 7));
                float ring = 0.1F * wobble(t, KICK + 2, 1.3F, 0.3F) + 0.1F * wobble(t, BURST + 3, 1.1F, 0.22F) + 0.035F * wobble(t, FETCH, 1.1F, 0.2F);
                float closing = shut(t);
                k = over(second, over(first, 0.36F, 0.56F), 1) * (1 - 0.3F * ease(t, 104, SHUT)) * closing;
                wide = k * fitX * (1 + ring);
                high = k * fitY * (1 - ring) * (t > SHUT + 2 ? closing : 1);
                g.mid = 0.06F + LARGE.h / 2F * one * fitY;
                g.push = t < BURST ? 0.24F * during(t, KICK + 1, BURST + 1, 3) * Mth.abs(Mth.sin(t * 1.1F)) : 0;
                g.to = t < KICK + 4 ? 0.2F : 0.82F;
            }
        } else {
            // Whoever is stuck in it takes it along, and it gets as large as it has to.
            float pull = ease(t, STUCK - 4, CORK - 1) * (t < CORK ? 1 : 0), strain = pull * Mth.sin(t * 2.3F);
            wide += 0.44F * pull + 0.03F * strain;
            high += 0.3F * pull - 0.03F * strain;
            float back = wobble(t, CORK, 1.25F, 0.2F) * (t < CORK ? 0 : 1);
            // It never gets quite as tight again.
            float worn = 0.36F * ease(t, CORK, CORK + 4);
            wide += worn + 0.3F * back;
            high += worn - 0.2F * back;
            // And it comes along towards the front, and jumps back.
            g.z = Math.max(g.z + 0.34F * pull - 0.2F * back, 0.1F - room.back());
            wide *= shut(t);
            high *= shut(t);
        }
        g.x = Math.max(0, wide) * one;
        g.y = Math.max(0, high) * one;
        g.mid = Math.max(g.mid, g.halfY() + 0.06F);
        return g;
    }

    private int shutAt() { return big ? SHUT : before - 5; }

    /** Swells once more, and is gone. */
    private float shut(float t) {
        float k = part(t, shutAt(), shutAt() + 6);
        return k < 0.35F ? 1 + 0.16F * Mth.sin(k / 0.35F * Mth.PI) : 1 - Flow.smooth((k - 0.35F) / 0.65F);
    }

    /** Whether one sees the beach in it. */
    private boolean open(float t) { return big && t >= BURST; }

    // ---- the figure -------------------------------------------------------------------------------

    @Override void figure(float t, Room room, Doll d) {
        // The gold and the beach shine on whoever comes through.
        d.lit = (big ? 13 : 9) * (1 - part(t, before - 8, before));
        if (big && t >= KICK) { stroll(t, room, d); return; }
        if (t < (big ? BALL : HEAD)) leg(t, room, d); else if (!big) cork(t, room, d); else d.gone = true;
    }

    /** One leg comes through and feels for the ground, which is further down than it thought. */
    private void leg(float t, Room room, Doll d) {
        float from = big ? 11 : LEG, to = big ? BALL : HEAD, out = ease(t, from, from + 4) * (1 - ease(t, to - 3, to));
        d.gone = t < from || out <= 0;
        float taps = Math.max(during(t, from + 4, from + 7, 1.6F), during(t, from + 7, from + 10, 1.6F));
        // It leans back behind the gold, so that nothing but the leg comes through.
        d.pivot = 0.7F;
        d.pitch = -34;
        d.z = plane(room) - 0.74F + 0.56F * out;
        d.y = 0.02F - 0.1F * taps;
        d.st.rightLeg = -52 + 48 * taps;
        d.st.leftLeg = 80;
    }

    /** Head first, stuck at the shoulders, and out like a cork. */
    private void cork(float t, Room room, Doll d) {
        float z = plane(room), mid = 1.02F;
        d.pivot = 0.9F;
        if (t < CORK) {
            float head = Flow.pop(part(t, HEAD, HEAD + 4)), push = ease(t, STUCK - 2, CORK - 2), strain = part(t, STUCK, STUCK + 3) * (float) Math.sin(t * 2.3F);
            // Lies on the air behind the gold. What is behind is not there, so only what is through counts.
            d.pitch = 84;
            d.y = mid - 0.9F - 0.08F;
            d.z = z - 1.02F + 0.42F * head + 0.78F * push + 0.05F * strain;
            d.gone = t < HEAD;
            float left = during(t, HEAD + 3, HEAD + 6.5F, 1.5F), right = during(t, HEAD + 5.5F, STUCK, 1.5F);
            look(d.st, -80 + 8 * strain, 58 * left - 58 * right);
            // Both hands on the ring, from outside, and push.
            float arms = Flow.pop(part(t, STUCK - 1, STUCK + 4));
            d.st.lift = d.st.leftOut = 92 * arms + 8 * strain;
            d.st.rightSwing = d.st.leftSwing = -20 * arms + 24 * push;
            d.sx = 1 - 0.3F * push;
            d.sz = 1 - 0.12F * push;
            d.sy = 1 + 0.16F * push;
            return;
        }
        float fly = part(t, CORK, DOWN), back = ease(t, DOWN + 1, before - 3), out = 1 - ease(t, before - 6, before);
        // Long in the air, wide on the ground.
        d.y = over(fly, mid - 0.98F, 0) + (t < DOWN ? 4 * fly * (1 - fly) * 0.32F : 0);
        d.z = t < DOWN ? over(Flow.out(fly * 0.9F) / 0.999F, z + 0.18F, 0.46F) : 0.46F * (1 - back);
        d.pitch = t < DOWN ? 84 * (1 - ease(t, CORK + 1, DOWN)) + 18 * fly : 18 * wobble(t, DOWN, 0.62F, 0.12F) * out;
        float hit = wobble(t, DOWN, 1.1F, 0.32F) * out;
        if (t < DOWN) { float thin = 1 - Flow.out(fly * 1.6F); d.sx = 1 - 0.3F * thin + 0.12F * Mth.sin(fly * Mth.PI); d.sy = 1 + 0.2F * (1 - fly); }
        else d.squash(0.24F * hit);
        // The arms go round like a windmill, one behind the other.
        float mill = t < DOWN ? ease(t, CORK, DOWN) : out, turn = (t - CORK) * 0.75F;
        d.st.lift = 92 * (t < DOWN ? 1 - fly : 0) + 62 * mill;
        d.st.leftOut = d.st.lift;
        d.st.rightSwing = 62 * Mth.sin(turn) * mill;
        d.st.leftSwing = 62 * Mth.sin(turn + 2.2F) * mill;
        // Two quick steps back.
        float step = Mth.sin(part(t, DOWN, before - 3) * Mth.TWO_PI) * 34;
        d.st.rightLeg = t < DOWN ? 22 * (1 - fly) : -step;
        d.st.leftLeg = t < DOWN ? -26 * fly : step;
        d.st.headPitch = t < DOWN ? -78 * (1 - fly) : -10 * wobble(t, DOWN, 0.62F, 0.12F) * out;
        if (t >= before - 0.01F) d.rest();
    }

    /** For somebody who lies on the air: the head up by so much, and then from there to a side, as one looks round. */
    private static void look(Skin.Stance st, float up, float side) {
        float a = up * Mth.DEG_TO_RAD, b = side * Mth.DEG_TO_RAD, sa = Mth.sin(a), ca = Mth.cos(a), sb = Mth.sin(b), cb = Mth.cos(b);
        st.headYaw = (float) Mth.atan2(sb, ca * cb) * Mth.RAD_TO_DEG;
        st.headPitch = (float) Math.asin(sa * cb) * Mth.RAD_TO_DEG;
        st.headTilt = (float) Mth.atan2(sa * sb, ca) * Mth.RAD_TO_DEG;
    }

    /** Where the figure stands before it comes out. */
    private static float inside(Room room) { return Math.max(plane(room) - 0.86F, -room.back() + 0.42F); }

    /** How much of the coconut it is drinking, 0 to 1. */
    private static float sips(float t) { return Math.max(during(t, KICK, 45, 5), during(t, SIP, THROW - 1, 3.5F)); }

    /** Nobody has ever been so relaxed. */
    private void stroll(float t, Room room, Doll d) {
        d.gone = t < BURST;
        float raw = part(t, WALK, THERE), go = 0.45F * raw + 0.55F * Flow.smooth(raw), walks = during(t, WALK - 2, THERE + 2, 6), rest = 1 - ease(t, 95, before - 0.5F);
        // Three long, lazy steps. Everything else hangs behind them.
        int steps = steps(-inside(room), 3);
        float s = go * steps, beat = Mth.PI * s, idle = Mth.sin(t * 0.22F) * (1 - walks) * rest, nod = (0.5F - 0.5F * Mth.cos(2 * beat - 0.7F)) * walks;
        // Weight on one hip, and then on the other.
        float sip = sips(t), dodge = during(t, BURST + 1, BURST + 9, 4), lean = -9 * rest;
        d.pitch = lean - 3 * sip * rest;
        d.z = -walk(d, s, steps, -inside(room), 5);
        // Standing, the weight is on one hip, and the legs stay upright under it.
        float hip = (3 * idle + 3 * (1 - walks)) * rest;
        d.roll += hip;
        d.st.rightApart += hip;
        d.st.leftApart -= hip;
        d.squash(0.03F * nod + 0.012F * Mth.sin(t * 0.44F) * (1 - walks) * rest);
        // The loose arm hangs behind the beat, the other one carries the drink.
        d.st.leftSwing = -(24 * Mth.sin(beat - 0.55F) + 4) * walks + 5 * idle;
        d.st.leftOut = 9 * rest;
        float holds = 1 - ease(t, THROW + 2, THROW + 7), throwing = during(t, THROW - 1, THROW + 6, 3);
        d.st.rightSwing = -(58 + 4 * nod) * holds - 33 * sip - 96 * throwing;
        d.st.lift = 5 * holds + 12 * throwing;
        // The head nods to a music that only it can hear. A surfboard flies past: it knows.
        d.st.headPitch = (-lean * 0.6F + 7 * nod + 4 * Mth.sin(t * 0.44F) * (1 - walks)) * rest * (1 - sip) + 13 * sip;
        d.st.headYaw = -30 * sip + 20 * during(t, WALK + 8, WALK + 22, 6);
        d.st.headTilt = -0.8F * d.roll * walks - 26 * dodge;
        // The pull at the end only gets the knees a little.
        d.pitch -= 5 * during(t, 95, before - 1, 3);
        if (t >= before - 0.01F) d.rest();
    }

    /** Only what is through the gold is there. In the window one sees the figure behind it too, but only as far as the window goes. */
    @Override void cut(PoseStack ps, Set s) { keep(ps, s, gate(s.t, s.room)); }

    private void keep(PoseStack ps, Set s, Gate g) {
        Vector3f eye = eye(s, g);
        float d = eye.z - g.z, side = Math.abs(eye.x);
        if (!open(s.t) || d < 0.6F || side > d * 1.5F) { Cut.keep(ps, 0, 0, 1, g.z); return; }
        for (int i = -1; i <= 1; i += 2) {
            // Upright, through the lens and the edge of the window.
            float nx = d, nz = i * g.halfX() - eye.x;
            nx *= -i; nz *= i;
            Cut.keep(ps, nx, 0, -nz, nx * eye.x - nz * eye.z);
        }
    }

    private static Vector3f eye(Set s, Gate g) { return s.flat ? new Vector3f(s.eye).mul(80).add(0, g.mid, g.z) : new Vector3f(s.eye); }

    // ---- the camera -------------------------------------------------------------------------------

    @Override void camera(float t, Room room, Cam c) {
        if (!big) {
            c.near = 1 - 0.36F * during(t, -9, CORK + 4, 9) + 0.04F * during(t, CORK - 1, before, 5);
            c.y = -0.16F * during(t, -9, CORK + 4, 9);
            c.shake = t >= CORK ? 0.06F * (float) Math.exp(-(t - CORK) * 0.4F) * (1 - part(t, before - 2, before + 5)) : 0;
            return;
        }
        float show = during(t, KICK, 100, 10), close = during(t, 62, 94, 14);
        c.near = 1 - 0.2F * during(t, 0, KICK + 2, 6) + 0.08F * show - 0.26F * close;
        c.y = -0.1F * during(t, 0, KICK + 2, 6) + 0.16F * show + 0.1F * close;
        c.shake = t >= BURST ? 0.12F * (float) Math.exp(-(t - BURST) * 0.3F) : t >= KICK ? 0.07F * (float) Math.exp(-(t - KICK) * 0.4F) : 0;
        if (t > before + 5.9F) c.rest();
    }

    // ---- the ground and the window ----------------------------------------------------------------

    @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
        Gate g = gate(s.t, s.room);
        if (big) spill(ps, vc, s, g);
        if (s.t < before && s.doll.z > g.z && !s.doll.gone && (big ? s.t > WALK : s.t > CORK)) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.4F, 0.3F, Math.max(0, s.doll.y), s.light);
        if (g.x <= 0.001F || clock(s.t) < SNAP - 1) return;
        View v = new View(ps, vc, s, g);
        if (open(s.t) && v.front) beach(v, s, g); else swirl(ps, vc, s, g, v);
    }

    /**
     * The gold: the surface of a nether portal in the colour of the ring, and every pixel of it shows what one would see behind it: two swirls, one behind the other, and a light
     * far inside. So it looks deep from every side.
     */
    private void swirl(PoseStack ps, VertexConsumer vc, Set s, Gate g, View v) {
        Oval o = g.oval;
        PoseStack.Pose p = ps.last();
        float t = s.t, far = Math.max(0.4F, Math.abs(v.ez - g.z)), wave = big ? t < BALL ? t - 15 : t - KICK : t < HEAD ? t - LEG - 2 : t < CORK ? (t - HEAD - 1) % 9 : t - CORK;
        for (int j = 0; j < o.h; j++) {
            int from = -1, last = 0;
            for (int i = 0; i <= o.w; i++) {
                int c = 0;
                if (i < o.w && o.in[j][i]) {
                    float x = (i + 0.5F - o.w / 2F) * g.x, y = (j + 0.5F - o.h / 2F) * g.y;
                    c = deep(x, y, (x - v.ex) / far, (y + g.mid - v.ey) / far, g, t, wave);
                }
                if (c == last && i < o.w) continue;
                if (last != 0) {
                    float x0 = (from - o.w / 2F) * g.x, x1 = (i - o.w / 2F) * g.x, y0 = g.mid + (j - o.h / 2F) * g.y, y1 = y0 + g.y;
                    strip(p, vc, Tex.PLAIN.cell, x0, y0, x1, y1, g.z, 0, v, far, last);
                }
                from = i;
                last = c;
            }
        }
        // Over it, thin, the moving picture of the nether portal, a step further behind.
        float up = v.front ? 0.004F : -0.004F;
        for (int j = 0; j < o.h; j++) {
            int in = 0;
            while (in < o.w && !o.in[j][in]) in++;
            float x = (o.w / 2F - in) * g.x, y0 = g.mid + (j - o.h / 2F) * g.y;
            strip(p, vc, Tex.PORTAL.now(t * 1.5F), -x, y0, x, y0 + g.y, g.z + up, 0.6F, v, far, 0x40FFB020);
        }
    }

    /** One row of pixels. deep: how far behind the surface the picture lies: it moves against the ring when one walks past. */
    private static void strip(PoseStack.Pose p, VertexConsumer vc, int cell, float x0, float y0, float x1, float y1, float z, float deep, View v, float far, int argb) {
        float u = Parts.start((x0 + (x0 - v.ex) / far * deep) * 16), w = Parts.start(-(y1 + (y1 - v.ey) / far * deep) * 16), wide = (x1 - x0) * (1 + deep / far) * 16, high = (y1 - y0) * (1 + deep / far) * 16;
        dot(p, vc, x0, y1, z, cell, u, w, argb);
        dot(p, vc, x1, y1, z, cell, u + wide, w, argb);
        dot(p, vc, x1, y0, z, cell, u + wide, w + high, argb);
        dot(p, vc, x0, y0, z, cell, u, w + high, argb);
    }

    /** u, v: pixels on the surface. As bright as day, but a view and no lamp. */
    private static void dot(PoseStack.Pose p, VertexConsumer vc, float x, float y, float z, int cell, float u, float v, int argb) {
        vc.addVertex(p, x, y, z).setColor(argb).setUv(Parts.u(cell, u), Parts.v(cell, v)).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(Parts.SHOWN)
                .setNormal(0, Glow.inWorld() ? 1 : -0.5F, Glow.inWorld() ? 0 : 0.85F);
    }

    private static float arm(float a, float n, float r, float twist, float turn) { return Mth.frac(a * n + r * twist - turn); }

    /** dx, dy: how the look goes on behind this pixel, for each block. */
    private static int deep(float x, float y, float dx, float dy, Gate g, float t, float wave) {
        float hx = g.halfX(), hy = g.halfY(), edge = Mth.sqrt(x * x / (hx * hx) + y * y / (hy * hy));
        // A ring runs outwards over the surface from where somebody comes through.
        if (wave > 0 && wave < 9 && Math.abs(edge - wave * 0.13F) < 0.09F) return 0xFFFFF4B8;
        float u = (x + dx * 0.35F) / hx, w = (y + dy * 0.35F) / hy, r = Mth.sqrt(u * u + w * w), a = (float) Mth.atan2(u, w) / Mth.TWO_PI + 1, k = arm(a, 3, r, 2.3F, t * 0.055F);
        if (k < 0.34F && r > 0.24F) return k < 0.12F ? 0xFFFFE884 : 0xFFFFD75D;
        u = (x + dx * 1.1F) / hx; w = (y + dy * 1.1F) / hy; r = Mth.sqrt(u * u + w * w);
        if (r < 0.3F) return 0xFFFFFADC;
        if (r < 0.46F) return 0xFFFFEEA5;
        k = arm((float) Mth.atan2(u, w) / Mth.TWO_PI + 1, 4, r, 3, t * 0.09F);
        return k < 0.42F ? 0xFFFFC02E : edge > 0.86F ? 0xFFD07A0E : 0xFFF09A16;
    }

    /**
     * What one sees through the opening is painted: every face of a small world behind it is followed along the look to the ground right behind the portal and to a wall a
     * step further back, and cut off at the ring. So the beach is as deep as it likes, also with a real wall behind, and the figure can stand in it.
     */
    private static final class View {
        private final PoseStack.Pose p;
        private final VertexConsumer vc;
        private final Gate g;
        private final boolean front;
        /** The camera, and from where the small world is looked at: never so high that there is no sky. */
        private final float ex, ey, ez, vx, vy, vz, fold;
        private float lift;
        private static final int ROUND = 24;
        private final float[] cx = new float[ROUND], cy = new float[ROUND];
        private float[] now = new float[4 * 40], next = new float[4 * 40];
        private int count;

        View(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
            p = ps.last(); this.vc = vc; this.g = g;
            Vector3f e = eye(s, g);
            ex = e.x; ey = e.y; ez = e.z;
            front = ez > g.z;
            float near = s.flat ? 5 / 80F : 1;
            vx = ex * near; vz = g.z + Math.max(0.5F, (ez - g.z) * near); vy = Mth.clamp(s.flat ? g.mid + (ey - g.mid) * near : ey, 0.7F, 2.1F);
            // Where the ground ends and the wall begins, as seen on the opening.
            fold = ey + (Ground.OVER - ey) * (g.z - ez) / (g.back - ez);
            for (int i = 0; i < ROUND; i++) {
                float a = i * Mth.TWO_PI / ROUND;
                // A little into the ring: its steps cover the round edge.
                cx[i] = Mth.sin(a) * (g.halfX() + 0.55F * g.x) * 1.01F;
                cy[i] = g.mid + Mth.cos(a) * (g.halfY() + 0.55F * g.y) * 1.01F;
            }
        }

        /** The next thing lies over all before. */
        void over() { lift += 0.0004F; }

        /** Four corners in the small world, behind the opening: above left, above right, below right, below left. tex: null for one plain colour. u, v, wide, high: which pixels of it. */
        void face(Tex tex, int argb, float ax, float ay, float az, float bx, float by, float bz, float qx, float qy, float qz, float dx, float dy, float dz, float u, float v, float wide, float high) {
            cell = tex == null ? -1 : tex.now(Parts.time);
            u = Parts.start(u); v = Parts.start(v);
            corner(0, ax, ay, az, u, v); corner(1, bx, by, bz, u + wide, v); corner(2, qx, qy, qz, u + wide, v + high); corner(3, dx, dy, dz, u, v + high);
            count = 4;
            float hx = g.halfX() * 0.94F, hy = g.halfY() * 0.94F;
            boolean all = true, above = true, below = true, left = true, right = true;
            for (int i = 0; i < 4; i++) {
                float x = now[i * 4], y = now[i * 4 + 1] - g.mid;
                all &= x * x / (hx * hx) + y * y / (hy * hy) < 1;
                left &= x < -hx * 1.2F; right &= x > hx * 1.2F; below &= y < -hy * 1.2F; above &= y > hy * 1.2F;
            }
            if (left || right || above || below) return;
            if (!all) for (int i = 0; i < ROUND; i++) {
                int n = (i + 1) % ROUND;
                float nx = cy[n] - cy[i], ny = -(cx[n] - cx[i]);
                cut(nx, ny, nx * cx[i] + ny * cy[i]);
                if (count < 3) return;
            }
            // One part on the ground, one on the wall.
            System.arraycopy(now, 0, whole, 0, count * 4);
            int n = count;
            cut(0, 1, fold);
            put(argb, true);
            System.arraycopy(whole, 0, now, 0, n * 4);
            count = n;
            cut(0, -1, -fold);
            put(argb, false);
        }

        private int cell;
        private final float[] whole = new float[4 * 40];

        private void corner(int i, float x, float y, float z, float u, float v) {
            float k = (g.z - vz) / (Math.min(z, g.z - 0.001F) - vz);
            now[i * 4] = vx + (x - vx) * k; now[i * 4 + 1] = vy + (y - vy) * k; now[i * 4 + 2] = u; now[i * 4 + 3] = v;
        }

        /** Keeps what is on this side: nx * x + ny * y >= d. */
        private void cut(float nx, float ny, float d) {
            int out = 0;
            for (int i = 0; i < count; i++) {
                int a = i * 4, b = (i + 1) % count * 4;
                float da = nx * now[a] + ny * now[a + 1] - d, db = nx * now[b] + ny * now[b + 1] - d;
                if (da >= 0) System.arraycopy(now, a, next, out++ * 4, 4);
                if (da >= 0 != db >= 0) {
                    float k = da / (da - db);
                    for (int j = 0; j < 4; j++) next[out * 4 + j] = now[a + j] + (now[b + j] - now[a + j]) * k;
                    out++;
                }
            }
            float[] swap = now; now = next; next = swap;
            count = out;
        }

        private void put(int argb, boolean wall) {
            for (int i = 1; i + 1 < count; i += 2) { spot(0, argb, wall); spot(i, argb, wall); spot(i + 1, argb, wall); spot(Math.min(i + 2, count - 1), argb, wall); }
        }

        private void spot(int i, int argb, boolean wall) {
            float x = now[i * 4], y = now[i * 4 + 1], k = wall || y >= ey - 0.01F ? (g.back - ez) / (g.z - ez) : (Ground.OVER - ey) / (y - ey);
            // A touch closer to the lens than what was painted before.
            k *= 1 - lift;
            float px = ex + (x - ex) * k, py = ey + (y - ey) * k, pz = ez + (g.z - ez) * k;
            if (cell < 0) Parts.vertex(p, vc, Parts.WHITE, px, py, pz, 0.5F, 0.5F, Parts.SHOWN, argb); else dot(p, vc, px, py, pz, cell, now[i * 4 + 2], now[i * 4 + 3], argb);
        }

        static int shade(int rgb, float k) { return 0xFF000000 | Parts.mix(0, rgb, k); }

        /** A block, or a part of one, up to three blocks long: the three sides one can see, lit as the game does it. */
        void block(Tex tex, int rgb, float x0, float y0, float z0, float x1, float y1, float z1) {
            over();
            float w = (x1 - x0) * 16, h = (y1 - y0) * 16, d = (z1 - z0) * 16;
            if (vx < x0) face(tex, shade(rgb, 0.68F), x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0, z0 * 16, -y1 * 16, d, h);
            if (vx > x1) face(tex, shade(rgb, 0.68F), x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1, -z1 * 16, -y1 * 16, d, h);
            if (vy > y1) face(tex, shade(rgb, 1), x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, x0 * 16, z0 * 16, w, d);
            if (vy < y0) face(tex, shade(rgb, 0.55F), x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, x0 * 16, z0 * 16, w, d);
            face(tex, shade(rgb, 0.84F), x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1, x0 * 16, -y1 * 16, w, h);
        }

        void lying(Tex tex, int argb, float x0, float z0, float x1, float z1, float y) { face(tex, argb, x0, y, z0, x1, y, z0, x1, y, z1, x0, y, z1, x0 * 16, z0 * 16, (x1 - x0) * 16, (z1 - z0) * 16); }

        void standing(int argb, float x0, float y0, float x1, float y1, float z) { face(null, argb, x0, y1, z, x1, y1, z, x1, y0, z, x0, y0, z, 0, 0, 1, 1); }

        /** Blocks next to each other on a plane, in rows of one, three wide. */
        void floor(Tex tex, int argb, float mid, float half, int z0, float z1, float y) {
            for (int z = z0; z < z1; z++) for (int x = Mth.floor((mid - half) / 3) * 3; x < mid + half; x += 3) lying(tex, argb, x, z, x + 3, Math.min(z + 1, z1), y);
        }
    }

    private static final int[] SKY = {0xC4E6FF, 0xA9D8FF, 0x90CAFF, 0x7CBEFF, 0x6CB2FC};
    private static final int SHORE = -8, OUT = -52, SEA = 0xFF52A8F0;

    /** A small beach of blocks: sky, a square sun, the sea, a boat, a palm. */
    private static void beach(View v, Set s, Gate g) {
        float t = s.t, turn = -v.vx * 11, mid = -v.vx * 1.4F;
        for (int i = 0; i < SKY.length; i++) v.standing(0xFF000000 | SKY[i], -400, i == 0 ? -4 : 2.2F + 2.8F * i, 400, i == SKY.length - 1 ? 90 : 5 + 2.8F * i, OUT);
        // The sun of the game: squares.
        v.over();
        v.standing(0x50FFF6C0, turn + 6.4F, 8, turn + 15, 16.6F, OUT);
        v.over();
        v.standing(0xFFFFEE8A, turn + 8.2F, 9.8F, turn + 13.2F, 14.8F, OUT);
        v.over();
        v.standing(0xFFFFFDE8, turn + 9, 10.6F, turn + 12.4F, 14, OUT);
        v.over();
        for (int i = 0; i < 4; i++) {
            float x = turn - 15 + i * 11 + t * 0.03F, y = 6.4F + (i * 5 % 4) * 1.7F;
            v.standing(0xFFFFFFFF, x, y, x + 6.5F, y + 1.1F, OUT + 1);
            v.standing(0xFFF2F8FF, x + 1.4F, y + 1.1F, x + 4.6F, y + 2.1F, OUT + 1);
        }
        v.over();
        v.lying(null, 0xFF2F78D2, -400, OUT, 400, -30, -0.12F);
        v.lying(null, 0xFF3B88DC, -400, -30, 400, -17, -0.12F);
        boat(v, turn - 7, t);
        v.over();
        v.floor(Tex.WATER, SEA, mid, s.few ? 6 : 10.5F, -17, SHORE - 1, -0.12F);
        // White caps in pixels, that come closer.
        v.over();
        int n = s.few ? 8 : 18;
        for (int i = 0; i < n; i++) {
            float k = Mth.frac(BITS[i][1] + t * 0.006F), z = Math.round(Mth.lerp(k, -30, SHORE - 1.4F) * 8) / 8F, x = Math.round((mid + (BITS[i][2] - 0.5F) * (12 - z * 0.9F)) * 8) / 8F, l = 0.5F + Math.round(8 * BITS[i][3]) / 8F;
            v.lying(null, 0xFFCFEAFF, x, z, x + l, z + 0.125F - Math.round(z / 6) * 0.0625F, -0.11F);
        }
        // Sand, block by block, and the edge of the sea that runs over it.
        v.over();
        v.floor(Tex.SAND, 0xFFFFFFFF, mid, 6.5F, SHORE - 1, g.z, Ground.OVER);
        v.over();
        for (int i = -7; i < 8; i++) {
            float run = Math.round((0.9F + 0.55F * Mth.sin(t * 0.11F + i * 0.7F)) * 8) / 8F, x = Math.round(mid) + i;
            v.lying(Tex.WATER, 0xFF7CC8F8, x, SHORE - 1, x + 1, SHORE + run - 0.5F, Ground.OVER);
            v.lying(Tex.PLAIN, 0xFFFFFFFF, x, SHORE + run - 0.5F, x + 1, SHORE + run - 0.25F, Ground.OVER);
        }
        palm(v, -2.3F - v.vx * 0.7F, -6, t);
    }

    private static void boat(View v, float x, float t) {
        float y = 0.125F * Math.round(Mth.sin(t * 0.14F)) - 0.1F, z = -30;
        v.block(Tex.OAK, 0xFFFFFF, x, y, z, x + 3, y + 1, z + 1);
        v.block(Tex.WOOL, 0xFFFFFF, x + 1.4F, y + 1.5F, z + 0.4F, x + 3, y + 2.8F, z + 0.5F);
        v.block(Tex.WOOL, RED, x + 1.4F, y + 2.8F, z + 0.4F, x + 2.4F, y + 4, z + 0.5F);
        v.block(Tex.DARK_OAK, 0xFFFFFF, x + 1, y + 1, z + 0.4F, x + 1.3F, y + 4.5F, z + 0.6F);
    }

    /** Of logs and leaves, as somebody would build it. */
    private static void palm(View v, float x, float z, float t) {
        for (int i = 0; i < 5; i++) { float o = i * i * 0.0625F; v.block(Tex.JUNGLE_LOG, 0xFFFFFF, x + o, i * 0.75F, z, x + o + 0.5F, i * 0.75F + 0.75F, z + 0.5F); }
        float top = 3.5F, a = x + 0.8F, wind = 0.0625F * Math.round(1.6F * Mth.sin(t * 0.13F));
        int leaf = 0x6CCB3C, dark = 0x59AE30;
        v.block(Tex.LEAVES, dark, a - 0.5F, top, z - 1.4F, a + 0.5F, top + 0.5F, z - 0.2F);
        v.block(Tex.LEAVES, dark, a - 1.75F + wind, top - 0.125F, z - 0.2F, a - 0.5F + wind, top + 0.375F, z + 0.8F);
        v.block(Tex.LEAVES, leaf, a - 2.5F + wind * 2, top - 0.75F, z - 0.1F, a - 1.625F + wind * 2, top - 0.125F, z + 0.7F);
        v.block(Tex.LEAVES, dark, a + 0.5F + wind, top - 0.125F, z - 0.2F, a + 1.75F + wind, top + 0.375F, z + 0.8F);
        v.block(Tex.LEAVES, leaf, a + 1.625F + wind * 2, top - 0.75F, z - 0.1F, a + 2.5F + wind * 2, top - 0.125F, z + 0.7F);
        v.block(Tex.LEAVES, leaf, a - 0.625F, top, z - 0.3F, a + 0.625F, top + 0.5F, z + 0.9F);
        v.block(Tex.LEAVES, dark, a - 0.5F + wind, top - 0.75F, z + 0.9F, a + 0.5F + wind, top + 0.25F, z + 1.6F);
    }

    /** How far the sea has run out of the portal, in blocks. */
    private static float sea(float t, Room room) {
        float first = 1.25F * during(t, 42, 66, 12), second = 2.1F * ease(t, FETCH, FETCH + 6) * (1 - ease(t, 98, 117));
        return Math.min(Math.max(first, second), room.front() + 0.5F);
    }

    /** The edge of the water at a place across the portal, -1 to 1 are its sides. In steps of two pixels. */
    private static float edge(float t, float reach, float x) {
        float a = Mth.floor(x * 13), b = a / 13;
        return Math.round(8 * reach * (1 - 0.45F * b * b + 0.09F * Mth.sin(a * 1.9F + t * 0.3F) + 0.06F * Mth.sin(a * 0.8F - t * 0.2F))) / 8F;
    }

    /** Sand that came along, and the water over it. */
    private void spill(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, sand = Flow.out(part(t, BURST, BURST + 9)) * (1 - ease(t, 100, SHUT + 6)), reach = sea(t, s.room), half = g.halfX() * 1.1F;
        if (half < 0.1F || t < BURST) return;
        ps.pushPose();
        ps.translate(0, Ground.OVER, g.z);
        if (sand > 0.02F) Ground.pixels(ps, vc, Tex.SAND, -half, 0, half, 1.3F, s.light, (x, z) -> {
            float k = x / half, far = sand * (0.95F * (1 - 0.65F * k * k) + 0.09F * Mth.sin(Mth.floor(x * 8) * 1.7F) + 0.07F * Mth.sin(Mth.floor(x * 16) * 2.9F));
            // The edge crumbles.
            return z < far || z < far + 0.25F && Ground.grain(x, z) < 0.35F ? 0xFFFFFFFF : 0;
        });
        if (reach > 0.02F) {
            float wide = half * (1 + 0.12F * reach);
            ps.translate(0, 0.008F, 0);
            Ground.pixels(ps, vc, Tex.WATER, -wide, 0, wide, reach + 0.4F, Parts.lit(s.light, 8), (x, z) -> z < edge(t, reach, x / wide) ? 0xD0489EFF : 0);
            ps.translate(0, 0.006F, 0);
            Ground.pixels(ps, vc, Tex.PLAIN, -wide, 0, wide, reach + 0.5F, Parts.lit(s.light, 10), (x, z) -> { float d = z - edge(t, reach, x / wide); return d > 0 && d < 0.13F || d > -0.45F && d < -0.36F && reach > 0.5F ? 0xF0FFFFFF : 0; });
        }
        ps.popPose();
    }

    // ---- everything one could touch -----------------------------------------------------------------

    /** In pixels of a block. */
    private static void b(PoseStack ps, VertexConsumer vc, Tex tex, float x0, float y0, float z0, float x1, float y1, float z1, int light, int rgb) {
        Parts.box(ps, vc, tex, x0 * PX, y0 * PX, z0 * PX, x1 * PX, y1 * PX, z1 * PX, light, rgb);
    }

    @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
        Gate g = gate(s.t, s.room);
        ring(ps, vc, s, g);
        sparks(ps, vc, s, g);
        if (!big) return;
        // The sun of the beach lies on everything that has come out, also at night.
        int dark = s.light;
        float sun = open(s.t) ? 1 - ease(s.t, SHUT, SHUT + 6) : 0;
        s.light = Parts.lit(dark, (int) (8 * sun));
        if (s.t < before + 6) {
            if (s.t < THERE) keep(ps, s, g); else Cut.keep(ps, 0, 0, 1, g.z);
            worn(ps, vc, s, g);
            Cut.off();
        }
        s.light = Parts.lit(dark, (int) (11 * sun));
        foam(ps, vc, s, g);
        Cut.keep(ps, 0, 0, 1, g.z);
        ball(ps, vc, s, g);
        flamingo(ps, vc, s, g);
        board(ps, vc, s, g);
        parasol(ps, vc, s, g);
        chair(ps, vc, s, g);
        crab(ps, vc, s, g);
        pulled(ps, vc, s, g);
        splash(ps, vc, s, g);
        Cut.off();
        s.light = dark;
    }

    /** The ring of pixels: it draws itself, light runs round in it, and it swells where something pushes. */
    private void ring(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, o = clock(t), drawn = part(o, 1.5F, DRAWN);
        if (g.x <= 0.002F) return;
        Parts.airy = true;
        if (o < 4) {
            // A point of gold, before anything else.
            ps.pushPose();
            ps.translate(0, g.mid, g.z);
            ps.mulPose(Axis.ZP.rotation(o * 0.8F));
            Parts.cube(ps, vc, Parts.WHITE, 0.09F * Flow.pop(part(o, 0, 2)) * (1 - part(o, 2.5F, 4)), Parts.BRIGHT, GOLD[4]);
            ps.popPose();
        }
        float[][] all = g.oval.ring;
        for (int i = 0; i < all.length; i++) {
            float[] c = all[i];
            float age = (drawn - c[2]) * 8;
            if (age <= 0) break;
            float pop = o < DRAWN + 3 ? Flow.pop(Math.min(1, age)) : 1, k = g.bump(c[2]), light = Mth.frac(c[2] * 3 - t * 0.05F), beat = light < 0.12F ? 1.3F : 1;
            float x = c[0] * g.x * k, y = g.mid + c[1] * g.y * k, hx = g.x * 0.5F * pop * beat, hy = g.y * 0.5F * pop * beat, hz = PX * (light < 0.12F ? 1.7F : 1.1F) * pop;
            Parts.box(ps, vc, light < 0.12F ? Tex.PLAIN : Tex.GOLD, x - hx, y - hy, g.z - hz, x + hx, y + hy, g.z + hz, Parts.BRIGHT, light < 0.06F ? 0xFFFBE0 : light < 0.12F ? 0xFFEE9A : (i & 1) == 0 ? 0xFFFFFF : 0xF2C46A);
        }
        Parts.airy = false;
    }

    /** They leave the ring in the direction in which it turns, and fall. */
    private void sparks(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, o = clock(t), there = Math.min(part(o, 2, 5), 1 - part(t, shutAt(), shutAt() + 4));
        Parts.airy = true;
        int n = there <= 0 ? 0 : s.few ? 8 : big && open(t) ? 16 : 22;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i];
            float run = t * (0.07F + 0.04F * b[1]) + b[2], k = run - Mth.floor(run), a = o < DRAWN ? part(o - k * 4, 1.5F, DRAWN) * Mth.TWO_PI : b[0] + Mth.floor(run) * 2.4F;
            float x = Mth.sin(a) * g.halfX(), y = Mth.cos(a) * g.halfY(), away = 0.75F * Flow.out(k);
            float half = Math.round((1.4F + b[3]) * (1 - k) * 2) / 2F * PX * 0.6F * there;
            if (half <= 0) continue;
            ps.pushPose();
            ps.translate(x + Mth.cos(a) * away + Mth.sin(a) * away * 0.4F, Math.max(0.03F, g.mid + y - Mth.sin(a) * away + Mth.cos(a) * away * 0.4F - 0.6F * k * k), g.z + (b[4] - 0.3F) * 0.5F * k);
            Parts.cube(ps, vc, Tex.PLAIN, half, Parts.BRIGHT, GOLD[k < 0.3F ? 4 : k < 0.65F ? 3 : 2]);
            ps.popPose();
        }
        // Pixels that burst off: when it opens, when it is pushed open, and when it closes.
        burst(ps, vc, t - (big ? BURST : CORK), g, big ? 1.5F : 0.7F, s.few);
        burst(ps, vc, t - shutAt() - 5, g, 0.5F, s.few);
        if (big) burst(ps, vc, t - KICK, g, 0.6F, s.few);
        Parts.airy = false;
    }

    private static void burst(PoseStack ps, VertexConsumer vc, float age, Gate g, float wide, boolean few) {
        if (age <= 0 || age >= 13) return;
        for (int i = 0; i < (few ? 9 : 24); i++) {
            float[] b = BITS[i];
            float k = age / (8 + 5 * b[1]), out = wide * (0.5F + 0.5F * b[5]) + (0.5F + 0.9F * b[2]) * Flow.out(k), half = PX * (0.7F + b[3]) * (1 - k * k);
            if (k >= 1) continue;
            ps.pushPose();
            ps.translate(Mth.sin(b[0]) * out, Math.max(half, g.mid + Mth.cos(b[0]) * out * 0.85F - 1.1F * k * k), g.z + (0.1F + 1.1F * b[4]) * Flow.out(k));
            ps.mulPose(Axis.ZP.rotation(b[5] * 6 + k * 4));
            Parts.cube(ps, vc, Tex.PLAIN, half, Parts.BRIGHT, GOLD[1 + i % 4]);
            ps.popPose();
        }
    }

    /** The white edge of the water stands up a little. */
    private void foam(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, reach = sea(t, s.room), up = t > FETCH - 2 ? 2.6F : 1.4F, wide = g.halfX() * 1.1F * (1 + 0.12F * reach);
        if (reach < 0.05F || g.halfX() < 0.2F) return;
        for (int i = 0; i < 26; i += s.few ? 2 : 1) {
            float far = edge(t, reach, (i - 12.5F) / 13), h = Math.round(up * (0.7F + 0.6F * Mth.sin(i * 2.3F + t * 0.8F)) * Math.min(1, reach * 2)) * PX;
            if (far <= 0.06F || h <= 0) continue;
            float x0 = (i - 13) / 13F * wide;
            Parts.box(ps, vc, Tex.SNOW, x0, 0.03F, g.z + far, x0 + wide / 13, 0.03F + h, g.z + far + 0.125F, Parts.lit(s.light, 10), 0xFFFFFF);
        }
    }

    // ---- what comes out, and goes back in ------------------------------------------------------------

    /** The way back: 0 it lies there, 1 it is through. First it only trembles. */
    private static float back(float t, float at) { return Flow.in(part(t, at, at + 8)) * 0.6F + 0.4F * Mth.square(part(t, at, at + 8)); }

    private static float shiver(float t, float at) { return during(t, at - 5, at + 1, 3) * Mth.sin(t * 3.1F); }

    /** From where it lies to the middle of the portal and a bit further, in a bow. */
    private static void place(PoseStack ps, Gate g, float x, float y, float z, float k) {
        ps.translate(x * (1 - k), over(k, y, g.mid) + 0.5F * Mth.sin(k * Mth.PI) * (1 - k), over(k, z, g.z - 0.7F));
        float small = 1 - 0.5F * k;
        ps.scale(small, small, small);
    }

    /** Props stand closer together in a small room. */
    private static float side(Room room) { return Math.min(1, (room.sides() - 0.45F) / 1.6F); }

    /** What one could wear on holiday, on the figure, until the portal wants it back. */
    private void worn(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t;
        if (s.doll.gone) return;
        if (t < KICK) { flop(ps, vc, s, g, Skin.Limb.RIGHT_LEG, 0); return; }
        flop(ps, vc, s, g, Skin.Limb.RIGHT_LEG, back(t, 99));
        flop(ps, vc, s, g, Skin.Limb.LEFT_LEG, back(t, 100));
        // Straw hat: a gust gets under it.
        float k = off(ps, s, g, Skin.Limb.HEAD, 0, 0.47F, -0.03F, back(t, 96));
        if (k < 1) {
            // Pushed back, so that the glasses are free.
            ps.mulPose(Axis.XP.rotationDegrees(-17 - 14 * during(t, 93, 97, 2) - 300 * k));
            b(ps, vc, Tex.HAY, -6, 0, -6, 6, 1, 6, s.light, 0xFFF0B8);
            b(ps, vc, Tex.HAY, -4, 0, -7, 4, 1, 7, s.light, 0xF4E0A0);
            b(ps, vc, Tex.HAY, -7, 0, -4, 7, 1, 4, s.light, 0xF4E0A0);
            b(ps, vc, Tex.WOOL, -4.5F, 1, -4.5F, 4.5F, 2, 4.5F, s.light, RED);
            b(ps, vc, Tex.HAY, -4, 2, -4, 4, 5, 4, s.light, 0xFFF0B8);
        }
        ps.popPose();
        // Sunglasses.
        k = off(ps, s, g, Skin.Limb.HEAD, 0, 0.24F, 0.25F, back(t, 97));
        if (k < 1) {
            ps.mulPose(Axis.XP.rotationDegrees(420 * k));
            b(ps, vc, Tex.WOOL, -4.2F, 0, 0, 4.2F, 0.8F, 0.9F, s.light, 0x16161C);
            for (int i = -1; i <= 1; i += 2) {
                b(ps, vc, Tex.WOOL, i * 2.2F - 1.6F, -1.6F, -0.05F, i * 2.2F + 1.6F, 0.1F, 1, s.light, 0x16161C);
                b(ps, vc, Tex.WOOL, i * 2.2F - 1.1F, -0.7F, 1, i * 2.2F - 0.3F, 0, 1.12F, Parts.lit(s.light, 12), 0xDDF0FF);
                b(ps, vc, Tex.WOOL, i * 4.2F - 0.35F, 0, -4, i * 4.2F + 0.35F, 0.7F, 0.5F, s.light, 0x16161C);
            }
        }
        ps.popPose();
        // Flowers round the neck.
        k = off(ps, s, g, Skin.Limb.BODY, 0, 0, 0, back(t, 98));
        if (k < 1) {
            ps.mulPose(Axis.YP.rotationDegrees(500 * k));
            for (int i = 0; i < 10; i++) {
                float a = i * Mth.TWO_PI / 10, x = Math.round(4 * Mth.sin(a) * 2) / 2F, z = Math.round(2.9F * Mth.cos(a) * 2) / 2F, y = z > 0 ? -1.6F * z : -0.5F;
                b(ps, vc, Tex.WOOL, x - 1, y - 1, z - 0.8F, x + 1, y + 1, z + 0.8F, s.light, i % 3 == 0 ? PINK : i % 3 == 1 ? 0xFFFFFF : YELLOW);
            }
        }
        ps.popPose();
        coconut(ps, vc, s, g);
    }

    /** To something worn, or on its way back. Gives how far it has gone; the pose has to be closed by whoever called. */
    private static float off(PoseStack ps, Set s, Gate g, Skin.Limb limb, float x, float y, float z, float k) {
        ps.pushPose();
        if (k <= 0) {
            s.doll.limb(ps, limb);
            ps.translate(x, y, z);
            ps.scale(0.9375F, 0.9375F, 0.9375F);
            return 0;
        }
        Vector3f at = where(s, limb, x, y, z);
        // First up, over the head, and only then back.
        float up = limb == Skin.Limb.HEAD ? 0.5F : limb == Skin.Limb.BODY ? 0.85F : 0;
        ps.translate(0, up * Math.min(1, k * 9) * (1 - k), 0);
        place(ps, g, at.x, at.y, at.z, k);
        return k;
    }

    /** A place on a limb, in the pose of the scene. */
    private static Vector3f where(Set s, Skin.Limb limb, float x, float y, float z) {
        PoseStack own = new PoseStack();
        s.doll.limb(own, limb);
        return own.last().pose().transformPosition(new Vector3f(x, y, z));
    }

    private void flop(PoseStack ps, VertexConsumer vc, Set s, Gate g, Skin.Limb leg, float k) {
        off(ps, s, g, leg, 0, -0.7F, 0, k);
        if (k < 1) {
            if (k > 0) ps.mulPose(Axis.XP.rotationDegrees(500 * k));
            b(ps, vc, Tex.CONCRETE, -2.4F, -0.4F, -2.6F, 2.4F, 0.5F, 3.6F, s.light, PINK);
            b(ps, vc, Tex.CONCRETE, -2.4F, 0.5F, 0.4F, 2.4F, 1.4F, 2.4F, s.light, YELLOW);
        }
        ps.popPose();
    }

    /** It stays upright in the hand. When it is empty it goes over the shoulder, and nobody looks where. */
    private void coconut(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, fly = part(t, THROW + 2, before - 2);
        if (fly >= 1) return;
        Vector3f hand = where(s, Skin.Limb.RIGHT_ARM, 0, -0.62F, 0.02F);
        ps.pushPose();
        if (fly <= 0) {
            ps.translate(hand.x, hand.y, hand.z);
            ps.mulPose(Axis.YP.rotationDegrees(s.doll.yaw + 20));
            ps.mulPose(Axis.XP.rotationDegrees(-22 * sips(t)));
        } else {
            ps.translate(over(fly, hand.x, 0.55F), over(fly, hand.y, 1.5F) + 1.35F * Mth.sin(Mth.sqrt(fly) * Mth.PI), over(fly, hand.z, g.z - 0.3F));
            ps.mulPose(Axis.XP.rotationDegrees(-540 * fly));
        }
        b(ps, vc, Tex.MUD, -3, -3, -2, 3, 2, 2, s.light, 0xC98E5C);
        b(ps, vc, Tex.MUD, -2, -3, -3, 2, 2, 3, s.light, 0xC98E5C);
        b(ps, vc, Tex.SNOW, -2, 2, -2, 2, 2.6F, 2, s.light, 0xFFFFFF);
        ps.pushPose();
        ps.translate(0.5F * PX, 2.5F * PX, -1 * PX);
        ps.mulPose(Axis.XP.rotationDegrees(-18));
        for (int i = 0; i < 5; i++) b(ps, vc, Tex.WOOL, -0.4F, i, -0.4F, 0.4F, i + 1, 0.4F, s.light, i % 2 == 0 ? RED : 0xFFFFFF);
        ps.popPose();
        ps.translate(-1.2F * PX, 2.5F * PX, 0.6F * PX);
        ps.mulPose(Axis.ZP.rotationDegrees(24));
        b(ps, vc, Tex.WOOL, -0.25F, 0, -0.25F, 0.25F, 4, 0.25F, s.light, 0xF0E2BE);
        b(ps, vc, Tex.WOOL, -3, 3, -3, 3, 4, 3, s.light, YELLOW);
        b(ps, vc, Tex.WOOL, -1, 4, -1, 1, 5, 1, s.light, RED);
        ps.popPose();
    }

    /** The faces of a ball of small cubes: place, direction, colour. One cube is an eighth of a block. */
    private static final int[][] ROUND = round(3);

    private static int[][] round(int half) {
        List<int[]> out = new ArrayList<>();
        int[] sides = {RED, 0xFFFFFF, YELLOW, 0xFFFFFF, BLUE, 0xFFFFFF};
        for (int x = -half; x < half; x++) for (int y = -half; y < half; y++) for (int z = -half; z < half; z++) {
            if (!full(x, y, z, half)) continue;
            int c = y == half - 1 || y == -half ? 0xFFFFFF : sides[(int) ((Mth.atan2(x + 0.5F, z + 0.5F) / Mth.TWO_PI + 1.02F) * 6) % 6];
            for (int d = 0; d < 6; d++) if (!full(x + (d == 0 ? 1 : d == 1 ? -1 : 0), y + (d == 2 ? 1 : d == 3 ? -1 : 0), z + (d == 4 ? 1 : d == 5 ? -1 : 0), half)) out.add(new int[] {x, y, z, d, c});
        }
        return out.toArray(int[][]::new);
    }

    private static boolean full(int x, int y, int z, int half) { return Mth.square(x + 0.5F) + Mth.square(y + 0.5F) + Mth.square(z + 0.5F) < half * half; }

    /** Squeezed out of the portal like a pip, twice on the ground, past the lens, and back when the holiday is over. */
    private void ball(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, r = 0.375F;
        if (t < BALL || t > 108) return;
        float wide = Math.min(1.7F, s.room.left() - 0.45F), out = Math.min(1, (s.room.front() - 0.5F) / 3.6F);
        float[][] way = {{KICK, 0, 1.02F, g.z + 0.05F, 0}, {KICK + 6, 0.5F * wide, r, 0.9F * out, 0.35F}, {KICK + 15, 0.95F * wide, r, 2.3F * out, 1.25F}, {KICK + 23, 1.2F * wide, r, 3.6F * out, 0.8F}, {KICK + 30, 1.35F * wide, r, 5 * out, 0.5F}};
        float x = 0, y = 1.02F, z = g.z - 0.42F + 0.5F * ease(t, BALL, KICK), flat = 0, k = back(t, 99);
        if (t >= KICK) for (int i = 1; i < way.length; i++) {
            float[] a = way[i - 1], c = way[i];
            float p = part(t, a[0], c[0]);
            if (t < a[0]) break;
            x = over(p, a[1], c[1]); y = over(p, a[2], c[2]) + 4 * p * (1 - p) * c[4]; z = over(p, a[3], c[3]);
            flat += 0.34F * wobble(t, c[0], 1.4F, 0.5F);
        }
        // Out of sight; in a small room it stays where it is.
        if (t > KICK + 32 && k <= 0 && out > 0.9F) return;
        ps.pushPose();
        place(ps, g, x, y, z, k);
        // On the stage of the shop one would see it stop out there: it gets smaller on the way.
        float there = out > 0.9F ? k > 0 || t > 90 ? part(t, 99, 102) : 1 - ease(t, KICK + 26, KICK + 32) : 1;
        ps.scale(there, there, there);
        // Long while it is squeezed, flat on the ground.
        float thin = t < KICK ? 0.12F * Mth.sin(t * 2.4F) * part(t, BALL, KICK) : 0.2F * during(t, KICK, KICK + 5, 2);
        ps.translate(0, -r * flat, 0);
        ps.scale(1 + 0.6F * flat - thin * 0.5F, 1 - flat - thin * 0.5F, 1 + 0.6F * flat + thin);
        ps.mulPose(Axis.XP.rotationDegrees(20 + 13 * (Math.min(t, KICK + 30) - KICK) - 500 * k));
        ps.mulPose(Axis.ZP.rotationDegrees(24));
        PoseStack.Pose p = ps.last();
        float u = 0.125F;
        for (int[] f : ROUND) {
            float a = f[0] * u, h = f[1] * u, c = f[2] * u, a1 = a + u, h1 = h + u, c1 = c + u;
            switch (f[3]) {
                case 0 -> quad(p, vc, a1, h1, c, a1, h1, c1, a1, h, c1, a1, h, c, 1, 0, 0, f[2] * 2 + 8, 8 - f[1] * 2, s.light, f[4]);
                case 1 -> quad(p, vc, a, h1, c, a, h1, c1, a, h, c1, a, h, c, -1, 0, 0, f[2] * 2 + 8, 8 - f[1] * 2, s.light, f[4]);
                case 2 -> quad(p, vc, a, h1, c, a1, h1, c, a1, h1, c1, a, h1, c1, 0, 1, 0, f[0] * 2 + 8, f[2] * 2 + 8, s.light, f[4]);
                case 3 -> quad(p, vc, a, h, c, a1, h, c, a1, h, c1, a, h, c1, 0, -1, 0, f[0] * 2 + 8, f[2] * 2 + 8, s.light, f[4]);
                case 4 -> quad(p, vc, a, h1, c1, a1, h1, c1, a1, h, c1, a, h, c1, 0, 0, 1, f[0] * 2 + 8, 8 - f[1] * 2, s.light, f[4]);
                default -> quad(p, vc, a, h1, c, a1, h1, c, a1, h, c, a, h, c, 0, 0, -1, f[0] * 2 + 8, 8 - f[1] * 2, s.light, f[4]);
            }
        }
        ps.popPose();
    }

    /** One face of a cube of two pixels, cut off as everything else. u, v: which pixels of the wool. */
    private static void quad(PoseStack.Pose p, VertexConsumer vc, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float nx, float ny, float nz, float u, float v, int light, int rgb) {
        int c = 0xFF000000 | rgb, cell = Tex.WOOL.cell;
        float u0 = Parts.u(cell, u + 0.02F), v0 = Parts.v(cell, v + 0.02F), u1 = Parts.u(cell, u + 1.98F), v1 = Parts.v(cell, v + 1.98F);
        if (Cut.on()) {
            Cut.face(p, (x, y, z, q, w) -> vc.addVertex(x, y, z).setColor(c).setUv(q, w).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz),
                    ax, ay, az, u0, v0, bx, by, bz, u1, v0, cx, cy, cz, u1, v1, dx, dy, dz, u0, v1);
            return;
        }
        for (int i = 0; i < 4; i++) vc.addVertex(p, i == 0 ? ax : i == 1 ? bx : i == 2 ? cx : dx, i == 0 ? ay : i == 1 ? by : i == 2 ? cy : dy, i == 0 ? az : i == 1 ? bz : i == 2 ? cz : dz)
                .setColor(c).setUv(i == 1 || i == 2 ? u1 : u0, i >= 2 ? v1 : v0).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }

    /** A swim ring that rides out on the first wave and is left behind. */
    private void flamingo(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, k = back(t, 100);
        if (t < 43 || k >= 1) return;
        float w = side(s.room), rides = Flow.out(part(t, 43, 56)), wet = during(t, 42, 64, 6), sits = wobble(t, 62, 0.9F, 0.2F);
        ps.pushPose();
        place(ps, g, over(rides, 0.5F, 1.5F * w), 0.09F * wet + 0.04F * wet * Mth.sin(t * 0.55F), over(rides, g.z - 0.5F, Math.min(0.4F, s.room.front() - 0.6F)), k);
        ps.scale(0.62F + 0.38F * w, 0.62F + 0.38F * w, 0.62F + 0.38F * w);
        ps.mulPose(Axis.YP.rotationDegrees(-30 + 150 * (1 - rides) + 5 * shiver(t, 100) + 500 * k));
        ps.mulPose(Axis.XP.rotationDegrees(7 * wet * Mth.sin(t * 0.5F) + 5 * sits));
        ps.mulPose(Axis.ZP.rotationDegrees(6 * wet * Mth.cos(t * 0.43F)));
        // A ring as one lays it with blocks.
        int c = PINK, d = 0xF76AAC;
        b(ps, vc, Tex.CONCRETE, -4, 0, 5, 4, 4, 9, s.light, c);
        b(ps, vc, Tex.CONCRETE, -4, 0, -9, 4, 4, -5, s.light, c);
        b(ps, vc, Tex.CONCRETE, 5, 0, -4, 9, 4, 4, s.light, c);
        b(ps, vc, Tex.CONCRETE, -9, 0, -4, -5, 4, 4, s.light, c);
        for (int i = 0; i < 4; i++) { float x = i < 2 ? 3 : -7, z = i % 2 == 0 ? 3 : -7; b(ps, vc, Tex.CONCRETE, x, 0.2F, z, x + 4, 3.8F, z + 4, s.light, d); }
        // The neck nods.
        ps.translate(0, 3 * PX, 7 * PX);
        ps.mulPose(Axis.XP.rotationDegrees(8 * Mth.sin(t * 0.4F) + 16 * sits));
        b(ps, vc, Tex.CONCRETE, -1.5F, 0, -1.5F, 1.5F, 9, 1.5F, s.light, c);
        b(ps, vc, Tex.CONCRETE, -2, 8, -1.5F, 2, 12, 3.5F, s.light, c);
        b(ps, vc, Tex.CONCRETE, -1, 8.5F, 3.5F, 1, 10.5F, 6, s.light, 0xFFF3E0);
        b(ps, vc, Tex.CONCRETE, -1, 7.5F, 5, 1, 9.5F, 6.5F, s.light, 0x26222A);
        ps.popPose();
    }

    /** A surfboard: past the head, and into the ground. */
    private void board(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, k = back(t, 104), hit = BURST + 9, fly = part(t, BURST + 2, hit), w = side(s.room);
        if (t < BURST + 2 || k >= 1) return;
        float x = over(fly, 0.4F, 1.6F * w), shake = wobble(t, hit, 2.1F, 0.16F);
        ps.pushPose();
        place(ps, g, x, over(fly, 0.75F, 0) + 0.5F * 4 * fly * (1 - fly), over(fly, g.z - 0.9F, -0.28F), k);
        ps.mulPose(Axis.YP.rotationDegrees(-24));
        ps.mulPose(Axis.ZP.rotationDegrees(-9 + 14 * shake * (fly >= 1 ? 1 : 0) + 6 * shiver(t, 104)));
        // In the air it turns round its middle: flat first, once over, and upright.
        ps.translate(0, 1, 0);
        ps.mulPose(Axis.XP.rotationDegrees(fly < 1 ? 450 * (fly - 1) : 5 * shake));
        ps.translate(0, -1, 0);
        ps.scale(0.7F + 0.3F * w, 0.7F + 0.3F * w, 0.7F + 0.3F * w);
        // Point down: some of it is in the ground.
        float y = -3;
        b(ps, vc, Tex.CONCRETE, -4, y + 6, -0.75F, 4, y + 28, 0.75F, s.light, 0x25B7CF);
        b(ps, vc, Tex.CONCRETE, -3, y + 2, -0.75F, 3, y + 6, 0.75F, s.light, 0x25B7CF);
        b(ps, vc, Tex.CONCRETE, -3, y + 28, -0.75F, 3, y + 32, 0.75F, s.light, 0x25B7CF);
        b(ps, vc, Tex.CONCRETE, -1.5F, y + 32, -0.75F, 1.5F, y + 34, 0.75F, s.light, 0x25B7CF);
        b(ps, vc, Tex.CONCRETE, -0.5F, y + 3, -0.95F, 0.5F, y + 33, 0.95F, s.light, 0xFFFFFF);
        b(ps, vc, Tex.CONCRETE, -4.05F, y + 12, -0.9F, 4.05F, y + 14, 0.9F, s.light, 0xFF8A2A);
        b(ps, vc, Tex.CONCRETE, -4.05F, y + 22, -0.9F, 4.05F, y + 24, 0.9F, s.light, 0xFF8A2A);
        ps.popPose();
        grains(ps, vc, s, t - hit, x, -0.28F);
    }

    /** A parasol comes like a spear and opens with a pop. */
    private void parasol(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, k = back(t, 102), hit = 51, fly = part(t, 45, hit), w = side(s.room), x = -1.55F * w, z = -0.3F;
        if (t < 45 || k >= 1) return;
        float open = Flow.pop(part(t, 55, 60)) * (1 - ease(t, 97, 101)), shake = fly >= 1 ? wobble(t, hit, 1.9F, 0.2F) : 0, tall = Math.min(1, (s.room.up() - 0.2F) / 2.6F) * (0.75F + 0.25F * w);
        ps.pushPose();
        place(ps, g, over(fly, -0.95F * w, x), over(fly, 1.5F, 0) + 0.7F * 4 * fly * (1 - fly), over(fly, g.z - 0.6F, z), k);
        ps.mulPose(Axis.ZP.rotationDegrees(7 * part(t, hit, hit + 2) + 10 * shake + 4 * shiver(t, 102)));
        ps.mulPose(Axis.XP.rotationDegrees(fly < 1 ? 105 * (1 - fly) - 30 * Mth.sin(fly * Mth.PI) : 6 * shake));
        ps.scale(tall, tall, tall);
        b(ps, vc, Tex.WOOL, -0.75F, -2, -0.75F, 0.75F, 36, 0.75F, s.light, 0xF2EAD8);
        // Closed it is a thin roll; open a roof of three steps.
        float wide = 0.2F + 0.8F * open, high = 1 + 1.6F * (1 - open);
        ps.translate(0, 38 * PX, 0);
        ps.scale(wide, high, wide);
        ps.translate(0, 0.06F * wobble(t, 59, 1.3F, 0.3F), 0);
        b(ps, vc, Tex.WOOL, -3, -1.5F, -3, 3, 0.5F, 3, s.light, 0xFFFFFF);
        for (int i = 0; i < 2; i++) {
            float a = i == 0 ? 8 : 13, c = i == 0 ? 5 : 9, y = i == 0 ? -3.5F : -5.5F;
            int m = i == 0 ? RED : 0xFFFFFF, n = i == 0 ? 0xFFFFFF : RED;
            b(ps, vc, Tex.WOOL, -a, y, -c, -c, y + 2, c, s.light, m);
            b(ps, vc, Tex.WOOL, c, y, -c, a, y + 2, c, s.light, m);
            b(ps, vc, Tex.WOOL, -c, y, c, c, y + 2, a, s.light, m);
            b(ps, vc, Tex.WOOL, -c, y, -a, c, y + 2, -c, s.light, m);
            b(ps, vc, Tex.WOOL, -c, y + 0.05F, -c, c, y + 1.95F, c, s.light, n);
        }
        ps.popPose();
        grains(ps, vc, s, t - hit, x, z);
    }

    /** A deck chair: flat on the ground, and then it stands there with a clack. */
    private void chair(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, k = back(t, 101), hit = 62, fly = part(t, 55, hit), w = side(s.room);
        if (t < 55 || k >= 1) return;
        float open = Flow.pop(part(t, 65, 69)) * (1 - ease(t, 97, 100)), jump = hop(t, 64.5F, 69, 0.3F), hits = fly >= 1 ? wobble(t, hit, 1.2F, 0.4F) + 0.7F * wobble(t, 69, 1.3F, 0.35F) : 0;
        ps.pushPose();
        place(ps, g, over(fly, -0.95F * w, -1.25F * w), over(fly, 1.2F, 0) + 1.1F * 4 * fly * (1 - fly) + jump, over(fly, g.z - 0.5F, Math.min(0.5F, s.room.front() - 0.6F)), k);
        ps.scale((0.7F + 0.3F * w) * (1 + 0.1F * hits), (0.7F + 0.3F * w) * (1 - 0.16F * hits), 0.7F + 0.3F * w);
        ps.mulPose(Axis.YP.rotationDegrees(24 + 200 * (1 - fly) + 6 * shiver(t, 101)));
        ps.mulPose(Axis.XP.rotationDegrees(360 * (1 - fly)));
        float up = 1 + 5 * open;
        for (int i = -1; i <= 1; i += 2) {
            b(ps, vc, Tex.WOOL, i * 4.5F - 0.5F, up - 1, -6, i * 4.5F + 0.5F, up, 6, s.light, WOOD);
            b(ps, vc, Tex.WOOL, i * 4.5F - 0.5F, 0, 3.5F, i * 4.5F + 0.5F, up - 1, 4.5F, s.light, 0x9A7040);
            b(ps, vc, Tex.WOOL, i * 4.5F - 0.5F, 0, -4.5F, i * 4.5F + 0.5F, up - 1, -3.5F, s.light, 0x9A7040);
        }
        for (int i = 0; i < 4; i++) b(ps, vc, Tex.WOOL, -4 + 2 * i, up - 0.6F, -5, -2 + 2 * i, up + 0.2F, 6, s.light, i % 2 == 0 ? BLUE : 0xFFFFFF);
        ps.translate(0, up * PX, -5.5F * PX);
        ps.mulPose(Axis.XP.rotationDegrees(-112 * open));
        for (int i = 0; i < 4; i++) b(ps, vc, Tex.WOOL, -4 + 2 * i, 0.2F, 0, -2 + 2 * i, 1, 11, s.light, i % 2 == 0 ? BLUE : 0xFFFFFF);
        for (int i = -1; i <= 1; i += 2) b(ps, vc, Tex.WOOL, i * 4.5F - 0.5F, 0, 0, i * 4.5F + 0.5F, 1, 12, s.light, WOOD);
        ps.popPose();
    }

    /** Sand that jumps up where something has hit the ground. */
    private static void grains(PoseStack ps, VertexConsumer vc, Set s, float age, float x, float z) {
        if (age <= 0 || age > 12) return;
        for (int i = 0; i < (s.few ? 4 : 10); i++) {
            float[] b = BITS[i];
            float k = age / (7 + 5 * b[1]), out = (0.15F + 0.45F * b[2]) * Flow.out(k), h = PX * (0.6F + 0.6F * b[3]);
            if (k >= 1) continue;
            ps.pushPose();
            ps.translate(x + Mth.sin(b[0]) * out, h + 4 * k * (1 - k) * (0.25F + 0.4F * b[4]), z + Mth.cos(b[0]) * out);
            Parts.cube(ps, vc, Tex.SAND, h, s.light, 0xFFFFFF);
            ps.popPose();
        }
    }

    /** It follows the figure sideways, as cool as it can, and is the last one who has to go home. */
    private void crab(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, k = back(t, LETS_GO - 3), walk = part(t, 68, 93), w = side(s.room);
        if (t < 66 || k >= 1) return;
        float restX = 0.62F * w, restZ = Math.min(1.2F, s.room.front() - 0.5F), hold = during(t, 102, LETS_GO + 1, 3), flutter = hold * Mth.sin(t * 1.9F);
        // Out on one side, along behind the figure, and on the other side to the front.
        float x = over(walk, -0.7F * w, restX), z = over(ease(t, 80, 94), over(ease(t, 66, 72), g.z - 0.3F, g.z + 0.3F), restZ) - 0.4F * ease(t, 104, LETS_GO - 3) * (1 - k), quick = part(t, 66, 68) * (1 - part(t, 93, 95));
        ps.pushPose();
        place(ps, g, x, 0.03F * Mth.abs(Mth.sin(t * 1.6F)) * quick, z, k);
        ps.mulPose(Axis.YP.rotationDegrees(-15 + 5 * Mth.sin(t * 1.6F) * quick + 600 * k));
        ps.scale(1.25F, 1.25F, 1.25F);
        // Its claws are in the ground, and the rest of it flies like a flag.
        ps.translate(0, 0, 4.5F * PX);
        ps.mulPose(Axis.XP.rotationDegrees((52 + 12 * flutter) * hold));
        ps.mulPose(Axis.ZP.rotationDegrees(14 * flutter));
        ps.translate(0, 0, -4.5F * PX);
        float nod = Mth.sin(t * 0.44F) * (1 - quick) * (1 - hold), y = 2 + 0.6F * nod;
        b(ps, vc, Tex.CONCRETE, -4, y, -2.5F, 4, y + 3, 2.5F, s.light, 0xE2452D);
        b(ps, vc, Tex.CONCRETE, -3, y + 3, -1.5F, 3, y + 4, 1.5F, s.light, 0xF0603F);
        b(ps, vc, Tex.CONCRETE, -3, y - 0.6F, -1.5F, 3, y, 1.5F, s.light, 0xF7B08A);
        for (int i = -1; i <= 1; i += 2) {
            for (int j = 0; j < 3; j++) {
                float up = Math.max(0, Mth.sin(t * 1.6F + j * 2.1F + i)) * quick + 2 * hold * Math.max(0, Mth.sin(t * 2.6F + j * 2));
                b(ps, vc, Tex.CONCRETE, i > 0 ? 4 : -6.5F, 1 + up, -2 + j * 1.7F, i > 0 ? 6.5F : -4, 2 + up, -1 + j * 1.7F, s.light, 0xD8482E);
                b(ps, vc, Tex.CONCRETE, i > 0 ? 5.8F : -6.8F, up, -2 + j * 1.7F, i > 0 ? 6.8F : -5.8F, 1.2F + up, -1 + j * 1.7F, s.light, 0xC83A24);
            }
            // The claws go up and down with the music; one loses its hold first.
            float lift = (3 + 2.4F * Mth.sin(t * 0.44F + (i > 0 ? 0 : 2.2F))) * (1 - hold) + (i > 0 ? 6 * ease(t, 111, 113) * hold : 0);
            b(ps, vc, Tex.CONCRETE, i * 5.5F - 1, y + 0.5F + lift * 0.4F, 1.5F, i * 5.5F + 1, y + 2 + lift * 0.6F, 4, s.light, 0xD23F29);
            b(ps, vc, Tex.CONCRETE, i * 5.5F - 1.8F, y - 0.5F + lift, 3.5F, i * 5.5F + 1.8F, y + 2.2F + lift, 6, s.light, 0xE2452D);
            b(ps, vc, Tex.CONCRETE, i * 5.5F - 1.8F, y + 2.2F + lift, 3.5F, i * 5.5F - 0.5F, y + 4 + lift, 6, s.light, 0xF0603F);
            b(ps, vc, Tex.CONCRETE, i * 5.5F + 0.7F, y + 2.2F + lift, 3.5F, i * 5.5F + 1.8F, y + 3.4F + lift, 6, s.light, 0xF0603F);
        }
        // Sunglasses, of course.
        b(ps, vc, Tex.CONCRETE, -3, y + 3.6F, 1.6F, 3, y + 4.3F, 2.6F, s.light, 0x16161C);
        for (int i = -1; i <= 1; i += 2) b(ps, vc, Tex.CONCRETE, i * 1.6F - 1.2F, y + 2.2F, 2.2F, i * 1.6F + 1.2F, y + 3.8F, 2.8F, s.light, 0x16161C);
        ps.popPose();
    }

    /** Sand and drops that the pull takes along, so that one sees where it goes. */
    private void pulled(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float t = s.t, there = during(t, 94, LETS_GO + 4, 4);
        if (there <= 0) return;
        for (int i = 0; i < (s.few ? 8 : 26); i++) {
            float[] b = BITS[i];
            float k = Mth.frac(t * (0.09F + 0.03F * b[1]) + b[2]), in = k * k, r = (1.4F + 1.4F * b[3]) * side(s.room), a = (0.45F + 0.95F * (b[0] % 1)) * (i % 2 == 0 ? 1 : -1), half = PX * (0.5F + 0.6F * b[4]) * there * Math.min(1, k * 5);
            ps.pushPose();
            ps.translate(Mth.sin(a) * r * (1 - in), over(in, 0.06F + 0.4F * b[5] * k, g.mid), over(in, g.z + Mth.cos(a) * r, g.z - 0.1F));
            ps.scale(1, 1, 1 + 3 * k);
            Parts.cube(ps, vc, i % 3 == 0 ? Tex.SNOW : Tex.SAND, half, s.light, 0xFFFFFF);
            ps.popPose();
        }
    }

    /** The coconut has come down in the sea. Nobody looked. */
    private void splash(PoseStack ps, VertexConsumer vc, Set s, Gate g) {
        float age = s.t - before + 2;
        if (age <= 0 || age > 14) return;
        for (int i = 0; i < (s.few ? 10 : 30); i++) {
            float[] b = BITS[i];
            float k = age / (8 + 5 * b[1]), out = Flow.out(k), half = PX * (0.7F + 0.8F * b[3]) * (1 - k * k);
            if (k >= 1) continue;
            ps.pushPose();
            ps.translate((b[2] - 0.5F) * (0.6F + 2.6F * out) + (b[2] < 0.5F ? -0.3F : 0.3F) * out, 1.3F + (0.5F + 1.1F * b[4]) * out - 2.6F * k * k, g.z + (0.1F + 1.5F * b[5]) * out);
            ps.mulPose(Axis.YP.rotation(b[5] * 6));
            Parts.cube(ps, vc, i % 3 == 0 ? Tex.SNOW : Tex.WATER, half, Parts.lit(s.light, 10), i % 3 == 0 ? 0xFFFFFF : 0x6FC0FF);
            ps.popPose();
        }
    }

    // ---- light ------------------------------------------------------------------------------------

    @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
        Gate g = gate(s.t, s.room);
        float t = s.t, o = clock(t), there = part(o, 0, 5), hx = g.halfX(), hy = g.halfY(), flash = big ? hit(t, BURST) + 0.6F * hit(t, KICK) : hit(t, CORK);
        flash += 0.5F * hit(o, SNAP);
        // The halo stands behind the ring and the flashes in front of it: a card that faces the lens would cut through the gold.
        float side = eye(s, g).z < g.z ? -1 : 1;
        ps.pushPose();
        ps.translate(0, g.mid, g.z - side * (0.1F + hx * 0.8F));
        Glow.add(ps, vc, unit * (hx * 2 + 0.4F), unit * (hy * 1.9F + 0.4F), 0xFFB22E, (open(t) ? 0.2F : 0.5F) * there * strength);
        ps.popPose();
        ps.pushPose();
        ps.translate(0, g.mid, g.z + side * 0.9F);
        Glow.add(ps, vc, unit * (1.2F + 2.4F * flash), 0xFFE9A8, 0.75F * flash * strength);
        ps.popPose();
        ps.pushPose();
        ps.translate(0, g.mid, g.z + side * 0.2F);
        Glow.add(ps, vc, unit * 0.75F, 0xFFE9A8, hit(t, shutAt() + 5) * strength);
        ps.popPose();
        // Warm light on the ground in front.
        ps.pushPose();
        ps.translate(0, 0, g.z + 0.35F);
        Glow.pool(ps, vc, 0.6F + hx * 1.7F, open(t) ? 0xFFE2A0 : 0xFFB83A, (open(t) ? 0.3F : 0.45F) * there * Math.min(1, hx * 4) * strength);
        ps.popPose();
    }

    private static float hit(float t, float at) { return t < at ? 0 : (float) Math.exp(-(t - at) * 0.34F); }

    // ---- sound ------------------------------------------------------------------------------------

    /** Eight notes of a steel band, while it walks. */
    private static final float[] TUNE = {1, 1.26F, 1.5F, 1.26F, 1.68F, 1.5F, 1.26F, 2};

    @Override void sound(int t, Room room, Noise.At at) {
        int snap = big ? 9 : SNAP;
        if (t == 1) at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 1.4F);
        if (t == 3 || t == 5 || t == 7) at.play(SoundEvents.AMETHYST_BLOCK_HIT, 0.5F, 1 + t * 0.12F);
        if (t == snap) { at.play(SoundEvents.PORTAL_TRIGGER, 0.35F, 1.8F); at.play(SoundEvents.SLIME_BLOCK_PLACE, 0.8F, 1.3F); }
        if (!big) {
            if (t == LEG + 5 || t == LEG + 8) at.play(SoundEvents.WOOL_STEP, 0.8F, 1.5F);
            if (t == HEAD + 1) at.play(SoundEvents.CHICKEN_EGG, 0.8F, 1.1F);
            if (t == STUCK || t == STUCK + 4 || t == STUCK + 7) at.play(SoundEvents.HONEY_BLOCK_SLIDE, 0.9F, 0.7F + (t - STUCK) * 0.09F);
            if (t == CORK) { at.play(SoundEvents.SLIME_BLOCK_BREAK, 1, 1.2F); at.play(SoundEvents.CROSSBOW_SHOOT, 0.6F, 0.7F); }
            if (t == DOWN) at.play(SoundEvents.PLAYER_SMALL_FALL, 1, 1.1F);
            if (t == DOWN + 4 || t == DOWN + 8) at.play(SoundEvents.STONE_STEP, 0.6F, 1.2F);
            if (t == before) { at.play(SoundEvents.CHICKEN_EGG, 1, 1.7F); at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 2); }
            return;
        }
        if (t == 16 || t == 19) at.play(SoundEvents.WOOL_STEP, 0.8F, 1.5F);
        if (t == BALL || t == BALL + 3) at.play(SoundEvents.HONEY_BLOCK_SLIDE, 0.9F, 0.8F + (t - BALL) * 0.12F);
        if (t == KICK) { at.play(SoundEvents.SLIME_BLOCK_BREAK, 1, 1.3F); at.play(SoundEvents.CROSSBOW_SHOOT, 0.5F, 0.8F); }
        if (t == BURST - 1) at.play(SoundEvents.SLIME_JUMP, 1, 0.6F);
        if (t == BURST) at.play(SoundEvents.BEACON_ACTIVATE, 0.8F, 1.4F);
        if (t == KICK + 6 || t == KICK + 15 || t == KICK + 23) at.play(SoundEvents.SLIME_BLOCK_FALL, 0.8F, 1.6F);
        if (t == BURST + 5) at.play(SoundEvents.TRIDENT_THROW, 0.5F, 1.4F);
        if (t == BURST + 9) at.play(SoundEvents.TRIDENT_HIT_GROUND, 0.8F, 1);
        if (t == 40 || t == 85) at.play(SoundEvents.GENERIC_DRINK, 0.6F, 1.3F);
        if (t == 42) at.play(SoundEvents.PLAYER_SPLASH, 0.35F, 0.8F);
        if (t == 51) at.play(SoundEvents.SAND_BREAK, 0.8F, 0.9F);
        if (t == 56) at.play(SoundEvents.WOOL_BREAK, 1, 0.7F);
        if (t == 62) at.play(SoundEvents.BAMBOO_WOOD_FALL, 0.8F, 1);
        if (t == 67) at.play(SoundEvents.BAMBOO_WOOD_TRAPDOOR_CLOSE, 0.8F, 1.3F);
        if (t >= WALK && t < WALK + 32 && (t - WALK) % 4 == 0) at.play(SoundEvents.NOTE_BLOCK_IRON_XYLOPHONE, 0.5F, TUNE[(t - WALK) / 4]);
        if (t >= 68 && t < 94 && t % 6 == 0) at.play(SoundEvents.TURTLE_SHAMBLE, 0.4F, 1.7F);
        if (t == FETCH) at.play(SoundEvents.PLAYER_SPLASH, 0.5F, 0.6F);
        if (t == THROW + 3) at.play(SoundEvents.SPLASH_POTION_THROW, 0.6F, 0.8F);
        if (t >= 96 && t <= 100) at.play(SoundEvents.ITEM_PICKUP, 0.5F, 1 + (t - 96) * 0.14F);
        if (t == before - 1) at.play(SoundEvents.GENERIC_SPLASH, 0.8F, 1.2F);
        if (t == 100 || t == 104 || t == 107 || t == 110) at.play(SoundEvents.CHICKEN_EGG, 0.8F, 0.8F + (t - 100) * 0.06F);
        if (t == 106 || t == 111 || t == 115) at.play(SoundEvents.SAND_HIT, 0.8F, 1.6F);
        if (t == LETS_GO + 3) at.play(SoundEvents.CHICKEN_EGG, 1, 1.8F);
        if (t == SHUT + 5) { at.play(SoundEvents.BUCKET_FILL, 0.8F, 1.1F); at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 2); }
    }

    // ---- the picture in the shop --------------------------------------------------------------------

    private static final Oval TILE = new Oval(8, 10);

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {
        float a = Math.max(0, t), u = 0.082F;
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-14));
        for (int j = 0; j < TILE.h; j++) for (int i = 0; i < TILE.w; i++) {
            if (!TILE.in[j][i]) continue;
            float x = i - TILE.w / 2F, y = j - TILE.h / 2F, r = Mth.sqrt(x * x / 16 + y * y / 25), k = Mth.frac((float) Mth.atan2(x + 0.5F, y + 0.5F) / Mth.TWO_PI * 3 + 3 + r - a * 0.03F);
            int c = !big ? r < 0.3F ? 0xFFFBE0 : k < 0.35F ? GOLD[4] : k < 0.65F ? GOLD[2] : GOLD[1] : j < 3 ? 0xF2DC9E : j < 5 ? 0x35A9DE : j == 5 ? 0xC4ECFF : i > 5 && j > 6 ? 0xFFF7B8 : 0x7CCBFA;
            // A palm in it.
            if (big && i == 2 && j > 1 && j < 7) c = 0x8A6236;
            if (big && (j == 7 && i > 0 && i < 5 || j == 6 && (i == 1 || i == 4) || j == 8 && i == 2)) c = 0x4FAE34;
            Parts.box(ps, vc, x * u, y * u, -0.02F, (x + 1) * u, (y + 1) * u, 0.02F, Parts.BRIGHT, c);
        }
        for (int i = 0; i < TILE.ring.length; i++) {
            float[] c = TILE.ring[i];
            float h = u * 0.52F;
            Parts.box(ps, vc, c[0] * u - h, c[1] * u - h, -0.06F, c[0] * u + h, c[1] * u + h, 0.06F, Parts.BRIGHT, GOLD[Mth.frac(c[2] * 3 - a * 0.04F) < 0.25F ? 4 : 2 + i % 2]);
        }
        if (big) {
            // The ball lies in front.
            float up = 0.05F * Mth.abs(Mth.sin(a * 0.25F));
            for (int j = 0; j < 4; j++) for (int i = 0; i < 4; i++) {
                if ((i == 0 || i == 3) && (j == 0 || j == 3)) continue;
                float x = 0.12F + i * 0.09F, y = -0.48F + j * 0.09F + up, z = (i == 0 || i == 3 || j == 0 || j == 3) ? 0.2F : 0.26F;
                Parts.box(ps, vc, x, y, 0.08F, x + 0.09F, y + 0.09F, z, Parts.BRIGHT, i == 0 ? RED : i == 1 ? 0xFFFFFF : i == 2 ? BLUE : YELLOW);
            }
        }
        ps.popPose();
    }
}
