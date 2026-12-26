package dev.skm4.portal.client;

import static dev.skm4.portal.client.Pose.Ch.*;

import dev.skm4.portal.Theme;
import java.util.ArrayList;
import java.util.List;

/**
 * What the figure does in each scene, worked out once before it starts: key moments first, then springs, so that arms, head and trunk arrive late and swing out.
 * Nothing in here needs the game to run, see src/lab.
 */
final class Act {
    static final int RATE = 120;

    /** Something that happens at a moment: a sound, dust, a knock against the camera. See Fx. */
    record Cue(float t, String what) {}

    final Theme theme;
    /** back: when the view starts to go back to the eyes. end: when it is there. free: from when on the whole figure is out of the portal. */
    float back, end, free;
    final List<Cue> cues = new ArrayList<>();
    private final float[][] target = new float[Pose.N][], baked = new float[Pose.N][];
    private int n;
    private float[] low;

    /** When the figure comes through in a short scene. */
    static final float BRIEF_OUT = 0.1F;

    private Act(Theme theme) { this.theme = theme; }

    // ---- key moments ----

    /**
     * "0:1 0.5:2i 1:0": value 1 at first, after half a second 2, then 0. The letter says how it gets there:
     * none: soft start and end, l: evenly, i: faster and faster, o: slower and slower, s: at once, b: a little too far and back.
     */
    private void key(Pose.Ch c, String keys) {
        float[] a = target[c.ordinal()] = new float[n];
        float t0 = 0, v0 = 0;
        boolean first = true;
        int i = 0;
        for (String k : keys.trim().split("\\s+")) {
            int at = k.indexOf(':');
            char how = k.charAt(k.length() - 1);
            boolean letter = Character.isLetter(how);
            float t1 = Float.parseFloat(k.substring(0, at)), v1 = Float.parseFloat(k.substring(at + 1, letter ? k.length() - 1 : k.length()));
            if (first) { v0 = v1; first = false; }
            for (; i < n && i <= t1 * RATE; i++) {
                float x = t1 <= t0 ? 1 : Math.max(0, Math.min(1, ((float) i / RATE - t0) / (t1 - t0)));
                float e = switch (letter ? how : ' ') {
                    case 'l' -> x;
                    case 'i' -> x * x;
                    case 'o' -> 1 - (1 - x) * (1 - x);
                    case 's' -> x >= 1 ? 1 : 0;
                    case 'b' -> 1 + 2.7F * (x - 1) * (x - 1) * (x - 1) + 1.7F * (x - 1) * (x - 1);
                    default -> x * x * (3 - 2 * x);
                };
                a[i] = v0 + (v1 - v0) * e;
            }
            t0 = t1;
            v0 = v1;
        }
        for (; i < n; i++) a[i] = v0;
    }

    /** Swings on top of the keys: from a to b, so many times a second. */
    private void swing(Pose.Ch c, float a, float b, float size, float often, float phase) {
        float[] v = target[c.ordinal()] == null ? target[c.ordinal()] = new float[n] : target[c.ordinal()];
        for (int i = 0; i < n; i++) {
            float t = (float) i / RATE;
            if (t < a || t > b) continue;
            float fade = Math.min(1, Math.min(t - a, b - t) / 0.12F);
            v[i] += size * fade * (float) Math.sin((t - a) * often * 2 * Math.PI + phase);
        }
    }

    private void cue(float t, String what) { cues.add(new Cue(t, what)); }

    // ---- springs ----

    /** How stiff and how damped each number follows its key moments. 0: exactly. */
    private static float[] spring(Pose.Ch c) {
        return switch (c) {
            case F, S, U, PITCH, ROLL, SPIN, BULGE -> null;
            case YAW -> new float[] {26, 0.75F};
            case TALL -> new float[] {38, 0.42F};
            case LONG -> new float[] {42, 0.5F};
            case BX, BY, BZ -> new float[] {30, 0.62F};
            case HX, HY, HZ -> new float[] {27, 0.55F};
            case RX, RY, RZ, LX, LY, LZ -> new float[] {24, 0.42F};
            case RLX, RLZ, LLX, LLZ -> new float[] {40, 0.7F};
        };
    }

