package dev.skm4.intro.client;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** For the lab: a block is one box in the colour it has on a map. */
final class Shape {
    static final RenderType[] LAYERS = {RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucent()};
    static final int GLASS = 2;
    final boolean full;
    final int rgb;
    final float[] box;
    private static final java.util.Map<BlockState, Shape> KNOWN = new java.util.concurrent.ConcurrentHashMap<>();

    private Shape(BlockState s) {
        boolean f;
        AABB b = new AABB(0, 0, 0, 1, 1, 1);
        try {
            f = s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            var v = s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (!v.isEmpty()) b = v.bounds();
        } catch (RuntimeException e) { f = false; }
        full = f;
        // Grass and flowers would hide the feet.
        if (!f && s.getBlock() instanceof net.minecraft.world.level.block.BushBlock) b = new AABB(0.35, 0, 0.35, 0.65, Math.min(b.maxY, 0.6), 0.65);
        box = new float[] {(float) b.minX, (float) b.minY, (float) b.minZ, (float) b.maxX, (float) b.maxY, (float) b.maxZ};
        int c;
        try { c = s.getMapColor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).col; } catch (RuntimeException e) { c = 0x888888; }
        rgb = c == 0 ? 0x9AA0A8 : c;
    }

    static Shape of(BlockState s) { return KNOWN.computeIfAbsent(s, Shape::new); }
}
