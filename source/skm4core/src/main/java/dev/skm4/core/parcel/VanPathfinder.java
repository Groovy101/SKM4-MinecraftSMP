package dev.skm4.core.parcel;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Winding drives for the van, so it comes in from round a corner and leaves the same way instead of only along a straight line.
 * A search on a one-block grid lined up with the van's heading: eight headings, a 45 degree turn only after two straight
 * steps (a van can't spin on the spot), every cell van-wide and van-high, at most a block up or down per step. The path is
 * smoothed, then checked with van-shaped boxes along its heading. When nothing fits, the caller keeps the straight drive.
 */
public final class VanPathfinder {
    private VanPathfinder() {}

    private static final int RADIUS = 44;
    private static final double MAX_COST = 46, TURN_COST = 1.6;
    /** The bit of the drive that gets planned here, past the straight run up to (or away from) the stop. */
    private static final double MIN_LEN = 16, MAX_LEN = 34;
    /** Straight run kept next to the stop so the van lines up with the kerb. */
    static final double STRAIGHT = 7;

    /** The arrival with a planned approach in front of the straight run in, or the plan unchanged. */
    public static VanRoute.Plan arrival(ServerLevel level, ServerPlayer player, VanRoute.Plan plan) {
        List<Vec3> in = plan.in();
        int keep = (int) Math.ceil(STRAIGHT / VanRoute.STEP);
        if (in.size() <= keep + 1) return plan;
        List<Vec3> straight = in.subList(in.size() - keep - 1, in.size());
        Vec3 a = straight.getFirst();
        Vec3 u = VanRoute.forward(plan.yaw());
        // Searched backwards from the start of the straight run: the van drives the result the other way round.
        List<Vec3> back = search(level, player, a, u.scale(-1), VanRoute.left(plan.yaw()).scale(-1));
        if (back == null) return plan;
        Collections.reverse(back);
        List<Vec3> route = new ArrayList<>(back);
        route.addAll(straight.subList(1, straight.size()));
        return new VanRoute.Plan(route, plan.yaw(), plan.stop());
    }

    /** A drive away ahead of the parked van, or null (then it uses the straight exit or reverses out). */
    public static List<Vec3> exit(ServerLevel level, ServerPlayer player, Vec3 stop, float yaw) {
        List<Vec3> ahead = VanRoute.trace(level, stop, VanRoute.forward(yaw), STRAIGHT + VanRoute.HALF_LENGTH);
        if ((ahead.size() - 1) * VanRoute.STEP < STRAIGHT + VanRoute.HALF_LENGTH - 1.0E-3) return null;
        List<Vec3> straight = ahead.subList(0, (int) Math.round(STRAIGHT / VanRoute.STEP) + 1);
        List<Vec3> on = search(level, player, straight.getLast(), VanRoute.forward(yaw), VanRoute.left(yaw));
        if (on == null) return null;
        List<Vec3> route = new ArrayList<>(straight);
        route.addAll(on.subList(1, on.size()));
        return route;
    }

    // ---- free roads (the Gerak car) ----------------------------------------------------------------

    private static final int FREE_RADIUS = 56;
    /** Cells a car searches for its road away, a little each tick. */
    public static final int FREE_NODES = 60_000;
    private static final double FREE_MIN = 14, FREE_MAX = 72, FREE_COST = 115, PIVOT_COST = 4;

    /** Server time all the vehicles' road searches may use in one tick, together (of the 50 ms a tick has). */
    private static final long TICK_BUDGET_NS = 3_000_000L;
    /** A search done all at once (in one tick) stops after this and takes the best road found so far. */
    static final long SYNC_BUDGET_NS = 25_000_000L;
    private static long budgetTick = Long.MIN_VALUE, budgetLeft;

    /** away() all at once, for short searches (a drive in). */
    public static List<Vec3> away(ServerLevel level, Vec3 from, float yaw, List<Vec3> eyes, boolean pivot) {
        FreeSearch search = new FreeSearch(level, from, yaw, eyes, pivot ? PIVOT_COST : -1, 14_000);
        search.runFor(SYNC_BUDGET_NS);
        return search.result();
    }

    /**
     * A road away from `from` to a spot out of sight of every eye (or as far from them as it gets), turning as it needs
     * to: round buildings, along fences, back the way it came. pivot: it may set off in another direction than yaw
     * (a car turning out of a tight spot), at a price. Run a little each tick with step(); result() gives ground points
     * STEP apart, `from` first, or null if it can't move.
     */
    public static final class FreeSearch {
        private final ServerLevel level;
        private final Vec3 from, u, v;
        private final List<Vec3> eyes;
        private final int maxNodes;
        private final Map<Long, Double> best = new HashMap<>(), floor = new HashMap<>();
        private final Map<Long, Node> ends = new HashMap<>();
        private final PriorityQueue<Node> open = new PriorityQueue<>((x, y) -> Double.compare(x.cost, y.cost));
        private int popped;
        private boolean done;
        private List<Vec3> result;

        /** pivotCost: what setting off in another direction than yaw costs per 45 degrees; below 0, never. */
        public FreeSearch(ServerLevel level, Vec3 from, float yaw, List<Vec3> eyes, double pivotCost, int maxNodes) {
            this.level = level;
            this.from = from;
            this.u = VanRoute.forward(yaw);
            this.v = VanRoute.left(yaw);
            this.eyes = eyes;
            this.maxNodes = maxNodes;
            for (int h = 0; h < 8; h++) {
                if (h != 0 && pivotCost < 0) break;
                open.add(new Node(0, 0, h, 2, from.y, Math.min(h, 8 - h) * pivotCost, 0, null));
            }
        }

        /** Searches up to `pops` more cells; true once finished (then result() is ready). */
        public boolean step(int pops) {
            if (done) return true;
            for (int k = 0; k < pops; k++) {
                if (open.isEmpty() || popped++ >= maxNodes) {
                    finish();
                    return true;
                }
                expand(open.poll());
            }
            return false;
        }

        /**
         * Searches for this tick's share of the time budget all the vehicles share (TICK_BUDGET_NS), so many vehicles
         * at once never cost the server more than that. True once finished.
         */
        public boolean stepBudget(long gameTime) {
            if (done) return true;
            if (gameTime != budgetTick) {
                budgetTick = gameTime;
                budgetLeft = TICK_BUDGET_NS;
            }
            if (budgetLeft <= 0) return false;
            long t0 = System.nanoTime(), end = t0 + budgetLeft;
            boolean finished;
            do finished = step(150); while (!finished && System.nanoTime() < end);
            budgetLeft -= System.nanoTime() - t0;
            return finished;
        }

        /** Searches all at once, but for at most `nanos`: then it ends with the best road found so far. */
        public void runFor(long nanos) {
            long end = System.nanoTime() + nanos;
            while (!step(200)) {
                if (System.nanoTime() > end) {
                    finish();
                    return;
                }
            }
        }

        public List<Vec3> result() {
            return result;
        }

        private void expand(Node n) {
            long key = key(n.i, n.j, n.h, n.s, n.y);
            Double seen = best.get(key);
            if (seen != null && seen <= n.cost) return;
            best.put(key, n.cost);
            if (n.len >= FREE_MIN) ends.merge(key(n.i, n.j, 0, 0, n.y), n, (x, y) -> x.cost <= y.cost ? x : y);
            if (n.len >= FREE_MAX) return;
            for (int turn = -1; turn <= 1; turn++) {
                if (turn != 0 && n.s < 2) continue;
                int h = (n.h + turn + 8) % 8;
                int ni = n.i + DIRS[h][0], nj = n.j + DIRS[h][1];
                if (Math.abs(ni) > FREE_RADIUS || Math.abs(nj) > FREE_RADIUS) continue;
                Vec3 at = from.add(u.scale(ni)).add(v.scale(nj));
                double ny = cell(level, floor, ni, nj, at, n.y);
                if (Double.isNaN(ny)) continue;
                double step = (h % 2 == 0) ? 1 : Math.sqrt(2);
                if (h % 2 == 1) {
                    Vec3 mid = from.add(u.scale(n.i + DIRS[h][0] * 0.5)).add(v.scale(n.j + DIRS[h][1] * 0.5));
                    if (Double.isNaN(VanRoute.vanGround(level, mid.x, Math.max(n.y, ny), mid.z))) continue;
                }
                double cost = n.cost + step + (turn != 0 ? TURN_COST : 0);
                if (cost > FREE_COST) continue;
                open.add(new Node(ni, nj, h, turn != 0 ? 1 : Math.min(2, n.s + 1), ny, cost, n.len + step, n));
            }
        }

        private void finish() {
            done = true;
            if (ends.isEmpty()) return;
            // Far from everyone first (cheap), then the few farthest checked for sight lines.
            List<Node> order = new ArrayList<>(ends.values());
            Map<Node, Double> far = new HashMap<>();
            for (Node n : order) far.put(n, nearestEye(eyes, endPoint(from, u, v, n)));
            order.sort((x, y) -> Double.compare(far.get(y) + y.len * 0.2, far.get(x) + x.len * 0.2));
            List<Node> top = new ArrayList<>(order.subList(0, Math.min(70, order.size())));
            Map<Node, Double> scores = new HashMap<>();
            for (Node n : top) {
                Vec3 end = endPoint(from, u, v, n).add(0, 1.2, 0);
                boolean hidden = true;
                for (Vec3 eye : eyes) if (eye.distanceToSqr(end) < 72 * 72 && VanRoute.sees(level, eye, end)) { hidden = false; break; }
                scores.put(n, (hidden ? 100 : 0) + Math.min(40, far.get(n)) + n.len * 0.2 - n.cost * 0.15);
            }
            top.sort((x, y) -> Double.compare(scores.get(y), scores.get(x)));
            for (int k = 0; k < Math.min(8, top.size()); k++) {
                List<Vec3> route = smooth(level, top.get(k), from, u, v);
                if (route == null) route = raw(level, top.get(k), from, u, v);
                if (route != null) {
                    result = route;
                    return;
                }
            }
        }
    }

    /**
     * A drive in to park on `stop` where no straight run fits (a school yard, between houses): the reverse of a road away
     * from it, picked out of sight of eye. Null if no road leads there.
     */
    public static VanRoute.Plan approach(ServerLevel level, Vec3 stop, float start, Vec3 eye) {
        if (!VanRoute.fits(level, stop.x, stop.y, stop.z)) return null;
        // One search that may set off in any direction at no cost: driven the other way round, that is the way it arrives.
        FreeSearch search = new FreeSearch(level, stop, start, eye == null ? List.of() : List.of(eye), 0, 20_000);
        search.runFor(SYNC_BUDGET_NS);
        List<Vec3> road = search.result();
        if (road == null || road.size() < 3) return null;
        List<Vec3> in = new ArrayList<>(road);
        Collections.reverse(in);
        Vec3 a = in.get(in.size() - 3), b = in.getLast();
        float yaw = (float) (Math.atan2(b.z - a.z, b.x - a.x) * 180 / Math.PI) - 90F;
        return new VanRoute.Plan(in, yaw, stop);
    }

    /**
     * The Hahamove van where no straight run fits beside the player: a winding drive in to a spot 4-5 blocks from them,
     * sliding door towards them, with a clear walk from the door. Tries a few spots; null if none has a road in.
     */
    public static VanRoute.Plan windIn(ServerLevel level, ServerPlayer player) {
        if (!player.onGround() || player.isPassenger()) return null;
        Vec3 target = player.position(), eye = player.getEyePosition();
        float start = player.getRandom().nextFloat() * 360;
        int tried = 0;
        long giveUp = System.nanoTime() + 2 * SYNC_BUDGET_NS;
        for (double side : new double[]{4.4, 5.2}) {
            for (int k = 0; k < 8; k++) {
                Vec3 dir = VanRoute.forward(start + k * 45F);
                Vec3 at = target.add(dir.scale(side));
                double y = VanRoute.ground(level, at.x, target.y, at.z, 1.5, 2.5);
                if (!Double.isNaN(y)) y = VanRoute.vanGround(level, at.x, y, at.z);
                if (Double.isNaN(y)) continue;
                Vec3 stop = new Vec3(at.x, y, at.z);
                // Parked with its left (the sliding door) towards the player.
                float yaw = (float) (Math.atan2(-dir.z, -dir.x) * 180 / Math.PI);
                Vec3 door = stop.add(VanRoute.left(yaw).scale(1.7));
                if (Double.isNaN(VanRoute.ground(level, door.x, y, door.z, 1.0, 1.5)) || !VanRoute.walkable(level, door, target)) continue;
                // Room for its nose past the stop.
                if ((VanRoute.trace(level, stop, VanRoute.forward(yaw), 3.0).size() - 1) * VanRoute.STEP < 2.5 - 1.0E-3) continue;
                if (++tried > 6 || System.nanoTime() > giveUp) return null;
                FreeSearch search = new FreeSearch(level, stop, yaw + 180F, List.of(eye), -1, 14_000);
                search.runFor(SYNC_BUDGET_NS);
                List<Vec3> road = search.result();
                if (road == null || road.size() < 3) continue;
                List<Vec3> in = new ArrayList<>(road);
                Collections.reverse(in);
                return new VanRoute.Plan(in, yaw, stop);
            }
        }
        return null;
    }

    /** The grid path itself, without cutting corners (where the curves would scrape), points STEP apart. */
    private static List<Vec3> raw(ServerLevel level, Node end, Vec3 from, Vec3 u, Vec3 v) {
        List<Vec3> pts = new ArrayList<>();
        for (Node p = end; p != null; p = p.parent) pts.add(endPoint(from, u, v, p));
        Collections.reverse(pts);
        List<Vec3> out = new ArrayList<>();
        out.add(from);
        for (int k = 0; k < pts.size() - 1; k++) {
            Vec3 a = pts.get(k), b = pts.get(k + 1);
            int n = (int) Math.round(Math.sqrt(Math.pow(b.x - a.x, 2) + Math.pow(b.z - a.z, 2)) / VanRoute.STEP);
            for (int i = 1; i <= n; i++) {
                Vec3 at = a.lerp(b, i / (double) n);
                double y = VanRoute.vanGround(level, at.x, out.getLast().y, at.z);
                if (Double.isNaN(y)) return null;
                out.add(new Vec3(at.x, y, at.z));
            }
        }
        return out.size() < 2 ? null : out;
    }

    private static Vec3 endPoint(Vec3 from, Vec3 u, Vec3 v, Node n) {
        Vec3 at = from.add(u.scale(n.i)).add(v.scale(n.j));
        return new Vec3(at.x, n.y, at.z);
    }

    private static double nearestEye(List<Vec3> eyes, Vec3 at) {
        double d = 64;
        for (Vec3 e : eyes) d = Math.min(d, Math.sqrt(Math.pow(e.x - at.x, 2) + Math.pow(e.z - at.z, 2)));
        return d;
    }

    // ---- the search ------------------------------------------------------------------------------

    private record Node(int i, int j, int h, int s, double y, double cost, double len, Node parent) {}

    /** Grid steps for the eight headings, in (u, v) units. Heading 0 is u. */
    private static final int[][] DIRS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    /** From `from`, starting along u; v is a right angle to it. Returns ground points STEP apart, `from` first. */
    private static List<Vec3> search(ServerLevel level, ServerPlayer player, Vec3 from, Vec3 u, Vec3 v) {
        Map<Long, Double> best = new HashMap<>();
        Map<Long, Double> floor = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>((x, y) -> Double.compare(x.cost, y.cost));
        open.add(new Node(0, 0, 0, 2, from.y, 0, 0, null));
        Map<Long, Node> ends = new HashMap<>();
        while (!open.isEmpty()) {
            Node n = open.poll();
            long key = key(n.i, n.j, n.h, n.s, n.y);
            Double seen = best.get(key);
            if (seen != null && seen <= n.cost) continue;
            best.put(key, n.cost);
            double len = n.len;
            if (len >= MIN_LEN) ends.merge(key(n.i, n.j, 0, 0, n.y), n, (x, y) -> x.cost <= y.cost ? x : y);
            if (len >= MAX_LEN) continue;
            for (int turn = -1; turn <= 1; turn++) {
                if (turn != 0 && n.s < 2) continue;
                int h = (n.h + turn + 8) % 8;
                // Never doubles back on itself: at most 90 degrees off the starting heading.
                if (h == 3 || h == 4 || h == 5) continue;
                int ni = n.i + DIRS[h][0], nj = n.j + DIRS[h][1];
                if (Math.abs(ni) > RADIUS || Math.abs(nj) > RADIUS) continue;
                Vec3 at = from.add(u.scale(ni)).add(v.scale(nj));
                double ny = cell(level, floor, ni, nj, at, n.y);
                if (Double.isNaN(ny)) continue;
                double step = (h % 2 == 0) ? 1 : Math.sqrt(2);
                if (h % 2 == 1) {
                    // Diagonal: the corners it cuts must be clear too.
                    Vec3 mid = from.add(u.scale(n.i + DIRS[h][0] * 0.5)).add(v.scale(n.j + DIRS[h][1] * 0.5));
                    if (Double.isNaN(VanRoute.vanGround(level, mid.x, Math.max(n.y, ny), mid.z))) continue;
                }
                double cost = n.cost + step + (turn != 0 ? TURN_COST : 0);
                if (cost > MAX_COST) continue;
                open.add(new Node(ni, nj, h, turn != 0 ? 1 : Math.min(2, n.s + 1), ny, cost, n.len + step, n));
            }
        }
        if (ends.isEmpty()) return null;
        // Out of sight and well away from the player first, then the longer drive.
        Map<Node, Double> scores = new HashMap<>();
        for (Node n : ends.values()) scores.put(n, score(level, player, from, u, v, n));
        List<Node> order = new ArrayList<>(ends.values());
        order.sort((x, y) -> Double.compare(scores.get(y), scores.get(x)));
        for (int k = 0; k < Math.min(6, order.size()); k++) {
            List<Vec3> route = smooth(level, order.get(k), from, u, v);
            if (route != null) return route;
        }
        return null;
    }

    /** The van's ground height at a cell reached from height y, or NaN if it doesn't fit. Cached per cell and level. */
    private static double cell(Level level, Map<Long, Double> cache, int i, int j, Vec3 at, double y) {
        long k = key(i, j, 0, 0, y);
        Double c = cache.get(k);
        if (c != null) return c;
        double ny = VanRoute.vanGround(level, at.x, y, at.z);
        cache.put(k, ny);
        return ny;
    }

    private static long key(int i, int j, int h, int s, double y) {
        long yy = (long) Math.floor(y * 2) & 0xFFFF;
        return ((long) (i + 512) & 0x3FF) | (((long) (j + 512) & 0x3FF) << 10) | ((long) h << 20) | ((long) s << 23) | (yy << 26);
    }

    private static double score(ServerLevel level, ServerPlayer player, Vec3 from, Vec3 u, Vec3 v, Node n) {
        Vec3 end = from.add(u.scale(n.i)).add(v.scale(n.j));
        end = new Vec3(end.x, n.y, end.z);
        boolean hidden = !VanRoute.sees(level, player, end.add(0, 1.2, 0));
        double away = Math.min(30, Math.sqrt(end.distanceToSqr(player.position())));
        return (hidden ? 30 : 0) + away + n.len * 0.3 - n.cost * 0.1;
    }

    /** Grid path to a smooth line of ground points STEP apart, from `from`. Null if the van would scrape anything. */
    private static List<Vec3> smooth(ServerLevel level, Node end, Vec3 from, Vec3 u, Vec3 v) {
        List<Vec3> pts = new ArrayList<>();
        for (Node p = end; p != null; p = p.parent) {
            Vec3 at = from.add(u.scale(p.i)).add(v.scale(p.j));
            pts.add(new Vec3(at.x, p.y, at.z));
        }
        Collections.reverse(pts);
        // Two rounds of corner cutting, ends kept, so the van takes curves rather than corners.
        for (int round = 0; round < 2; round++) {
            List<Vec3> next = new ArrayList<>();
            next.add(pts.getFirst());
            for (int k = 0; k < pts.size() - 1; k++) {
                Vec3 a = pts.get(k), b = pts.get(k + 1);
                if (k > 0) next.add(a.lerp(b, 0.25));
                if (k < pts.size() - 2) next.add(a.lerp(b, 0.75));
            }
            next.add(pts.getLast());
            pts = next;
        }
        // Even spacing.
        List<Vec3> out = new ArrayList<>();
        out.add(from);
        double y = from.y, carry = 0;
        for (int k = 0; k < pts.size() - 1; k++) {
            Vec3 a = pts.get(k), b = pts.get(k + 1);
            double seg = Math.sqrt(Math.pow(b.x - a.x, 2) + Math.pow(b.z - a.z, 2));
            double d = VanRoute.STEP - carry;
            while (d <= seg + 1.0E-6) {
                Vec3 at = a.lerp(b, d / Math.max(seg, 1.0E-6));
                double ny = VanRoute.vanGround(level, at.x, y, at.z);
                if (Double.isNaN(ny)) return null;
                y = ny;
                out.add(new Vec3(at.x, y, at.z));
                d += VanRoute.STEP;
            }
            carry = seg - (d - VanRoute.STEP);
        }
        // Every point van-wide and van-high, like the straight drive.
        for (Vec3 p : out) if (!VanRoute.fits(level, p.x, p.y, p.z)) return null;
        return out;
    }
}
