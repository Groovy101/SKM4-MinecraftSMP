package dev.skm4.flow;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Vector3f;

/**
 * A heavy vault gate, the one special entrance that has to be earned. It comes out of the ground, somebody knocks from inside, it unlocks and opens, slowly and heavily. Behind it code falls in the
 * light, and the code makes the player: first a black figure, and with every step a band of the real one. The slowest of all entrances, on purpose.
 */
final class SceneVault extends Scene {
    /** When it sits, the two knocks, when the reader wakes and when it says yes. */
    private static final int SEAT = 28, KNOCK = 33, AGAIN = 38, WAKE = 42, YES = 47;
    /** The notches of the lock, the bolts, and the breath before it opens. */
    private static final float[] NOTCH = {50, 53.5F, 56.5F, 59}, BOLT = {62, 64.5F, 66.5F, 68};
    /** A hand wide, stuck; then it gives way; wide open. */
    private static final int OPENS = 77, GIVES = 92, WIDE = 126;
    /** The code gathers, the figure stands in it, walks, has arrived; the arm goes out, and the leaves are shut. */
    private static final int CODE = 96, WALK = 114, THERE = 173, FLICK = 180, SHUT = 183, SINKS = 203;

    private final Scene out = new Back();

    SceneVault() { super("vault", 195, 44); }

    @Override Scene exit() { return out; }

    private static final int STEEL = 0x4E5463, PLATE = 0x6C7384, EDGE = 0x383D49, BARE = 0xC6CCD8, DULL = 0xB07A28, GOLD = 0xFFD25A, LIGHT = 0xFFF4DA, WARM = 0xFFCE74, GREEN = 0x4DFF88, DARK = 0x0B110D;
    private static final float PX = 1 / 16F;

    /** The numbers of 48 pieces that fly, 0 to 1. Always the same ones. */
    private static final float[][] BITS = new float[48][6];
    static {
        RandomSource r = RandomSource.create(77);
        for (float[] b : BITS) for (int j = 0; j < 6; j++) b[j] = r.nextFloat();
    }

    // ---- the measures ---------------------------------------------------------------------------------

    /** In blocks, all on the lines of the pixels: half the opening, its height, posts, lintel; how far its front is behind the player, and how deep it goes. crown: there is room for the steps on top. */
    private record Gate(float w, float h, float p, float l, float d, float deep, boolean crown) {
        float top() { return h + l + (crown ? 0.625F : 0); }

        /** Where the light stands, and where the code gathers in front of it. */
        float light() { return -d - deep + PX; }

        float begins() { return -d - Math.max(0, deep - 0.4375F); }
    }

    private static float fine(float x) { return Mth.floor(x * 16 + 0.01F) * PX; }

    private static Gate gate(Room r) {
        float side = Math.max(1, r.sides()), p = side >= 2 ? 0.5F : 0.25F, w = Mth.clamp(fine(side - p - 0.02F), 0.75F, 1.5F);
        float l = r.up() >= 4.2F ? 0.5F : 0.1875F, h = Mth.clamp(fine(r.up() - l - 0.03F), 1.9375F, 3.5F);
        // Close to a wall it is a door in that wall.
        float deep = Mth.clamp(fine(r.back() * 0.25F), 0.125F, 0.75F), d = Mth.clamp(fine(r.back() - deep - 0.03F), 0.3125F, 2.25F);
        return new Gate(w, h, p, l, d, deep, r.up() >= h + l + 0.7F);
    }

    /** How everything stands in one moment. */
    private static final class State {
        /** How far it is out of the ground, 0 to 1. angle: of the leaves. lock: of the wheel, 0 is shut and 180 open. */
        float up, angle, lock;
        final float[] bolt = new float[4];
        /** The gold lines: how far the light has run in them from the lock, 0 to 1. lamps: the ones on the posts. */
        float vein, lamps;
        int led = 0x301010;
        /** The reader: where the line runs over it, or -1. */
        float scan = -1;
        /** It shakes: sideways, and towards the front. */
        float x, z;
        /** How much of the opening is free, 0 to 1. */
        float free;

        void frees() { free = Flow.clamp(1 - Mth.cos(Math.min(90, angle) * Mth.DEG_TO_RAD)); }
    }

    /** Snaps to its place, a little too far and back. */
    private static float snap(float t, float at, float over) { return Flow.pop(part(t, at, at + over)); }

    private static State state(float t) {
        State q = new State();
        // Three heaves. After the first two it hangs for a moment.
        q.up = 0.28F * snap(t, 6, 6) + 0.32F * snap(t, 14, 6) + 0.4F * Flow.in(part(t, 22, SEAT)) + 0.012F * wobble(t, SEAT, 1.6F, 0.35F) - 0.012F * (t < SEAT ? 0 : (float) Math.exp(-(t - SEAT) * 0.35F));
        for (float n : NOTCH) q.lock += 45 * snap(t, n, 2.6F);
        for (int i = 0; i < 4; i++) q.bolt[i] = snap(t, BOLT[i], 2) * (1 - ease(t, SHUT + 2 + i, SHUT + 4 + i));
        q.lock *= 1 - Flow.pop(part(t, SHUT + 1, SHUT + 8));
        // Stuck: it strains and trembles, and goes a little further by itself. Then slowly, all its weight behind it.
        float strain = during(t, OPENS + 4, GIVES + 1, 3);
        q.angle = 20 * snap(t, OPENS, 4) + 7 * ease(t, OPENS + 5, GIVES) + 0.9F * strain * Mth.sin(t * 2.7F) + 73 * ease(t, GIVES, WIDE) + 2.5F * (t < WIDE ? 0 : Mth.sin((t - WIDE) * 0.5F) * (float) Math.exp(-(t - WIDE) * 0.16F));
        q.angle *= 1 - Flow.in(part(t, SHUT - 6, SHUT));
        q.angle += t < SHUT ? 0 : 3.5F * Math.abs(Mth.sin((t - SHUT) * 1.1F)) * (float) Math.exp(-(t - SHUT) * 0.5F);
        q.scan = t > WAKE + 1 && t < YES - 1 ? part(t, WAKE + 1, YES - 1) : -1;
        float on = part(t, WAKE, WAKE + 1), yes = part(t, YES, YES + 1), no = part(t, SHUT + 6, SHUT + 7);
        q.led = Parts.mix(Parts.mix(Parts.mix(0x301010, 0xFF3A2A, on), GOLD, yes), 0xFF3A2A, no);
        q.vein = part(t, YES + 1, BOLT[3]) * (1 - 0.85F * ease(t, SHUT, SHUT + 10));
        q.lamps = Flow.pop(part(t, YES, YES + 3)) * (1 - 0.7F * ease(t, SHUT, SHUT + 8));
        // Every bolt kicks harder than the one before.
        for (int i = 0; i < 4; i++) q.x += (0.012F + 0.009F * i) * (i % 2 == 0 ? 1 : -1) * wobble(t, BOLT[i], 2.6F, 0.5F);
        q.x += 0.014F * strain * Mth.sin(t * 3.1F) + (t < SEAT ? 0.012F * Mth.sin(t * 4.3F) * part(t, 5, 8) : 0);
        q.z = 0.05F * (wobble(t, KNOCK, 1.9F, 0.55F) + 1.3F * wobble(t, AGAIN, 1.9F, 0.55F)) + 0.05F * wobble(t, SHUT, 1.5F, 0.4F);
        q.up *= 1 - Flow.in(part(t, SINKS, SINKS + 20));
        q.frees();
        return q;
    }

    // ---- who comes out ----------------------------------------------------------------------------------

    private static int paces(float length) { return Mth.clamp(Math.round(length / 0.6F), 1, 4); }

    /**
     * How many of n steps are done. In no hurry at all: the weight goes over the foot, rests there, and only then comes the next one. A foot comes down at every half.
     */
    private static float paced(float t, float from, float to, int n) {
        float k = part(t, from, to), r = 0.12F, soft = (k < r ? k * k / (2 * r) : k > 1 - r ? 1 - r - (1 - k) * (1 - k) / (2 * r) : k - r / 2) / (1 - r), u = n * soft + 0.5F, f = u - Mth.floor(u);
        return Mth.floor(u) + 0.4F * f + 0.6F * Flow.smooth(f) - 0.5F;
    }

    /** The moment foot number i of n comes down, from 1 on. */
    private static float lands(int i, float from, float to, int n) {
        float a = from, b = to;
        for (int j = 0; j < 12; j++) { float mid = (a + b) / 2; if (paced(mid, from, to, n) < i - 0.5F) a = mid; else b = mid; }
        return b;
    }

    /** Whoever walks like that has nothing to prove: the arms hang a little away from the body and hardly move, the chest leans back, the shoulders roll, and the head never leaves the one who looks. */
    private static void struts(Doll d, float s, float walks) {
        float beat = Mth.PI * s;
        d.pitch = -3.5F * walks;
        d.st.rightSwing = (7 - 7 * Mth.sin(beat)) * walks;
        d.st.leftSwing = (7 + 7 * Mth.sin(beat)) * walks;
        d.st.lift = 11 * walks;
        d.st.leftOut = 11 * walks;
    }

