package dev.skm4.menu.stage;

import static dev.skm4.menu.stage.Calc.*;

/**
 * Where the pair runs. Time goes in, a place comes out. On the lap the time of the chase is the place; pressing Join cuts a way out of the lap
 * to the tower door, up the stairs, left around the landing and into the hall, which never ends.
 */
final class Route {
    static final double X1 = 4.5, X2 = 13.5, Z = 5.4, R = 2.9, LAP = 2 * (X2 - X1) + TAU * R, LAPS = 2, LOOP = 16;
    /** Metres per second on the lap: two laps in one loop of the chase. */
    static final double SPEED = LAP * LAPS / LOOP, FRONT = 2, STEPS = 27 / LOOP;
    static final double DOOR = 13, HALL_Z = -11, UP = 5;
    private static final double H = 1 / 240.;

    static final class Spot {
        double x, y, z, /** direction in the plane, 0 = towards the viewer, a quarter turn = to the right */ head, bend, speed;
        /** Share of stair running. */ double stairs;
    }

    private double[][] table;
    private double t0;
    /** Times at which the pair is at the door, at the first step and in the hall. */
    double atDoor, atStairs, atTop, atHall;

    static void lap(double t, Spot o) {
        double s = mod((t - FRONT) * SPEED, LAP), w = X2 - X1, c = Math.PI * R;
        o.y = 0; o.speed = SPEED; o.stairs = 0;
        if (s < w) { o.x = X1 + s; o.z = Z + R; o.head = Math.PI / 2; o.bend = 0; }
        else if (s < w + c) { double a = (s - w) / R; o.x = X2 + R * Math.sin(a); o.z = Z + R * Math.cos(a); o.head = Math.PI / 2 + a; o.bend = 1; }
        else if (s < 2 * w + c) { o.x = X2 - (s - w - c); o.z = Z - R; o.head = Math.PI * 1.5; o.bend = 0; }
        else { double a = (s - 2 * w - c) / R; o.x = X1 - R * Math.sin(a); o.z = Z - R * Math.cos(a); o.head = Math.PI * 1.5 + a; o.bend = 1; }
        // the turn starts and ends softly
        double k = s < w ? Math.min(s, w - s) : s < w + c ? 0 : s < 2 * w + c ? Math.min(s - w - c, 2 * w + c - s) : 0;
        if (o.bend == 0) o.bend = .5 * (1 - ss(0, .8, k)); else { double q = s < w + c ? Math.min(s - w, w + c - s) : Math.min(s - 2 * w - c, LAP - s); o.bend = .5 + .5 * ss(0, .8, q); }
    }

    void at(double t, Spot o) {
        if (table == null || t <= t0) { lap(t, o); return; }
        double i = (t - t0) / H;
        int n = table.length - 1;
        if (i >= n) {
            double[] e = table[n];
            o.x = e[0] - (i - n) * H * SPEED; o.y = e[1]; o.z = e[2]; o.head = e[3]; o.bend = 0; o.speed = SPEED; o.stairs = 0;
            return;
        }
        int a = (int) i;
        double k = i - a;
        double[] p = table[a], q = table[a + 1];
        o.x = lerp(p[0], q[0], k); o.y = lerp(p[1], q[1], k); o.z = lerp(p[2], q[2], k); o.head = lerp(p[3], q[3], k); o.bend = lerp(p[4], q[4], k); o.speed = lerp(p[5], q[5], k); o.stairs = lerp(p[6], q[6], k);
    }

    /** Steps of the run cycle since time 0. Stairs are taken in quick small steps. */
    double cycles(double t) {
        if (table == null || t <= t0) return t * STEPS;
        double i = (t - t0) / H;
        int n = table.length - 1;
        if (i >= n) return table[n][7] + (i - n) * H * STEPS;
        int a = (int) i;
        return lerp(table[a][7], table[a + 1][7], i - a);
    }

    boolean leaving() { return table != null; }
    void reset() { table = null; }

    /** Room for the middle of the pair in the yard: the planters and the door posts on one side, the palm and the flag pole on the other. */
    private static boolean free(double x, double z) { return x > 1.2 && x < 17.2 && z < 9.5 && (z > 2.35 || Math.abs(x - DOOR) < .12); }

    /** True if the way {time, turn, angle, straight, angle} from this spot stays away from the walls. */
    private static boolean clear(Spot s, double[] d) {
        double x = s.x, z = s.z, a = s.head, step = .05;
        double[] len = {Math.abs(d[1]) * TURN, d[2], Math.abs(d[3]) * TURN}, rate = {Math.signum(d[1]) / TURN, 0, Math.signum(d[3]) / TURN};
        for (int i = 0; i < 3; i++) for (double g = 0; g < len[i]; g += step) {
            if (!free(x, z)) return false;
            double q = Math.min(step, len[i] - g);
            a += rate[i] * q; x += Math.sin(a) * q; z += Math.cos(a) * q;
        }
        return true;
    }

