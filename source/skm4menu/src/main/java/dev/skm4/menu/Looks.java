package dev.skm4.menu;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.skm4.menu.stage.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/** How the blocks of the school look in this game: read from the models that the game has loaded. A few per picture, so that nothing stutters. */
final class Looks {
    /** x or y or z below 0 or above it, in the order of the stage: west east down up north south. */
    private static final int[] AXIS = {0, 0, 1, 1, 2, 2};
    private record Pixels(boolean cut, boolean clear, float[] colour) {}

    private final ArrayDeque<String> todo = new ArrayDeque<>();
    private final Map<String, Kind> kinds = new HashMap<>();
    private final Map<TextureAtlasSprite, Pixels> pixels = new IdentityHashMap<>();
    private final RandomSource random = RandomSource.create();
    final List<String> missing = new ArrayList<>();

    Looks() throws IOException {
        Set<String> all = new LinkedHashSet<>();
        for (String set : new String[] {"yard", "hall"}) all.addAll(Arrays.asList(Blocks.read(open(set)).palette));
        all.add("minecraft:white_concrete");
        all.addAll(Props.states());
        todo.addAll(all);
    }

    static InputStream open(String set) throws IOException {
        InputStream in = Looks.class.getResourceAsStream("/assets/skm4menu/set/" + set + ".set");
        if (in == null) throw new IOException("no set " + set);
        return in;
    }

    /** Reads blocks for about this long. True when all are done. */
    boolean read(long nanos) {
        long end = System.nanoTime() + nanos;
        while (!todo.isEmpty()) {
            String s = todo.poll();
            Kind k;
            try {
                k = look(s);
            } catch (Exception | LinkageError e) {
                missing.add(Kind.id(s));
                SKM4Menu.LOG.debug("[SKM4 Menu] No look for {}", s, e);
                k = Kind.AIR;
            }
            kinds.put(s, k);
            if (System.nanoTime() > end) break;
        }
        return todo.isEmpty();
    }

    Kind of(String s) { return kinds.getOrDefault(s, Kind.AIR); }

