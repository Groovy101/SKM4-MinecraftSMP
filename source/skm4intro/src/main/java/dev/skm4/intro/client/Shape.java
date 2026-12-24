package dev.skm4.intro.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The sides of one kind of block, taken from the game's models once and then used for every block of that kind. Also: how light falls on a side. */
final class Shape {
    static final RenderType[] LAYERS = {RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucent()};
    static final int GLASS = 2;
    /** Grass, sand and others look a little different from block to block. */
    private static final int VARIANTS = 4;

    /** v: x, y, z, u, v of the four corners. cull: hidden when a full block is on that side (null: never). */
    record Side(int layer, Direction cull, Direction face, boolean shade, int tint, float[] v, float nx, float ny, float nz) {}

    final Side[] sides;
    /** full: hides whatever is behind it. dark: no light gets through. shadow: the sun doesn't get through. */
    final boolean full, dark, shadow;
    final int glow;

    private static final Map<BlockState, Shape[]> KNOWN = new HashMap<>();
    private static BakedModel sample;

    static Shape of(BlockState s, BlockPos p) { return of(s, (int) (Ease.noise(p.getX() * 31 + p.getY(), p.getZ()) * VARIANTS)); }

    /** Also asked for by the threads that prepare the big things. */
    static synchronized Shape of(BlockState s, int variant) {
        // New textures were loaded: everything baked before is worth nothing now.
        BakedModel stone = Minecraft.getInstance().getBlockRenderer().getBlockModel(Blocks.STONE.defaultBlockState());
        if (stone != sample) { KNOWN.clear(); sample = stone; }
        Shape[] all = KNOWN.computeIfAbsent(s, k -> new Shape[VARIANTS]);
        if (all[variant] == null) all[variant] = new Shape(s, variant);
        return all[variant];
    }

    private Shape(BlockState s, int variant) {
        full = s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        dark = full || s.useShapeForLightOcclusion();
        shadow = dark || s.getBlock() instanceof LeavesBlock;
        glow = s.getLightEmission();
        List<Side> out = new ArrayList<>();
        var mc = Minecraft.getInstance();
        BakedModel m = mc.getBlockRenderer().getBlockModel(s);
        RandomSource random = RandomSource.create();
        random.setSeed(variant * 7919L + 11);
        for (RenderType t : m.getRenderTypes(s, random, ModelData.EMPTY)) {
            int layer = t == RenderType.translucent() || t == RenderType.tripwire() ? GLASS : t == RenderType.cutout() ? 1 : 0;
            for (int d = 0; d < 7; d++) {
                Direction cull = d < 6 ? Direction.from3DDataValue(d) : null;
                random.setSeed(variant * 7919L + 11);
                for (BakedQuad q : m.getQuads(s, cull, random, ModelData.EMPTY, t)) out.add(side(q, s, layer, cull));
            }
        }
        sides = out.toArray(Side[]::new);
    }

    private static Side side(BakedQuad q, BlockState s, int layer, Direction cull) {
        int[] raw = q.getVertices();
        int stride = raw.length / 4;
        float[] v = new float[20];
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 3; j++) v[i * 5 + j] = Float.intBitsToFloat(raw[i * stride + j]);
            for (int j = 0; j < 2; j++) v[i * 5 + 3 + j] = Float.intBitsToFloat(raw[i * stride + 4 + j]);
        }
        int tint = 0xFFFFFF;
        if (q.isTinted()) try { tint = Minecraft.getInstance().getBlockColors().getColor(s, null, null, q.getTintIndex()) & 0xFFFFFF; } catch (RuntimeException | LinkageError ignored) { }
        // Mods that ask the land for its colour have no answer when there is no land.
        if (q.isTinted() && tint == 0xFFFFFF) tint = green(s);
        // Without a biome the game's own green is a dull one.
        if (q.isTinted() && (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.SHORT_GRASS))) tint = 0xA4DE5E;
        float ax = v[5] - v[0], ay = v[6] - v[1], az = v[7] - v[2], bx = v[10] - v[0], by = v[11] - v[1], bz = v[12] - v[2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1.0e-6F) { nx = 0; ny = 1; nz = 0; l = 1; }
        return new Side(layer, cull, q.getDirection(), q.isShade(), tint, v, nx / l, ny / l, nz / l);
    }

    private static int green(BlockState s) {
        if (s.is(Blocks.CHERRY_LEAVES) || s.is(Blocks.AZALEA_LEAVES) || s.is(Blocks.FLOWERING_AZALEA_LEAVES)) return 0xFFFFFF;
        if (s.getBlock() instanceof LeavesBlock) return s.is(Blocks.BIRCH_LEAVES) ? 0x80A755 : s.is(Blocks.SPRUCE_LEAVES) ? 0x619961 : 0x48B518;
        return s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.FERN) || s.is(Blocks.LARGE_FERN) || s.is(Blocks.POTTED_FERN) ? 0x91BD59 : 0xFFFFFF;
    }

    /** The colour of a side that looks this way. lit: how much of the sun reaches it, ao: 1 open, less in corners. sun null: like the game's own land. */
    static int color(float nx, float ny, float nz, Vec3 sun, float lit, float ao, int tint) {
        float r, g, b;
        if (sun == null) {
            r = g = b = Math.min(1, nx * nx * 0.6F + ny * ny * (3 + ny) / 4 + nz * nz * 0.8F) * ao;
        } else {
            // In the shade it is the blue of the sky that lights things, in the sun its gold.
            float sky = (0.60F + 0.17F * ny) * ao, d = (float) (nx * sun.x + ny * sun.y + nz * sun.z) * 1.35F + 0.12F;
            d = Ease.clamp(d) * lit * (0.55F + 0.45F * ao);
            r = sky * 0.92F + (1.0F - sky * 0.92F) * d;
            g = sky * 0.95F + (0.94F - sky * 0.95F) * d;
            b = sky * 1.12F + (0.80F - sky * 1.12F) * d;
        }
        return 0xFF000000 | (int) (Ease.clamp(r) * (tint >> 16 & 255)) << 16 | (int) (Ease.clamp(g) * (tint >> 8 & 255)) << 8 | (int) (Ease.clamp(b) * (tint & 255));
    }

    /** The palest a colour can get: with a little rose in it. */
    static int shine(int tint, float lift) {
        float g = 1 - 0.3F * lift, r = 1 - 0.1F * lift;
        return 0xFF000000 | (int) ((tint >> 16 & 255) * r) << 16 | (int) ((tint >> 8 & 255) * g) << 8 | (int) ((tint & 255) * g);
    }

    static int mix(int a, int b, float k) {
        int q = (int) (k * 256), p = 256 - q;
        return 0xFF000000 | ((a >> 16 & 255) * p + (b >> 16 & 255) * q >> 8) << 16 | ((a >> 8 & 255) * p + (b >> 8 & 255) * q >> 8) << 8 | (a & 255) * p + (b & 255) * q >> 8;
    }
}
