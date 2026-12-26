package dev.skm4.menu.stage;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;

import static dev.skm4.menu.stage.Calc.*;

/**
 * What happens at the school and where the camera is. Mona and Melly chase each other around the yard; every button of the menu is a trip of the camera.
 * The clock only moves by the time of one picture, so a freeze of the game pauses the show instead of making it jump.
 */
public final class Show {
    public enum Place { LOADING, MENU, SINGLE, MULTI, MODS, OPTIONS, JOIN, SENT }
    /** Things that make a sound. */
    public enum Cue { DOOR, SLAM, WHOOSH, LAND, STEP }

    /* ---------- beats of the chase, seconds in a loop of 16 ---------- */
    private static final double LUNGE = 2.5, STEAL = 5.6, SPIN = 8.75, HF = 11.25, TOSS = 13.05, CATCH = 14, L = 16;
    private static final Fn X_MONA = curve(L, 0, 1.5, 1.9, 1.15, 2.7, 1.8, 3.8, 1.5, 4.7, 1.2, 5.6, .75, 7, -1.2, 8.3, -.55, 9.1, -1.1, 9.9, -1.15, 11.25, .42, 12.4, .5, 14, 1.1);
    private static final Fn X_MELLY = curve(L, 0, -1.4, 1.7, -1.2, 2.6, .05, 3.5, -1.65, 4.6, -.7, 5.6, .55, 7, 1.5, 8.2, .75, 9.1, 1.5, 11.25, -.42, 12.4, -.4, 14, -.85);
    private static final double[][][] JUMPS = {{{2.62, .52, .74}, {7.27, .5, .6}, {HF, .64, .76}}, {{LUNGE, .58, .48}, {STEAL, .56, .62}, {SPIN, .7, .86}, {HF, .64, .76}}};
    private static final double[] PHASE = {0, .31}, LEAN = {.15, .2}, HIP = {9.9, 9.8}, BOB = {4.1, 4.3}, TWIST = {.19, .22}, LANE = {-.62, .62};
    /** Through the door they run one behind the other, a little to the left: the slice is in the right hand. */
    private static final double THROUGH = -.22;

    /* ---------- run cycle, measured on sprint footage; p = 0 when this foot lands, z forward, y up, in pixels ---------- */
    private static final double DS = .22, LOW = .08, TRAVEL = Route.SPEED * 16 / Route.STEPS * DS, ZF = 4.7;
    private static final Fn RISE = curve(1, 0, 0, .14, .3, .26, .6, .37, .88, .48, 1, .58, .97, .7, .78, .81, .48, .92, .07);
    private static final double[] SWING = {.265, .84, .345, 1.3, .43, 1.47, .515, 1.34, .595, .78, .68, .02, .765, -.36, .845, -.58, .93, -.56};
    private static final double[] SLIDE_Z = {.265, -.5, .345, -1.2, .43, -1.5, .515, -.3, .595, 2.4, .68, 1.6, .765, .9, .845, .4, .93, .1};
    private static final double[] SLIDE_Y = {.265, -1.2, .345, -.5, .43, -.1, .515, 1.4, .595, 3.9, .68, 3.3, .765, 1.5, .845, .5, .93, .1};
    private static final double[] BACK = {.74, 0, .5}, HANG = {.04, 0, .12}, FRONT = {-.84, 0, -.3};
    private final Fn[][] air = new Fn[2][3];

    private final Rig[] rig = {new Rig(0, 0), new Rig(64, 0)};
    /** Pupils on the upper floor: place, skin, own rhythm. They stand on the balcony beside the tower and cheer. */
    private static final float[][] PUPIL = {{8.1f, 0, .1f}, {7.0f, 1, .62f}, {5.9f, 2, .35f}, {4.7f, 3, .8f}, {3.4f, 0, .5f}, {2.3f, 2, .05f}, {-1.2f, 1, .3f}, {-3.4f, 3, .7f}};
    private final Rig[] pupil = new Rig[PUPIL.length];
    { for (int i = 0; i < pupil.length; i++) { int k = (int) PUPIL[i][1]; pupil[i] = new Rig(128 + k % 2 * 64, k / 2 * 64); pupil[i].root.size.set(.92f / 16); } }
    private final Route route = new Route();
    private final Route.Spot[] spot = {new Route.Spot(), new Route.Spot()};
    private final Route.Spot mid = new Route.Spot();
    private final double[] late = new double[2], phase = new double[2], phaseGoal = new double[2], cyc = new double[2], lastCyc = new double[2];
    public final ArrayDeque<Cue> cues = new ArrayDeque<>();

    /** Seconds of the show. The loop of the chase is 16 s long. */
    public double clock;
    private Place place = Place.MENU;
    private double chase, joinAt = -1, leftAt = -1, hallAt = -1, sentAt = -1, chaseShift, doorAngle, doorSpeed, doorGoal, shake, hover;
    /** Who has the slice, and who runs in front, on the way through the door. */
    private int owner, lead;
    private boolean slammed;
    public double pointerX, pointerY;
    private double px, py;

    /* ---------- camera ---------- */
    public final Vector3f eye = new Vector3f(9, 1.75f, 19), look = new Vector3f();
    public double fov = 50;
    /** True once the camera is in the tower: then the hall takes the place of the rooms. */
    public boolean inside;
    /** Exposure: the eye gets used to the shade of a room. */
    public double bright = 1;
    /** Whole pieces of the hall that the runners have left behind. The hall repeats, so the numbers can stay small. */
    public int piece;
    private final Vector3f fromEye = new Vector3f(), fromLook = new Vector3f();
    private double fromFov = 50, moveAt = -99, moveFor = 1, reach = 1;
    private Place from = Place.MENU;

    private static final double[][] HOME = {{9, 1.75, 19}, {4.3, 4.4, 4.9}};
    private static final double LOADING_FOV = 40;

    public Show() {
        for (int i = 0; i < 2; i++) {
            double e = 1e-3;
            double[] a = plant(i, DS), a0 = plant(i, DS - e), b = plant(i, 0), b1 = plant(i, e);
            double[][] k = {SWING, SLIDE_Z, SLIDE_Y};
            for (int q = 0; q < 3; q++) {
                double[] keys = new double[k[q].length + 4];
                keys[0] = DS; keys[1] = a[q]; keys[keys.length - 2] = 1; keys[keys.length - 1] = b[q];
                System.arraycopy(k[q], 0, keys, 2, k[q].length);
                air[i][q] = path((a[q] - a0[q]) / e, (b1[q] - b[q]) / e, keys);
            }
        }
        cut(Place.MENU);
        update(0);
    }

    /* ---------- where the camera goes ---------- */

    /** Stops of a trip from the menu: places of the eye, then what it looks at. */
    private static double[][][] trip(Place p) {
        return switch (p) {
            case SINGLE -> new double[][][] {{HOME[0], {-3, 2.6, 10}, {-8.6, 2.2, 3}, {-8.5, 2.05, -7.1}}, {HOME[1], {-6, 2.6, 0}, {-8.6, 2.1, -8}, {-8.5, 2.05, -13}}};
            case OPTIONS -> new double[][][] {{HOME[0], {-2, 5.2, 11}, {-8.6, 7.25, 3}, {-8.5, 7.05, -7.1}}, {HOME[1], {-6, 6, 0}, {-8.6, 7.2, -8}, {-8.5, 7.05, -13}}};
            case MULTI -> new double[][][] {{HOME[0], {-3, 2.6, 20.5}, {-14, 2.4, 17.5}, {-18.5, 2.05, 12.9}}, {HOME[1], {-10, 3, 8}, {-17.6, 2.2, 7}, {-18.5, 2.05, 7}}};
            case MODS -> new double[][][] {{HOME[0], {17, 2.5, 13}, {25, 2.4, 5}, {26.5, 2.05, -3.1}}, {HOME[1], {18, 3, 0}, {26.2, 2.3, -8}, {26.5, 2.05, -9}}};
            default -> new double[][][] {{HOME[0], HOME[0]}, {HOME[1], HOME[1]}};
        };
    }

