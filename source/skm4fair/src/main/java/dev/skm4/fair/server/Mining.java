package dev.skm4.fair.server;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.skm4.fair.SKM4Fair;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * The one check that doesn't depend on the player's game telling the truth. Every block somebody digs away uncovers a few new ones.
 * Without x-ray, the chance that one of those starts a buried vein is at most the share of ore in that layer, which the server knows.
 * Whoever keeps hitting veins far more often than that can see them, or was told where they are.
 *
 * <p>The score is a CUSUM: it falls a little with every uncovered block and rises with every vein, and never goes below zero, so it
 * notices a player who starts cheating after a hundred honest hours. In a simulation of the game's own diamond and debris placement,
 * honest miners were flagged about 0.03 times in 1000 hours of digging, and somebody who tunnels from vein to vein after about 250
 * blocks. That is a simulation, not this server, and there are honest ways to find buried ore (a friend's tip, a fairy ring), so
 * this alone is never more than a reason to look. Debris that was blown free with beds or TNT is not seen at all.
 */
public final class Mining {
    enum Ore {
        DIAMOND(Level.OVERWORLD, 16, "diamond", 1.0, 0.55, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
        DEBRIS(Level.NETHER, 119, "ancient debris", 1.25, 1.0, Blocks.ANCIENT_DEBRIS);

        /** Only where the game itself puts it. Other mods' dimensions have veins of other sizes, which the numbers don't fit. */
        final ResourceKey<Level> dim;
        /** What lies above was put there by something else, such as Quark's fairy rings. */
        final int top;
        final Set<Block> blocks;
        final String label;
        /** Safety margin on the expected number. */
        final double margin;
        /** What honest miners really find of the upper limit, for the text admins see. */
        final double typical;

        Ore(ResourceKey<Level> dim, int top, String label, double margin, double typical, Block... blocks) {
            this.dim = dim;
            this.top = top;
            this.blocks = Set.of(blocks);
            this.label = label;
            this.margin = margin;
            this.typical = typical;
        }

        static Ore of(BlockState s) {
            return DIAMOND.blocks.contains(s.getBlock()) ? DIAMOND : DEBRIS.blocks.contains(s.getBlock()) ? DEBRIS : null;
        }
    }

    /** One player, one ore. Saved with the flags, so a restart doesn't help anybody. */
    public static final class Score {
        /** Fast rule: twice and four times the honest rate. */
        public double[] fast = new double[2];
        /** Patient rule, for x-ray hidden in a lot of pointless digging. Diamond only; it isn't safe for small veins. */
        public double[] slow = new double[2];
        /** Since the score was last zero. Both fade like the score. */
        public double veins;
        public double expected;
        /** Time played, in ticks, when this was last faded. */
        public long at;
        public int allVeins;
        public double allExpected;
        public boolean alarmed;
        /** Which admin marked an earlier streak as fine. */
        public String fine = "";
        /** Found near an ore finder item of the pack, so not counted. */
        public int helped;
        /** The last finds: "x y z", and who was near. */
        public List<String> finds = new ArrayList<>();
    }

    public static final class Tally {
        public long blocks;
        public Map<Ore, Score> ores = new EnumMap<>(Ore.class);
    }

    private static final double[] FAST = {2, 4};
    private static final double[] SLOW = {1.7, 2.5};
    private static final double SLOW_MARGIN = 0.65;
    private static final double ALARM = 9.2;
    private static final double MIN_VEINS = 7.5;
    /** The score halves every ten hours played, or a handful of friendly tips would add up over the months. */
    private static final double HALF_LIFE = 10 * 3600 * 20;
    private static final long IDLE = 20 * 60 * 20;
    /** After flying around as a spectator or in creative, a player knows where things are. */
    private static final long AFTER_SPECTATING = 30L * 60 * 1000;
    private static final int KEEP_FINDS = 20;
    private static final int CACHE_TICKS = 6000;

    /** Per height: how many solid blocks, and how many of them are the ore of this dimension. */
    private record Layers(int tick, int[] solid, int[] ore) {
    }

    private record Rod(UUID by, ResourceKey<Level> dim, BlockPos at, int until) {
    }

    private static final Map<UUID, LongLinkedOpenHashSet> RECENT = new HashMap<>();
    private static final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Layers>> LAYERS = new HashMap<>();
    /** Ore that was already uncovered or found by somebody. Finding it again proves nothing. */
    private static Map<String, LongOpenHashSet> known = new HashMap<>();
    /** Something was added to it since it was last saved. */
    private static boolean changed;
    private static final List<Rod> RODS = new ArrayList<>();
    private static final Map<UUID, Long> SPECTATED = new HashMap<>();
    private static final Set<UUID> LOGGING_IN = new HashSet<>();

    private Mining() {
    }

    static void register(IEventBus bus) {
        bus.addListener(EventPriority.LOWEST, Mining::broken);
        bus.addListener(EventPriority.LOWEST, Mining::placed);
        bus.addListener(Mining::used);
        bus.addListener(Mining::modeChanged);
        bus.addListener((ServerStartedEvent e) -> load());
        bus.addListener((ServerStoppingEvent e) -> save());
    }

    private static boolean off() {
        return FairServer.server() == null || !FairConfig.get().miningCheck;
    }

    /** MixAuth makes everybody a spectator until the password is in, and the jail uses adventure mode. Neither shows where ores are. */
    private static void modeChanged(PlayerEvent.PlayerChangeGameModeEvent e) {
        if (off() || !(e.getEntity() instanceof ServerPlayer sp)) {
            return;
        }
        UUID id = sp.getUUID();
        if (!FairServer.isReallyThem(sp)) {
            LOGGING_IN.add(id);
        } else if (!LOGGING_IN.remove(id) && !(e.getCurrentGameMode().isSurvival() && e.getNewGameMode().isSurvival())) {
            SPECTATED.put(id, System.currentTimeMillis());
        }
    }

    private static void broken(BlockEvent.BreakEvent e) {
        if (e.getPlayer() instanceof ServerPlayer sp) {
            dug(sp, sp.serverLevel(), e.getPos(), e.getState());
        }
    }

    /** Called while the block is still there. */
    static void dug(ServerPlayer sp, ServerLevel level, BlockPos pos, BlockState was) {
        if (off() || sp.isFakePlayer() || !sp.gameMode.isSurvival() || !FairServer.isReallyThem(sp)) {
            return;
        }
        Ore here = level.dimension() == Ore.DIAMOND.dim ? Ore.DIAMOND : level.dimension() == Ore.DEBRIS.dim ? Ore.DEBRIS : null;
        if (here == null || !was.isSolidRender(level, pos)
            || System.currentTimeMillis() - SPECTATED.getOrDefault(sp.getUUID(), 0L) < AFTER_SPECTATING) {
            return;
        }
        boolean rod = rodNear(sp, pos);
        LongLinkedOpenHashSet recent = RECENT.computeIfAbsent(sp.getUUID(), k -> new LongLinkedOpenHashSet());
        Tally tally = null;
        // First the block itself. It is only buried when somebody breaks it right through the rock, and ore that anybody can see is noted here.
        for (int i = -1; i < 6; i++) {
            BlockPos n = i < 0 ? pos : pos.relative(Direction.values()[i]);
            if (!level.isLoaded(n)) {
                continue;
            }
            BlockState s = level.getBlockState(n);
            if (!s.isSolidRender(level, n)) {
                continue;
            }
            boolean ore = here.blocks.contains(s.getBlock()) && !known(level).contains(n.asLong()) && !placedOre(level).contains(n.asLong());
            LongOpenHashSet vein = ore ? vein(level, n, here) : null;
            // The block being dug is still there, so "buried" means solid on all six sides.
            if (buried(level, n) && recent.add(n.asLong())) {
                if (recent.size() > 2048) {
                    recent.removeFirstLong();
                }
                if (tally == null) {
                    tally = tally(sp);
                    tally.blocks++;
                }
                Score score = score(sp, tally, here);
                if (!rod) {
                    expect(score, here, share(level, n, here));
                }
                if (ore && n.getY() <= here.top && isNew(level, vein) && isNatural(level, n, here, vein.size())) {
                    if (rod) {
                        score.helped++;
                    } else {
                        hit(sp, score, here, n);
                    }
                }
            }
            if (ore) {
                changed |= known(level).addAll(vein);
            }
        }
    }

    private static void placed(BlockEvent.EntityPlaceEvent e) {
        if (!off() && e.getLevel() instanceof ServerLevel level && Ore.of(e.getPlacedBlock()) != null) {
            changed |= placedOre(level).add(e.getPos().asLong());
        }
    }

    /** Some items of the pack show ores to anybody, fair and square. What is found near them doesn't count. */
    private static void used(PlayerInteractEvent.RightClickItem e) {
        if (!off() && e.getLevel() instanceof ServerLevel level
            && FairConfig.get().oreFinderItems.contains(BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem()).toString())) {
            int now = level.getServer().getTickCount();
            RODS.removeIf(r -> r.until < now || r.by.equals(e.getEntity().getUUID()) && r.dim == level.dimension() && r.at.closerThan(e.getPos(), 4));
            RODS.add(new Rod(e.getEntity().getUUID(), level.dimension(), e.getPos().immutable(), now + 20 * 60 * 10));
        }
    }

    /** Only for whoever used it: nobody else saw what it showed. */
    private static boolean rodNear(ServerPlayer sp, BlockPos pos) {
        ServerLevel level = sp.serverLevel();
        int now = level.getServer().getTickCount();
        return RODS.stream().anyMatch(r -> r.until >= now && r.by.equals(sp.getUUID()) && r.dim == level.dimension() && r.at.closerThan(pos, 28));
    }

    // ---- the score ----

    private static Tally tally(ServerPlayer sp) {
        Flags.Person p = Flags.of(sp.getUUID(), sp.getGameProfile().getName());
        if (p.mining == null) {
            p.mining = new Tally();
        }
        Flags.touch();
        return p.mining;
    }

    private static Score score(ServerPlayer sp, Tally t, Ore ore) {
        Score s = t.ores.computeIfAbsent(ore, k -> new Score());
        long now = sp.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
        if (now > s.at && s.at > 0) {
            // A night of standing around doesn't wash it away.
            double f = Math.pow(0.5, Math.min(now - s.at, IDLE) / HALF_LIFE);
            for (int i = 0; i < 2; i++) {
                s.fast[i] *= f;
                s.slow[i] *= f;
            }
            s.veins *= f;
            s.expected *= f;
        }
        s.at = now;
        return s;
    }

    private static void expect(Score s, Ore ore, double share) {
        s.expected += share;
        s.allExpected += share;
        for (int i = 0; i < 2; i++) {
            s.fast[i] = Math.max(0, s.fast[i] - (FAST[i] - 1) * ore.margin * share);
            s.slow[i] = Math.max(0, s.slow[i] - (SLOW[i] - 1) * SLOW_MARGIN * share);
        }
        double top = top(s, ore);
        if (top <= 0) {
            s.veins = 0;
            s.expected = 0;
        }
        if (top < ALARM / 2) {
            s.alarmed = false;
        }
    }

    private static double top(Score s, Ore ore) {
        double f = Math.max(s.fast[0], s.fast[1]);
        return ore == Ore.DIAMOND ? Math.max(f, Math.max(s.slow[0], s.slow[1])) : f;
    }

    private static void hit(ServerPlayer sp, Score s, Ore ore, BlockPos at) {
        s.veins++;
        s.allVeins++;
        for (int i = 0; i < 2; i++) {
            s.fast[i] += Math.log(FAST[i]);
            s.slow[i] += Math.log(SLOW[i]);
        }
        // Whoever hears the coordinates from a friend with x-ray gets the flag. So say who was there.
        String near = String.join(" and ", sp.serverLevel().players().stream().filter(o -> o != sp && !o.isSpectator() && o.distanceToSqr(sp) < 64 * 64)
            .limit(3).map(o -> o.getGameProfile().getName()).toList());
        s.finds.addFirst(at.getX() + " " + at.getY() + " " + at.getZ() + (near.isEmpty() ? "" : " (near " + near + ")"));
        while (s.finds.size() > KEEP_FINDS) {
            s.finds.removeLast();
        }
        if (s.veins < MIN_VEINS || top(s, ore) < ALARM) {
            return;
        }
        Flags.Person p = Flags.of(sp.getUUID(), sp.getGameProfile().getName());
        String key = "mining:" + ore.name().toLowerCase(java.util.Locale.ROOT);
        if (!s.alarmed) {
            // Marked as fine before, but the score started over then. This is a new streak.
            p.flags.stream().filter(f -> f.key.equals(key) && !f.open()).forEach(f -> s.fine = f.dismissedBy);
            p.flags.removeIf(f -> f.key.equals(key) && !f.open());
        }
        s.alarmed = true;
        double fair = s.expected * ore.typical;
        Flags.Flag f = Judge.flag(key, Flags.YELLOW, "Finds buried " + ore.label + " too easily",
            Math.round(s.veins) + " buried veins, where about " + Math.max(1, Math.round(fair)) + " would be normal for that much digging. "
                + "X-ray does that; so do tips from a friend. Look at the tunnels: " + String.join("; ", s.finds.subList(0, Math.min(3, s.finds.size()))) + "."
                + (s.fine.isEmpty() ? "" : " Before this, " + s.fine + " marked it as fine."));
        if (Flags.add(p, f)) {
            FairServer.alertYellow(p.name, List.of(f), FairConfig.get().alertMining);
        }
    }

    /** An admin looked at it and found it fine: start counting from zero. */
    static void forgive(Flags.Person p, String key) {
        if (p.mining != null && key.startsWith("mining:")) {
            p.mining.ores.forEach((o, s) -> {
                if (key.equals("mining:" + o.name().toLowerCase(java.util.Locale.ROOT))) {
                    s.fast = new double[2];
                    s.slow = new double[2];
                    s.veins = s.expected = 0;
                    s.alarmed = false;
                }
            });
        }
    }

    /** One line for the admin page, empty as long as there is nothing to say. */
    static String summary(Tally t) {
        if (t == null || t.blocks < 100) {
            return "";
        }
        StringBuilder b = new StringBuilder("Dug " + t.blocks + " blocks in solid rock");
        t.ores.forEach((ore, s) -> {
            if (s.allVeins > 0) {
                b.append(", ").append(s.allVeins).append(" buried ").append(ore.label).append(s.allVeins == 1 ? " vein" : " veins")
                    .append(" (normal: ").append(Math.max(1, Math.round(s.allExpected * ore.typical))).append(")");
            }
            if (s.helped > 0) {
                b.append(", ").append(s.helped).append(" more with an ore finder of the pack");
            }
        });
        return b.toString();
    }

    // ---- the ground ----

    private static boolean buried(ServerLevel level, BlockPos p) {
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            if (!level.isLoaded(n) || !level.getBlockState(n).isSolidRender(level, n)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isNew(ServerLevel level, LongSet vein) {
        LongSet seen = known(level);
        for (long l : vein) {
            if (seen.contains(l) || !buried(level, BlockPos.of(l))) {
                return false;
            }
        }
        return true;
    }

    /** The game never puts a single vein where there is no other. A mod that makes ore out of stone does. */
    private static boolean isNatural(ServerLevel level, BlockPos p, Ore ore, int size) {
        int all = 0;
        for (Layers l : around(level, p)) {
            for (int n : l.ore) {
                all += n;
            }
        }
        return all > size;
    }

    /** Ore blocks up to two steps apart belong together, the way the game scatters them. */
    private static LongOpenHashSet vein(ServerLevel level, BlockPos start, Ore ore) {
        LongOpenHashSet out = new LongOpenHashSet();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        out.add(start.asLong());
        next.add(start);
        while (!next.isEmpty() && out.size() < 64) {
            BlockPos p = next.poll();
            for (BlockPos n : BlockPos.betweenClosed(p.offset(-2, -2, -2), p.offset(2, 2, 2))) {
                if (!out.contains(n.asLong()) && level.isLoaded(n) && Ore.of(level.getBlockState(n)) == ore && !placedOre(level).contains(n.asLong())) {
                    out.add(n.asLong());
                    next.add(n.immutable());
                }
            }
        }
        return out;
    }

    /** How much of the rock at this height is this ore, over the 3x3 chunks around. Per layer: debris sits in a narrow band. */
    private static double share(ServerLevel level, BlockPos p, Ore ore) {
        int y = p.getY() & 15;
        long solid = 0;
        long found = 0;
        for (Layers l : around(level, p)) {
            solid += l.solid[y];
            found += l.ore[y];
        }
        return solid == 0 ? 0 : (double) found / solid;
    }

    private static List<Layers> around(ServerLevel level, BlockPos p) {
        int cx = SectionPos.blockToSectionCoord(p.getX());
        int cz = SectionPos.blockToSectionCoord(p.getZ());
        List<Layers> out = new ArrayList<>(9);
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int z = cz - 1; z <= cz + 1; z++) {
                Layers l = layers(level, x, SectionPos.blockToSectionCoord(p.getY()), z);
                if (l != null) {
                    out.add(l);
                }
            }
        }
        return out;
    }

    private static Layers layers(ServerLevel level, int cx, int sy, int cz) {
        var cache = LAYERS.computeIfAbsent(level.dimension(), k -> new Long2ObjectOpenHashMap<>());
        int now = level.getServer().getTickCount();
        long key = SectionPos.asLong(cx, sy, cz);
        Layers l = cache.get(key);
        if (l != null && now - l.tick < CACHE_TICKS) {
            return l;
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
        int i = level.getSectionIndexFromSectionY(sy);
        if (chunk == null || i < 0 || i >= chunk.getSectionsCount()) {
            return l;
        }
        if (cache.size() > 4000) {
            cache.values().removeIf(old -> now - old.tick >= CACHE_TICKS);
        }
        int[] solid = new int[16];
        int[] ore = new int[16];
        LevelChunkSection section = chunk.getSection(i);
        if (!section.hasOnlyAir()) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState s = section.getBlockState(x, y, z);
                        if (s.isAir() || s.is(Blocks.BEDROCK) || !s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
                            continue;
                        }
                        solid[y]++;
                        if (Ore.of(s) != null) {
                            ore[y]++;
                        }
                    }
                }
            }
        }
        l = new Layers(now, solid, ore);
        cache.put(key, l);
        return l;
    }

    // ---- saving ----

    /** Ore put there by a player. Kept apart, or one block of it next to a hidden vein would make the vein look known. */
    private static LongOpenHashSet placedOre(ServerLevel level) {
        return known.computeIfAbsent("placed " + level.dimension().location(), k -> new LongOpenHashSet());
    }

    private static LongOpenHashSet known(ServerLevel level) {
        return known.computeIfAbsent(level.dimension().location().toString(), k -> new LongOpenHashSet());
    }

    private static Path file() {
        return FairServer.server().getWorldPath(LevelResource.ROOT).resolve("skm4fair").resolve("known_ores.json");
    }

    private static void load() {
        known = new HashMap<>();
        changed = false;
        RECENT.clear();
        LAYERS.clear();
        RODS.clear();
        SPECTATED.clear();
        LOGGING_IN.clear();
        if (FairServer.server() == null || !Files.exists(file())) {
            return;
        }
        try {
            Map<String, long[]> m = new Gson().fromJson(Files.readString(file()), new TypeToken<HashMap<String, long[]>>() { }.getType());
            if (m != null) {
                m.forEach((dim, list) -> known.put(dim, new LongOpenHashSet(list)));
            }
        } catch (IOException | RuntimeException e) {
            SKM4Fair.LOG.warn("[SKM4 fair play] Could not read {}: {}", file(), e.toString());
        }
    }

    static void save() {
        if (FairServer.server() == null || !changed) {
            return;
        }
        Map<String, long[]> m = new HashMap<>();
        known.forEach((dim, set) -> m.put(dim, set.toLongArray()));
        changed = !Approved.save(file(), m);
    }
}