    private void bake() {
        float[] up = target[U.ordinal()];
        for (Pose.Ch c : Pose.Ch.values()) {
            int o = c.ordinal();
            if (target[o] == null) target[o] = new float[n];
            if ((c == TALL || c == LONG) && target[o][0] == 0) java.util.Arrays.fill(target[o], 1);
            float[] s = spring(c), in = target[o], out = baked[o] = new float[n];
            if (s == null) { System.arraycopy(in, 0, out, 0, n); continue; }
            float x = in[0], v = 0, dt = 1F / RATE;
            for (int i = 0; i < n; i++) {
                // Arms fly up when the figure drops and are pressed down when it goes up.
                float wind = 0;
                if (up != null && i > 0 && (c == RZ || c == LZ)) wind = Math.max(-0.2F, Math.min(1.1F, -(up[i] - up[i - 1]) * RATE * 0.16F)) * (c == RZ ? 1 : -1);
                v += (s[0] * s[0] * (in[i] + wind - x) - 2 * s[1] * s[0] * v) * dt;
                x += v * dt;
                out[i] = x;
            }
        }
        // Whatever the springs do, the figure stands still at the end, exactly where the player is.
        for (Pose.Ch c : Pose.Ch.values()) {
            float rest = c == TALL || c == LONG ? 1 : c == PITCH || c == ROLL || c == SPIN ? Math.round(baked[c.ordinal()][n - 1] / 360) * 360 : c == F ? baked[c.ordinal()][n - 1] : 0;
            for (int i = (int) (back * RATE); i < n; i++) {
                float k = Math.min(1, (i - back * RATE) / ((end - back) * RATE * 0.7F));
                baked[c.ordinal()][i] += (rest - baked[c.ordinal()][i]) * k * k * (3 - 2 * k);
            }
        }
        low = new float[n];
        Pose p = new Pose();
        for (int i = 0; i < n; i++) { for (int c = 0; c < Pose.N; c++) p.v[c] = baked[c][i]; low[i] = p.lowest(); }
        cues.sort((a, b) -> Float.compare(a.t, b.t));
    }

    /** The pose at a moment. Its U is then the height of the feet's level above the floor, and no longer that of the lowest point. */
    Pose at(float t) {
        float x = Math.max(0, Math.min(n - 1.001F, t * RATE));
        int i = (int) x;
        float k = x - i;
        Pose p = new Pose();
        for (int c = 0; c < Pose.N; c++) p.v[c] = baked[c][i] + (baked[c][i + 1] - baked[c][i]) * k;
        p.v[U.ordinal()] -= low[i] + (low[i + 1] - low[i]) * k;
        return p;
    }

    // ---- the scenes ----

    /** reach: from the portal to where the player stands. high: how high the opening above is, for those who fall. side: 1 if the camera stands to the figure's left, else -1. */
    static Act of(Theme theme, float reach, float high, int side, boolean brief) {
        Act a = new Act(theme);
        float[] times = switch (theme) { case NETHER -> new float[] {3.35F, 4.2F}; case END, DROP -> new float[] {3.3F, 4.15F}; case OTHER -> new float[] {2.45F, 3.25F}; default -> new float[] {3.5F, 4.35F}; };
        if (brief) times = theme.falls() ? new float[] {1.05F, 1.6F} : new float[] {0.95F, 1.5F};
        a.back = times[0];
        a.end = times[1];
        a.n = (int) (a.end * RATE) + 2;
        if (brief) {
            switch (theme) {
                case END, DROP -> a.briefFall(high, side);
                case ELYTHIA -> a.briefFloat(reach, side);
                case THORAXIS -> a.briefTurn(reach, side);
                case CAVARYN -> a.briefRoll(reach, side);
                case DEEP -> a.briefSwim(reach, side);
                default -> a.briefLeap(reach, side);
            }
        } else switch (theme) {
            case NETHER -> a.nether(reach, side);
            case END, DROP -> a.fall(high, side);
            case ELYTHIA -> a.asleep(reach, side);
            case THORAXIS -> a.wrongWayUp(reach, side);
            case CAVARYN -> a.cork(reach, side);
            case DEEP -> a.washedOut(reach, side);
            case OTHER -> a.careful(reach, side);
        }
        a.bake();
        return a;
    }

    private static String f(float v) { return String.format(java.util.Locale.ROOT, "%.3f", v); }

    // The short ones, for everybody who has been here before: the same way of coming out, but by now they know how it is done.

    /** The landing of all short scenes: deep into it, a touch too high, and still. */
    private void landing(float t) {
        key(TALL, "0:1.18 " + f(t - 0.02F) + ":1.12 " + f(t) + ":0.66s " + f(t + 0.09F) + ":0.74 " + f(t + 0.2F) + ":1.05 " + f(t + 0.32F) + ":1");
        key(BX, "0:0.1 " + f(t - 0.02F) + ":0.05 " + f(t) + ":0.5s " + f(t + 0.12F) + ":0.35 " + f(t + 0.28F) + ":0");
    }

    /** A long jump out of the portal, one arm in front. */
    private void briefLeap(float r, int side) {
        key(F, "0:-0.7 0.4:" + f(r - 0.15F) + " 0.62:" + f(r) + "o");
        key(U, "0:0.1 0.2:0.5o 0.42:0i");
        key(PITCH, "0:10 0.2:16 0.42:0");
        landing(0.42F);
        key(RLX, "0:-0.9 0.25:-0.85 0.42:-0.55 0.72:0");
        key(LLX, "0:0.8 0.25:0.8 0.42:0.5 0.72:0");
        key(RX, "0:0.9 0.25:0.9 0.42:-0.5 0.6:-0.3 0.85:0");
        key(LX, "0:-1.5 0.25:-1.6 0.42:-0.4 0.6:-0.2 0.85:0");
        key(RZ, "0:0.3 0.42:0.6 0.85:0");
        key(LZ, "0:-0.3 0.42:-0.6 0.85:0");
        key(HX, "0:-0.2 0.42:0.2 0.7:0");
        key(BULGE, "0:0.5 0.1:0.8 0.18:0");
        cue(0.06F, "whoosh"); cue(0.42F, "land");
        free = 0.45F;
    }