    private static void along(double[][] k, double u, Vector3f o) {
        int n = k.length - 1, i = (int) Math.min(n - 1, Math.floor(u * n));
        double f = u * n - i;
        double[] r = new double[3];
        for (int q = 0; q < 3; q++) {
            double a = k[Math.max(0, i - 1)][q], b = k[i][q], c = k[i + 1][q], d = k[Math.min(n, i + 2)][q];
            r[q] = hermite(f, b, i == 0 ? c - b : (c - a) / 2, c, i == n - 1 ? c - b : (d - b) / 2);
        }
        o.set((float) r[0], (float) r[1], (float) r[2]);
    }

    private static boolean board(Place p) { return p == Place.SINGLE || p == Place.MULTI || p == Place.MODS || p == Place.OPTIONS; }

    public Place place() { return place; }

    /** Sends the camera to a place. Going back to the menu is the same trip the other way round. */
    public void go(Place p) {
        if (p == place) return;
        if (p == Place.JOIN && place == Place.SENT || p == Place.SENT || p == Place.MENU && (place == Place.SENT || place == Place.JOIN)) { cut(p); if (p == Place.JOIN) join(); return; }
        from = place;
        fromEye.set(eye); fromLook.set(look); fromFov = fov;
        place = p;
        moveAt = clock;
        moveFor = p == Place.JOIN ? 1.25 : p == Place.MENU && from == Place.LOADING ? 2.1 : board(p) ? 1.55 : 1.25;
        if (p == Place.JOIN) join();
        else cues.add(Cue.WHOOSH);
    }

    /** Puts everything at a place without a trip, for screens that open from somewhere else. */
    public void cut(Place p) {
        from = place = p;
        moveAt = clock - 99;
        route.reset();
        joinAt = leftAt = hallAt = -1;
        inside = false;
        piece = 0;
        sentAt = p == Place.SENT ? clock : -1;
        slammed = false;
        doorAngle = p == Place.SENT ? 1.5 : 0; doorSpeed = 0;
        chaseShift = 0;
        if (p == Place.SENT) cues.add(Cue.DOOR);
    }

    /** 0 while the camera is on its way to the present place, 1 when it is there. */
    public double arrived() { return clamp((clock - moveAt) / moveFor); }
    /** How long ago the pair were thrown out, or -1. */
    public double sentFor() { return sentAt < 0 ? -1 : clock - sentAt; }
    /** Mouse on the Join button: the doors open a little. */
    public void hover(boolean on) { hover = on ? 1 : 0; }
    public double joiningFor() { return joinAt < 0 ? 0 : clock - joinAt; }

    private void join() { joinAt = clock; leftAt = hallAt = -1; route.reset(); chaseShift = 0; }

    /** Middle of the pair, for the sharp shadow map. */
    Vector3f focus() { return goal.set((rig[0].root.pos.x + rig[1].root.pos.x) / 2 + piece * 32, (rig[0].root.pos.y + rig[1].root.pos.y) / 2 + .9f, (rig[0].root.pos.z + rig[1].root.pos.z) / 2); }
    /** For the test bench: a camera beside one runner. */
    public void beside(int i, double dx, double dy, double dz, double angle) { Vector3f p = rig[i].root.pos; look.set(p.x, p.y + .75f, p.z); eye.set((float) (p.x + dx), (float) (p.y + dy), (float) (p.z + dz)); fov = angle; }
    double runnerX() { return Math.min(spot[0].x, spot[1].x); }

    /* ---------- the clock ---------- */

    public void update(double dt) {
        dt = Math.min(Math.max(dt, 0), .06);
        clock += dt;
        px = follow(px, pointerX, 4, dt);
        py = follow(py, pointerY, 4, dt);
        chase = clock;
        double tm = mod(clock, L);
        if (joinAt >= 0 && leftAt < 0 && quiet(tm)) {
            leftAt = clock;
            owner = tm < STEAL || tm >= CATCH ? 0 : 1;
            lead = offset(0, clock) > offset(1, clock) ? 0 : 1;
            for (int i = 0; i < 2; i++) { late[i] = offset(i, clock) / Route.SPEED; phase[i] = PHASE[i] - Route.STEPS * late[i]; }
            route.leave(clock + Math.max(late[0], late[1]) + .15);
            layRail();
            double at = route.cycles(route.atStairs);
            for (int i = 0; i < 2; i++) phaseGoal[i] = Math.round((at + phase[i]) * 2) / 2. - at;
        }
        if (leftAt >= 0 && hallAt < 0 && clock > route.atHall + 1.2) { hallAt = clock; chaseShift = (owner == 0 ? 16 : lead == 1 ? 7 : 11.8) - clock; }
        if (hallAt >= 0) chase = clock + chaseShift;
        doors(dt);
        if (sentAt >= 0) thrown(dt); else run(dt);
        dust(dt);
        camera(dt);
    }

    /** True when nobody is in the air and the pizza is in a hand, so that they can turn off the lap. */
    private static boolean quiet(double t) {
        if (t > STEAL - .45 && t < STEAL + .4 || t > TOSS - .25 && t < CATCH + .1) return false;
        // one runs well in front and stays there, so nobody has to pass the other one at the door
        double ahead = Math.signum(offset(0, t) - offset(1, t));
        for (double k = 0; k < .7; k += .3) if (ahead * (offset(0, t + k) - offset(1, t + k)) < .8) return false;
        for (double[][] who : JUMPS) for (double[] j : who) if (Math.abs(t - j[0]) < j[1] / 2 + .12) return false;
        return true;
    }

    private static double offset(int i, double t) { return (i == 0 ? X_MONA : X_MELLY).at(t); }

    private void doors(double dt) {
        double goal = .32 * hover;
        if (sentAt >= 0) goal = clock - sentAt < .95 ? 1.5 : 0;
        else if (leftAt >= 0) goal = clock > route.atDoor - .55 ? 1.72 : 0;
        else if (joinAt >= 0) goal = .5;
        if (goal > 1 && doorGoal <= 1 && sentAt < 0) cues.add(Cue.DOOR);
        doorGoal = goal;
        boolean slam = sentAt >= 0 && goal == 0;
        double k = slam ? 260 : goal > 1 ? 190 : 60, c = slam ? 9 : goal > 1 ? 13 : 13;
        for (int i = 0; i < 4; i++) {
            doorSpeed += ((goal - doorAngle) * k - doorSpeed * c) * dt / 4;
            doorAngle += doorSpeed * dt / 4;
            if (doorAngle < 0) {
                if (slam && !slammed) { slammed = true; shake = 1; cues.add(Cue.SLAM); }
                doorAngle = 0; doorSpeed = -doorSpeed * .25;
            }
        }
        shake = follow(shake, 0, 6, dt);
    }

    /* ---------- the runners ---------- */