    /** How much of the real one is there after s of n steps: every foot that comes down brings its part. */
    private static float made(float s, int n) {
        float k = 0;
        for (int i = 0; i < n; i++) k += Flow.smooth((s - i - 0.42F) / 0.4F) / n;
        return k;
    }

    /** The cubes: black with code running in it, and the skin from the feet up to `made`. */
    private static void coded(Skin.Cell c, Skin.Pose p, float t, float made) {
        float line = made * 1.2F - 0.1F, k = made >= 1 ? 1 : part(line - (c.rise + 0.09F * (c.r1 - 0.5F)), 0, 0.07F);
        if (k >= 1) return;
        boolean runs = Math.floorMod((int) (c.r2 * 7) * 3 + (int) (c.rise * 16) + (int) (t * 0.55F), 11) == 0;
        p.tint = Parts.mix(runs ? GREEN : DARK, 0xFFFFFF, k * k);
        p.glow = Math.max(runs ? 0.4F * (1 - k) : 0, 0.75F * 4 * k * (1 - k));
    }

    @Override void figure(float t, Room room, Doll d) {
        Gate g = gate(room);
        float length = -g.begins();
        int n = paces(length);
        if (t < CODE) { d.gone = true; d.z = -length; return; }
        float s = paced(t, WALK, THERE, n), walks = during(t, WALK - 3, THERE + 4, 8), made = made(s, n);
        struts(d, s, walks);
        d.z = -walk(d, s, n, length, 6);
        // The head stays where it is while the shoulders roll under it.
        d.st.headYaw = -d.yaw;
        d.st.headTilt = -0.8F * d.roll;
        // The arms hang a little open while it is only code, like on a hanger; the chin is down until the face is there.
        float hangs = 1 - ease(t, WALK - 3, WALK + 8);
        d.st.lift += 9 * hangs;
        d.st.leftOut += 9 * hangs;
        // Then it comes up slowly, once, when the last step is done.
        d.st.headPitch = 17 * (1 - ease(t, THERE - 2, THERE + 6)) - 7 * during(t, THERE + 1, FLICK + 2, 5);
        // One arm out, straight, without a look back. The gate obeys.
        float back = during(t, THERE + 1, FLICK + 1, 2.5F), arm = Flow.pop(part(t, FLICK - 1, FLICK + 2.5F)) * (1 - ease(t, SHUT + 3, before - 1.5F));
        d.st.rightSwing += -20 * back;
        d.st.lift += 84 * arm;
        d.st.headYaw -= 7 * back;
        d.roll += -2.5F * arm;
        // The blow of the leaves lifts it off its feet, a hand high.
        float hit = 1 - ease(t, SHUT + 4, before - 1);
        d.y += hop(t, SHUT + 1, SHUT + 5, 0.09F);
        d.squash(0.09F * wobble(t, SHUT + 5, 1.5F, 0.45F) * hit );
        float high = (g.h - 1.8F) * 16 / 0.9375F;
        d.lit = 6 * (1 - part(t, WALK, THERE));
        if (made < 1) d.motion = (c, p) -> {
            // Falls into place from the lintel, the feet first.
            float at = CODE + 9 * c.rise + 3 * c.r1, fall = part(t, at, at + 4.5F);
            p.dy = -Math.min(high, 26) * (1 - fall) * (1 - fall);
            p.size = part(t, at, at + 1.5F);
            coded(c, p, t, made);
            if (fall < 1) { p.tint = GREEN; p.glow = 0.55F; }
        };
    }

    /** Behind the light nobody is, and nobody sticks out over the lintel while the code falls. */
    @Override void cut(PoseStack ps, Set s) {
        if (s.t < WALK + 12) held(ps, gate(s.room), s.t < WALK);
    }

    private static void held(PoseStack ps, Gate g, boolean above) {
        Cut.keep(ps, 0, 0, 1, g.light());
        if (above) Cut.keep(ps, 0, -1, 0, -g.h);
    }

    // ---- the gate -------------------------------------------------------------------------------------

    /** A box in a leaf or in the frame, a0 and a1 counted from the hinge or from the middle, for the side it belongs to. */
    private static void at(PoseStack ps, VertexConsumer vc, float side, Tex tex, float a0, float y0, float z0, float a1, float y1, float z1, int light, int rgb) {
        Parts.box(ps, vc, tex, Math.min(side * a0, side * a1), y0, z0, Math.max(side * a0, side * a1), y1, z1, light, rgb);
    }

    /** A line of gold. far: how far it is from the lock, 0 to 1; the light comes to it along the lines. */
    private static void vein(PoseStack ps, VertexConsumer vc, State q, float side, float a0, float y0, float z0, float a1, float y1, float z1, float far, int light) {
        float k = Flow.clamp((q.vein * 1.25F - far) * 6);
        at(ps, vc, side, Tex.GOLD, a0, y0, z0, a1, y1, z1, k > 0.5F ? Parts.BRIGHT : light, Parts.mix(DULL, 0xFFF0B8, k));
    }

    private static void door(PoseStack ps, VertexConsumer vc, Set s, Gate g, State q) {
        if (q.up <= 0.004F) return;
        ps.pushPose();
        // What is still in the ground is not there yet.
        if (q.up < 0.999F) Cut.keep(ps, 0, 1, 0, 0);
        ps.translate(q.x, -(g.top() + PX) * (1 - q.up), q.z);
        frame(ps, vc, s, g, q);
        light(ps, vc, s, g, q);
        for (int side = -1; side <= 1; side += 2) leaf(ps, vc, s, g, q, side);
        Cut.off();
        ps.popPose();
    }

    private static void frame(PoseStack ps, VertexConsumer vc, Set s, Gate g, State q) {
        int l = s.light;
        float front = -g.d + 0.125F, back = -g.d - g.deep, w = g.w, out = g.w + g.p;
        for (int side = -1; side <= 1; side += 2) {
            at(ps, vc, side, Tex.IRON, w, 0, back, out, g.h, front, l, STEEL);
            // The foot is wider, and the edge outside darker: a frame of weight.
            at(ps, vc, side, Tex.IRON, w + PX, 0, front, out + (g.crown ? 0.125F : 0), 0.25F, front + 0.125F, l, EDGE);
            at(ps, vc, side, Tex.IRON, out - 0.125F, 0.25F, front, out, g.h, front + PX, l, EDGE);
            vein(ps, vc, q, side, w + PX, 0.25F, front, w + 0.125F, g.h + 0.0625F, front + 0.03F, 0.9F, l);
            if (!s.few) for (int i = 0; i < 6; i++) at(ps, vc, side, Tex.GOLD, out - 0.09375F, 0.4375F + i * fine((g.h - 0.6F) / 5), front + PX, out - 0.03125F, 0.5F + i * fine((g.h - 0.6F) / 5), front + 0.09F, l, DULL);
            if (g.p >= 0.5F) lamp(ps, vc, side * (w + g.p / 2), g.h - 0.75F, front, q.lamps, l);
        }
        at(ps, vc, 1, Tex.IRON, -out, g.h, back, out, g.h + g.l, front, l, STEEL);
        at(ps, vc, 1, Tex.IRON, -out - PX, g.h + g.l - PX, back - PX, out + PX, g.h + g.l, front + PX, l, EDGE);
        vein(ps, vc, q, 1, -w - PX, g.h + PX, front, w + PX, g.h + 0.125F, front + 0.03F, 0.95F, l);
        at(ps, vc, 1, Tex.IRON, -w, 0, back, w, PX, front, l, PLATE);
        at(ps, vc, 1, Tex.IRON, -w, 0, back - PX, w, g.h, back, l, EDGE);
        if (g.crown) {
            float y = g.h + g.l, m = fine(out * 0.62F);
            at(ps, vc, 1, Tex.IRON, -m, y, back + 0.125F, m, y + 0.25F, front - PX, l, STEEL);
            at(ps, vc, 1, Tex.IRON, -m - PX, y + 0.1875F, back + PX, m + PX, y + 0.25F, front, l, EDGE);
            at(ps, vc, 1, Tex.IRON, -0.5F, y + 0.25F, back + 0.1875F, 0.5F, y + 0.5F, front - 0.125F, l, STEEL);
            at(ps, vc, 1, Tex.GOLD, -0.1875F, y + 0.0625F, front - PX, 0.1875F, y + 0.4375F, front + PX, q.vein > 0.95F ? Parts.BRIGHT : l, q.vein > 0.95F ? 0xFFF0B8 : 0xE8B848);
            for (int side = -1; side <= 1; side += 2) at(ps, vc, side, Tex.GOLD, out - 0.375F, y, front - 0.375F, out - 0.125F, y + 0.25F, front - 0.125F, l, 0xE8B848);
        }
        // The reader, in the middle over the leaves.
        float y = g.h + g.l / 2, top = Math.min(y + 0.125F, g.h + g.l);
        at(ps, vc, 1, Tex.NETHERITE, -0.3125F, y - 0.09375F, front, 0.3125F, top, front + 0.125F, l, 0xFFFFFF);
        boolean on = (q.led >> 16) > 0x60;
        Parts.airy = true;
        at(ps, vc, 1, Tex.PLAIN, -0.1875F, y - 0.03125F, front + 0.125F, 0.1875F, top - 0.0625F, front + 0.15F, on ? Parts.BRIGHT : l, q.led);
        if (q.scan >= 0) at(ps, vc, 1, Tex.PLAIN, -0.25F + 0.4375F * q.scan, y - 0.0625F, front + 0.15F, -0.1875F + 0.4375F * q.scan, top - 0.03125F, front + 0.175F, Parts.BRIGHT, 0xFFFFFF);
        Parts.airy = false;
    }