    /** Lets go of the edge and lands on its feet. */
    private void briefFall(float h, int side) {
        float hang = h - 1.0F, fast = (float) Math.sqrt(2 * hang / 26), hit = 0.14F + fast;
        key(F, "0:0");
        key(U, "0:" + f(hang + 0.3F) + " 0.14:" + f(hang) + " " + f(hit) + ":0i");
        key(BULGE, "0:1 " + f(hit + 0.05F) + ":1 " + f(hit + 0.2F) + ":0i");
        landing(hit);
        key(RX, "0:-3.0 0.14:-3.0 " + f(hit) + ":-0.9 " + f(hit + 0.35F) + ":0");
        key(LX, "0:-3.0 0.14:-3.0 " + f(hit) + ":-0.3 " + f(hit + 0.35F) + ":0");
        key(RZ, "0:0 " + f(hit) + ":0.5 " + f(hit + 0.35F) + ":0");
        key(LZ, "0:0 " + f(hit) + ":-1.0 " + f(hit + 0.35F) + ":0");
        key(RLX, "0:0 " + f(hit - 0.05F) + ":-0.2 " + f(hit) + ":-0.6 " + f(hit + 0.3F) + ":0");
        key(LLX, "0:0 " + f(hit - 0.05F) + ":0.2 " + f(hit) + ":0.6 " + f(hit + 0.3F) + ":0");
        key(HX, "0:0.5 " + f(hit) + ":0.3 " + f(hit + 0.3F) + ":0");
        cue(0.02F, "slip"); cue(hit, "land");
        free = hit - 0.02F;
    }

    /** Wide awake this time: glides out standing and sets down one foot after the other. */
    private void briefFloat(float r, int side) {
        key(F, "0:-0.5 0.72:" + f(r) + "o");
        key(U, "0:0.55 0.3:0.6 0.72:0");
        key(PITCH, "0:12 0.4:-6 0.75:0");
        key(RLX, "0:0.25 0.4:-0.35 0.72:-0.1 0.88:0");
        key(LLX, "0:0.4 0.4:0.3 0.72:0.15 0.88:0");
        key(RZ, "0:0.7 0.4:0.9 0.72:0.4 0.92:0");
        key(LZ, "0:-0.7 0.4:-0.9 0.72:-0.4 0.92:0");
        key(HX, "0:-0.15 0.5:0.25 0.8:0");
        key(TALL, "0:1.05 0.7:1 0.76:0.9 0.88:1");
        key(BULGE, "0:0.3 0.2:0");
        cue(0.04F, "whoosh"); cue(0.72F, "step");
        free = 0.5F;
    }

    /** Comes out upside down as always, and has turned over before anybody can laugh. */
    private void briefTurn(float r, int side) {
        key(F, "0:-0.4 0.48:" + f(r - 0.08F) + " 0.65:" + f(r) + "o");
        key(U, "0:0.2 0.26:0.55o 0.5:0i");
        key(ROLL, "0:180 0.12:180 0.48:" + (180 + 180 * side));
        landing(0.5F);
        key(RZ, "0:0.3 0.3:0.9 0.5:1.2 0.65:0.8 0.92:0");
        key(LZ, "0:-0.3 0.3:-0.9 0.5:-1.2 0.65:-0.8 0.92:0");
        key(RLZ, "0:0.1 0.45:0.4 0.65:0.35 0.85:0");
        key(LLZ, "0:-0.1 0.45:-0.4 0.65:-0.35 0.85:0");
        key(BULGE, "0:0.4 0.12:0.6 0.2:0");
        cue(0.05F, "whoosh"); cue(0.2F, "turn"); cue(0.5F, "land");
        free = 0.45F;
    }

    /** Head first, and out of the roll straight onto its feet. */
    private void briefRoll(float r, int side) {
        key(F, "0:-0.7 0.5:" + f(r - 0.2F) + " 0.7:" + f(r) + "o");
        key(U, "0:0.6 0.1:0.65 0.28:0i 0.46:0.05 0.56:0.16o 0.68:0i");
        key(PITCH, "0:80 0.1:90 0.6:360 9:360");
        key(BX, "0:0 0.14:0.6 0.45:0.6 0.62:0.1 0.68:0.35 0.85:0");
        key(HX, "0:-0.8 0.1:-0.5 0.2:0.6 0.5:0.3 0.75:0");
        key(RX, "0:-2.9 0.15:-2.8 0.4:-0.9 0.7:-0.3 0.9:0");
        key(LX, "0:-2.9 0.15:-2.8 0.4:-0.9 0.7:-0.3 0.9:0");
        key(RLX, "0:0 0.12:0 0.28:-1.4 0.48:-1.3 0.6:0");
        key(LLX, "0:0 0.12:0 0.28:-1.4 0.48:-1.0 0.6:0");
        key(TALL, "0:1.1 0.26:1 0.6:1.1 0.68:0.78s 0.8:1.03 0.9:1");
        key(BULGE, "0:0.6 0.1:0.9 0.18:0");
        cue(0.05F, "whoosh"); cue(0.3F, "soft"); cue(0.68F, "land");
        free = 0.45F;
    }