    private static double step(double c) { return mod(c * 2 - LOW * 2, 1); }
    private static double hipAt(int i, double c) { return HIP[i] + BOB[i] * RISE.at(step(c)); }

    /** The sole stays on the moving ground and the whole leg slides up into the body as the body drops: {swing, slide z, slide y}. */
    private static double[] plant(int i, double p) { return planted(i, p, 1); }
    private static double[] planted(int i, double p, double stretch) {
        double z = ZF - TRAVEL * p / DS, c = ZF - TRAVEL / 2;
        z = clamp(c * stretch + (z - c) * stretch, -11, 11);
        double th = Math.asin(-z / 12);
        return new double[] {th, 0, 12 * Math.cos(th) + 2 * Math.abs(Math.sin(th)) - hipAt(i, p)};
    }

    /** stretch: speed over the ground compared with the lap. The planted foot follows it, so it never slides. */
    private double[] leg(int i, double p, double stretch) {
        p = mod(p, 1);
        if (p <= DS) return planted(i, p, stretch);
        double[] o = {air[i][0].at(p), air[i][1].at(p), air[i][2].at(p)};
        double a = 1 - ss(DS, DS + .2, p), b = ss(.8, 1, p);
        if (a > 0) add(o, planted(i, DS, stretch), plant(i, DS), a);
        if (b > 0) add(o, planted(i, 0, stretch), plant(i, 0), b);
        return o;
    }
    private static void add(double[] o, double[] a, double[] b, double k) { for (int q = 0; q < 3; q++) o[q] += (a[q] - b[q]) * k; }

    /** Swing and length of a leg whose sole is dz in front of and dy above the hip, in pixels. */
    private static double[] polar(double dz, double dy) {
        double th = Math.atan2(-dz, -dy);
        return new double[] {th, Math.min(12.6, Math.hypot(dz, dy + 2.1 * Math.abs(Math.sin(th))))};
    }

    private static final double STAND = .33;
    /** The swing of a foot from one stair to the one after next: angle, then length. The foot rises straight up behind the hip and only then goes forward, so a stiff leg clears two edges. */
    private interface Swing { double at(double u, double from, double to); }
    private static final Swing[] SWING_UP = {(u, a, b) -> path(1.91, -3.15, 0, a, .25, .46, .5, .49, .75, .53, 1, b).at(u), (u, a, b) -> path(-3.65, 45.5, 0, a, .25, 10.74, .5, 8.69, .75, 6.15, 1, b).at(u)};

    /** Foot on the stairs. It stands on every second step for a third of a cycle, then swings back, through and up to the one after next. */
    private double[] climb(double steps, double late, double hipY, double z) {
        double c = steps + late, n = Math.floor(c), p = c - n, t = (n - late) * 2;
        double[] o;
        if (p < STAND) o = polar((z - treadZ(t)) * 16, (tread(t) - hipY) * 16);
        else {
            // both ends of the swing move with the body, so the foot leaves and meets the steps without a jump
            double u = (p - STAND) / (1 - STAND), gone = (p - STAND) * 16, left = (1 - p) * 16;
            double[] a = polar((z - treadZ(t)) * 16 + gone, (tread(t) - hipY) * 16 + gone), b = polar((z - treadZ(t + 2)) * 16 - left, (tread(t + 2) - hipY) * 16 - left);
            o = new double[2];
            for (int q = 0; q < 2; q++) o[q] = SWING_UP[q].at(u, a[q], b[q]);
        }
        double s = 12 - o[1];
        return new double[] {o[0], Math.sin(o[0]) * s, Math.cos(o[0]) * s};
    }
    private static double tread(double n) { return clamp(n * .5 + .5, 0, 5); }
    private static double treadZ(double n) { return -5.25 - n * .5; }

    private static final class Pose { double ph, u, up, a, sq, yaw, roll, v, side; }
    private final Pose[] pose = {new Pose(), new Pose()};

    private static double whip(double x) { return Math.tanh(1.7 * Math.cos(TAU * x)) / Math.tanh(1.7); }

    private void body(int i, double t, double g, double dive, double spin, double trip) {
        Rig p = rig[i];
        Pose o = pose[i];
        Route.Spot s = spot[i];
        double c = cyc[i], ph = TAU * c, y = 0, a = 0, sq = 0, tm = mod(t, L);
        for (double[] j : JUMPS[i]) {
            double u = (tm - j[0]) / j[1] + .5;
            if (u > 0 && u < 1) y += 4 * j[2] * u * (1 - u);
            a = Math.max(a, win(tm, j[0] - j[1] / 2 - .05, j[0] - j[1] / 2 + .1, j[0] + j[1] / 2 - .1, j[0] + j[1] / 2 + .05));
            sq += bump(tm, j[0] - j[1] / 2 - .04, .13) * .7 + bump(tm, j[0] + j[1] / 2 + .05, .15) - bump(tm, j[0] - j[1] / 4, .16) * .6;
        }
        y *= hallAt < 0 ? g : g * .85; a *= g; sq *= g;   // a little lower in the hall, the brackets of the columns are above
        double u = step(c), up = RISE.at(u), run = 1 - a * .8, pitch = .62 * dive, st = s.stairs;
        double hip = lerp(lerp(hipAt(i, c), 11.7 + .5 * Math.sin(ph * 2), st), 12, a);
        double k = Math.max(a, dive), fl = .2 * Math.sin(ph * 2), stretch = s.speed / Route.SPEED;
        for (int q = 0; q < 2; q++) {
            boolean first = q == 0 == (i == 0);
            double[] l = leg(i, c + q * .5, stretch);
            if (st > 0) {
                // the leg keeps its beat of the run: one foot takes the even stairs, the other one the odd ones
                double start = phaseAtStairs(i) + .5, late = Math.round(2 * mod(start + q * .5, 1)) % 2 / 2.;
                double[] m = climb(c - start, late, s.y + hip / 16, s.z);
                for (int e = 0; e < 3; e++) l[e] = lerp(l[e], m[e], st);
            }
            double th = lerp(first ? -.95 : 1.15, .3 + (first ? fl : -fl), dive), side = q == 0 ? -1 : 1;
            Rig.Node n = q == 0 ? p.legR : p.legL;
            n.pos.set((float) (side * 2), (float) (l[2] * (1 - k)), (float) (l[1] * (1 - k)));
            n.turn(lerp(l[0], th, k), 0, side * -.045);
        }
        o.side = Math.sin(s.head);
        p.hips.pos.y = (float) hip;
        p.root.pos.set((float) s.x, (float) (s.y + y), (float) s.z);
        p.root.turn(0, s.head - .14 * o.side + spin, 0);
        double v = whip(c - .805), vl = whip(c - .82);
        p.hips.turn(pitch, .09 * v * run, 0);
        double lean = LEAN[i] + .13 * (1 - up) * run * (1 - st) + .07 * st + .1 * a * (1 - dive) + .14 * sq + .1 * trip, yaw = -TWIST[i] * vl * run;
        double roll = -.1 * vl * run + trip * .22 * Math.sin(ph + .6) - .16 * s.bend * run;
        p.torso.turn(lean, yaw, roll);
        p.torso.pos.y = (float) (lerp(-.8, 1.35, up) * run * (1 - st * .7) - 1.2 * sq);
        stretch(p, 1 + .085 * (up - .5) * run - .11 * sq);
        o.ph = ph; o.u = u; o.up = up; o.a = a; o.sq = sq; o.yaw = yaw; o.roll = roll; o.v = v;
    }