    private static void lamp(PoseStack ps, VertexConsumer vc, float x, float y, float z, float on, int light) {
        Parts.box(ps, vc, Tex.NETHERITE, x - 0.125F, y + 0.25F, z, x + 0.125F, y + 0.3125F, z + 0.25F, light, 0xFFFFFF);
        Parts.box(ps, vc, Tex.NETHERITE, x - 0.125F, y - PX, z, x + 0.125F, y, z + 0.25F, light, 0xFFFFFF);
        Parts.box(ps, vc, Tex.SHROOMLIGHT, x - 0.09375F, y, z + 0.03125F, x + 0.09375F, y + 0.25F, z + 0.21875F, on > 0.4F ? Parts.BRIGHT : light, Parts.mix(0x4A3A2A, 0xFFFFFF, on));
    }

    /** What stands behind the leaves: light, brightest in the middle, and code that falls in it, in three depths. */
    private static void light(PoseStack ps, VertexConsumer vc, Set s, Gate g, State q) {
        if (q.angle < 0.5F) return;
        float z = g.light() - 0.03F, w = g.w, h = g.h;
        Parts.airy = true;
        Parts.box(ps, vc, Tex.SNOW, -w, PX, z - 0.03F, w, h, z, Parts.BRIGHT, WARM);
        Parts.box(ps, vc, Tex.SNOW, -w + 0.125F, PX, z, w - 0.125F, h - 0.125F, z + 0.004F, Parts.BRIGHT, 0xFFE4A8);
        Parts.box(ps, vc, Tex.SNOW, -w + 0.3125F, PX, z + 0.004F, w - 0.3125F, h - 0.3125F, z + 0.008F, Parts.BRIGHT, LIGHT);
        // It lies on the inside of the frame, in steps.
        for (int i = 0; i < 3 && g.deep > 0.3F; i++) {
            float a = z + (g.deep - PX) * i / 3, b = z + (g.deep - PX) * (i + 1) / 3;
            int c = Parts.mix(0xFFE0A0, STEEL, 0.2F + 0.3F * i), shown = Parts.lit(s.light, 15 - 3 * i);
            for (int side = -1; side <= 1; side += 2) at(ps, vc, side, Tex.IRON, w - 0.02F, PX, a, w, h, b, shown, c);
            Parts.box(ps, vc, Tex.IRON, -w, h - 0.02F, a, w, h, b, shown, c);
            Parts.box(ps, vc, Tex.IRON, -w, PX, a, w, PX + 0.02F, b, shown, c);
        }
        Parts.airy = false;
        for (int layer = 0; layer < (s.few ? 1 : 3); layer++) {
            float half = 0.09F + 0.025F * layer, wide = half * 2.3F, deep = z + 0.03F + Math.min(0.09F, g.deep * 0.13F) * layer;
            int columns = (int) (2 * w / wide);
            for (int i = 0; i < columns; i++) {
                float[] b = BITS[(i * 5 + layer * 17) % BITS.length];
                if (layer > 0 && b[4] < 0.45F) continue;
                float runs = h + 1.6F, head = h + 0.6F - (s.t * (0.05F + 0.05F * b[0]) * (1 + 0.3F * layer) + b[1] * runs) % runs;
                for (int j = 0; j < 6; j++) {
                    float y = head + j * half * 2.2F;
                    if (y < PX + half || y > h - half) continue;
                    ps.pushPose();
                    ps.translate(-w + (i + 0.5F) * 2 * w / columns, y, deep);
                    Parts.upright(ps.last(), vc, Parts.GLYPH + Math.floorMod(i * 7 + j * 5 + layer * 3 + (int) (s.t * 0.12F + b[2] * 9), Parts.GLYPHS), half, half, Parts.SHOWN, 0xFF000000 | Parts.mix(layer == 2 ? 0x7A4A08 : 0xA86E18, 0xFFE9BC, j / 6.5F));
                    ps.popPose();
                }
            }
        }
    }

    private static void leaf(PoseStack ps, VertexConsumer vc, Set s, Gate g, State q, int side) {
        int l = s.light, rows = 5;
        float w = g.w, h = g.h, row = fine(h / rows), c = fine(h * 0.5F);
        ps.pushPose();
        ps.translate(side * w, 0, -g.d);
        ps.mulPose(Axis.YP.rotationDegrees(side * q.angle));
        // From here on a counts from the hinge to the middle, and the middle is on the other side of it.
        float to = -side;
        // The light of the door is on the inside, and on the teeth.
        float open = Flow.clamp(q.angle / 30);
        int inside = Parts.lit(l, (int) (13 * open)), warm = Parts.mix(PLATE, 0xFFDFA0, 0.55F * open);
        for (int i = 0; i < rows; i++) {
            float y0 = i == 0 ? PX : i * row, y1 = i == rows - 1 ? h - 0.01F : (i + 1) * row, end = w + (i % 2 == 0 == side > 0 ? 0.125F : -0.125F) - 0.004F;
            at(ps, vc, to, Tex.IRON, 0.01F, y0, -0.1875F, end, y1, 0, l, STEEL);
            at(ps, vc, to, Tex.IRON, 0.125F, y0 + PX, -0.25F, end - PX, y1 - PX, -0.1875F, inside, warm);
            at(ps, vc, to, Tex.GOLD, end - 0.1875F, y0 + 0.125F, -0.28F, end - 0.125F, y1 - 0.125F, -0.25F, inside, Parts.mix(DULL, 0xFFF0B8, open));
        }
        // Plates in front, with a groove of gold round them.
        float[] ys = {0.1875F, c - 0.6875F, c - 0.5625F, c + 0.5625F, c + 0.6875F, h - 0.1875F};
        for (int i = 0; i < 3; i++) {
            float y0 = ys[i * 2], y1 = ys[i * 2 + 1], a1 = i == 1 ? w - 0.6875F : w - 0.25F;
            if (y1 - y0 < 0.12F || a1 < 0.3F) continue;
            at(ps, vc, to, Tex.IRON, 0.25F, y0 + PX, 0, a1 - PX, y1 - PX, PX, l, PLATE);
            float far = i == 1 ? 0.3F : 0.6F;
            vein(ps, vc, q, to, 0.1875F, y0, 0, a1, y0 + PX, 0.03F, far, l);
            vein(ps, vc, q, to, 0.1875F, y1 - PX, 0, a1, y1, 0.03F, far, l);
            vein(ps, vc, q, to, 0.1875F, y0 + PX, 0, 0.25F, y1 - PX, 0.03F, far + 0.2F, l);
            vein(ps, vc, q, to, a1 - PX, y0 + PX, 0, a1, y1 - PX, 0.03F, far - 0.15F, l);
        }
        for (float y : new float[] {0.375F, c - 0.125F, h - 0.625F}) at(ps, vc, to, Tex.NETHERITE, -0.0625F, y, -0.0625F, 0.1875F, y + 0.25F, 0.125F, l, 0xFFFFFF);
        // The bolts of this leaf reach over to the other one.
        for (int i = side > 0 ? 0 : 1; i < 4; i += 2) {
            float y = i < 2 ? fine(h * 0.17F) + (i == 0 ? 0 : 0.1875F) : fine(h * 0.8F) - (i == 2 ? 0 : 0.1875F), back = 0.4375F * q.bolt[i], a = w - 0.4375F;
            at(ps, vc, to, Tex.NETHERITE, a - 0.0625F, y - 0.03125F, PX, a + 0.0625F, y + 0.15625F, 0.21875F, l, 0xFFFFFF);
            at(ps, vc, to, Tex.IRON, a - 0.125F - back, y, 0.0625F, w + 0.3125F - back, y + 0.125F, 0.1875F, l, BARE);
            at(ps, vc, to, Tex.GOLD, w + 0.3125F - back, y, 0.0625F, w + 0.375F - back, y + 0.125F, 0.1875F, l, 0xE8B848);
        }
        ps.translate(to * w, c, 0);
        wheel(ps, vc, q, side, l);
        ps.popPose();
    }

