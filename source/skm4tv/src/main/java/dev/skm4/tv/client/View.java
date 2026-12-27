package dev.skm4.tv.client;

import dev.skm4.tv.Glass;
import dev.skm4.tv.TvBlock;
import dev.skm4.tv.TvEntity;
import dev.skm4.tv.compat.Craft;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What the game of a player remembers about one TV. */
final class View {
    /** Where players see the middle of the glass, and how far that is from the camera, squared. Worked out once per tick. */
    Vec3 at = Vec3.ZERO;
    double far = Double.MAX_VALUE;
    /** The preview that it shows. */
    Web.Entry entry;
    /** The corners of the picture in the block, from the left above against the clock: x, y, z. */
    final float[] corners = new float[12];
    private BlockState shape;
    private Vec3 middle = Vec3.ZERO;

    static View of(TvEntity tv) { if (tv.view instanceof View v) return v; View v = new View(); tv.view = v; return v; }

    /** Works out where the picture lies, 16 to 9 in the middle of the glass. Only again when the block has changed. */
    void shape(TvEntity tv) {
        BlockState s = tv.getBlockState();
        if (s == shape || !(s.getBlock() instanceof TvBlock b)) return;
        shape = s;
        Glass g = b.glass(s);
        Direction f = s.getValue(TvBlock.FACING);
        float w = g.x1() - g.x0(), h = g.y1() - g.y0(), k = Math.min(w / 16, h / 9), cx = (g.x0() + g.x1()) / 2, cy = (g.y0() + g.y1()) / 2;
        // A little in front of the glass, or both would fight for the same place.
        float d = g.deep() - 0.15F;
        for (int i = 0; i < 4; i++) {
            float x = cx + (i == 0 || i == 1 ? -8 : 8) * k, y = cy + (i == 0 || i == 3 ? 4.5F : -4.5F) * k;
            corners[i * 3] = (float) Glass.px(f, x, d);
            corners[i * 3 + 1] = y / 16;
            corners[i * 3 + 2] = (float) Glass.pz(f, x, d);
        }
        middle = Vec3.atLowerCornerOf(tv.getBlockPos()).add(Glass.px(f, cx, d), cy / 16, Glass.pz(f, cx, d));
    }

    /** Once per tick. On a flying craft the place changes all the time. */
    void place(TvEntity tv, Vec3 camera) {
        shape(tv);
        at = Craft.toWorld(tv.getLevel(), middle);
        far = at.distanceToSqr(camera);
    }
}