    /** A foot that would be in the ground lifts the whole figure. The sole may be as deep as the outer layer of the skin is thick. */
    private void stand(Rig p, double ground) {
        p.update();
        double low = 9;
        for (Rig.Node n : new Rig.Node[] {p.legR, p.legL}) for (int k = 0; k < 4; k++) low = Math.min(low, n.world.transformPosition(goal.set((k & 1) * 4.46f - 2.23f, -12.25f, (k >> 1) * 4.46f - 2.23f)).y - ground);
        if (low < -.02) p.root.pos.y -= (float) (low + .02);
    }

    private static void stretch(Rig p, double s) {
        float w = (float) (1 - (s - 1) * .5), h = (float) (12 * s);
        p.chest.size.set(w, (float) s, w);
        p.chest.pos.y = p.head.pos.y = h;
        p.armR.pos.set(-5.5f, h - 2, 0);
        p.armL.pos.set(5.5f, h - 2, 0);
    }

    private double phaseAtStairs(int i) { return route.cycles(route.atStairs) + phaseGoal[i]; }

    /** up: share of stairs. There the hands swing higher, because the next stairs are right in front of them. */
    private static double[] pump(double v, double side, double up) {
        double e = Math.abs(v);
        double[] to = v > 0 ? BACK : FRONT;
        return new double[] {lerp(HANG[0], to[0], e) - up * (1.7 + (v > 0 ? -.8 : 0) * e), side * lerp(HANG[1], to[1], e), side * lerp(HANG[2], to[2], e)};
    }
    private static double[] mix(double[] a, double k, double x, double y, double z) { return new double[] {lerp(a[0], x, k), lerp(a[1], y, k), lerp(a[2], z, k)}; }
    private static void arm(Rig.Node n, double[] q) { n.turn(q[0], q[1], q[2]); }

    private final org.joml.Quaternionf qh = new org.joml.Quaternionf(), qi = new org.joml.Quaternionf();

    /** The head stays level whatever the body does. */
    private void head(int i, double yaw, double nod) {
        Rig p = rig[i];
        Pose b = pose[i];
        double lag = RISE.at(mod(b.u - .09, 1)) - b.up, g = 1 - b.a, hs = 1 + .07 * (b.up - .5) * g - .06 * b.sq;
        p.head.pos.y += (float) (1.1 * lag * g);
        float w = (float) (1 - (hs - 1) * .5);
        p.head.size.set(w, (float) hs, w);
        qi.set(p.hips.turn).mul(p.torso.turn).invert();
        qh.rotationYXZ((float) (yaw + b.yaw * .12), (float) (nod + .05 + .15 * (1 - b.up) * g - .04 * g + .14 * b.sq), (float) (b.roll * .5 + .075 * Math.sin(b.ph - .5) * g));
        qi.mul(qh, p.head.turn);
    }

    private final Vector3f handM = new Vector3f(), handL = new Vector3f(), goal = new Vector3f();
    private final Vector3f pizza = new Vector3f();
    private double pizzaRoll, pizzaYaw;

