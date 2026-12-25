package dev.skm4.intro.client;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** What the land around the spawn offers: how high it is, where one can stand, how far the camera may go. Works on any map. */
public final class Stage {
    /** A place to play a small scene. at: the middle, on the ground. radius: this far around it people can stand on about the same height
     *  (ask ground() for each of them, it may be a block up or down). deck: there was no such place, so call Deck.draw for it; everybody stands
     *  at at.y then. floor: the lowest ground or water under it. */
    public record Spot(Vec3 at, float radius, boolean deck, float floor) {}

    private static final int WANTED = 7;
    private static final float APART = 15;

    public final ClientLevel level;
    /** The middle of the film: the world spawn, or the player when that is far away. On the ground. */
    public final Vec3 heart;
    /** The camera may go this far from the heart. Everything within is loaded. */
    public final float reach;
    /** The land is loaded this far around the heart. */
    public final float land;
    /** The best place. */
    public final Spot plaza;
    /** At least six more, none of them the plaza, well apart from each other. The best ones first. */
    public final List<Spot> spots;

    /** What is higher than this and has nothing under it (a platform, an island in the sky) is not the ground of the film. */
    private final float high;
    private final Long2FloatOpenHashMap tops = new Long2FloatOpenHashMap(), grounds = new Long2FloatOpenHashMap();
    private final it.unimi.dsi.fastutil.longs.LongOpenHashSet wet = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();

    private Stage(ClientLevel level, Vec3 player) {
        this.level = level;
        tops.defaultReturnValue(Float.NaN);
        grounds.defaultReturnValue(Float.NaN);
        BlockPos spawn = level.getSharedSpawnPos();
        double sx = spawn.getX() + 0.5 - player.x, sz = spawn.getZ() + 0.5 - player.z;
        boolean near = sx * sx + sz * sz < 40 * 40;
        double x = near ? spawn.getX() + 0.5 : player.x, z = near ? spawn.getZ() + 0.5 : player.z;
        high = usual(x, z) + 30;
        heart = beside(x, z);
        land = Math.max(loaded(level, heart), 24);
        reach = Mth.clamp(land * 0.75F, 32, 128);
        List<Spot> found = search();
        plaza = found.removeFirst();
        spots = List.copyOf(found);
        dev.skm4.intro.SKM4Intro.LOG.info("[SKM4 Intro] {} at {}, reach {}, plaza {}, others {}", level.getBiome(BlockPos.containing(heart)).unwrapKey().map(k -> k.location().toString()).orElse("?"),
                brief(heart), reach, brief(plaza), spots.stream().map(Stage::brief).toList());
    }

    private Stage(Stage old, float land) {
        level = old.level;
        high = old.high;
        heart = old.heart;
        plaza = old.plaza;
        spots = old.spots;
        this.land = land;
        reach = Mth.clamp(land * 0.75F, 32, 128);
        tops.defaultReturnValue(Float.NaN);
        grounds.defaultReturnValue(Float.NaN);
    }

    /** How high the land around this place usually is. */
    private float usual(double x, double z) {
        List<Float> all = new ArrayList<>();
        for (int i = 0; i < 72; i++) {
            double a = i * 2.4, r = 8 + i * 0.7, px = x + Math.cos(a) * r, pz = z + Math.sin(a) * r;
            if (!blank(px, pz)) all.add(ground(px, pz));
        }
        all.sort(null);
        return all.isEmpty() ? 1000 : all.get(all.size() / 2);
    }

    /** Whether what one would stand on here hangs in the air, far above the rest of the land. */
    public boolean hangs(double x, double z) {
        float y = ground(x, z);
        if (y <= high) return false;
        int air = 0;
        for (int i = 2; i < 26; i++) if (level.getBlockState(BlockPos.containing(x, y - i, z)).isAir()) air++;
        return air > 7;
    }

    /** The middle of the film: this place, or the nearest one that has nothing hanging above it. */
    private Vec3 beside(double x, double z) {
        if (hangs(x, z)) for (int r = 6; r <= 48; r += 3) for (int i = 0; i < 16; i++) {
            double px = Math.floor(x + Math.cos(i * Math.PI / 8) * r) + 0.5, pz = Math.floor(z + Math.sin(i * Math.PI / 8) * r) + 0.5;
            boolean free = !blank(px, pz);
            for (int dx = -5; free && dx <= 5; dx += 5) for (int dz = -5; free && dz <= 5; dz += 5) free = !hangs(px + dx, pz + dz);
            if (free) return new Vec3(px, ground(px, pz), pz);
        }
        return new Vec3(x, ground(x, z), z);
    }

    /** The same places, when more of the land has loaded in the meantime. It shares nothing that changes, so it may be used in the background. */
    public Stage wider() {
        float now = loaded(level, heart);
        return now > land + 20 ? new Stage(this, now) : this;
    }

