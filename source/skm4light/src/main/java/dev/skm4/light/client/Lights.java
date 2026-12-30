package dev.skm4.light.client;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Keeps the list of everything that glows near the camera, and moves their light along. */
public final class Lights {
    /** A light this far from the camera (sideways, up or down) still fits into the volume with all of its reach. */
    private static final int FAR = Volume.WIDE / 2 - Glow.REACH - 2, TALL = Volume.HIGH / 2 - Glow.REACH - 2;
    /** It fades out over the last blocks before that. */
    private static final float FADE = 8;
    private static final int MOST = 64, PER_FRAME = 4;
    /** Nanoseconds that the lights of others may take in a frame. In a crowd they move in turns. */
    private static final long LONGEST = 1_000_000;

    private static final List<Glow> GLOWS = new ArrayList<>();
    private static final Int2ObjectOpenHashMap<Glow> BY_ID = new Int2ObjectOpenHashMap<>();
    private static final Cells CELLS = new Cells();
    private static ClientLevel world;
    private static int turn;
    private static double cost;
    private static Vec3 eye = Vec3.ZERO;
    /** Set while entities, block entities and the things of other mods are drawn: only then does the game's own question about light get our answer too. */
    public static boolean drawing;

    /** Lights that other mods of ours put somewhere for a while. SKM4 Flow does it for the special entrances. */
    private static final class Lamp {
        double x, y, z;
        float level;
        int left;
        Glow glow;
    }

    private static final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Lamp> LAMPS = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();

    private Lights() {}

    /** A light at this place, 0 to 14. It has to be said again in every tick, otherwise it fades away after three. id: any number that nobody else uses. */
    public static void lamp(long id, double x, double y, double z, float level) {
        if (!Minecraft.getInstance().isSameThread()) return;
        Lamp l = LAMPS.computeIfAbsent(id, i -> new Lamp());
        l.x = x;
        l.y = y;
        l.z = z;
        l.level = Math.min(level, Glow.BRIGHTEST);
        l.left = 3;
    }

    private static void lamps() {
        for (var it = LAMPS.values().iterator(); it.hasNext(); ) {
            Lamp l = it.next();
            if (--l.left < 0 || !LightConfig.enabled()) {
                it.remove();
                continue;
            }
            double side = Math.max(Math.abs(l.x - eye.x), Math.abs(l.z - eye.z)), room = Math.min(FAR - side, TALL - Math.abs(l.y - eye.y));
            float light = room < FADE ? l.level * (float) (room / FADE) : l.level;
            if (light < 1) continue;
            if (l.glow == null || !GLOWS.contains(l.glow)) GLOWS.add(l.glow = new Glow(null));
            l.glow.x = l.x;
            l.glow.y = l.y;
            l.glow.z = l.z;
            l.glow.level = light;
        }
    }

    private record Found(Entity entity, float light, float full, double distance) {}