    private void run(double dt) {
        double t = mod(chase, L), j = leftAt < 0 ? 0 : ss(0, 1.1, clock - leftAt), w = hallAt < 0 ? 0 : ss(0, 1.2, clock - hallAt), g = 1 - j * (1 - w), alone = 1 - g;
        for (int i = 0; i < 2; i++) {
            double file = i == lead ? .32 : -.32, e = 1e-2;
            double d = lerp(offset(i, chase) / Route.SPEED, file, alone), d2 = lerp(offset(i, chase + e) / Route.SPEED, file, alone);
            Route.Spot s = spot[i];
            route.at(clock + d, s);
            double lane = lerp(LANE[i], lerp(THROUGH, LANE[i] * 1.15, Math.min(1, s.stairs)), alone) * (1 + (1 - alone) * ((i == 0 ? .3 : 0) * win(t, STEAL - .4, STEAL, STEAL + .3, STEAL + .8) + .25 * win(t, HF - 1.1, HF - .7, HF - .5, HF - .1))), cos = Math.cos(s.head), sin = Math.sin(s.head);
            s.x += lane * -cos; s.z += lane * sin;
            s.speed *= (1 + (d2 - d) / e) * (1 + s.bend * lane / Route.R * (leftAt < 0 ? 1 : 0));
            lastCyc[i] = cyc[i];
            if (leftAt < 0) cyc[i] = clock * Route.STEPS + PHASE[i];
            else cyc[i] = route.cycles(clock + d) + lerp(phase[i], phaseGoal[i], ss(0, Math.max(.5, Math.min(1.4, route.atStairs - .2 - leftAt)), clock - leftAt));
        }
        double dive = g * win(t, LUNGE - .28, LUNGE - .06, LUNGE + .14, LUNGE + .42), trip = g * win(t, LUNGE + .3, LUNGE + .5, 3.3, 3.8), spin = leftAt >= 0 && hallAt < 0 || t > SPIN + .34 ? 0 : TAU * ss(SPIN - .34, SPIN + .34, t);   // no pirouette on the way through the door and up the stairs
        body(0, chase, g, 0, 0, 0);
        body(1, chase, g, dive, spin, trip);
        for (int i = 0; i < 2; i++) if (spot[i].y < 1e-9 || spot[i].y > Route.UP - 1e-9) stand(rig[i], spot[i].y);
        Pose A = pose[0], B = pose[1];
        double mh = clamp(1 - ss(STEAL - .04, STEAL + .2, t) + ss(CATCH - .6, CATCH - .22, t)), lh = win(t, STEAL - .1, STEAL + .25, TOSS + .05, TOSS + .3);
        mh = lerp(owner == 0 ? 1 : 0, mh, leftAt < 0 ? 1 : g); lh = lerp(owner == 1 ? 1 : 0, lh, leftAt < 0 ? 1 : g);
        double rage = g * win(t, 5.9, 6.3, 7.7, 8.15), reach = g * win(t, 4.2, 4.7, STEAL, STEAL + .25), swipe = g * win(t, 8.3, 8.55, 8.8, 9.15);
        double pair = g * win(t, HF - .75, HF - .4, HF + .5, HF + .9), raise = g * win(t, HF - .5, HF - .16, HF + .14, HF + .5), five = g * win(t, HF - .2, HF - .03, HF + .04, HF + .2);
        double wind = g * bump(t, TOSS - .16, .2), taunt = g * win(t, 6.3, 6.65, 7.6, 7.95), show = g * win(t, 8.5, 8.7, 8.85, 9.15), cheer = g * win(t, 3, 3.25, 3.7, 4);
        double steal = g * win(t, STEAL - .1, STEAL + .06, STEAL + .3, STEAL + .55), fx = Math.sin(spot[1].head), fz = Math.cos(spot[1].head);
        double grasp = .75 * alone;                                     // on the way to class the one behind stretches out for the slice
        // Mona
        double[] r = pump(A.v, -1, spot[0].stairs), l = pump(-A.v, 1, spot[0].stairs);
        r = mix(r, rage, -2.65 + .3 * Math.sin(A.ph * 2), 0, -.35); l = mix(l, rage, -2.65 - .3 * Math.sin(A.ph * 2), 0, .35);
        r = mix(r, swipe, -1.6 + .1 * A.v, .25, -.1); l = mix(l, swipe, -1.45, -.2, .15);
        if (lead == 1) r = mix(r, grasp, -1.7 + .16 * A.v, 0, -.05);
        r = mix(r, mh, lerp(-1.3, -1.8 - .4 * A.up, cheer) - .14 * A.up - .8 * spot[0].stairs, 0, -.3); l = mix(l, A.a * (1 - rage) * (1 - raise), -.3, 0, 1);
        r = mix(r, raise, -2.75, 0, -.35);
        arm(rig[0].armR, r); arm(rig[0].armL, l);
        // Melly
        double wm = Math.sin(B.ph);
        r = pump(B.v, -1, spot[1].stairs); l = pump(-B.v, 1, spot[1].stairs);
        r = mix(r, trip, -1.3 + .9 * wm, 0, -1.1); l = mix(l, trip, -1.3 - .9 * wm, 0, 1.1);
        r = mix(r, reach, -1.85 + .1 * B.v, 0, -.05); l = mix(l, reach, -1.5 - .15 * B.v, 0, .1);
        if (lead == 0 && owner == 0) r = mix(r, grasp, -1.75 + .16 * B.v, 0, -.05);
        r = mix(r, dive, -2.75, 0, -.12); l = mix(l, dive, -2.75, 0, .12);
        r = mix(r, lh, lerp(lerp(lerp(-1.3, -1.75 - .4 * B.up, taunt), -2.5, show), .75, pair) - .14 * B.up + .8 * wind - .8 * spot[1].stairs, 0, lerp(-.3, -.4, pair));
        l = mix(l, B.a * (1 - dive) * (1 - reach) * (1 - raise), -.2, 0, 1.1);
        l = mix(l, steal, .75, 0, .1);                                  // the free arm goes back, out of the way of the one who is robbed
        l = mix(l, raise, -2.75, 0, .35);
        arm(rig[1].armR, r); arm(rig[1].armL, l);
        // heads: level, a little late, glances on the beats
        double back = g * (win(t, .8, 1.05, 1.5, 1.8) + win(t, 4.1, 4.4, 5.2, 5.5)), sky = g * win(t, TOSS + .08, TOSS + .35, CATCH - .1, CATCH + .2);
        double over = alone * win(mod(clock - leftAt, 2.6), .7, .95, 1.4, 1.7);
        head(0, A.side * (-.42 * g - 1.05 * back - .5 * pair - .5 * cheer) + (lead == 0 ? 1.1 * over : 0), -.5 * sky - .18 * rage - .1 * back);
        head(1, B.side * (-.34 * g - 1.05 * taunt + .3 * pair + .12 * reach) + (lead == 1 ? 1.1 * over : 0), -.12 * reach - .3 * sky - .12 * pair + .1 * dive);
        for (Rig p : rig) p.update();
        // hands that touch
        if (five > 0) {
            Vector3f a = rig[0].root.pos, b = rig[1].root.pos;
            double h = spot[0].head;
            goal.set((float) ((a.x + b.x) / 2 + .14 * Math.sin(h)), a.y + 2.1f, (float) ((a.z + b.z) / 2 + .14 * Math.cos(h)));
            float sx = (float) (.04 * Math.cos(h)), sz = (float) (-.04 * Math.sin(h));   // the palms meet, they do not go through each other
            goal.add(sx, 0, sz); rig[0].aim(rig[0].armR, goal, five); goal.add(-2 * sx, 0, -2 * sz); rig[1].aim(rig[1].armL, goal, five);
            for (Rig p : rig) p.update();
        }
        rig[0].hand(rig[0].armR, handM);
        double grab = g * win(t, STEAL - .36, STEAL - .04, STEAL + .02, STEAL + .28);
        if (grab > 0) { goal.set(handM).add((float) (.45 * fx), .2f, (float) (.45 * fz)); rig[1].aim(rig[1].armR, goal, grab); rig[1].update(); }
        rig[1].hand(rig[1].armR, handL);
        beside(handM, spot[0].head); beside(handL, spot[1].head + spin * g);
        double hopM = .13 * RISE.at(mod(A.u - .14, 1)) * (1 - A.a), hopL = .13 * RISE.at(mod(B.u - .14, 1)) * (1 - B.a), fly = (t - TOSS) / (CATCH - TOSS), st = ss(STEAL - .02, STEAL + .16, t);
        double wa = wobble(A, Math.max(cheer, show), pair), wb = wobble(B, Math.max(cheer, show), pair);
        boolean settled = leftAt >= 0 && w < .02;
        if (settled ? owner == 0 : t < STEAL - .02 || t >= CATCH) { pizza.set(handM).add(0, (float) hopM, 0); pizzaRoll = wa; }
        else if (settled || t < TOSS) { double q = settled ? 1 : st; handM.lerp(handL, (float) q, pizza).add(0, (float) lerp(hopM, hopL, q), 0); double round = settled ? 0 : win(t, STEAL - .04, STEAL + .06, STEAL + .16, STEAL + .42); pizza.add((float) (.62 * round * fx), (float) (.2 * round), (float) (.62 * round * fz)); pizzaRoll = lerp(wa, wb, q); }   // around the chest of the thief, not through it
        else { front(1, handL, ss(-.05, .1, fly)); front(0, handM, 1 - ss(.8, 1, fly)); handL.lerp(handM, (float) fly, pizza).add(0, (float) (lerp(hopL, hopM, fly) + (hallAt < 0 ? 5.2 : 3.8) * fly * (1 - fly)), 0); double round = Math.sin(Math.PI * Math.pow(fly, .6)); pizza.add((float) (.7 * round * fx), 0, (float) (.7 * round * fz)); pizzaRoll = lerp(wb, wa, fly) - TAU * 2 * ss(.02, .9, fly); }   // the hall is lower than the sky
        double toCamera = Math.atan2(eye.x - piece * 32 * -1 * 0 - pizza.x, eye.z - pizza.z);
        pizzaYaw = toCamera * .8 - .25 + (t > STEAL && t < TOSS ? spin * g : 0);
        for (int i = 0; i < 2; i++) feet(i);
    }

    /** While the slice flies, its ends are places beside the two and not their hands, because a hand that has let go swings on through the body. */
    private void front(int i, Vector3f hand, double k) {
        double h = spot[i].head;
        Vector3f p = rig[i].root.pos;
        goal.set((float) (p.x - .65 * Math.cos(h) + .7 * Math.sin(h)), p.y + 1.3f, (float) (p.z + .65 * Math.sin(h) + .7 * Math.cos(h)));
        hand.lerp(goal, (float) k);
    }

    /** The slice is held a little outside and in front of the hand, clear of chest and head. */
    private static void beside(Vector3f hand, double h) { hand.add((float) (-.15 * Math.cos(h) + .1 * Math.sin(h)), 0, (float) (.15 * Math.sin(h) + .1 * Math.cos(h))); }

    private static double wobble(Pose b, double show, double pair) { return .42 * (RISE.at(mod(b.u - .14, 1)) - .5) * (1 - b.a) - .5 + .45 * show + .6 * pair; }

    /* ---------- dust under every landing foot ---------- */

    private static final int GRAINS = 160;
    private final float[][] grain = new float[GRAINS][8];
    private int next;
    private long seed;

    private float some() { return (float) rnd(seed++ % 9973); }