    /** Half the wheel, the one on this side. It turns as a whole, and parts when it stands upright again. */
    private static void wheel(PoseStack ps, VertexConsumer vc, State q, int side, int l) {
        // The bed it lies in stays where it is.
        for (int i = -5; i < 5; i++) at(ps, vc, side, Tex.NETHERITE, 0, i * 0.125F, 0, fine((float) Math.sqrt(0.43F - (i + 0.5F) * (i + 0.5F) * 0.0156F)), (i + 1) * 0.125F, PX, l, 0xD8D8E0);
        ps.pushPose();
        ps.mulPose(Axis.ZP.rotationDegrees(180 - q.lock));
        // Shut it is turned round by half, so that each half is on its own leaf when the last notch has clicked.
        boolean lit = q.vein > 0.12F;
        for (int i = -4; i < 4; i++) {
            float m = Math.abs(i + 0.5F) * 2, x1 = Math.round(Math.sqrt(72 - m * m)) * PX, x0 = m < 5 ? Math.round(Math.sqrt(27 - m * m)) * PX : 0;
            at(ps, vc, side, Tex.IRON, x0, i * 0.125F, PX, x1, (i + 1) * 0.125F, 0.1875F, l, BARE);
        }
        at(ps, vc, side, Tex.IRON, 0.1875F, -0.0625F, PX, 0.3125F, 0.0625F, 0.16F, l, BARE);
        for (int k = -1; k <= 1; k += 2) at(ps, vc, side, Tex.IRON, 0, k > 0 ? 0.1875F : -0.3125F, PX, 0.0625F, k > 0 ? 0.3125F : -0.1875F, 0.16F, l, BARE);
        at(ps, vc, side, Tex.GOLD, 0, -0.1875F, PX, 0.1875F, 0.1875F, 0.21875F, lit ? Parts.BRIGHT : l, lit ? 0xFFF0B8 : 0xE8B848);
        // Knobs, or one would not see it turn.
        at(ps, vc, side, Tex.GOLD, 0.5F, -0.0625F, 0.09375F, 0.6875F, 0.0625F, 0.25F, l, 0xE8B848);
        for (int k = -1; k <= 1; k += 2) at(ps, vc, side, Tex.GOLD, 0, k > 0 ? 0.5F : -0.6875F, 0.09375F, 0.0625F, k > 0 ? 0.6875F : -0.5F, 0.25F, l, 0xE8B848);
        ps.popPose();
    }

    // ---- on the ground --------------------------------------------------------------------------------

    /** The line it comes out of, as long as it is drawn: grown 0 to 1 from the back round to the front. */
    private static void slit(PoseStack ps, VertexConsumer vc, Gate g, float grown, float bright, int light) {
        if (grown <= 0 || bright <= 0.02F) return;
        float x = g.w + g.p + PX, z0 = -g.d - g.deep - 0.125F, z1 = -g.d + 0.25F, mid = (z0 + z1) / 2;
        int hot = Parts.mix(0x3A2A14, 0xFFE6A0, bright);
        ps.pushPose();
        ps.translate(0, Ground.OVER, 0);
        Ground.pixels(ps, vc, Tex.PLAIN, -x - 0.2F, z0 - 0.2F, x + 0.2F, z1 + 0.2F, Parts.lit(light, (int) (15 * bright)), (px, pz) -> {
            float out = Math.max(Math.abs(px) - x, Math.max(z0 - pz, pz - z1));
            if (out > 0.02F + 0.07F * Ground.grain(px, pz) || out < -0.09F) return 0;
            float way = Math.abs((float) Mth.atan2(px, -(pz - mid) * x / Math.max(0.2F, (z1 - z0) / 2))) / Mth.PI;
            return way > grown ? 0 : 0xFF000000 | (out > -0.045F ? 0x2A1E12 : hot);
        });
        ps.popPose();
    }

    /** The light that falls out of the gate, in steps, and the shadow of whoever stands in it, long towards the one who looks. */
    private static void spill(PoseStack ps, VertexConsumer vc, Set s, Gate g, State q, float shade) {
        if (q.angle < 0.5F) return;
        float half = Math.max(0.03F, g.w * Math.min(1, q.free * 1.15F)), z0 = -g.d + 0.02F, reach = Math.min(s.room.front() + g.d, 2.2F + 2.8F * Math.min(1, q.free * 1.4F));
        float who = s.doll.gone ? 99 : s.doll.z, wide = half + reach * 0.42F * Math.max(0.12F, q.free);
        // Paint can't be brighter than sunny ground: with a shader pack it came out darker than the floor. There only the added light of beams() lies on it.
        boolean paint = !Glow.hot();
        ps.pushPose();
        ps.translate(0, Ground.OVER * 0.8F, 0);
        Ground.pixels(ps, vc, Tex.PLAIN, -wide, z0, wide, z0 + reach, Parts.SHOWN, (x, z) -> {
            float far = z - z0, k = far / reach + 0.12F * (Ground.grain(x, z) - 0.5F), edge = half + far * 0.42F * Math.max(0.12F, q.free);
            if (Math.abs(x) > edge || k > 1) return 0;
            float behind = z - who - 0.05F;
            if (shade > 0.05F && behind > 0 && behind < 2.2F && Math.abs(x) < 0.24F + behind * 0.07F) return (int) ((behind < 1 ? 120 : 80) * shade) << 24 | 0x1A1206;
            return !paint ? 0 : (k < 0.25F ? 190 : k < 0.5F ? 130 : k < 0.75F ? 80 : 40) << 24 | (k < 0.25F ? 0xFFF0C8 : 0xFFDB90);
        });
        ps.popPose();
    }