    /** Swims out through the open door. */
    private void briefSwim(float r, int side) {
        key(F, "0:-0.9 0.7:" + f(r) + "o");
        key(U, "0:0.6 0.35:0.6 0.78:0");
        key(PITCH, "0:84 0.35:80 0.78:0");
        key(ROLL, "0:0 0.6:" + 360 * side + " 9:" + 360 * side);
        key(HX, "0:-0.9 0.4:-0.6 0.8:0");
        key(RX, "0:-3 0.2:-2.9 0.55:-0.6 0.9:0");
        key(LX, "0:-3 0.2:-2.9 0.55:-0.6 0.9:0");
        key(RZ, "0:0.1 0.35:0.9 0.65:0.6 0.92:0");
        key(LZ, "0:-0.1 0.35:-0.9 0.65:-0.6 0.92:0");
        swing(RLX, 0, 0.75F, 0.4F, 3.5F, 0);
        swing(LLX, 0, 0.75F, 0.4F, 3.5F, 3.1F);
        cue(0.0F, "open"); cue(0.78F, "wetstep");
        free = 0.55F;
    }

    /** Pressed against the portal's skin twice, spat out, all is well, is it not? */
    private void nether(float r, int side) {
        key(F, "0:-0.8 0.22:-0.42o 0.4:-0.62 0.62:-0.3o 0.82:-0.3 0.95:-0.5i 1.0:0.1l 1.34:" + f(r - 0.12F) + "o 1.6:" + f(r) + "o");
        key(U, "0:0 0.95:0 1.13:0.62o 1.33:0i 2.12:0 2.22:0.2o 2.32:0i 2.46:0 2.57:0.24o 2.68:0i");
        key(BULGE, "0:0 0.22:0.3o 0.4:0.08 0.62:0.62o 0.86:0.7 0.95:0.35i 1.0:0.95o 1.08:0i");
        key(PITCH, "0:0 0.95:0 1.12:38o 1.33:0i");
        key(TALL, "0:1 0.6:0.9 0.93:0.8 1.0:1.32s 1.2:1.12 1.33:0.62s 1.42:0.7 1.55:1.04 2.1:0.93 2.18:1.1 2.32:0.86s 2.4:1 2.46:0.93 2.55:1.12 2.68:0.86s 2.78:1");
        key(BX, "0:0.2 0.95:0.3 1.0:-0.35s 1.33:0.55s 1.5:0.1 1.62:-0.14 1.9:-0.14 1.98:0.05 2.7:0.12 3.1:0");
        key(HX, "0:0 0.95:0.2 1.0:-0.5s 1.33:0.5s 1.6:-0.22 1.9:-0.22 1.96:0.5 2.7:0.4 2.85:-0.1 3.2:0");
        key(YAW, "0:0 1.6:0 1.9:0 2.04:" + 62 * side + " 2.75:" + 62 * side + " 3.05:0");
        key(HY, "0:0 1.9:0 1.96:" + f(1.15F * side) + "o 2.75:" + f(1.1F * side) + " 2.95:0");
        key(BY, "0:0 1.9:0 2.02:" + f(0.4F * side) + " 2.7:" + f(0.4F * side) + " 2.95:0");
        // Hands flat against the skin, thrown up in the air, down on landing, on the hips, and then the pats.
        key(RX, "0:-1.4 0.95:-1.5 1.0:-2.9s 1.3:-2.4 1.34:-0.5s 1.6:0.15 1.95:0.1 2.1:-0.9 2.24:1.05i 2.34:0.2 2.46:-0.8 2.6:1.1i 2.75:0.5 3.0:0");
        key(LX, "0:-1.4 0.95:-1.5 1.0:-2.7s 1.3:-2.2 1.34:-0.5s 1.6:0.15 1.95:0.1 2.1:-0.9 2.24:1.05i 2.34:0.2 2.46:-0.8 2.6:1.1i 2.75:0.5 3.0:0");
        key(RZ, "0:0.2 0.95:0.25 1.0:0.7 1.34:0.9s 1.55:0.42 1.95:0.42 2.1:0.3 2.7:0.12 3.0:0");
        key(LZ, "0:-0.2 0.95:-0.25 1.0:-0.7 1.34:-0.9s 1.55:-0.42 1.95:-0.42 2.1:-0.3 2.7:-0.12 3.0:0");
        key(RLX, "0:0 0.95:0 1.02:0.75 1.25:-0.4 1.33:-0.6 1.55:0 2.12:0 2.22:-0.35 2.32:0 2.46:0 2.57:0.35 2.68:0");
        key(LLX, "0:0 0.95:0 1.02:0.3 1.25:0.2 1.33:0.5 1.55:0 2.12:0 2.22:0.35 2.32:0 2.46:0 2.57:-0.35 2.68:0");
        key(RLZ, "0:0 1.4:0 1.55:0.12 3.0:0");
        key(LLZ, "0:0 1.4:0 1.55:-0.12 3.0:0");
        swing(HX, 1.66F, 1.88F, 0.08F, 5, 0);
        cue(0.12F, "press"); cue(0.5F, "press2"); cue(0.97F, "snap"); cue(1.33F, "land"); cue(1.72F, "hiss"); cue(1.93F, "notice"); cue(2.24F, "pat"); cue(2.32F, "step"); cue(2.6F, "pat"); cue(2.62F, "out"); cue(2.68F, "step");
        free = 1.3F;
    }