    private void feet(int i) {
        if (pose[i].a > .3 || Math.abs(cyc[i] - lastCyc[i]) > .4) return;
        if (Math.floor(cyc[i] * 2) == Math.floor(lastCyc[i] * 2)) return;
        boolean right = Math.floorMod((long) Math.floor(cyc[i] * 2), 2) == 0;
        Route.Spot s = spot[i];
        double side = right ? .13 : -.13, fx = s.x - Math.cos(s.head) * side + Math.sin(s.head) * .25, fz = s.z + Math.sin(s.head) * side + Math.cos(s.head) * .25;
        puff(fx, s.y, fz, s.stairs > .3 || s.y > 4 ? 4 : 7, s.head, .8);
        if (joinAt >= 0) cues.add(Cue.STEP);
    }

    private void puff(double x, double y, double z, int n, double head, double back) {
        for (int k = 0; k < n; k++) {
            float[] g = grain[next = (next + 1) % GRAINS];
            g[0] = (float) (x + (some() - .5) * .22); g[1] = (float) y + .05f; g[2] = (float) (z + (some() - .5) * .22);
            g[3] = (float) (-Math.sin(head) * back * some() + (some() - .5) * .8); g[4] = .9f + some() * 1.3f; g[5] = (float) (-Math.cos(head) * back * some() + (some() - .5) * .8);
            g[6] = .55f; g[7] = .035f + some() * .045f;
        }
    }

    private void dust(double dt) {
        float d = (float) dt;
        for (float[] g : grain) if (g[6] > 0) { g[6] -= d; g[4] -= 4.2f * d; for (int q = 0; q < 3; q++) g[q] += g[3 + q] * d; }
    }

    /* ---------- thrown out of the door ---------- */

    private static final double[][] OUT = {{12.05, 3.0, .28}, {13.95, 2.45, .56}};

    private void thrown(double dt) {
        double e = clock - sentAt;
        for (int i = 0; i < 2; i++) {
            Rig p = rig[i];
            double go = OUT[i][2], u = clamp((e - go) / .62), since = e - go - .62, land = since < 0 ? 0 : bump(since, .07, .14) + .35 * bump(since, .36, .16), calm = ss(.25, .9, since);
            double x = lerp(13, OUT[i][0], ss(.58, 1, u)), z = lerp(-3, OUT[i][1], u), y = u <= 0 ? -9 : 4 * 1.05 * u * (1 - u) + .22 * Math.sin(Math.PI * clamp((since - 1.1) / .36));
            double turn = TAU * ss(0, 1, u), breathe = Math.sin(clock * 2.1 + i * 1.7), about = ss(1.1, 1.5, since), head = Math.PI + (i == 0 ? .35 : -.3) + (i == 0 ? 2.1 : 2.35) * about;
            // the flip goes around the middle of the body
            double cy = .95;
            p.root.turn(0, head, 0);
            p.root.turn.rotateX((float) -turn);
            p.root.pos.set((float) (x + cy * Math.sin(turn) * Math.sin(head)), (float) (y + cy * (1 - Math.cos(turn))), (float) (z + cy * Math.sin(turn) * Math.cos(head)));
            double tuck = Math.sin(Math.PI * u), squash = land, outside = ss(.52, .75, u);   // arms stay close until the door is behind them
            p.hips.pos.y = (float) (12 - 3.4 * squash);
            p.hips.turn(0, 0, 0);
            p.torso.pos.y = (float) (-1.1 * squash);
            p.torso.turn(.25 * squash + .5 * tuck + .02 * breathe, 0, 0);
            stretch(p, 1 - .12 * squash + .012 * breathe);
            for (int q = 0; q < 2; q++) {
                double side = q == 0 ? -1 : 1;
                Rig.Node n = q == 0 ? p.legR : p.legL, a = q == 0 ? p.armR : p.armL;
                n.pos.set((float) (side * 2), (float) (3.4 * squash), 0);
                n.turn(-1.2 * tuck, 0, side * (.05 + .12 * squash));
                double shrug = since < 0 ? 0 : win(mod(since + i * 2.2, 5.4), 1.2, 1.5, 2.3, 2.7);
                a.turn(-2.3 * tuck - .5 * squash - .55 * shrug + .03 * breathe, 0, side * (.08 + .9 * tuck * outside + .5 * squash + .75 * shrug));
            }
            double glance = since < 0 ? 0 : win(mod(since + i * 2.2, 5.4), .9, 1.2, 2.6, 3);
            p.head.size.set(1);
            p.head.turn(-.1 * calm + .3 * tuck + .25 * squash, (i == 0 ? .75 : -.9) * glance, .06 * breathe * calm + (i == 0 ? .12 : -.12) * glance);
            if (since >= 0 && since - dt < 0) { puff(x, 0, z, 9, 0, .1); cues.add(Cue.LAND); }
            p.update();
        }
        rig[0].hand(rig[0].armR, handM);
        pizza.set(12.9f, .06f, 4.1f);
        pizzaYaw = .5; pizzaRoll = -Math.PI / 2;
        if (e < 1.5) { double u = clamp((e - .02) / .9); pizza.set((float) lerp(13, 12.9, u), (float) (.06 + 4 * 1.9 * u * (1 - u)), (float) lerp(-2, 4.1, u)); pizzaRoll = -Math.PI / 2 + TAU * 2 * (1 - u); }
    }

    /* ---------- camera ---------- */

    private final Vector3f e2 = new Vector3f(), l2 = new Vector3f();

    private void camera(double dt) {
        double k = ss(0, 1, arrived()), a = TAU * clock / L;
        fov = 50;
        if (place == Place.LOADING) { eye.set(9, 2.65f, 19.6f); look.set(9, 2.9f, 4.6f); fov = LOADING_FOV; }
        else if (place == Place.MENU || board(place)) {
            boolean back = place == Place.MENU && board(from);
            Place p = back ? from : place;
            double[][][] trip = trip(p);
            double u = back ? 1 - k : k;
            along(trip[0], u, e2); along(trip[1], u, l2);
            if (from == Place.MENU || back) { eye.set(e2); look.set(l2); }
            else { along(trip[0], 1, e2); along(trip[1], 1, l2); fromEye.lerp(e2, (float) k, eye); fromLook.lerp(l2, (float) k, look); fov = lerp(fromFov, 50, k); }
            double free = board(place) || back ? 1 - u : 1;
            sway(free * (from == Place.LOADING ? k : 1), a);
        } else if (place == Place.JOIN) joinCamera(k);
        else {
            double e = clock - sentAt;
            eye.set(9.9f, 1.75f, 9.4f); look.set(9.9f, 1.95f, 0);
            sway(.6, a);
            double s = .09 * shake;
            eye.add((float) (s * Math.sin(e * 71)), (float) (s * Math.sin(e * 83 + 1)), 0);
        }
        double room = place == Place.JOIN ? 1 - ss(-3, 2, eye.z) : board(place) ? arrived() : board(from) && place == Place.MENU ? 1 - arrived() : 0;
        bright = 1 + (place == Place.MULTI || from == Place.MULTI && place == Place.MENU ? .5 : .75) * ss(0, 1, room);
        inside = place == Place.JOIN && eye.z < 3 && eye.x > 0 && leftAt >= 0 || piece > 0 || inside && place == Place.JOIN;
    }

    private void sway(double k, double a) {
        eye.add((float) (k * (.3 * px + .12 * Math.sin(a))), (float) (k * (-.14 * py + .05 * Math.sin(a * 2))), 0);
        look.add((float) (k * .1 * px), (float) (k * -.06 * py), 0);
    }

    private final Fn[] rail = new Fn[3];