    static void clear() {
        try {
            if (world != null) {
                for (Glow g : List.copyOf(GLOWS)) remove(g);
                Volume.flush(world, CELLS, GLOWS);
            }
        } finally {
            GLOWS.clear();
            BY_ID.clear();
            LAMPS.clear();
            CELLS.clear();
        }
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world) {
            clear();
            world = mc.level;
        }
        if (world == null || mc.player == null) return;
        for (Glow g : GLOWS) g.level = 0;
        if (LightConfig.enabled()) {
            eye = mc.gameRenderer.getMainCamera().getPosition();
            List<Found> found = new ArrayList<>();
            if (LightConfig.others()) for (Entity e : world.entitiesForRendering()) look(e, e == mc.player, eye, found);
            else look(mc.player, true, eye, found);
            if (found.size() > 1) found = thin(found);
            for (int i = 0; i < found.size() && i < MOST; i++) {
                Found f = found.get(i);
                Glow g = BY_ID.get(f.entity.getId());
                if (g == null) {
                    g = new Glow(f.entity);
                    BY_ID.put(f.entity.getId(), g);
                    GLOWS.add(g);
                }
                g.entity = f.entity;
                g.level = f.light;
            }
        }
        lamps();
        for (int i = GLOWS.size() - 1; i >= 0; i--) {
            Glow g = GLOWS.get(i);
            if (g.level > 0) continue;
            g.entity = null;
            if (!g.placed) remove(g);
        }
    }

    private static void look(Entity e, boolean mine, Vec3 eye, List<Found> found) {
        if (e.isRemoved()) return;
        double side = Math.max(Math.abs(e.getX() - eye.x), Math.abs(e.getZ() - eye.z)), up = Math.abs(e.getY() - eye.y);
        double room = Math.min(FAR - side, TALL - up);
        if (room <= 0) return;
        float full = Sources.of(e, mine), light = room < FADE ? full * (float) (room / FADE) : full;
        if (light >= 1) found.add(new Found(e, light, full, mine ? -1 : e.distanceToSqr(eye)));
    }

    /**
     * In a crowd, a light right next to one that is at least as bright cannot be seen. Who stays must not depend on the camera, or the
     * light would blink whenever somebody walks past. Returns the ones that stay, the nearest first.
     */
    private static List<Found> thin(List<Found> found) {
        found.sort(Comparator.comparing((Found f) -> f.distance >= 0).thenComparing(f -> -f.full).thenComparing(f -> f.entity.getId()));
        List<Found> kept = new ArrayList<>();
        next:
        for (Found f : found) {
            for (Found k : kept) if (k.full >= f.full && k.entity.distanceToSqr(f.entity) < 1) continue next;
            kept.add(f);
        }
        kept.sort(Comparator.comparingDouble(Found::distance));
        return kept;
    }

    static void frame(DeltaTracker time) {
        if (world == null || world != Minecraft.getInstance().level) return;
        Volume.bind();
        if (GLOWS.isEmpty()) {
            cost *= 0.98;
            return;
        }
        long start = System.nanoTime();
        Entity mine = Minecraft.getInstance().player;
        eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float part = time.getGameTimeDeltaPartialTick(true);
        // the own light is always up to date, whatever the crowd does
        Glow own = mine == null ? null : BY_ID.get(mine.getId());
        if (own != null && own.entity == mine) {
            follow(own, part);
            if (!own.idle() && !outside(own.x, own.y, own.z) && (!own.placed || start - own.updated > 15_000_000L)) update(own, start);
        }
        int left = PER_FRAME;
        for (int n = GLOWS.size(), i = 0; i < n && left > 0; i++) {
            Glow g = GLOWS.get((turn + i) % n);
            if (g == own && g.entity == mine) continue;
            double far = Math.max(Math.abs(g.cx - eye.x), Math.abs(g.cz - eye.z));
            if (g.placed && start - g.updated < (far < 32 ? 50_000_000L : 100_000_000L)) continue;
            follow(g, part);
            // painted outside the volume, it would wipe out what is on the other side of it
            if (g.idle() || g.entity != null && outside(g.x, g.y, g.z)) continue;
            update(g, start);
            if (System.nanoTime() - start > LONGEST) left = 0;
            else left--;
            if (left == 0) turn = (turn + i + 1) % n;
        }
        for (int i = GLOWS.size() - 1; i >= 0; i--) {
            Glow g = GLOWS.get(i);
            if (!g.placed) continue;
            if (outside(g.cx, g.cy, g.cz) || g.entity == null && g.dark()) remove(g);
        }
        Volume.flush(world, CELLS, GLOWS);
        cost = cost * 0.98 + (System.nanoTime() - start) / 1e6 * 0.02;
    }

    /** The volume wraps around, so out there a light would show up on the other side of it. */
    private static boolean outside(double x, double y, double z) {
        return Math.abs(x - eye.x) > FAR + 1 || Math.abs(z - eye.z) > FAR + 1 || Math.abs(y - eye.y) > TALL + 1;
    }

    private static void follow(Glow g, float part) {
        Entity e = g.entity;
        if (e == null) return;
        Vec3 at = e.getPosition(part);
        double x = at.x, z = at.z;
        for (double up : new double[] {e.getBbHeight() * 0.6, e.getEyeHeight(), 0.1}) {
            double y = at.y + up;
            if ((CELLS.at(world, Mth.floor(x), Mth.floor(y), Mth.floor(z)) & Cells.SOLID) != 0) continue;
            g.x = x;
            g.y = y;
            g.z = z;
            return;
        }
        // inside a wall: the light stays where it last was, or goes out if it never was anywhere
        if (!g.placed) {
            g.x = x;
            g.y = at.y;
            g.z = z;
        }
    }

    private static void update(Glow g, long now) {
        if (!g.dark()) Volume.changed(g.x0, g.y0, g.z0, g.x1, g.y1, g.z1);
        g.update(world, CELLS, !g.placed ? 0.016F : Math.min(0.1F, (now - g.updated) / 1e9F));
        g.updated = now;
        if (!g.dark()) Volume.changed(g.x0, g.y0, g.z0, g.x1, g.y1, g.z1);
    }

    private static void remove(Glow g) {
        GLOWS.remove(g);
        BY_ID.values().remove(g);
        if (!g.dark()) Volume.changed(g.x0, g.y0, g.z0, g.x1, g.y1, g.z1);
    }

    public static void blockChanged(ClientLevel level, BlockPos pos, BlockState now) {
        Minecraft mc = Minecraft.getInstance();
        if (level != world || GLOWS.isEmpty()) {
            if (level == world) CELLS.clear();
            return;
        }
        if (!mc.isSameThread()) {
            BlockPos at = pos.immutable();
            mc.execute(() -> blockChanged(level, at, now));
            return;
        }
        CELLS.blockChanged(level, pos, now);
        for (Glow g : GLOWS) if (g.near(pos.getX(), pos.getY(), pos.getZ(), 1)) g.stale = true;
    }

    static void chunkChanged(int x, int z) {
        if (world == null) return;
        CELLS.chunkChanged(world, x, z);
        for (Glow g : GLOWS) if (g.near((x << 4) + 8, g.cy, (z << 4) + 8, 9)) g.stale = true;
    }

    static boolean any() { return !GLOWS.isEmpty(); }

    /** Puts our light into a packed light value of the game, where 16 is one level. Other levels are the small worlds that mods show in a screen. */
    public static int mix(int packed, Level level, double x, double y, double z) {
        // most questions come from places that are lit well enough already, or have no light of ours near them
        if (GLOWS.isEmpty() || (packed & 0xFFFF) >= Glow.BRIGHTEST * 16 || level != world) return packed;
        if (Math.abs(x - eye.x) > Volume.WIDE / 2 - 1 || Math.abs(z - eye.z) > Volume.WIDE / 2 - 1 || Math.abs(y - eye.y) > Volume.HIGH / 2 - 1) return packed;
        int light = (int) (Volume.at(x, y, z) * 16);
        return light > (packed & 0xFFFF) ? packed & 0xFFFF0000 | light : packed;
    }

    public static String report() {
        return String.format(java.util.Locale.ROOT, "SKM4 Light: %d lights, %.2f ms", GLOWS.size(), cost);
    }
}