    /** Legs first out of a hole in the sky. */
    private void fall(float h, int side) {
        float hang = h - 1.05F, fast = (float) Math.sqrt(2 * hang / 26), hit = 1.36F + fast;
        String on = f(hit), hold = f(hit + 0.24F), top = f(hit + 0.4F), down = f(hit + 0.58F);
        key(F, "0:0");
        key(U, "0:" + f(h + 0.15F) + " 0.34:" + f(hang + 0.12F) + "o 1.1:" + f(hang + 0.04F) + " 1.24:" + f(hang) + " 1.36:" + f(hang) + " " + on + ":0i " + hold + ":0 " + top + ":0.34o " + down + ":0i");
        key(BULGE, "0:0 0.12:1b 2.6:1 2.78:0i");
        key(TALL, "0:1 0.3:1.08 1.2:1.02 1.36:1.05 " + f(hit - 0.02F) + ":1.3i " + on + ":0.2s " + f(hit + 0.2F) + ":0.24 " + hold + ":0.24 " + f(hit + 0.29F) + ":1.42 " + top + ":1.1 " + down + ":0.8s " + f(hit + 0.7F) + ":1");
        // Kicking about, then giving up.
        swing(RLX, 0.28F, 1.16F, 0.95F, 2.9F, 0);
        swing(LLX, 0.28F, 1.16F, 0.95F, 2.9F, 3.1F);
        swing(ROLL, 0.3F, 1.2F, 5, 1.6F, 0);
        add(RLX, "0:0 1.36:0 " + on + ":-0.35 " + hold + ":-0.3 " + top + ":0.2 " + down + ":-0.3 " + f(hit + 0.75F) + ":0");
        add(LLX, "0:0 1.36:0 " + on + ":0.35 " + hold + ":0.3 " + top + ":-0.2 " + down + ":0.3 " + f(hit + 0.75F) + ":0");
        key(RX, "0:-3.0 1.36:-3.05 " + on + ":-0.4s " + hold + ":-0.3 " + top + ":-1.2 " + down + ":-0.3 2.75:-0.2 2.84:-1.3 3.0:-0.3 3.2:0");
        key(LX, "0:-3.0 1.36:-3.05 " + on + ":-0.4s " + hold + ":-0.3 " + top + ":-1.2 " + down + ":-0.3 2.75:-0.2 2.84:-1.3 3.0:-0.3 3.2:0");
        key(RZ, "0:0 1.36:0 " + on + ":1.35s " + hold + ":1.3 " + top + ":0.5 " + down + ":0.35 2.7:0.05 2.84:0.4 3.1:0");
        key(LZ, "0:0 1.36:0 " + on + ":-1.35s " + hold + ":-1.3 " + top + ":-0.5 " + down + ":-0.35 2.7:-0.05 2.84:-0.4 3.1:0");
        key(HX, "0:0.2 1.2:0.4 " + on + ":0.2 " + down + ":0 " + f(hit + 0.74F) + ":-1.0 2.78:-1.0 2.84:0.45 3.0:0.1 3.2:0");
        key(HY, "0:0 " + down + ":0 " + f(hit + 0.8F) + ":" + f(-0.25F * side) + " 2.9:0");
        key(BX, "0:0 " + down + ":0.1 " + f(hit + 0.74F) + ":-0.2 2.78:-0.2 2.84:0.3 3.1:0");
        cue(0.02F, "tear"); cue(0.34F, "kick"); cue(0.68F, "kick"); cue(1.02F, "kick"); cue(1.36F, "slip"); cue(hit, "splat"); cue(hit + 0.27F, "boing"); cue(hit + 0.58F, "step"); cue(2.76F, "shut");
        free = 1.36F + fast * 0.9F;
    }

    private void add(Pose.Ch c, String keys) {
        float[] was = target[c.ordinal()];
        key(c, keys);
        for (int i = 0; i < n; i++) target[c.ordinal()][i] += was[i];
    }