    @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        Gate g = gate(s.room);
        State q = state(t);
        // It lies under everything: bright before the gate comes, and once more when it has gone.
        slit(ps, vc, g, part(t, 0, 7), t < SINKS ? 1 - 0.55F * part(t, SEAT, SEAT + 6) : (0.45F + 0.55F * part(t, SINKS + 8, SINKS + 18)) * (1 - ease(t, SINKS + 22, before + after - 2)), s.light);
        spill(ps, vc, s, g, q, part(t, CODE + 6, CODE + 14));
        int n = paces(-g.begins());
        treads(ps, vc, s, WALK, THERE, n, g.begins(), -g.begins());
        if (!s.doll.gone && t > WALK) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.36F, 0.3F, s.doll.y, s.light);
    }

    // ---- what one could touch ---------------------------------------------------------------------------

    @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        Gate g = gate(s.room);
        State q = state(t);
        door(ps, vc, s, g, q);
        slabs(ps, vc, s, g, Flow.pop(part(t, 6, 11)) * (1 - ease(t, SINKS + 16, SINKS + 28)), t < SEAT ? 0 : 0.05F * wobble(t, SEAT, 1.5F, 0.4F) + 0.05F * wobble(t, SHUT, 1.5F, 0.4F));
        crumbs(ps, vc, s, g, t - SEAT, 12, 1);
        crumbs(ps, vc, s, g, t - AGAIN, 5, 0.6F);
        crumbs(ps, vc, s, g, t - SHUT, 14, 1.2F);
        falls(ps, vc, s, g, t);
        rises(ps, vc, s, g, t - SINKS - 4);
        int n = paces(-g.begins());
        stones(ps, vc, s, paced(t, WALK, THERE, n) / n, part(t, FLICK + 1, SHUT + 4));
    }

    /**
     * Pebbles leave the ground around whoever walks there, more with every step, and hang in the air trembling. come: how far the walk is, 0 to 1. drop: then all of them fall at once.
     */
    private static void stones(PoseStack ps, VertexConsumer vc, Set s, float come, float drop) {
        if (come <= 0.02F || drop >= 1 || s.doll.gone && drop <= 0) return;
        for (int i = 0; i < (s.few ? 9 : 24); i++) {
            float[] b = BITS[(i * 5 + 2) % BITS.length];
            float up = ease(come, 0.06F + 0.8F * i / 24F, 0.3F + 0.8F * i / 24F) * (1 - drop * drop);
            if (up <= 0.01F) continue;
            float a = i * 2.4F + 0.004F * s.t, r = 0.62F + 0.75F * b[0], size = 0.03F + 0.05F * b[1];
            ps.pushPose();
            ps.translate(Mth.sin(a) * r, size + (0.15F + 1.25F * b[2]) * up + 0.02F * Mth.sin(s.t * 0.35F + i * 2) * up, s.doll.z + Mth.cos(a) * r * 0.9F);
            ps.mulPose(Axis.YP.rotation(b[3] * 6 + s.t * 0.03F));
            ps.mulPose(Axis.XP.rotation(b[4] * 6 + s.t * 0.025F));
            Parts.box(ps, vc, i % 6 == 5 ? Tex.GOLD : Tex.HERE, -size, -size * 0.75F, -size, size, size * 0.75F, size, s.light, 0xFFFFFF);
            ps.popPose();
        }
    }

    /** The ground gives a little under every foot: a ring of dust, and light that runs out of it. */
    private static void treads(PoseStack ps, VertexConsumer vc, Set s, float from, float to, int n, float start, float way) {
        for (int i = 1; i <= n; i++) {
            float age = s.t - lands(i, from, to, n);
            if (age <= 0 || age >= 16) continue;
            float k = age / 16;
            ps.pushPose();
            ps.translate((i % 2 == 1 ? -0.12F : 0.12F) * Math.signum(way), 0.07F, start + way * i / n);
            Parts.arc(ps, vc, 0.2F + (0.55F + 0.12F * i) * Flow.out(k), 0.07F * (1 - 0.5F * k), 0, 1, 32, Parts.lit(s.light, 11), (int) (190 * (1 - k)) << 24 | 0xFFE3A4);
            ps.popPose();
        }
    }

    /** The ground round it is broken up. */
    private static void slabs(PoseStack ps, VertexConsumer vc, Set s, Gate g, float up, float jump) {
        if (up <= 0.02F) return;
        float x = g.w + g.p, z = -g.d + 0.25F;
        int n = s.few ? 4 : 7;
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i + 5];
            float w = fine(0.16F + 0.12F * b[0]), px = -x + 2 * x * (i + 0.5F) / n;
            ps.pushPose();
            ps.translate(px, -0.05F + jump, z);
            ps.mulPose(Axis.XP.rotationDegrees((14 + 16 * b[1]) * up));
            Parts.box(ps, vc, Tex.HERE, -w, -0.125F, 0, w, 0.06F * up, 0.25F + 0.125F * Math.round(b[2]), s.light, 0xEDE8E0);
            ps.popPose();
        }
        for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 2; i++) {
            ps.pushPose();
            ps.translate(side * (x + PX), -0.05F + jump, z - 0.35F - 0.45F * i);
            ps.mulPose(Axis.ZP.rotationDegrees(side * (18 + 8 * i) * up));
            at(ps, vc, side, Tex.HERE, 0, -0.125F, -0.17F, 0.3125F, 0.06F * up, 0.17F, s.light, 0xEDE8E0);
            ps.popPose();
        }
    }

    /** Pieces of the ground that jump up along the front of it. */
    private static void crumbs(PoseStack ps, VertexConsumer vc, Set s, Gate g, float age, int n, float power) {
        if (age <= 0 || age > 26) return;
        for (int i = 0; i < (s.few ? n / 2 : n); i++) {
            float[] b = BITS[i];
            float life = 7 + 5 * b[2], k = Math.min(1, age / life), size = (0.035F + 0.05F * b[3]) * (1 - part(age, 18, 26));
            if (size < 0.006F) continue;
            float x = (b[0] * 2 - 1) * (g.w + g.p), away = (0.35F + 1.3F * b[1]) * power * Flow.out(k);
            ps.pushPose();
            ps.translate(x * (1 + 0.25F * k), size + 4 * k * (1 - k) * (0.3F + 0.8F * b[4]) * power, -g.d + 0.35F + Math.min(away, s.room.front() + g.d - 0.5F));
            ps.mulPose(Axis.YP.rotation(b[5] * 6 + k * 5));
            ps.mulPose(Axis.XP.rotation(k * 7 * b[0]));
            Parts.cube(ps, vc, Tex.HERE, size, s.light, 0xF0ECE4);
            ps.popPose();
        }
    }

    /** Sand that runs off it while it comes up, a crumb for each bolt, and with the last bolt a nut that has sat there for ages: it hops, rolls and lies down. */
    private static void falls(PoseStack ps, VertexConsumer vc, Set s, Gate g, float t) {
        float over = g.top();
        for (int i = 0; i < (s.few ? 8 : 22); i++) {
            float[] b = BITS[(i * 3 + 1) % BITS.length];
            float when = i < 14 ? 8 + 22 * b[0] : BOLT[(i - 14) % 4] + b[0], up = Math.min(1, state(when).up), from = Math.max(0.2F, over * up - 0.3F), age = t - when;
            if (age <= 0 || age > 14) continue;
            float y = from - 0.028F * age * age;
            if (y < 0) continue;
            ps.pushPose();
            ps.translate((b[1] * 2 - 1) * (g.w + g.p), y, -g.d + 0.2F + 0.12F * b[2]);
            ps.mulPose(Axis.YP.rotation(age * b[3]));
            Parts.cube(ps, vc, Tex.HERE, 0.03F + 0.04F * b[4], s.light, 0xF0ECE4);
            ps.popPose();
        }
        float age = t - BOLT[3];
        if (age <= 0 || t > SINKS + 14) return;
        float y0 = g.h * 0.8F, falls = (float) Math.sqrt(y0 / 0.03F), k = age / falls, y = k < 1 ? y0 - 0.03F * age * age : hop(age, falls, falls + 7, 0.3F) + hop(age, falls + 7, falls + 11, 0.08F), roll = Flow.out(part(age, falls * 0.6F, falls + 24));
        ps.pushPose();
        ps.translate(0.35F + 0.55F * roll, y + 0.05F, -g.d + 0.3F + Math.min(0.9F, s.room.front() + g.d - 0.6F) * roll);
        ps.mulPose(Axis.YP.rotationDegrees(200 * roll));
        ps.mulPose(Axis.XP.rotationDegrees(age < falls + 11 ? age * 30 : (falls + 11) * 30));
        Parts.box(ps, vc, Tex.GOLD, -0.09F, -0.05F, -0.09F, 0.09F, 0.05F, 0.09F, s.light, 0xFFFFFF);
        ps.popPose();
    }

    /** What is left of it goes up as code. */
    private static void rises(PoseStack ps, VertexConsumer vc, Set s, Gate g, float age) {
        if (age <= 0) return;
        for (int i = 0; i < (s.few ? 12 : 40); i++) {
            float[] b = BITS[i];
            float k = (age - 14 * b[0]) / (13 + 6 * b[1]);
            if (k <= 0 || k >= 1) continue;
            float y = 0.15F + (0.6F + 2.1F * b[2]) * Flow.out(k), half = 0.11F * (1 - k * k);
            if (y > s.room.up() - 0.2F) continue;
            ps.pushPose();
            ps.translate((b[3] * 2 - 1) * (g.w + g.p), y, -g.d - g.deep * b[4] + 0.1F);
            Parts.upright(ps.last(), vc, Parts.GLYPH + Math.floorMod(i * 5 + (int) (age * 0.3F), Parts.GLYPHS), half, half, Parts.BRIGHT, 0xFF000000 | (i % 4 == 0 ? 0xFFF6D8 : i % 4 == 1 ? GREEN : GOLD));
            ps.popPose();
        }
    }

    // ---- dust -------------------------------------------------------------------------------------------

    @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
        float t = s.t;
        Gate g = gate(s.room);
        for (int i = 0; i < 3; i++) dust(ps, vc, s, g, t - new float[] {7, 15, SEAT}[i], i == 2 ? 22 : 9, i == 2 ? 1 : 0.5F, 0xCDBFA4);
        dust(ps, vc, s, g, t - AGAIN, 6, 0.35F, 0xCDBFA4);
        dust(ps, vc, s, g, t - SHUT, 24, 1.25F, 0xE6D6B4);
        dust(ps, vc, s, g, t - SINKS - 17, 14, 0.7F, 0xCDBFA4);
        puffs(ps, vc, s, WALK, THERE, paces(-g.begins()), g.begins(), -g.begins());
        breath(ps, vc, s, g, t - OPENS - 1, 10, 0.5F);
        breath(ps, vc, s, g, t - GIVES - 4, 26, 1);
        // Gold dust hangs in the light.
        float there = during(t, GIVES + 4, SHUT + 2, 8);
        if (there > 0) for (int i = 0; i < (s.few ? 6 : 20); i++) {
            float[] b = BITS[i + 20];
            float drift = (t * (0.006F + 0.01F * b[0]) + b[1]) % 1, a = there * Mth.sin(drift * Mth.PI) * (0.6F + 0.4F * Mth.sin(t * 0.5F + i));
            puff(ps, vc, Tex.GLINT, 0, (b[2] * 2 - 1) * g.w * (0.9F + 0.5F * drift), 0.3F + (g.h - 0.6F) * b[3] + 0.3F * drift, -g.d + 0.1F + 1.7F * drift, 0.035F + 0.03F * b[4], Parts.BRIGHT, Flow.argb(a, 0xFFEFC0));
        }
    }

    private static void dust(PoseStack ps, VertexConsumer vc, Set s, Gate g, float age, int n, float power, int rgb) {
        if (age <= 0) return;
        for (int i = 0; i < (s.few ? n / 3 : n); i++) {
            float[] b = BITS[(i * 7 + 3) % BITS.length];
            float k = age / (12 + 9 * b[0]);
            if (k >= 1) continue;
            float x = (i + 0.5F) / n * 2 - 1, away = (0.15F + 1.1F * b[1]) * power * Flow.out(k);
            puff(ps, vc, Tex.PUFF, k, x * (g.w + g.p + 0.7F * power * Flow.out(k)), 0.12F + 0.5F * b[2] * k * power, -g.d + 0.3F + Math.min(away, s.room.front() + g.d - 0.4F), 0.13F + 0.14F * b[3], s.light, 225 << 24 | rgb);
        }
    }

    /** Dust from under each foot. */
    private static void puffs(PoseStack ps, VertexConsumer vc, Set s, float from, float to, int n, float start, float way) {
        for (int i = 1; i <= n; i++) {
            float age = s.t - lands(i, from, to, n);
            for (int j = 0; j < (s.few ? 3 : 8) && age > 0; j++) {
                float[] b = BITS[(i * 9 + j) % BITS.length];
                float k = age / (11 + 7 * b[0]), a = j * Mth.TWO_PI / 8 + b[1], r = 0.12F + (0.3F + 0.4F * b[2]) * Flow.out(k);
                if (k < 1) puff(ps, vc, Tex.PUFF, k, (i % 2 == 1 ? -0.12F : 0.12F) * Math.signum(way) + Mth.sin(a) * r, 0.07F + 0.12F * k, start + way * i / n + Mth.cos(a) * r, 0.08F + 0.07F * b[3], s.light, 210 << 24 | 0xE6D6B4);
            }
        }
    }

    /** The air of the vault, cold and golden: it rolls out over the ground. */
    private static void breath(PoseStack ps, VertexConsumer vc, Set s, Gate g, float age, int n, float power) {
        if (age <= 0) return;
        for (int i = 0; i < (s.few ? n / 3 : n); i++) {
            float[] b = BITS[(i * 5 + 11) % BITS.length];
            float k = (age - 12 * b[4] * power) / (18 + 12 * b[0]);
            if (k <= 0 || k >= 1) continue;
            float away = Math.min((0.6F + 2.2F * b[1]) * power * Flow.out(k), s.room.front() + g.d - 0.4F);
            puff(ps, vc, Tex.PUFF, k, (b[2] * 2 - 1) * g.w * (0.5F * power + away * 0.4F), 0.1F + 0.3F * b[3] * k, -g.d + 0.1F + away, 0.12F + 0.14F * b[5], Parts.lit(s.light, 12), 190 << 24 | (i % 2 == 0 ? 0xFFEFC8 : 0xF4DDA8));
        }
    }

    private static void puff(PoseStack ps, VertexConsumer vc, Tex tex, float life, float x, float y, float z, float half, int light, int argb) {
        ps.pushPose();
        ps.translate(x, y, z);
        Parts.sprite(ps, vc, tex, life, half, light, argb);
        ps.popPose();
    }

    // ---- light --------------------------------------------------------------------------------------------

    @Override float lamp(float t, Room room, Vector3f at) {
        Gate g = gate(room);
        State q = state(t);
        at.set(0, 1.5F, -g.d + 0.7F);
        return (3 * part(t, 0, 7) + 2 * Flow.clamp(q.lamps) + 9 * Math.min(1, q.free * 1.3F + (q.angle > 0.5F ? 0.25F : 0))) * (1 - ease(t, SINKS, before + after - 4)) + 5 * part(t, SHUT, SHUT + 4) * (1 - ease(t, before + 4, before + 24));
    }

    /** Something has just happened: 1 at that moment, then less. */
    private static float after(float t, float at, float calm) { return t < at ? 0 : (float) Math.exp(-(t - at) * calm); }

    @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
        float t = s.t;
        Gate g = gate(s.room);
        State q = state(t);
        glows(ps, vc, g, q, s.room.front(), unit, strength, after(t, YES, 0.25F), after(t, OPENS, 0.2F) + after(t, GIVES + 2, 0.08F), after(t, SHUT - 1, 0.35F));
        float slit = part(t, 0, 6) * (1 - part(t, SEAT - 4, SEAT + 4)) + 0.8F * part(t, SINKS + 10, SINKS + 18) * (1 - ease(t, SINKS + 20, before + after - 4));
        ps.pushPose();
        ps.translate(0, 0, -g.d - g.deep / 2);
        Glow.pool(ps, vc, 2.2F, 0xFFC04A, 0.45F * slit * strength);
        ps.popPose();
        // The last pixel of the face.
        if (t > THERE - 4 && t < THERE + 10) {
            ps.pushPose();
            ps.translate(0, 1.6F, s.doll.z + 0.2F);
            float k = after(t, THERE - 3, 0.3F);
            Glow.add(ps, vc, unit * 0.9F, 0xE8FFF0, 0.6F * k * strength);
            Glow.add(ps, vc, unit * 2.4F, unit * 0.08F, 0xE8FFF0, 0.7F * k * strength);
            ps.popPose();
        }
    }

    /** The same light on the floor, but added to it, so that it also shows in the sun: strips that get wider and weaker. */
    private static void beams(PoseStack ps, VertexConsumer vc, Gate g, State q, float front, float strength) {
        float open = Math.min(1, q.free * 1.4F), half = Math.max(0.03F, g.w * Math.min(1, q.free * 1.15F)), reach = Math.min(front + g.d, 2.2F + 2.8F * open), spread = 0.42F * Math.max(0.12F, q.free), z0 = -g.d + 0.05F;
        int n = 8;
        for (int i = 0; i < n; i++) {
            float a = reach * i / n, b = reach * (i + 1) / n, k = 1 - (i + 0.5F) / n, x = half + (a + b) / 2 * spread;
            // Straight steps, like everything else that is made of pixels.
            Glow.wall(ps, vc, -x, 0.05F, z0 + a, x, 0.05F, z0 + a, x, 0.05F, z0 + b, -x, 0.05F, z0 + b, 0.5F, 0.5F, -2, -2, 0xFFD488, (Glow.hot() ? 0.5F : 0.14F) * k * k * (0.35F + 0.65F * open) * strength);
        }
    }

    /** room: how much there is in front of the player. */
    private static void glows(PoseStack ps, VertexConsumer vc, Gate g, State q, float room, float unit, float strength, float yes, float burst, float slam) {
        if (q.up <= 0.01F) return;
        float low = -(g.top() + PX) * (1 - q.up), front = -g.d + 0.2F;
        ps.pushPose();
        ps.translate(q.x, low + g.h + g.l / 2, front);
        if ((q.led >> 16) > 0x60) Glow.add(ps, vc, unit * (0.32F + 0.8F * yes), q.led, (0.55F + 0.4F * yes) * strength);
        ps.popPose();
        if (q.lamps > 0.05F && g.p >= 0.5F) for (int side = -1; side <= 1; side += 2) {
            ps.pushPose();
            ps.translate(side * (g.w + g.p / 2), low + g.h - 0.62F, front + 0.1F);
            Glow.add(ps, vc, unit * 0.6F, 0xFFB850, 0.5F * q.lamps * strength);
            ps.popPose();
        }
        if (q.vein > 0.05F && q.angle < 1) {
            ps.pushPose();
            ps.translate(0, low + g.h / 2, front);
            Glow.add(ps, vc, unit * 0.9F, 0xFFC04A, 0.3F * q.vein * strength);
            ps.popPose();
        }
        if (q.angle > 0.3F) {
            // Only a hair of it at first, and that is the brightest.
            float gap = Math.max(0.03F, g.w * q.free), thin = 1 - Math.min(1, q.free * 3), deep = Mth.lerp(thin, g.light() + 0.02F, -g.d + 0.05F);
            // The wider it is open, the further back it shines: whoever stands in it is black against it.
            if (thin > 0) Glow.line(ps, vc, new Vector3f(0, 0.05F, deep), new Vector3f(0, g.h, deep), gap + 0.12F, LIGHT, 0.95F * thin * strength);
            // Flat on the wall of light. A card that turns to who looks would cut through it.
            Glow.wall(ps, vc, -g.w, 0.05F, g.light(), g.w, 0.05F, g.light(), g.w, g.h, g.light(), -g.w, g.h, g.light(), 0.5F, 0.5F, -2, -2, LIGHT, 0.4F * (1 - thin) * strength);
            ps.pushPose();
            ps.translate(0, g.h * 0.5F, deep);
            Glow.add(ps, vc, unit * (0.8F + 1.9F * Math.min(1, q.free * 1.4F)), unit * g.h * 0.75F, 0xFFD88A, (0.16F + 0.3F * q.free + 0.45F * Math.min(1, burst)) * strength);
            ps.popPose();
            ps.pushPose();
            ps.translate(0, 0, -g.d + 0.9F);
            Glow.pool(ps, vc, 1 + 1.9F * Math.min(1, q.free * 1.4F), 0xFFD88A, (0.2F + 0.35F * q.free) * strength);
            ps.popPose();
            beams(ps, vc, g, q, room, strength);
        }
        if (slam > 0.02F && slam < 1) {
            ps.pushPose();
            ps.translate(0, g.h * 0.5F, -g.d + 0.3F);
            Glow.line(ps, vc, new Vector3f(0, -g.h * 0.5F, 0), new Vector3f(0, g.h * 0.5F, 0), 0.05F + 0.5F * slam, LIGHT, slam * strength);
            Glow.add(ps, vc, unit * 3.4F, unit * 0.16F, 0xFFF0CC, 0.6F * slam * strength);
            ps.popPose();
        }
    }

    @Override boolean rays() { return true; }

    private static final Vector3f FROM = new Vector3f(), TO = new Vector3f();

    @Override void rays(PoseStack ps, VertexConsumer vc, Set s, float strength) { fan(ps, vc, s, gate(s.room), state(s.t), strength); }

    /** The fan of light out of the opening: some long shafts, that swing a little. It is only as wide as the leaves let it. */
    private static void fan(PoseStack ps, VertexConsumer vc, Set s, Gate g, State q, float strength) {
        if (q.angle < 0.5F) return;
        int n = s.few ? 4 : 9;
        float gap = g.w * Math.min(1, q.free * 1.2F), power = (0.3F + 0.7F * Math.min(1, q.free * 1.6F)) * strength, reach = Math.min(3.4F, s.room.front() + g.d - 0.1F) * (0.45F + 0.55F * Math.min(1, q.free * 1.5F));
        for (int i = 0; i < n; i++) {
            float[] b = BITS[i * 3 + 2];
            float a = n == 1 ? 0 : i * 2F / (n - 1) - 1, y = g.h * (0.35F + 0.6F * b[0]), swing = 0.1F * Mth.sin(s.t * 0.06F + i * 1.7F);
            FROM.set(a * gap * 0.85F, y, -g.d - 0.05F);
            // Not through the leaves, and not through a wall.
            TO.set(Mth.clamp(a * (gap * 0.85F + reach * 0.09F) + swing, 0.1F - Math.max(0.3F, s.room.right()), Math.max(0.3F, s.room.left()) - 0.1F), Math.max(0.05F, Math.min(s.room.up() - 0.1F, y + (b[1] - 0.6F) * reach * 0.8F)), -g.d + reach * (0.7F + 0.3F * b[2]));
            float strong = (Glow.tint ? 0.3F : 0.24F) * power * (0.7F + 0.6F * b[3]);
            Glow.shaft(ps, vc, FROM, TO, 0.05F + 0.09F * b[4], 0.12F + 0.26F * b[5], Glow.tint ? 0xFFDC90 : 0xFFEFC4, Glow.tint ? 0xFFB850 : 0xFFC868, strong, 0, 7, s.t * 0.05F);
        }
    }

    // ---- the camera ---------------------------------------------------------------------------------------

    @Override float far() { return 5; }

    @Override float wide() { return 6; }

    @Override int stay() { return 34; }

    @Override void camera(float t, Room room, Cam c) {
        Gate g = gate(room);
        // First the whole gate, then close to the lock, back when it opens, and down to whoever comes.
        float gate = ease(t, 0, 16) * (1 - ease(t, WALK - 2, THERE - 8)), lock = ease(t, WAKE - 2, NOTCH[0] + 4) * (1 - ease(t, OPENS + 4, GIVES + 12)), tall = g.h / 3.5F;
        c.y = 0.62F * tall * gate + 0.12F * lock - 0.22F * during(t, WALK + 8, FLICK + 2, 22);
        c.z = -0.45F * g.d * gate;
        c.near = 1 + 0.2F * tall * gate - 0.36F * lock - 0.2F * during(t, WALK + 6, FLICK + 1, 26) + 0.12F * during(t, FLICK - 2, before + 2, 6);
        float hit = 0.11F * (after(t, SEAT, 0.35F) - after(t, before + 2, 9));
        c.shake = 0.025F * part(t, 2, 6) * (1 - part(t, SEAT, SEAT + 2)) + Math.max(0, hit) + 0.04F * after(t, KNOCK, 0.6F) + 0.06F * after(t, AGAIN, 0.6F) + 0.02F * during(t, OPENS + 4, GIVES + 2, 3)
                + 0.012F * during(t, GIVES, WIDE, 6) + 0.14F * after(t, SHUT, 0.38F) * (1 - part(t, before - 2, before + 4));
        for (int i = 0; i < 4; i++) c.shake += (0.02F + 0.014F * i) * after(t, BOLT[i], 0.7F);
        int n = paces(-g.begins());
        for (int i = 1; i <= n; i++) c.shake += (0.016F + 0.006F * i) * after(t, lands(i, WALK, THERE, n), 0.45F) * (1 - part(t, before - 2, before + 4));
        if (t > before + 6) c.rest();
    }

    // ---- the sound -----------------------------------------------------------------------------------------

    /** The steps climb up a scale, and the last one is the chime. */
    private static final float[] SCALE = {0.6F, 0.71F, 0.8F, 0.9F, 1.06F};

    @Override void sound(int t, Room room, Noise.At at) {
        if (t == 1) at.play(SoundEvents.DEEPSLATE_BREAK, 0.8F, 0.5F);
        if (t == 6 || t == 14) { at.play(SoundEvents.PISTON_EXTEND, 0.8F, 0.5F); at.play(SoundEvents.GRINDSTONE_USE, 0.5F, 0.5F); }
        if (t == 22) at.play(SoundEvents.PISTON_EXTEND, 0.9F, 0.55F);
        if (t == SEAT) { at.play(SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.8F, 0.6F); at.play(SoundEvents.ANVIL_LAND, 0.4F, 0.5F); }
        if (t == KNOCK) at.play(SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.4F, 0.6F);
        if (t == AGAIN) at.play(SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, 0.55F, 0.55F);
        if (t == WAKE) at.play(SoundEvents.NOTE_BLOCK_BIT, 0.6F, 0.6F);
        if (t == YES) { at.play(SoundEvents.NOTE_BLOCK_CHIME, 0.8F, 1.5F); at.play(SoundEvents.VAULT_ACTIVATE, 1, 0.9F); }
        for (int i = 0; i < 4; i++) {
            if (t == Mth.ceil(NOTCH[i])) at.play(SoundEvents.VAULT_INSERT_ITEM, 0.9F, 0.6F + 0.1F * i);
            if (t == Mth.ceil(BOLT[i])) { at.play(SoundEvents.IRON_DOOR_OPEN, 0.5F + 0.12F * i, 0.6F + 0.05F * i); at.play(SoundEvents.HEAVY_CORE_PLACE, 0.8F, 0.6F); }
        }
        if (t == Mth.ceil(BOLT[3]) + 12) at.play(SoundEvents.CHAIN_PLACE, 0.5F, 1.7F);
        if (t == OPENS) { at.play(SoundEvents.VAULT_OPEN_SHUTTER, 1, 0.6F); at.play(SoundEvents.BEACON_ACTIVATE, 0.5F, 0.7F); }
        if (t == OPENS + 6 || t == OPENS + 11) at.play(SoundEvents.GRINDSTONE_USE, 0.35F, 0.5F);
        if (t == GIVES) { at.play(SoundEvents.IRON_DOOR_OPEN, 0.9F, 0.5F); at.play(SoundEvents.BEACON_POWER_SELECT, 0.6F, 0.6F); }
        if (t == GIVES + 14) at.play(SoundEvents.PISTON_CONTRACT, 0.6F, 0.5F);
        if (t == CODE) at.play(SoundEvents.BEACON_AMBIENT, 0.8F, 0.6F);
        if (t >= CODE && t < CODE + 14 && t % 2 == 0) at.play(SoundEvents.NOTE_BLOCK_BIT, 0.25F, new float[] {0.7F, 1.05F, 0.84F, 1.41F, 1.19F}[t * 7 % 5]);
        int n = paces(-gate(room).begins()), done = foot(t, n);
        if (done > foot(t - 1, n)) {
            at.play(SoundEvents.HEAVY_CORE_STEP, 1, 0.6F);
            at.play(SoundEvents.NOTE_BLOCK_CHIME, 0.5F, SCALE[Math.min(SCALE.length - 1, done - 1 + SCALE.length - n)]);
        }
        if (t == THERE - 2) at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1, 1.4F);
        if (t == FLICK) at.play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, 1.3F);
        if (t == SHUT) { at.play(SoundEvents.IRON_DOOR_CLOSE, 1, 0.5F); at.play(SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.8F, 0.7F); }
        if (t == SHUT + 4) at.play(SoundEvents.VAULT_CLOSE_SHUTTER, 1, 0.8F);
        if (t == SINKS) at.play(SoundEvents.GRINDSTONE_USE, 0.5F, 0.5F);
        if (t == SINKS + 18) { at.play(SoundEvents.DEEPSLATE_PLACE, 0.8F, 0.5F); at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.5F, 1.8F); }
    }

    /** How many feet have come down. */
    private static int foot(int t, int n) {
        return Mth.clamp(Mth.floor(paced(t, WALK, THERE, n) + 0.5F), 0, n);
    }

    // ---- the way out ----------------------------------------------------------------------------------------

    /** The gate knows them: it bursts up and is open at once. No hurry: they turn, one hand goes up without a look back, with every step more of them is code, and the leaves fall shut. */
    private final class Back extends Exit {
        private static final int UP = 9, OPEN = 12, TURN = 16, GOES = 25, INSIDE = 64, SHUT = 75;

        Back() { super(SceneVault.this, 75, 30); }

        private static State now(float t) {
            State q = new State();
            q.up = Flow.in(part(t, 3, UP)) + 0.02F * wobble(t, UP, 1.6F, 0.4F) * (t < UP ? 0 : 1);
            q.lock = 180 * Flow.pop(part(t, UP, OPEN + 1)) * (1 - Flow.pop(part(t, SHUT + 1, SHUT + 8)));
            for (int i = 0; i < 4; i++) q.bolt[i] = snap(t, OPEN - 2, 2) * (1 - ease(t, SHUT + 1 + i, SHUT + 3 + i));
            q.angle = 100 * Flow.pop(part(t, OPEN, OPEN + 8)) * (1 - Flow.in(part(t, SHUT - 7, SHUT))) + (t < SHUT ? 0 : 3.5F * Math.abs(Mth.sin((t - SHUT) * 1.1F)) * (float) Math.exp(-(t - SHUT) * 0.5F));
            q.vein = part(t, UP - 2, UP + 2) * (1 - ease(t, SHUT + 2, SHUT + 10));
            q.lamps = Flow.clamp(part(t, UP, UP + 2)) * (1 - ease(t, SHUT + 2, SHUT + 9));
            q.led = Parts.mix(Parts.mix(0x301010, GOLD, part(t, UP - 1, UP)), 0xFF3A2A, part(t, SHUT + 7, SHUT + 8));
            q.z = 0.05F * wobble(t, SHUT, 1.5F, 0.4F);
            q.up *= 1 - Flow.in(part(t, SHUT + 11, SHUT + 24));
            q.frees();
            return q;
        }

        @Override float far() { return 5; }

        @Override float wide() { return 6; }

        @Override void figure(float t, Room room, Doll d) {
            Gate g = gate(room);
            float length = -g.begins();
            int n = paces(length);
            float turned = ease(t, TURN, GOES), s = paced(t, GOES, INSIDE, n), walks = during(t, GOES - 3, INSIDE + 2, 7), wave = during(t, GOES + 9, INSIDE - 6, 8);
            // The blow under the feet, and a look over the shoulder.
            float jolt = hop(t, UP, UP + 5, 0.1F);
            struts(d, s, walks);
            d.z = walk(d, s, n, length, 6) - length;
            d.x = -d.x;
            d.yaw += 180 * turned;
            d.y += jolt ;
            d.squash(0.1F * wobble(t, UP + 5, 1.4F, 0.45F) * (1 - ease(t, TURN, GOES)));
            // The chin goes down first, then the shoulders turn, and the head is the last to leave.
            d.st.headPitch = 13 * during(t, UP + 1, INSIDE, 5);
            d.st.headYaw = -46 * during(t, TURN, GOES + 3, 5) + 4 * during(t, UP + 1, TURN + 2, 3);
            d.st.rightSwing *= 1 - wave;
            d.st.lift += 118 * wave + 14 * during(t, UP, TURN, 3);
            d.st.leftOut += 14 * during(t, UP, TURN, 3);
            d.lit = 9 * part(t, OPEN, GOES);
            d.gone = t >= before - 0.6F;
            float left = 1 - made(s, n);
            if (left < 1) d.motion = (c, p) -> {
                coded(c, p, t, left);
                // In the end the code flies up and is light.
                float at = INSIDE + 1 + 4 * c.r1 + 2.5F * (1 - c.rise), up = part(t, at, at + 4);
                if (up <= 0) return;
                p.dy = -13 * up * up;
                p.size = 1 - up;
                p.tint = c.r3 < 0.5F ? GREEN : GOLD;
                p.glow = 0.55F;
            };
        }

        @Override void cut(PoseStack ps, Set s) { if (s.t > GOES + 4) held(ps, gate(s.room), true); }

        @Override void ground(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            Gate g = gate(s.room);
            slit(ps, vc, g, part(t, 0, 3), t < SHUT + 11 ? 1 - 0.55F * part(t, UP, UP + 4) : 0.45F + 0.55F * part(t, SHUT + 14, SHUT + 20) - ease(t, SHUT + 21, before + after - 1), s.light);
            spill(ps, vc, s, g, now(t), 1 - part(t, INSIDE + 3, INSIDE + 8));
            treads(ps, vc, s, GOES, INSIDE, paces(-g.begins()), 0, g.begins());
            if (!s.doll.gone) Ground.shadow(ps, vc, s.doll.x, s.doll.z, 0.36F, 0.3F, s.doll.y, s.light);
        }

        @Override void solid(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            Gate g = gate(s.room);
            door(ps, vc, s, g, now(t));
            slabs(ps, vc, s, g, Flow.pop(part(t, 3, 7)) * (1 - ease(t, SHUT + 20, before + after - 1)), t < UP ? 0 : 0.05F * wobble(t, UP, 1.5F, 0.4F) + 0.05F * wobble(t, SHUT, 1.5F, 0.4F));
            crumbs(ps, vc, s, g, t - UP + 2, 14, 1.2F);
            crumbs(ps, vc, s, g, t - SHUT, 12, 1);
            rises(ps, vc, s, g, t - SHUT - 10);
            int n = paces(-g.begins());
            stones(ps, vc, s, paced(t, GOES, INSIDE, n) / n, part(t, INSIDE, INSIDE + 7));
        }

        @Override void soft(PoseStack ps, VertexConsumer vc, Set s) {
            float t = s.t;
            Gate g = gate(s.room);
            dust(ps, vc, s, g, t - UP + 2, 22, 1.1F, 0xCDBFA4);
            breath(ps, vc, s, g, t - OPEN - 1, 20, 0.9F);
            puffs(ps, vc, s, GOES, INSIDE, paces(-g.begins()), 0, g.begins());
            dust(ps, vc, s, g, t - SHUT, 20, 1, 0xE6D6B4);
        }

        @Override void shine(PoseStack ps, VertexConsumer vc, Set s, float unit, float strength) {
            float t = s.t;
            glows(ps, vc, gate(s.room), now(t), s.room.front(), unit, strength, after(t, UP, 0.25F), after(t, OPEN + 1, 0.12F), after(t, SHUT - 1, 0.3F));
        }

        @Override boolean rays() { return true; }

        @Override void rays(PoseStack ps, VertexConsumer vc, Set s, float strength) { fan(ps, vc, s, gate(s.room), now(s.t), strength); }

        @Override float lamp(float t, Room room, Vector3f at) {
            at.set(0, 1.5F, -gate(room).d + 0.7F);
            State q = now(t);
            return (4 + 8 * Math.min(1, q.free * 1.4F)) * ease(t, 2, UP + 4) * (1 - ease(t, SHUT + 6, before + after - 2));
        }

        @Override void camera(float t, Room room, Cam c) {
            Gate g = gate(room);
            float gate = ease(t, 4, 18), tall = g.h / 3.5F;
            c.y = 0.45F * tall * gate;
            c.z = -0.4F * g.d * gate;
            c.near = 1 + 0.16F * tall * gate - 0.22F * ease(t, GOES, SHUT);
            int n = paces(-g.begins());
            for (int i = 1; i <= n; i++) c.shake += 0.02F * after(t, lands(i, GOES, INSIDE, n), 0.45F);
            c.shake += 0.12F * after(t, UP, 0.35F) + 0.05F * after(t, OPEN + 6, 0.5F) + 0.13F * after(t, SHUT, 0.35F);
        }

        @Override void sound(int t, Room room, Noise.At at) {
            if (t == 2) at.play(SoundEvents.PISTON_EXTEND, 0.9F, 0.6F);
            if (t == UP) { at.play(SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.7F, 0.7F); at.play(SoundEvents.NOTE_BLOCK_CHIME, 0.7F, 1.5F); }
            if (t == OPEN) { at.play(SoundEvents.VAULT_OPEN_SHUTTER, 1, 0.8F); at.play(SoundEvents.IRON_DOOR_OPEN, 0.8F, 0.6F); }
            if (t == OPEN + 5) at.play(SoundEvents.BEACON_POWER_SELECT, 0.4F, 0.8F);
            int n = paces(-gate(room).begins()), done = Mth.floor(paced(t, GOES, INSIDE, n) + 0.5F);
            if (t <= INSIDE && done > Mth.floor(paced(t - 1, GOES, INSIDE, n) + 0.5F)) {
                at.play(SoundEvents.HEAVY_CORE_STEP, 1, 0.6F);
                at.play(SoundEvents.NOTE_BLOCK_CHIME, 0.45F, SCALE[Math.max(0, SCALE.length - 1 - done)]);
            }
            if (t == INSIDE + 3) at.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 1.6F);
            if (t == SHUT) { at.play(SoundEvents.IRON_DOOR_CLOSE, 1, 0.5F); at.play(SoundEvents.ANVIL_LAND, 0.3F, 0.6F); }
            if (t == SHUT + 4) at.play(SoundEvents.VAULT_CLOSE_SHUTTER, 1, 0.8F);
        }
    }

    // ---- the picture in the shop ----------------------------------------------------------------------------

    @Override void icon(PoseStack ps, VertexConsumer vc, float t) {
        float a = Math.max(0, t), open = t < 0 ? 0.55F : 0.5F + 0.12F * Mth.sin(a * 0.09F);
        ps.pushPose();
        ps.mulPose(Axis.XP.rotationDegrees(8));
        ps.mulPose(Axis.YP.rotationDegrees(-16));
        ps.translate(0, -0.44F, 0);
        for (int side = -1; side <= 1; side += 2) {
            at(ps, vc, side, Tex.IRON, 0.31F, 0, -0.1F, 0.42F, 0.82F, 0.1F, Parts.BRIGHT, PLATE);
            at(ps, vc, side, Tex.GOLD, 0.3F, 0, 0.1F, 0.33F, 0.8F, 0.115F, Parts.BRIGHT, 0xFFFFFF);
            ps.pushPose();
            ps.translate(side * 0.31F, 0, 0.02F);
            ps.mulPose(Axis.YP.rotationDegrees(side * 90 * open));
            at(ps, vc, -side, Tex.IRON, 0, 0.02F, -0.04F, 0.31F, 0.78F, 0, Parts.BRIGHT, PLATE);
            at(ps, vc, -side, Tex.GOLD, 0.05F, 0.36F, 0, 0.31F, 0.4F, 0.02F, Parts.BRIGHT, 0xFFFFFF);
            at(ps, vc, -side, Tex.GOLD, 0.21F, 0.28F, 0.01F, 0.31F, 0.48F, 0.05F, Parts.BRIGHT, 0xFFFFFF);
            ps.popPose();
        }
        at(ps, vc, 1, Tex.IRON, -0.42F, 0.78F, -0.1F, 0.42F, 0.9F, 0.1F, Parts.BRIGHT, PLATE);
        at(ps, vc, 1, Tex.PLAIN, -0.08F, 0.82F, 0.1F, 0.08F, 0.87F, 0.13F, Parts.BRIGHT, GREEN);
        Parts.airy = true;
        at(ps, vc, 1, Tex.PLAIN, -0.31F, 0, -0.1F, 0.31F, 0.78F, -0.08F, Parts.BRIGHT, 0xFFF0C4);
        Parts.airy = false;
        ps.popPose();
    }
}