    private static String brief(Vec3 p) { return Math.round(p.x) + " " + Math.round(p.y) + " " + Math.round(p.z); }
    private static String brief(Spot s) { return brief(s.at) + " r" + Math.round(s.radius) + (s.deck ? " deck" : ""); }

    /** Whether there is sky above this world at all. Costs nothing, so it can be asked before the land has loaded. */
    static boolean possible(ClientLevel level) { return !level.dimensionType().hasCeiling() && level.dimensionType().hasSkyLight(); }

    /** Looks at the whole land once. Takes some milliseconds, so it happens behind the black card. */
    static Stage survey(ClientLevel level, Vec3 player) { return new Stage(level, player); }

    /** The level itself always says yes. */
    static boolean here(ClientLevel level, int cx, int cz) { return level.getChunkSource().getChunk(cx, cz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null; }

    private boolean blank(double x, double z) { return !here(level, SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z)); }

    /** The land is loaded at least this far around the place, in blocks. */
    static float loaded(ClientLevel level, Vec3 p) {
        int cx = SectionPos.blockToSectionCoord(p.x), cz = SectionPos.blockToSectionCoord(p.z), most = Minecraft.getInstance().options.getEffectiveRenderDistance();
        for (int far = 1; far <= most; far++) for (int i = 0; i < 12; i++)
            if (!here(level, cx + Math.round(far * Mth.cos(i * Mth.PI / 6)), cz + Math.round(far * Mth.sin(i * Mth.PI / 6)))) return far * 16 - 8;
        return most * 16;
    }

    // ---- finding places ----

    private record Found(double x, double z, float y, int radius, float score) {}

    private List<Spot> search() {
        List<Found> dry = new ArrayList<>(), any = new ArrayList<>();
        int far = (int) Math.min(reach * 0.8F, 72);
        for (int dx = -far; dx <= far; dx += 3) for (int dz = -far; dz <= far; dz += 3) {
            if (dx * dx + dz * dz > far * far) continue;
            double x = Math.floor(heart.x) + dx + 0.5, z = Math.floor(heart.z) + dz + 0.5;
            float y = ground(x, z), open = open(x, z, 9);
            if (hangs(x, z)) continue;
            // Under rock or in a gorge it is dark.
            if (level.getBrightness(LightLayer.SKY, BlockPos.containing(x, y + 1.5, z)) < 11) continue;
            float away = (float) Math.sqrt(dx * dx + dz * dz) / far;
            // Not up on a peak or down in a hole, far from everything else in the film.
            float off = Math.min(1, Math.abs(y - (float) heart.y) / 40);
            int r = flat(x, z, y);
            if (r >= 3) dry.add(new Found(x, z, y, r, r * 1.6F + open * 9 - away * 4 - off * 6));
            any.add(new Found(x, z, y, 5, open * 9 - away * 4 - off * 6));
        }
        dry.sort(Comparator.comparingDouble(Found::score).reversed());
        any.sort(Comparator.comparingDouble(Found::score).reversed());
        // Everything was dark: then only the middle is left.
        if (any.isEmpty()) any.add(new Found(heart.x, heart.z, (float) heart.y, 5, 0));
        List<Spot> out = new ArrayList<>();
        for (Found f : dry) if (out.size() < WANTED + 3 && lonely(out, f, APART)) out.add(new Spot(new Vec3(f.x, f.y, f.z), f.radius, false, f.y));
        for (float apart = APART; out.size() < WANTED && apart >= 0; apart -= 5)
            for (Found f : any) if (out.size() < WANTED && lonely(out, f, apart)) out.add(deck(f));
        // In a dark wood with little land loaded: the same places again, that is better than none.
        for (int i = 0; out.size() < WANTED; i++) out.add(deck(any.get(i % any.size())));
        return out;
    }

    private static boolean lonely(List<Spot> out, Found f, float apart) {
        for (Spot s : out) if (Math.max(Math.abs(s.at.x - f.x), Math.abs(s.at.z - f.z)) < apart) return false;
        return true;
    }