    /** Drifts out on its back, wakes up in the air, and only falls once it has looked down. */
    private void asleep(float r, int side) {
        key(F, "0:-1.35 1.75:" + f(r - 0.25F) + "l 2.0:" + f(r - 0.1F) + "o 2.4:" + f(r) + " 9:" + f(r));
        key(U, "0:0.72 0.6:0.92 1.15:0.78 1.7:0.95 1.95:0.98 2.42:0.98 2.86:0.9 3.05:0i 3.17:0.2o 3.29:0i");
        key(PITCH, "0:-86 1.72:-84 1.95:6 2.05:0 3.05:0");
        key(ROLL, "0:0 0.6:5 1.2:-5 1.7:0");
        key(HX, "0:-0.35 1.62:-0.3 1.72:0.45 1.95:0 2.02:0.95 2.42:0.95 2.5:-0.1 2.86:0.1 3.05:0.4 3.3:0");
        key(HY, "0:" + f(-0.35F * side) + " 1.6:" + f(-0.35F * side) + " 1.75:0");
        key(HZ, "0:0.12 1.6:0.12 1.75:0");
        key(BX, "0:-0.1 1.7:-0.1 1.95:0.1 2.05:0.3 2.42:0.3 2.5:0 3.05:0.35 3.2:-0.1 3.42:0");
        // Limp: hanging down beside and behind.
        key(RX, "0:0.55 1.68:0.5 1.8:-0.6 2.05:-0.1 2.42:-0.1 2.5:-1.6 2.86:-2.6 3.05:0.5 3.35:0.2 3.5:0");
        key(LX, "0:0.7 1.68:0.6 1.8:-0.6 2.05:-0.1 2.42:-0.1 2.5:-1.6 2.86:-2.6 3.05:0.5 3.35:0.2 3.5:0");
        key(RZ, "0:0.55 1.68:0.5 1.95:0.5 2.42:0.3 2.5:0.8 3.05:0.45 3.4:0");
        key(LZ, "0:-0.35 1.68:-0.3 1.95:-0.5 2.42:-0.3 2.5:-0.8 3.05:-0.45 3.4:0");
        swing(RX, 2.44F, 2.88F, 0.9F, 5, 0);
        swing(LX, 2.44F, 2.88F, 0.9F, 5, 3.1F);
        key(RLX, "0:0.12 1.7:0.12 1.95:0 2.86:0 3.03:-1.45 3.3:-1.4 3.46:0");
        key(LLX, "0:-0.05 1.7:0 1.95:0 2.86:0 3.03:-1.45 3.3:-1.4 3.46:0");
        key(RLZ, "0:0.08 1.7:0.08 1.95:0 2.9:0 3.03:0.22 3.3:0.2 3.46:0");
        key(LLZ, "0:-0.12 1.7:-0.1 1.95:0 2.9:0 3.03:-0.22 3.3:-0.2 3.46:0");
        swing(RLX, 2.44F, 2.88F, 1.15F, 5, 0);
        swing(LLX, 2.44F, 2.88F, 1.15F, 5, 3.1F);
        key(TALL, "0:1 1.7:1 1.8:1.06 1.95:1 2.4:0.97 2.9:1.12 3.05:0.72s 3.14:1.05 3.29:0.86s 3.38:1.06 3.5:1");
        cue(0.3F, "snore"); cue(1.1F, "snore"); cue(1.68F, "wake"); cue(2.02F, "blink"); cue(2.44F, "run"); cue(2.6F, "run"); cue(2.76F, "run"); cue(3.05F, "bump"); cue(3.29F, "step");
        free = 1.1F;
    }

    /** The world is upside down, not the figure. It takes the figure a moment to notice. */
    private void wrongWayUp(float r, int side) {
        float stride = (r + 0.55F) / 2.0F;
        key(F, "0:-0.75 0.1:-0.65i 1.3:" + f(r - 0.12F) + "l 1.42:" + f(r - 0.05F) + "o 2.0:" + f(r - 0.05F) + " 2.25:" + f(r));
        key(ROLL, "0:180 1.92:180 2.0:" + (180 - 14 * side) + " 2.24:" + (180 + 180 * side) + "i");
        key(U, "0:0.14 1.92:0.14 2.0:0.08 2.12:0.6o 2.26:0i");
        float size = Math.min(0.62F, stride * 0.42F);
        swing(RLX, 0, 1.38F, size, 1.55F, 0.4F);
        swing(LLX, 0, 1.38F, size, 1.55F, 3.54F);
        swing(RX, 0, 1.38F, size * 0.8F, 1.55F, 3.54F);
        swing(LX, 0, 1.38F, size * 0.8F, 1.55F, 0.4F);
        add(RX, "0:0 1.92:0 2.0:-0.6 2.26:-0.9 2.5:-0.3 2.9:0");
        add(LX, "0:0 1.92:0 2.0:-0.6 2.26:-0.9 2.5:-0.3 2.9:0");
        // It looks at the camera, and then at the ground above it.
        key(HY, "0:0 1.4:0 1.5:" + f(-0.75F * side) + "o 1.92:" + f(-0.75F * side) + " 2.1:0");
        key(HX, "0:0 1.68:0 1.76:-0.45o 1.92:-0.45 2.1:0.2 2.26:0.45 2.5:0.05 3:0");
        key(RLZ, "0:0 2.05:0 2.22:0.52 2.75:0.5 3.0:0");
        key(LLZ, "0:0 2.05:0 2.22:-0.52 2.75:-0.5 3.0:0");
        key(RZ, "0:0.06 1.92:0.06 2.05:0.9 2.26:1.45 2.75:1.1 3.05:0");
        key(LZ, "0:-0.06 1.92:-0.06 2.05:-0.9 2.26:-1.45 2.75:-1.1 3.05:0");
        swing(BZ, 2.3F, 2.85F, 0.2F, 3.2F, 0);
        swing(RZ, 2.3F, 2.85F, 0.35F, 3.2F, 1);
        swing(LZ, 2.3F, 2.85F, 0.35F, 3.2F, 1);
        key(TALL, "0:1 1.92:1 2.0:0.88 2.1:1.2 2.26:0.68s 2.4:1 2.98:1 3.03:0.95 3.12:1");
        cue(0.34F, "soft"); cue(0.98F, "soft"); cue(1.42F, "soft"); cue(1.72F, "blink"); cue(2.0F, "turn"); cue(2.26F, "land"); cue(3.0F, "step");
        free = 1.15F;
    }