    /** The camera waits by the door until the pair is on the stairs, so that every step can be seen, and then flies up behind them. */
    private void layRail() {
        double a = route.atDoor, b = route.atStairs, c = route.atTop, h = route.atHall;
        double[][] k = {{a - .8, 12.4, 1.75, 6.6}, {b - .1, 13, 1.65, 1.7}, {b + .7, 13.1, 1.7, -2.3}, {c + .1, 13.6, 2.7, -3.3}, {c + .75, 13.8, 5.7, -6.4}, {h + .2, 11.6, 7.1, -8.6}, {h + .9, 7.6, 6.95, -7.4}, {h + 2, 1, 6.75, -6.15}};
        for (int q = 0; q < 3; q++) {
            double[] keys = new double[k.length * 2];
            for (int i = 0; i < k.length; i++) { keys[i * 2] = k[i][0]; keys[i * 2 + 1] = k[i][q + 1]; }
            rail[q] = path(0, 0, keys);
        }
    }

    private void joinCamera(double k) {
        double t = leftAt < 0 ? -1 : clamp(clock, route.atDoor - .8, route.atHall + 2);
        if (leftAt < 0) e2.set(12.4f, 1.75f, 6.6f); else e2.set((float) rail[0].at(t), (float) rail[1].at(t), (float) rail[2].at(t));
        route.at(clock, mid);
        double hx = mid.x, hall = leftAt < 0 ? 0 : ss(route.atHall + .1, route.atHall + 1.7, clock);
        l2.set((float) lerp(12.8, mid.x, leftAt < 0 ? .5 : lerp(.62, 1, ss(-.4, .5, clock - route.atDoor))), (float) (mid.y + 1.15), (float) (leftAt < 0 ? 0 : lerp(lerp(0, mid.z, .5), mid.z, ss(-.4, .5, clock - route.atDoor))));
        if (leftAt >= 0) { double aside = ss(2.2, 5.2, -e2.z) * (1 - ss(route.atHall - .7, route.atHall + .3, clock)); e2.x += (float) (1.5 * aside); e2.y += (float) (.35 * aside); }
        if (hall > 0) {
            eye.set((float) hx + .1f, 6.75f, -6.15f);
            e2.lerp(eye, (float) hall);
            goal.set((float) hx - .15f, 6.35f, -13);
            l2.lerp(goal, (float) hall);
        }
        if (k < 1) { fromEye.lerp(e2, (float) k, eye); fromLook.lerp(l2, (float) k, look); } else { eye.set(e2); look.set(l2); }
        // the pair can cross the way of the camera in the yard: go over them, not through a head
        double yard = leftAt < 0 ? 1 : 1 - ss(route.atDoor - 1.3, route.atDoor - .4, clock), up = 0;
        if (yard > 0) for (Rig r : rig) up = Math.max(up, 1 - ss(1, 3.2, Math.hypot(eye.x - r.root.pos.x, eye.z - r.root.pos.z)));
        eye.y += (float) (2.1 * up * yard);
        fov = lerp(fromFov, 50, k);
        // numbers stay small however long the wait is
        piece = hall >= 1 ? (int) Math.max(0, Math.floor((8 - hx) / 32)) : 0;
    }

    /** Direction of the camera, fitted so that the middle 16:9 part of the picture is the same in every window. */
    public Matrix4f view(double width, double height, Matrix4f projection, Matrix4f out) {
        double wide = width / height, t = Math.tan(Math.toRadians(fov) / 2);
        if (wide < 16 / 9.) t *= 16 / 9. / wide;
        projection.setPerspective((float) (2 * Math.atan(t)), (float) wide, .06f, 260);
        return projection.mul(out.identity().lookAt(eye.x + piece * 32, eye.y, eye.z, look.x + piece * 32, look.y, look.z, 0, 1, 0), out);
    }

    /* ---------- what the graphics card gets ---------- */

    private static final String[] SLICE = {".CCCCCCCCC.", "CcCcCCcCcCC", ".cYYyYYYc..", ".YYRRYYGYY.", "..YRRYYYY..", "..YYYYRRY..", "..GYYYRRY..", "...YRYYY...", "...YYYGY...", "....YYY....", "....YRY....", ".....Y.....", ".....Y....."};
    private final Matrix4f m = new Matrix4f();
    static final float WHITE_U = 250 / 256f, WHITE_V = 250 / 256f;

    /** Runners, slice, dust and flag. They need nothing but the picture of the skins, so they also work before the game has its block textures. */
    void actors(Stream s, java.util.function.Function<Vector3f, float[]> light, boolean school) {
        for (Rig p : rig) { shift(p.root.pos, goal); s.light(light.apply(goal)); drawShifted(p, s); }
        shift(pizza, goal);
        s.light(light.apply(goal));
        m.translation(goal).rotateY((float) pizzaYaw).rotateZ((float) pizzaRoll).scale(.054f);
        if (sentAt >= 0) m.translation(goal).rotateY((float) pizzaYaw).rotateX((float) pizzaRoll).scale(.054f);
        for (int y = 0; y < SLICE.length; y++) for (int x = 0; x < 11; x++) {
            char c = SLICE[y].charAt(x);
            if (c == '.') continue;
            int col = switch (c) { case 'C' -> 0xc9813d; case 'c' -> 0xa8632c; case 'Y' -> 0xffd257; case 'y' -> 0xf3b53b; case 'R' -> 0xc8352b; default -> 0x5c9a4b; };
            float d = c == 'R' || c == 'G' ? 1.1f : c == 'C' || c == 'c' ? 1.2f : .75f;
            s.box(m, x - 5.5f, y - .5f, -d, x - 4.5f, y + .5f, d, WHITE_U, WHITE_V, col, 18);
        }
        for (float[] g : grain) if (g[6] > 0) {
            float r = g[7] * g[6] / .55f;
            goal.set(g[0] + piece * 32, Math.max(g[1], (float) Math.floor(g[1] * 0) + r), g[2]);
            m.translation(goal);
            s.box(m, -r, -r, -r, r, r, r, WHITE_U, WHITE_V, goal.y > 4 ? 0xdccba4 : 0xd2a37c, 0);
        }
        if (inside) return;
        wind = still ? 0 : clock;
        flag(s, light);
        bunting(s, light);
        s.light(light.apply(goal.set(13, 5.4f, .6f)));
        m.identity();
        set(strip, 12.1f, 6.28f, .03f, 12.1f, 4.48f, .03f, 13.9f, 4.48f, .03f, 13.9f, 6.28f, .03f);
        s.quad(m, strip, 0, 64 / 256f, .5f, 192 / 256f, 0xffffff, 10, 1);
        // the pupils stand behind the rail, so they can only be there together with it
        if (school) for (int i = 0; i < pupil.length; i++) cheer(pupil[i], PUPIL[i], i, s, light);
    }

    private static void set(float[] o, float... v) { System.arraycopy(v, 0, o, 0, 12); }