    private Spot deck(Found f) {
        float high = -1000, low = 1000;
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) {
            float g = ground(f.x + x, f.z + z);
            high = Math.max(high, g);
            low = Math.min(low, g);
        }
        // Between trees it has to be a tree house: no crown may stick through the floor.
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) if (x * x + z * z <= 36) high = Math.max(high, top(f.x + x, f.z + z));
        return new Spot(new Vec3(f.x, Math.ceil(high) + 1, f.z), 5, true, low);
    }

    /** How far around this place the ground stays level, dry and free of trunks. */
    private int flat(double x, double z, float y) {
        if (water(x, z)) return 0;
        for (int r = 1; r <= 8; r++) for (int i = 0; i < 8 + r * 4; i++) {
            double a = Math.PI * 2 * i / (8 + r * 4), px = x + Math.cos(a) * r, pz = z + Math.sin(a) * r;
            if (Math.abs(ground(px, pz) - y) > 1.01F || water(px, pz) || trunk(px, pz)) return r - 1;
        }
        return 8;
    }

    /** The part of the surroundings that has nothing but sky above it. */
    private float open(double x, double z, int r) {
        int n = 0, free = 0;
        for (int dx = -r; dx <= r; dx += 3) for (int dz = -r; dz <= r; dz += 3, n++) if (top(x + dx, z + dz) - ground(x + dx, z + dz) < 1.5F) free++;
        return free / (float) n;
    }

    // ---- asking about the land ----

    /** The highest thing here, leaves and roofs included. For the camera. Where nothing has loaded: as high as the middle. */
    public float top(double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        long key = ChunkPos.asLong(bx, bz);
        float y = tops.get(key);
        if (Float.isNaN(y) && blank(x, z)) return heart == null ? 64 : (float) heart.y;
        if (Float.isNaN(y)) tops.put(key, y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz));
        return y;
    }

    /** Where feet would stand here: the ground, without trees and flowers. On water: its surface. */
    public float ground(double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        long key = ChunkPos.asLong(bx, bz);
        float y = grounds.get(key);
        if (!Float.isNaN(y)) return y;
        if (blank(x, z)) return top(x, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(bx, (int) top(x, z) - 1, bz);
        for (int least = Math.max(level.getMinBuildHeight(), p.getY() - 48); p.getY() > least; p.move(0, -1, 0)) {
            BlockState s = level.getBlockState(p);
            if (!s.getFluidState().isEmpty()) {
                wet.add(key);
                y = p.getY() + 0.9F;
                break;
            }
            if (plant(s)) continue;
            double high = s.getCollisionShape(level, p, CollisionContext.empty()).max(net.minecraft.core.Direction.Axis.Y);
            if (high > 0) { y = p.getY() + (float) Math.min(1, high); break; }
        }
        if (Float.isNaN(y)) y = top(x, z);
        grounds.put(key, y);
        return y;
    }

    private static boolean plant(BlockState s) {
        return s.isAir() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.getBlock() instanceof HugeMushroomBlock || s.is(Blocks.BAMBOO) || s.is(Blocks.CACTUS)
                || s.is(Blocks.MANGROVE_ROOTS) || s.is(Blocks.BEE_NEST) || s.is(Blocks.COCOA) || s.is(Blocks.SHROOMLIGHT);
    }

    public boolean water(double x, double z) { ground(x, z); return wet.contains(ChunkPos.asLong(Mth.floor(x), Mth.floor(z))); }

    /** Something stands on the ground here: a trunk, a cactus, leaves that touch the grass. */
    private boolean trunk(double x, double z) {
        BlockPos p = BlockPos.containing(x, ground(x, z) + 0.6, z);
        return !level.getBlockState(p).getCollisionShape(level, p).isEmpty() || !level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
    }

    /** Where somebody at this place stands: on the deck, or on the ground. */
    public Vec3 stand(Spot s, double x, double z) { return new Vec3(x, s.deck ? s.at.y : ground(x, z), z); }

    /** Nothing solid between the two points. */
    public boolean sees(Vec3 a, Vec3 b) {
        return level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty())).getType() == HitResult.Type.MISS;
    }

    /** How far one can look from here in this direction, at most this far. Leaves and water count as walls. */
    public float far(Vec3 from, float yaw, float pitch, float most) {
        var hit = level.clip(new ClipContext(from, from.add(Vec3.directionFromRotation(pitch, yaw).scale(most)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS ? most : (float) hit.getLocation().distanceTo(from);
    }

    /** The direction (a yaw, see Rail.around) from which a camera sees the target best at this distance and height, also while it moves by sweep degrees
     *  from there. As close to the wanted direction as possible. */
    public float seat(Vec3 target, float distance, float height, float wanted, float sweep) {
        float best = wanted, most = -1.0e9F;
        for (int i = 0; i < 24; i++) {
            float off = (i + 1) / 2 * 15 * ((i & 1) == 0 ? 1 : -1), score = -Math.abs(off) / 60;
            for (int j = 0; j <= 4; j++) {
                Vec3 eye = Rail.around(target, wanted + off + sweep * j / 4, distance, height);
                if (eye.y < ground(eye.x, eye.z) + 0.5) score -= 4;
                else if (!sees(eye, target) || !sees(target, eye)) score -= 3;
                else if (!sees(eye, target.add(0, 1, 0))) score -= 1;
            }
            if (score > most) { most = score; best = wanted + off; }
        }
        return best;
    }
}