    /** Head, arms, and then the hips are in the way. */
    private void cork(float r, int side) {
        key(F, "0:-1.6 0.2:-0.8o 0.5:-0.45 0.72:0.06 0.95:0.06 1.2:0.14 1.32:0.06 1.72:0.2 1.84:0.16 2.0:0.16 2.42:" + f(r - 0.2F) + "o 2.7:" + f(r) + "o");
        key(U, "0:0.5 0.72:0.5 1.95:0.5 2.02:0.5 2.18:0.72o 2.36:0i 2.52:0.1o 2.62:0i 3.12:0 3.22:0.12o 3.32:0i");
        key(PITCH, "0:82 0.7:84 1.2:76 1.32:84 1.72:74 1.9:86 2.02:86 2.6:368 2.75:360");
        key(LONG, "0:1 0.95:1 1.22:1.2i 1.32:1 1.4:1 1.74:1.42i 1.84:1.42 1.88:1 9:1");
        key(BULGE, "0:0 0.2:0.35b 0.72:0.18 0.95:0.18 1.2:0.32 1.32:0.16 1.72:0.5 1.86:0.2 2.0:0.2 2.08:0.8o 2.2:0i");
        key(HX, "0:-0.9 0.3:-1.1 0.72:-1.05 0.95:-0.6 1.2:-1.3 1.35:-0.5 1.7:-1.35 1.88:-0.9 2.0:-1.0 2.15:0.7 2.6:0.2 2.75:0 3.3:0");
        key(HY, "0:0 0.32:0 0.42:0.5 0.56:-0.5 0.7:0 1.88:0 1.94:" + f(-0.55F * side) + "o 2.02:" + f(-0.55F * side) + " 2.1:0 2.72:0 2.8:" + f(-0.4F * side) + " 3.1:0");
        // First one arm, then the other, then both push.
        key(RX, "0:0.2 0.34:0.2 0.44:-2.7o 0.72:-2.5 0.95:-1.9 1.2:-2.95 1.34:-2.0 1.72:-3.05 1.88:-1.6 2.0:-1.6 2.12:-2.8 2.4:-0.8 2.62:0.55 3.05:0.5 3.25:0");
        key(LX, "0:0.2 0.5:0.2 0.6:-2.7o 0.72:-2.5 0.95:-1.9 1.2:-2.95 1.34:-2.0 1.72:-3.05 1.88:-1.6 2.0:-1.6 2.12:-2.8 2.4:-0.8 2.62:0.55 3.05:0.5 3.25:0");
        key(RZ, "0:0 0.4:0 0.6:0.55 1.88:0.6 2.0:0.6 2.3:0.1 2.62:0.4 3.05:0.4 3.25:0");
        key(LZ, "0:0 0.55:0 0.65:-0.55 1.88:-0.6 2.0:-0.6 2.3:-0.1 2.62:-0.4 3.05:-0.4 3.25:0");
        swing(BZ, 0.98F, 1.24F, 0.1F, 9, 0);
        swing(BZ, 1.42F, 1.76F, 0.15F, 10, 0);
        key(BX, "0:0 2.02:0 2.15:0.7 2.45:0.5 2.62:-0.12 3.05:-0.1 3.18:0.4 3.32:0");
        key(RLX, "0:0 2.02:0 2.15:-1.3 2.62:-1.5 3.08:-1.5 3.24:0");
        key(LLX, "0:0 2.02:0 2.15:-1.3 2.62:-1.5 3.08:-1.5 3.24:0");
        key(RLZ, "0:0 2.3:0 2.62:0.22 3.08:0.22 3.24:0");
        key(LLZ, "0:0 2.3:0 2.62:-0.22 3.08:-0.22 3.24:0");
        key(TALL, "0:1 2.02:1 2.1:1.12 2.36:0.85s 2.5:1.03 2.62:0.8s 2.75:1 3.08:0.9 3.2:1.12 3.32:0.88s 3.42:1");
        cue(0.06F, "press"); cue(0.24F, "plop"); cue(0.42F, "plop"); cue(0.58F, "plop"); cue(0.98F, "pull"); cue(1.42F, "pull"); cue(2.03F, "cork"); cue(2.36F, "land"); cue(2.62F, "bump"); cue(3.32F, "step");
        free = 2.3F;
    }