    private void cheer(Rig p, float[] at, int i, Stream s, java.util.function.Function<Vector3f, float[]> light) {
        double beat = clock * (1.5 + .22 * (i % 3)) + at[2], u = mod(beat, 1), hop = i % 3 == 1 ? 0 : Math.max(0, Math.sin(u * Math.PI)) * .16, wave = Math.sin((clock * 1.9 + at[2]) * Math.PI * 2);
        // nobody cheers when somebody is sent out
        double glad = sentAt >= 0 ? 0 : 1;
        hop *= glad;
        // they look after the runners
        double to = clamp(Math.atan2(focus().x - piece * 32 - at[0], 9) * .8, -.9, .9);
        p.root.pos.set(at[0], (float) (5 + hop), -1.75f - i % 2 * .12f);
        p.root.turn(0, to * .35, 0);
        p.hips.pos.set(0, 12, 0);
        p.head.turn(.12, to * .65, .06 * Math.sin(clock * 2.3 + i));
        boolean both = i % 3 == 2, right = i % 2 == 0;
        double up = 2.72 + .1 * Math.sin(clock * 5 + i), side = .28 + .3 * wave;
        p.armR.turn((both || right) && glad > 0 ? -up : -.55, 0, (both || right) && glad > 0 ? -side : -.12);
        p.armL.turn((both || !right) && glad > 0 ? -up : -.55, 0, (both || !right) && glad > 0 ? side : .12);
        p.legR.turn(hop * 1.6, 0, 0); p.legL.turn(-hop * 1.6, 0, 0);
        p.update();
        s.light(light.apply(goal.set(at[0], 6.2f, -1.6f)));
        p.draw(s);
    }

    /** For the animation of the first window: cloth that hangs still keeps the changed part of each picture small, and with it the memory. */
    public boolean still;
    private double wind;

    private static final int[] PENNANT = {0xc9372d, 0xf2b01e, 0x2f68c6, 0x418a38};
    private static final double[] STRING = {-12, -5.5, 1.5, 9};

    /** Little flags on a string along the upper floor. */
    private void bunting(Stream s, java.util.function.Function<Vector3f, float[]> light) {
        m.identity();
        int n = 0;
        for (int b = 0; b + 1 < STRING.length; b++) {
            double from = STRING[b], wide = STRING[b + 1] - from;
            int all = (int) Math.round(wide / .52);
            s.light(light.apply(goal.set((float) (from + wide / 2), 8.6f, .5f)));
            for (int i = 0; i < all; i++, n++) {
                double u1 = (double) i / all, u2 = (i + 1.) / all;
                float x1 = (float) (from + u1 * wide), x2 = (float) (from + u2 * wide), y1 = sag(u1, b), y2 = sag(u2, b), z = .14f;
                set(strip, x1, y1 + .025f, z, x1, y1 - .025f, z, x2, y2 - .025f, z, x2, y2 + .025f, z);
                s.quad(m, strip, WHITE_U, WHITE_V, WHITE_U, WHITE_V, 0xf4ead0, 10, 1);
                // three steps of pixels make a pennant that swings on its string
                double swing = .22 * Math.sin(wind * 2.6 + n * .7) + .1 * Math.sin(wind * 4.3 + n * 1.9);
                float mid = (x1 + x2) / 2, my = (y1 + y2) / 2, d = .1f;
                for (int q = 0; q < 4; q++) {
                    float h = .19f - q * .05f, z1 = z + (float) swing * q * d, z2 = z + (float) swing * (q + 1) * d;
                    set(strip, mid - h, my - q * d, z1, mid - h, my - (q + 1) * d, z2, mid + h, my - (q + 1) * d, z2, mid + h, my - q * d, z1);
                    s.quad(m, strip, WHITE_U, WHITE_V, WHITE_U, WHITE_V, PENNANT[n % 4], 10, 1);
                }
            }
        }
    }

    private float sag(double u, int b) { return (float) (8.93 - 4 * u * (1 - u) * (.42 + .03 * Math.sin(wind * 1.3 + b))); }

    private void shift(Vector3f in, Vector3f out) { out.set(in.x + piece * 32, in.y, in.z); }
    private void drawShifted(Rig p, Stream s) { if (piece > 0) { p.root.pos.x += piece * 32; p.update(); } p.draw(s); if (piece > 0) { p.root.pos.x -= piece * 32; p.update(); } }

    private static final String[] FLAG = {"GGGGGGGGGGGGGGGGGGGGGGGGG", "GRRRRRRRRRRRRRRRRRRRRRRRG", "GRRRRRRRRRRRRRRRRRRRRRRRG", "GRRWWWRWRWRWRRRWRWRWRRRRG", "GRRWRRRWRWRWWRWWRWRWRRRRG", "GRRWWWRWWRRWRWRWRWWWRRRRG", "GRRRRWRWRWRWRRRWRRRWRRRRG", "GRRWWWRWRWRWRRRWRRRWRRRRG", "GRRRRRRRRRRRRRRRRRRRRRRRG", "GRRRRRRRRRRRRRRRRRRRRRRRG", "GGGGGGGGGGGGGGGGGGGGGGGGG"};

    private static final float POLE = 18.7f;

    private void flag(Stream s, java.util.function.Function<Vector3f, float[]> light) {
        s.light(light.apply(goal.set(POLE, 6.5f, 1.5f)));
        m.identity();
        s.box(m, POLE - .06f, 0, 1.44f, POLE + .06f, 8.2f, 1.56f, WHITE_U, WHITE_V, 0xcfd6d8, 0);
        s.box(m, POLE - .12f, 8.2f, 1.38f, POLE + .12f, 8.44f, 1.62f, WHITE_U, WHITE_V, 0xf2b01e, 0);
        float px = .11f;
        for (int x = 0; x < 25; x++) {
            float z0 = wave(x), z1 = wave(x + 1), y0 = drop(x), y1 = drop(x + 1);
            for (int y = 0; y < FLAG.length; y++) {
                char c = FLAG[y].charAt(x);
                int col = c == 'R' ? 0x9e2430 : c == 'G' ? 0xf2b01e : 0xfff3d6;
                float ax = POLE + .06f + x * px, top = 8.1f - y * px;
                System.arraycopy(new float[] {ax, top + y0, 1.5f + z0, ax, top - px + y0, 1.5f + z0, ax + px, top - px + y1, 1.5f + z1, ax + px, top + y1, 1.5f + z1}, 0, strip, 0, 12);
                s.quad(m, strip, WHITE_U, WHITE_V, WHITE_U, WHITE_V, col, 10, 1);
            }
        }
    }
    private final float[] strip = new float[12];
    private float wave(int x) { return (float) (Math.sin(wind * 5.2 - x * .42) * .014 * x + Math.sin(wind * 2.1 - x * .2) * .008 * x); }
    private float drop(int x) { return (float) (-.0011 * x * x + Math.sin(wind * 4.1 - x * .35) * .003 * x); }

    /** Doors and wheels: made of blocks of the game, so they need its textures. props: see Props. */
    void blocks(Stream s, Props props, java.util.function.Function<Vector3f, float[]> light) {
        if (piece > 0) return;
        s.light(light.apply(goal.set(13, 1.5f, .5f)));
        for (int k = 0; k < 2; k++) {
            float hinge = k == 0 ? 12 : 14;
            m.translation(hinge, 0, -.78f).rotateY((float) (k == 0 ? doorAngle : -doorAngle)).translate(k == 0 ? 0 : -1, 0, -.906f);
            props.door(s, m, k);
        }
        s.light(light.apply(goal.set(12.5f, 12.5f, .5f)));
        double a = clock * .55;
        props.wheel(s, m.translation(12.6f, 12.4f, -.35f).rotateZ((float) a), true);
        props.wheel(s, m.translation(14.02f, 13.72f, -.35f).rotateZ((float) (-a * 2 + .2)), false);
        props.wheel(s, m.translation(11.45f, 11.0f + .1f, -.35f).rotateZ((float) (-a * 2 + .35)), false);
    }
}