    private Kind look(String s) throws CommandSyntaxException {
        BlockState state = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), s, false).blockState();
        if (state.isAir()) return Kind.AIR;
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getBlockModel(state);
        Kind k = look(s, state, model);
        // gears and the like are drawn by machines of their mod; the plain model sits inside a wrapper
        for (int i = 0; k == Kind.AIR && i < 4 && model instanceof BakedModelWrapper<?>; i++) k = look(s, state, model = inside((BakedModelWrapper<?>) model));
        if (k == Kind.AIR) missing.add(Kind.id(s));
        return k;
    }

    private static BakedModel inside(BakedModelWrapper<?> w) {
        try {
            java.lang.reflect.Field f = BakedModelWrapper.class.getDeclaredField("originalModel");
            f.setAccessible(true);
            return (BakedModel) f.get(w);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private Kind look(String s, BlockState state, BakedModel model) {
        ModelData data = model.getModelData(new Alone(state), BlockPos.ZERO, state, ModelData.EMPTY);
        random.setSeed(42);
        boolean clearLayer = model.getRenderTypes(state, random, data).contains(RenderType.translucent());
        String id = Kind.id(s);
        int light = state.getLightEmission();
        boolean lamp = light > 7 && (id.contains("lantern") || id.contains("lamp") || id.contains("sconce") || id.contains("torch") || id.contains("light"));
        List<Kind.Face> faces = new ArrayList<>();
        int whole = 0;
        float[] sum = new float[3];
        float n = 0;
        Direction[] sides = {Direction.WEST, Direction.EAST, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, null};
        for (Direction d : sides) {
            random.setSeed(42);
            for (BakedQuad q : model.getQuads(state, d, random, data, null)) {
                int[] v = q.getVertices();
                int step = v.length / 4;
                float[] p = new float[12], uv = new float[8];
                for (int c = 0; c < 4; c++) {
                    for (int k = 0; k < 3; k++) p[c * 3 + k] = Float.intBitsToFloat(v[c * step + k]);
                    uv[c * 2] = Float.intBitsToFloat(v[c * step + 4]);
                    uv[c * 2 + 1] = Float.intBitsToFloat(v[c * step + 5]);
                }
                float ax = p[6] - p[0], ay = p[7] - p[1], az = p[8] - p[2], bx = p[9] - p[3], by = p[10] - p[4], bz = p[11] - p[5];
                float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (l < 1e-6) continue;
                nx /= l; ny /= l; nz /= l;
                float[] no = {nx, ny, nz};
                // on the edge of the block, so a neighbour can hide it; whole, if it covers all of that side
                int cull = 6;
                boolean full = false;
                for (int i = 0; i < 6; i++) {
                    if (no[AXIS[i]] * ((i & 1) * 2 - 1) < .999f) continue;
                    boolean edge = true, all = true;
                    for (int c = 0; c < 4; c++) for (int k = 0; k < 3; k++) {
                        float w = p[c * 3 + k];
                        if (k == AXIS[i]) edge &= Math.abs(w - (i & 1)) < 1e-3; else all &= Math.abs(w) < 1e-3 || Math.abs(w - 1) < 1e-3;
                    }
                    if (edge) { cull = i; full = all; }
                }
                Pixels px = pixels(q.getSprite());
                int tint = q.isTinted() ? Kind.tint(s) : 0xffffff;
                faces.add(new Kind.Face(p, uv, nx, ny, nz, cull, tint, lamp, clearLayer && px.clear));
                if (full && !px.cut) whole |= 1 << cull;
                float w = full ? 4 : 1;
                for (int k = 0; k < 3; k++) sum[k] += px.colour[k] * w * (tint >> 16 - k * 8 & 255) / 255f;
                n += w;
            }
        }
        if (faces.isEmpty()) return Kind.AIR;
        for (int k = 0; k < 3; k++) sum[k] /= n;
        boolean solid = whole == 63;
        return new Kind(s, faces.toArray(new Kind.Face[0]), solid, Kind.stops(s, solid), light, sum);
    }

    /** A world of one block, with the same block above and below, for models that look at their neighbours. */
    private record Alone(BlockState state) implements BlockAndTintGetter {
        @Override public BlockState getBlockState(BlockPos p) { return p.getX() == 0 && p.getZ() == 0 && Math.abs(p.getY()) < 2 ? state : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(); }
        @Override public FluidState getFluidState(BlockPos p) { return Fluids.EMPTY.defaultFluidState(); }
        @Override public BlockEntity getBlockEntity(BlockPos p) { return null; }
        @Override public float getShade(Direction d, boolean shade) { return 1; }
        @Override public LevelLightEngine getLightEngine() { return null; }
        @Override public int getBrightness(LightLayer l, BlockPos p) { return 15; }
        @Override public int getRawBrightness(BlockPos p, int less) { return 15; }
        @Override public int getBlockTint(BlockPos p, ColorResolver r) { return -1; }
        @Override public int getHeight() { return 384; }
        @Override public int getMinBuildHeight() { return -64; }
    }

    private Pixels pixels(TextureAtlasSprite sprite) {
        return pixels.computeIfAbsent(sprite, t -> {
            boolean cut = false, clear = false;
            double[] s = new double[3];
            double n = 0;
            try {
                int w = t.contents().width(), h = t.contents().height();
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int c = t.getPixelRGBA(0, x, y), a = c >>> 24;
                    if (a < 250) cut = true;
                    if (a > 20 && a < 235) clear = true;
                    if (a <= 100) continue;
                    for (int k = 0; k < 3; k++) s[k] += (c >> k * 8 & 255) / 255.;
                    n++;
                }
            } catch (RuntimeException e) {
                return new Pixels(false, false, new float[] {.6f, .6f, .6f});
            }
            return new Pixels(cut, clear, n == 0 ? new float[] {.6f, .6f, .6f} : new float[] {(float) (s[0] / n), (float) (s[1] / n), (float) (s[2] / n)});
        });
    }
}