    /** The door rattles, then the sea has enough. */
    private void washedOut(float r, int side) {
        key(F, "0:-2.0 0.94:-1.9 1.45:" + f(r * 0.72F) + "o 2.2:" + f(r) + "o");
        key(U, "0:0.45 0.95:0.45 1.3:0.75 1.7:0.55 2.35:0");
        key(BULGE, "0:0 0.9:0 0.97:1o 1.7:0");
        key(PITCH, "0:88 0.95:88 1.5:88 2.3:0");
        key(SPIN, "0:0 2.5:0 2.9:0");
        key(ROLL, "0:0 0.95:0 1.75:" + 720 * side + "o 9:" + 720 * side);
        key(HX, "0:-0.9 0.95:-0.7 1.6:-0.3 2.2:0 2.5:0.35 3.1:0.2 3.25:0");
        key(RX, "0:-2.9 0.95:-3 1.3:-2.2 1.7:-1.2 2.3:-0.5 2.6:0 3.3:0");
        key(LX, "0:-2.9 0.95:-3 1.3:-1.6 1.7:-1.8 2.3:-0.5 2.6:0 3.3:0");
        key(RZ, "0:0.2 0.95:0.2 1.4:1.0 2.2:0.9 2.6:0.25 3.1:0.25 3.3:0");
        key(LZ, "0:-0.2 0.95:-0.2 1.4:-1.0 2.2:-0.9 2.6:-0.25 3.1:-0.25 3.3:0");
        swing(RLX, 0.95F, 2.3F, 0.5F, 2.4F, 0);
        swing(LLX, 0.95F, 2.3F, 0.5F, 2.4F, 3.1F);
        // Like a wet dog.
        swing(YAW, 2.6F, 3.2F, 32, 5.5F, 0);
        swing(HY, 2.55F, 3.2F, 0.7F, 5.5F, 0.6F);
        swing(RZ, 2.6F, 3.25F, 0.55F, 5.5F, 1.5F);
        swing(LZ, 2.6F, 3.25F, 0.55F, 5.5F, 1.5F);
        key(BX, "0:0 2.35:0 2.55:0.35 3.15:0.35 3.35:0");
        key(TALL, "0:1 0.95:1 1.02:1.25s 1.6:1 2.35:0.9 2.5:1");
        cue(0.22F, "rattle"); cue(0.6F, "rattle"); cue(0.95F, "burst"); cue(1.4F, "bubbles"); cue(1.8F, "bubbles"); cue(2.35F, "wetstep"); cue(2.62F, "shake");
        free = 1.4F;
    }

    /** One foot first. */
    private void careful(float r, int side) {
        key(F, "0:-0.62 0.3:-0.3 0.86:-0.3 1.0:-0.85 1.22:-0.85 1.32:-0.95i 1.62:" + f(r - 0.62F) + "o 2.02:" + f(r) + "o");
        key(U, "0:0 1.28:0 1.44:0.42o 1.62:0i");
        key(RLX, "0:-0.3 0.28:-1.0 0.4:-0.62i 0.52:-0.98 0.64:-0.62i 0.8:-0.75 0.92:0 1.28:0.1 1.4:-0.9 1.62:-0.75 2.0:-0.5 2.25:0");
        key(LLX, "0:0 1.22:0 1.4:0.7 1.62:0.45 2.0:0.3 2.25:0");
        key(PITCH, "0:0 1.3:0 1.42:14 1.62:-14 1.95:-8 2.1:6 2.3:0");
        key(RX, "0:-0.5 0.9:-0.4 1.25:0.4 1.4:-1.5 1.62:-0.6 2.0:-0.3 2.3:0");
        key(LX, "0:-0.5 0.9:-0.4 1.25:0.4 1.4:-1.5 1.62:-0.6 2.0:-0.3 2.3:0");
        key(RZ, "0:0.4 0.9:0.4 1.25:0.1 1.42:1.0 1.62:1.45 2.0:1.2 2.3:0");
        key(LZ, "0:-0.4 0.9:-0.4 1.25:-0.1 1.42:-1.0 1.62:-1.45 2.0:-1.2 2.3:0");
        swing(RZ, 1.65F, 2.1F, 0.4F, 4, 0);
        swing(LZ, 1.65F, 2.1F, 0.4F, 4, 0);
        key(BX, "0:-0.32 1.2:-0.2 1.28:0.35 1.4:0 1.62:0.3 2.0:0.05 2.3:0");
        key(HX, "0:0.35 1.2:0.3 1.4:-0.2 1.62:0.3 2.05:0 2.2:0.28 2.34:0");
        key(TALL, "0:1 1.2:1 1.28:0.78 1.36:1.2 1.62:0.74s 1.78:1.02 2.0:1");
        key(BULGE, "0:0 0.2:0.12 0.9:0 1.3:0 1.38:0.4o 1.5:0");
        cue(0.4F, "tap"); cue(0.64F, "tap"); cue(0.95F, "soft"); cue(1.34F, "plop"); cue(1.62F, "skid"); cue(2.02F, "step");
        free = 1.6F;
    }
}