    /** Finds the shortest smooth way from the lap to the door that touches nothing. now: the time of the runner in front. */
    void leave(double now) {
        double best = 1e9;
        double[] plan = null;
        Spot s = new Spot();
        for (int i = 0; i < 80; i++) {
            double t = now + .1 + i * .1;
            lap(t, s);
            for (double[] d : dubins(s.x, -s.z, s.head - Math.PI / 2, DOOR, -2.4, Math.PI / 2)) {
                double len = (t - now) * SPEED + d[0] + (Math.abs(d[1]) + Math.abs(d[3])) * .5;
                if (len < best && clear(s, d)) { best = len; plan = new double[] {t, d[1], d[2], d[3]}; }
            }
        }
        t0 = plan[0];
        lap(t0, s);
        java.util.List<double[]> out = new java.util.ArrayList<>();
        double x = s.x, z = s.z, a = s.head, v = SPEED, cyc = t0 * STEPS, bend = s.bend;
        double[] seg = {Math.abs(plan[1]) * TURN, plan[2], Math.abs(plan[3]) * TURN};
        double[] rate = {Math.signum(plan[1]) / TURN, 0, Math.signum(plan[3]) / TURN};
        double round = 0;   // whole turns already made, so that the direction never jumps
        double gone = 0, l1 = seg[0], l2 = l1 + seg[1], l3 = l2 + seg[2];
        atDoor = atStairs = atTop = atHall = 0;
        for (int i = 0; i < 240 * 30; i++) {
            double t = t0 + i * H, y = rise(-z), st = win(-z, 3.9, 4.6, 9.8, 10.4);
            if (x < 11.5) st = 0;
            out.add(new double[] {x, y, z, a, bend, v, st, cyc});
            if (atDoor == 0 && gone >= l3 && z < .2) atDoor = t;
            if (atStairs == 0 && gone >= l3 && z <= STAIRS_Z) atStairs = t;
            if (atTop == 0 && gone >= l3 && z <= -9.9) atTop = t;
            if (atTop > 0 && x < 7) { atHall = t; break; }
            double goal = atDoor == 0 ? 5.5 : z > STAIRS_Z + .55 ? 4.6 : atTop == 0 ? .5 * 2 * STAIR : SPEED;
            double was = v;
            v = follow(v, goal, atTop == 0 && z < STAIRS_Z + .75 ? 30 : 5, H);
            if (z < STAIRS_Z && atTop == 0) v = STAIR;                    // from here on every step must meet a stair
            double step = (was + v) / 2 * H, turn;
            if (gone < l1) turn = rate[0]; else if (gone < l2) turn = 0; else if (gone < l3) turn = rate[2];
            else if (z > LANDING) { turn = 0; x = follow(x, DOOR, 4, H); }
            else turn = a < round + Math.PI * 1.5 ? 1 / BEND : 0;
            a += turn * step;
            if (gone < l3 && gone + step >= l3) { round = Math.round((a - Math.PI) / TAU) * TAU; a = round + Math.PI; }
            if (z <= LANDING && a > round + Math.PI * 1.5) a = round + Math.PI * 1.5;
            x += Math.sin(a) * step;
            z += Math.cos(a) * step;
            if (a >= round + Math.PI * 1.5 - 1e-6 && z < LANDING) z = follow(z, HALL_Z, 5, H);
            bend = follow(bend, turn * 2, 9, H);
            gone += step;
            cyc += H * lerp(STEPS, STAIR, atStairs > 0 && atTop == 0 ? 1 : 0);
        }
        table = out.toArray(new double[0][]);
    }

    /** On the stairs: metres per second. One step of the run is one half block, so two steps a cycle make one metre. */
    static final double STAIR = 2.7;
    /** From here on the steps of the run are tied to the stairs: one step before the first stair, and the foot lands this far in front of the hip. */
    static final double REACH = .15, STAIRS_Z = -4.75 + REACH;
    private static final double TURN = 1.7, /** radius of the turn from the landing into the hall */ BEND = 1.4, /** where it starts */ LANDING = -10.1;

    /** Height of the ground line: flat, then through the middle of every step, then flat. */
    static double rise(double back) { return soft(back - 4.75) - soft(back - 9.75); }
    private static double soft(double x) { double w = .22; return x < -w ? 0 : x > w ? x : (x + w) * (x + w) / (4 * w); }

    /** Curves with limited bend between two directed points (y up, angles from +x, left turns positive): {length, angle, straight, angle}. */
    private static java.util.List<double[]> dubins(double x0, double y0, double a0, double x1, double y1, double a1) {
        java.util.List<double[]> all = new java.util.ArrayList<>();
        for (int l1 = -1; l1 <= 1; l1 += 2) for (int l2 = -1; l2 <= 1; l2 += 2) {
            double c0x = x0 - l1 * TURN * Math.sin(a0), c0y = y0 + l1 * TURN * Math.cos(a0), c1x = x1 - l2 * TURN * Math.sin(a1), c1y = y1 + l2 * TURN * Math.cos(a1);
            double dx = c1x - c0x, dy = c1y - c0y, d = Math.hypot(dx, dy), th = Math.atan2(dy, dx), head, line;
            if (l1 == l2) { head = th; line = d; }
            else { if (d < 2 * TURN) continue; line = Math.sqrt(d * d - 4 * TURN * TURN); head = th + l1 * Math.atan2(2 * TURN, line); }
            double u = mod(l1 * (head - a0), TAU), w = mod(l2 * (a1 - head), TAU);
            if (u > TAU - 1e-6) u = 0;
            if (w > TAU - 1e-6) w = 0;
            double len = (u + w) * TURN + line;
            all.add(new double[] {len, l1 * u, line, l2 * w});
        }
        return all;
    }
}
