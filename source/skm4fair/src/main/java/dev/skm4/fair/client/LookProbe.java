package dev.skm4.fair.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.skm4.fair.Findings;
import dev.skm4.fair.SKM4Fair;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.chunk.VisGraph;
import net.minecraft.client.renderer.chunk.VisibilitySet;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Looks at what the game really draws, so it makes no difference what an x-ray pack or mod is called. Two questions: are ground
 * blocks still solid, and does an ore with rock on all sides stay hidden? Render thread only, but for the reading of files, and only
 * inside a world: Polytone, which the pack ships, applies a resource pack's block changes after joining.
 */
final class LookProbe {
    /** Full, solid cubes that no pack we ship touches. Not magma, glowstone or redstone blocks: Visual Effects+ changes those. */
    private static final List<Block> ROCK = List.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.TUFF, Blocks.GRANITE, Blocks.DIORITE,
        Blocks.ANDESITE, Blocks.DIRT, Blocks.GRAVEL, Blocks.SAND, Blocks.NETHERRACK, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.SMOOTH_BASALT,
        Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.END_STONE, Blocks.CALCITE);
    private static final List<Block> ORE = List.of(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
        Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.REDSTONE_ORE,
        Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE, Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE,
        Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE, Blocks.NETHER_GOLD_ORE, Blocks.NETHER_QUARTZ_ORE, Blocks.ANCIENT_DEBRIS);
    /** Blocks without a gap, by state. Emptied with every full look, because Polytone can change them. */
    private static final Map<BlockState, Boolean> SOLID = new IdentityHashMap<>();
    /** Parts that broke before; once in the log is enough. */
    private static final Set<String> BROKEN = new HashSet<>();
    /** Fewer can be a piece that is just being drawn anew. */
    static final int SEALED_ENOUGH = 3;
    private static final int GRID = 16;
    /** A quad counts for a side of the block when it lies this close to it. */
    private static final float NEAR = 1.25F / 16;
    private static final long[] SEEDS = {0L, 42L, 1234567L, -987654321L};
    private static final Direction[] SIDES = Direction.values();

    private LookProbe() {
    }

    /**
     * Does the quick look and lines up everything else.
     *
     * @param reader where files are read
     */
    static FullLook begin(int changes, Executor reader) {
        SOLID.clear();
        FullLook full = new FullLook(quick(), changes, reader);
        models(full);
        polytone(full);
        connected(full);
        return full;
    }

    /** The part that is cheap enough for every few seconds, which is how x-ray that is switched on with a key gets noticed. */
    static Findings.Look quick() {
        Findings.Look look = new Findings.Look();
        attempt(look, "culling", () -> culling(look));
        attempt(look, "hollow ground", () -> look.hollow = seesThroughSolidGround());
        if (ModList.get().isLoaded("sodium")) {
            attempt(look, "drawn ground", () -> look.sealed = MeshProbe.drawnInSealed(LookProbe::isSolid, SEALED_ENOUGH));
        }
        look.mark = look.open + "|" + look.drawn + "|" + look.hollow + "|" + (look.sealed >= SEALED_ENOUGH);
        return look;
    }

    private static boolean isSolid(BlockState s) {
        Boolean known = SOLID.get(s);
        if (known == null) {
            try {
                known = solid(s);
            } catch (RuntimeException e) {
                known = false; // A modded block that needs a real world around it.
            }
            SOLID.put(s, known);
        }
        return known;
    }

    /** Fills its space, and both it and the stone around it are normally left out where they touch. */
    private static boolean solid(BlockState s) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        Mass alone = new Mass(s, s);
        if (!s.canOcclude() || !s.isSolidRender(alone, Mass.AT) || s.getRenderShape() != RenderShape.MODEL || s.hasBlockEntity() || !s.getFluidState().isEmpty()) {
            return false;
        }
        for (Direction side : SIDES) {
            if (Block.shouldRenderFace(s, new Mass(s, stone), Mass.AT, side, Mass.AT.relative(side))
                || Block.shouldRenderFace(stone, new Mass(stone, s), Mass.AT, side, Mass.AT.relative(side))
                || Block.shouldRenderFace(s, alone, Mass.AT, side, Mass.AT.relative(side))) {
                // With x-ray that works through this very question everything ends up here. culling() is there for that.
                return false;
            }
        }
        return true;
    }

    /** One part that breaks, say after an update of Sodium, must not take the others down, nor look like a clean result. */
    static boolean attempt(Findings.Look look, String part, Runnable run) {
        try {
            run.run();
            return true;
        } catch (RuntimeException | LinkageError e) {
            look.failed.add(part);
            if (BROKEN.add(part)) {
                SKM4Fair.LOG.warn("[SKM4 fair play] Could not check: {}", part, e);
            }
            return false;
        }
    }

    /** Something is wrong, but it could be that things are only half loaded. X-ray in the culling itself has no such excuse, and may be gone in a second. */
    static boolean unsure(Findings.Look l) {
        return l.drawn.size() < 3 && !l.hollow && (!l.open.isEmpty() || !l.drawn.isEmpty() || !l.bare.isEmpty() || !l.thick.isEmpty() || !l.marks.isEmpty() || l.sealed > 0);
    }

    // ---- models: what resource packs change ----

    private static void models(FullLook full) {
        Findings.Look look = full.slow;
        List<Block> ground = new ArrayList<>();
        List<Block> ores = new ArrayList<>();
        for (Block b : ROCK) {
            shape(full, b, s -> {
                if (s.covered < 0.75F) {
                    add(look.open, id(b));
                    ground.add(b);
                }
            });
        }
        for (Block b : ORE) {
            shape(full, b, s -> {
                if (s.alwaysDrawn >= 0.5F) {
                    (s.flat ? look.bare : look.thick).add(id(b));
                    ores.add(b);
                }
            });
        }
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        full.aside("models", () -> {
            suppliers(rm, ground).forEach(s -> add(look.openFrom, s));
            look.oresFrom.addAll(suppliers(rm, ores));
        });
    }

    /**
     * @param covered     the most open side: how much of it is really opaque, 0 to 1
     * @param alwaysDrawn how much of a typical side is drawn even with a block in front of it
     * @param flat        nothing but the six sides of a cube
     */
    private record Shape(float covered, float alwaysDrawn, boolean flat) {
        Shape and(Shape o) {
            return new Shape(Math.min(covered, o.covered), Math.max(alwaysDrawn, o.alwaysDrawn), flat && o.flat);
        }
    }

    /** One step for each of the model's random looks. */
    private static void shape(FullLook full, Block b, Consumer<Shape> then) {
        BlockState state = b.defaultBlockState();
        Shape[] sum = {new Shape(1, 0, true)};
        for (long seed : SEEDS) {
            full.step("models", () -> sum[0] = sum[0].and(shape(state, seed)));
        }
        full.step("models", () -> then.accept(sum[0]));
    }

    private static Shape shape(BlockState state, long seed) {
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        float covered = 1;
        boolean flat = true;
        BitSet[] any = new BitSet[6];
        BitSet[] uncut = new BitSet[6];
        for (int i = 0; i < 6; i++) {
            any[i] = new BitSet(GRID * GRID);
            uncut[i] = new BitSet(GRID * GRID);
        }
        for (RenderType type : model.getRenderTypes(state, RandomSource.create(seed), ModelData.EMPTY)) {
            for (int i = 0; i <= 6; i++) {
                Direction side = i == 6 ? null : SIDES[i];
                for (BakedQuad q : model.getQuads(state, side, RandomSource.create(seed), ModelData.EMPTY, type)) {
                    flat &= paint(q, type, any, side == null ? uncut : null);
                }
            }
        }
        float[] u = new float[6];
        for (int i = 0; i < 6; i++) {
            covered = Math.min(covered, any[i].cardinality() / (float) (GRID * GRID));
            u[i] = uncut[i].cardinality() / (float) (GRID * GRID);
        }
        Arrays.sort(u);
        return new Shape(covered, u[3], flat);
    }

    /** Marks where a quad covers its side of the block. False when it isn't part of a plain cube. */
    private static boolean paint(BakedQuad q, RenderType type, BitSet[] any, BitSet[] uncut) {
        int[] raw = q.getVertices();
        int stride = raw.length / 4;
        float[][] p = new float[4][5];
        int alpha = 255;
        for (int i = 0; i < 4; i++) {
            for (int a = 0; a < 3; a++) {
                p[i][a] = Float.intBitsToFloat(raw[i * stride + a]);
            }
            alpha = Math.min(alpha, raw[i * stride + 3] >>> 24);
            p[i][3] = Float.intBitsToFloat(raw[i * stride + 4]);
            p[i][4] = Float.intBitsToFloat(raw[i * stride + 5]);
        }
        Direction dir = q.getDirection();
        int axis = dir.getAxis().ordinal();
        float plane = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        for (float[] c : p) {
            if (Math.abs(c[axis] - plane) > NEAR) {
                return false;
            }
        }
        // The solid layer ignores transparency, so a see-through picture means nothing there.
        boolean solid = type == RenderType.solid();
        int need = type == RenderType.translucent() || type == RenderType.tripwire() ? 250 : type == RenderType.cutoutMipped() ? 128 : 26;
        int ua = axis == 0 ? 1 : 0;
        int va = axis == 2 ? 1 : 2;
        int f = dir.get3DDataValue();
        // Only where the quad is. A 3D ore has hundreds of tiny ones.
        int x0 = GRID, x1 = -1, y0 = GRID, y1 = -1;
        for (float[] c : p) {
            x0 = Math.min(x0, Math.clamp((int) (c[ua] * GRID) - 1, 0, GRID - 1));
            x1 = Math.max(x1, Math.clamp((int) (c[ua] * GRID) + 1, 0, GRID - 1));
            y0 = Math.min(y0, Math.clamp((int) (c[va] * GRID) - 1, 0, GRID - 1));
            y1 = Math.max(y1, Math.clamp((int) (c[va] * GRID) + 1, 0, GRID - 1));
        }
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                float[] uv = at(p, ua, va, (x + 0.5F) / GRID, (y + 0.5F) / GRID);
                if (uv != null && (solid || alpha >= need && alpha(q.getSprite(), uv[0], uv[1]) >= need)) {
                    any[f].set(y * GRID + x);
                    if (uncut != null) {
                        uncut[f].set(y * GRID + x);
                    }
                }
            }
        }
        return true;
    }

    /** Texture coordinates at a point of the quad, null outside of it. Two triangles, like the graphics card does it. */
    private static float[] at(float[][] p, int ua, int va, float x, float y) {
        float[] r = at(p[0], p[1], p[2], ua, va, x, y);
        return r != null ? r : at(p[2], p[3], p[0], ua, va, x, y);
    }

    private static float[] at(float[] a, float[] b, float[] c, int ua, int va, float x, float y) {
        float d = (b[va] - c[va]) * (a[ua] - c[ua]) + (c[ua] - b[ua]) * (a[va] - c[va]);
        if (Math.abs(d) < 1e-7F) {
            return null;
        }
        float l0 = ((b[va] - c[va]) * (x - c[ua]) + (c[ua] - b[ua]) * (y - c[va])) / d;
        float l1 = ((c[va] - a[va]) * (x - c[ua]) + (a[ua] - c[ua]) * (y - c[va])) / d;
        float l2 = 1 - l0 - l1;
        if (l0 < -1e-4F || l1 < -1e-4F || l2 < -1e-4F) {
            return null;
        }
        return new float[] {l0 * a[3] + l1 * b[3] + l2 * c[3], l0 * a[4] + l1 * b[4] + l2 * c[4]};
    }

    private static int alpha(TextureAtlasSprite s, float u, float v) {
        try {
            SpriteContents c = s.contents();
            int x = Math.clamp((int) (s.getUOffset(u) * c.width()), 0, c.width() - 1);
            int y = Math.clamp((int) (s.getVOffset(v) * c.height()), 0, c.height() - 1);
            // Of the pictures an animation really shows, the most see-through one.
            return c.getUniqueFrames().limit(16).map(i -> s.getPixelRGBA(i, x, y) >>> 24).min().orElse(255);
        } catch (RuntimeException e) {
            return 255; // The picture is gone from memory. Not knowing is no reason to accuse anybody.
        }
    }

    // ---- culling: what x-ray mods change, and Polytone's can_occlude ----

    private interface Draws {
        boolean side(BlockState self, BlockGetter view, BlockPos pos, Direction side);
    }

    /** Only loaded when Sodium is there. */
    private static final class Sodium {
        static Draws create() {
            var cache = new net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache();
            return cache::shouldDrawSide;
        }
    }

    /** One block in the middle of an endless mass of another. Far out, where no mod hides blocks around the player. */
    private record Mass(BlockState middle, BlockState around) implements BlockGetter {
        static final BlockPos AT = new BlockPos(29_000_008, 8, 29_000_008);

        @Override
        public BlockState getBlockState(BlockPos p) {
            return p.equals(AT) ? middle : around;
        }

        @Override
        public FluidState getFluidState(BlockPos p) {
            return getBlockState(p).getFluidState();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos p) {
            return null;
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinBuildHeight() {
            return -64;
        }
    }

    private static void culling(Findings.Look look) {
        List<Draws> renderers = new ArrayList<>();
        renderers.add((s, w, p, d) -> Block.shouldRenderFace(s, w, p, d, p.relative(d)));
        if (ModList.get().isLoaded("sodium")) {
            try {
                renderers.add(Sodium.create());
            } catch (LinkageError e) {
                look.failed.add("Sodium's culling");
                if (BROKEN.add("sodium")) {
                    SKM4Fair.LOG.warn("[SKM4 fair play] Sodium has changed, checking the game's own renderer only", e);
                }
            }
        }
        Set<String> drawn = new LinkedHashSet<>();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (Block r : ROCK) {
            BlockState rock = r.defaultBlockState();
            if (!rock.canOcclude() || !rock.isSolidRender(new Mass(rock, rock), Mass.AT) || rock.getRenderShape() != RenderShape.MODEL) {
                add(look.open, id(r));
                continue;
            }
            boolean odd = false;
            Mass open = new Mass(rock, air);
            for (Draws d : renderers) {
                for (Direction side : SIDES) {
                    odd |= !d.side(rock, open, Mass.AT, side);
                }
            }
            if (odd) {
                drawn.add(id(r));
            }
        }
        for (Block o : ORE) {
            BlockState ore = o.defaultBlockState();
            for (Block r : List.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.NETHERRACK)) {
                Mass buried = new Mass(ore, r.defaultBlockState());
                for (Draws d : renderers) {
                    for (Direction side : SIDES) {
                        if (d.side(ore, buried, Mass.AT, side)) {
                            drawn.add(id(o));
                        }
                    }
                }
            }
        }
        look.drawn.addAll(drawn);
    }

    /** The game skips what lies behind 16x16x16 blocks of solid rock. X-ray mods switch that off. */
    private static boolean seesThroughSolidGround() {
        VisGraph g = new VisGraph();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 4096; i++) {
            g.setOpaque(p.set(i & 15, i >> 8, i >> 4 & 15));
        }
        VisibilitySet v = g.resolve();
        for (Direction a : SIDES) {
            for (Direction b : SIDES) {
                if (v.visibilityBetween(a, b)) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---- Polytone: a pack can tie particles, sounds or light to ores, without touching their model ----

    /** An id, a tag or a pattern. Not "spores". */
    private static final Pattern ORES = Pattern.compile("(?<![a-z])ores?(?![a-z])|ancient_debris");

    private static void polytone(FullLook full) {
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        full.aside("packs", () -> polytone(rm, full.slow));
    }

    private static void polytone(ResourceManager rm, Findings.Look look) {
        for (var e : rm.listResources("polytone", l -> l.getPath().endsWith(".json")).entrySet()) {
            String path = e.getKey().getPath();
            if (!path.contains("/block_modifiers/") && !path.contains("/block_properties/")) {
                continue;
            }
            try (Reader in = e.getValue().openAsReader()) {
                JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
                String self = path.substring(path.lastIndexOf('/') + 1, path.length() - 5);
                JsonElement targets = o.has("targets") ? o.get("targets") : o.get("target");
                String on = targets == null ? self : targets.toString();
                String pack = packName(e.getValue().sourcePackId());
                boolean ore = ORES.matcher(on).find();
                if (ore) {
                    for (String key : List.of("particle_emitters", "sound_emitters", "voxel_flags", "client_light", "colored_light")) {
                        if (o.has(key)) {
                            look.marks.add(self + " (" + key + ")");
                            add(look.marksFrom, pack);
                        }
                    }
                }
                if (!(look.drawn.isEmpty() && look.open.isEmpty()) && (o.has("can_occlude") || o.has("render_type"))) {
                    add(look.openFrom, pack);
                    add(look.drawnFrom, pack);
                }
            } catch (Exception ex) {
                SKM4Fair.LOG.debug("[SKM4 fair play] Skipped {}", e.getKey(), ex);
            }
        }
    }

    // ---- Continuity, which the pack ships: connected textures replace the picture of a block without touching its model ----

    private static void connected(FullLook full) {
        // The solid layer is drawn without holes, whatever the picture says. Nearly always that is the end of it.
        Map<Block, Set<String>> holey = new LinkedHashMap<>();
        for (Block b : ROCK) {
            full.step("connected textures", () -> {
                if (!solidLayer(b)) {
                    holey.put(b, sprites(b));
                }
            });
        }
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        full.aside("connected textures", () -> {
            if (!holey.isEmpty()) {
                connected(rm, holey, full.slow);
            }
        });
    }

    private static void connected(ResourceManager rm, Map<Block, Set<String>> holey, Findings.Look look) {
        // Pack by pack: a harmless file of the same name in another pack doesn't replace this one for Continuity.
        for (PackResources pack : rm.listPacks().filter(p -> p.packId().startsWith("file/")).toList()) {
            for (String space : pack.getNamespaces(PackType.CLIENT_RESOURCES)) {
                pack.listResources(PackType.CLIENT_RESOURCES, space, "optifine/ctm", (at, open) -> {
                    if (!at.getPath().endsWith(".properties")) {
                        return;
                    }
                    Properties p = new Properties();
                    try (InputStream in = open.get()) {
                        p.load(in);
                    } catch (IOException | IllegalArgumentException e) {
                        return;
                    }
                    if (p.getProperty("method", "").startsWith("overlay")) {
                        return;
                    }
                    String path = at.getPath();
                    Set<String> on = new HashSet<>();
                    for (String t : (path.substring(path.lastIndexOf('/') + 1, path.length() - 11) + " " + p.getProperty("matchBlocks", "") + " " + p.getProperty("matchTiles", "")).split("\\s+")) {
                        for (String part : t.replaceFirst("\\.png$", "").split("[:/=]")) {
                            on.add(part.replaceFirst("^block_", ""));
                        }
                    }
                    for (Block b : holey.keySet()) {
                        if (!look.open.contains(id(b)) && (on.contains(id(b)) || holey.get(b).stream().anyMatch(on::contains)) && seeThroughTile(rm, at, p.getProperty("tiles", ""))) {
                            look.open.add(id(b));
                            add(look.openFrom, packName(pack.packId()));
                        }
                    }
                });
            }
        }
    }

    private static boolean solidLayer(Block b) {
        BlockState s = b.defaultBlockState();
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
        return Arrays.stream(SEEDS).allMatch(seed -> model.getRenderTypes(s, RandomSource.create(seed), ModelData.EMPTY).asList().stream()
            .allMatch(t -> t == RenderType.solid()));
    }

    /** File names of the pictures on a block. */
    private static Set<String> sprites(Block b) {
        BlockState s = b.defaultBlockState();
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
        return Arrays.stream(SEEDS).boxed().flatMap(seed -> Arrays.stream(SIDES).flatMap(d -> model.getQuads(s, d, RandomSource.create(seed), ModelData.EMPTY, null).stream()))
            .map(q -> q.getSprite().contents().name().getPath()).map(n -> n.substring(n.lastIndexOf('/') + 1)).collect(Collectors.toSet());
    }

    private static boolean seeThroughTile(ResourceManager rm, ResourceLocation at, String tiles) {
        String dir = at.getPath().substring(0, at.getPath().lastIndexOf('/') + 1);
        List<String> names = new ArrayList<>();
        for (String t : tiles.trim().split("[\\s,]+")) {
            String n = t.replaceFirst("\\.png$", "").replaceFirst("^\\./", "");
            if (n.matches("\\d{1,4}-\\d{1,4}")) {
                int from = Integer.parseInt(n.substring(0, n.indexOf('-')));
                int to = Integer.parseInt(n.substring(n.indexOf('-') + 1));
                for (int i = from; i <= Math.min(to, from + 60); i++) {
                    names.add(dir + i);
                }
            } else if (n.contains(":")) {
                String path = n.substring(n.indexOf(':') + 1);
                names.add(n.substring(0, n.indexOf(':') + 1) + (path.startsWith("textures/") || path.startsWith("optifine/") ? path : "textures/" + path));
            } else {
                names.add(n.startsWith("textures/") || n.startsWith("optifine/") ? n : n.startsWith("~/") ? "optifine/" + n.substring(2) : dir + n);
                names.add("textures/" + n);
            }
        }
        for (String n : names) {
            ResourceLocation id = ResourceLocation.tryParse(n.contains(":") ? n + ".png" : at.getNamespace() + ":" + n + ".png");
            Resource r = id == null ? null : rm.getResource(id).orElse(null);
            if (r == null) {
                continue;
            }
            try (InputStream in = r.open(); NativeImage img = NativeImage.read(in)) {
                int clear = 0;
                for (int i = 0; i < 256; i++) {
                    clear += (img.getPixelRGBA((i & 15) * img.getWidth() / 16, (i >> 4) * img.getHeight() / 16) >>> 24) < 26 ? 1 : 0;
                }
                if (clear > 64) {
                    return true;
                }
            } catch (IOException | RuntimeException ex) {
                SKM4Fair.LOG.debug("[SKM4 fair play] Skipped {}", id, ex);
            }
        }
        return false;
    }

    // ---- names ----

    /** The packs that supply the look of these blocks, worst first. */
    private static List<String> suppliers(ResourceManager rm, List<Block> blocks) {
        List<String> out = new ArrayList<>();
        for (Block b : blocks) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(b);
            for (String path : List.of("blockstates/%s.json", "models/block/%s.json", "textures/block/%s.png")) {
                rm.getResource(id.withPath(path.formatted(id.getPath()))).map(Resource::sourcePackId).filter(s -> !s.equals("vanilla"))
                    .ifPresent(s -> add(out, packName(s)));
            }
        }
        return out.stream().limit(5).toList();
    }

    private static void add(List<String> list, String s) {
        if (!list.contains(s)) {
            list.add(s);
        }
    }

    static String packName(String id) {
        return id.startsWith("file/") ? id.substring(5) : id;
    }

    private static String id(Block b) {
        return BuiltInRegistries.BLOCK.getKey(b).getPath();
    }
}
