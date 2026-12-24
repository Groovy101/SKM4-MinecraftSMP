package dev.skm4.intro.client.scene.life;

import dev.skm4.intro.client.*;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** A cherry tree in full bloom and a string of little lamps from its crown to a post: something to stand under, wherever the film is made. */
public final class Blossom {
    private static final int LAMPS = 13;
    private final HashSet<BlockPos> leaves = new HashSet<>();
    private final BlockPos foot, post;
    /** The middle of the trunk on the ground, and the middle of the crown. */
    public final Vec3 trunk, crown;

    /** (x, z): the trunk, (px, pz): the post, both seen from the mark. */
    public Blossom(Mark m, double x, double z, double px, double pz) {
        foot = m.cell(x, z);
        post = m.cell(px, pz);
        trunk = Vec3.atBottomCenterOf(foot);
        crown = trunk.add(0, 4.8, 0);
        float[] wide = {1.9F, 3.1F, 2.9F, 1.7F};
        HashSet<BlockPos> all = new HashSet<>();
        for (int y = 0; y < 4; y++) for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++)
            if (Math.sqrt(i * i + j * j) < wide[y] + 0.5F * Ease.noise(i * 7 + y, j) - 0.2F) all.add(foot.offset(i, y + 3, j));
        // Here and there a branch hangs down from the rim.
        for (int i = 0; i < 7; i++) {
            float a = i * 0.9F + 0.4F;
            BlockPos p = foot.offset(Math.round(2.6F * Mth.cos(a)), 3, Math.round(2.6F * Mth.sin(a)));
            if (all.contains(p.above())) { all.add(p); if (i % 3 == 0) all.add(p.below()); }
        }
        // Only what can be seen.
        for (BlockPos p : all) for (var d : net.minecraft.core.Direction.values()) if (!all.contains(p.relative(d))) { leaves.add(p); break; }
    }

    private Vec3 lamp(int i) {
        float k = i / (LAMPS - 1F);
        return Vec3.atBottomCenterOf(post).add(0, 2.9, 0).lerp(trunk.add(0, 3.9, 0), k).add(0, -1.1 * Moves.arc(k), 0);
    }

    /** jolt: 1 right after something heavy has hit the ground, see Moves.wobble. */
    public void draw(WorldDraw w, float t, float jolt) {
        if (w.solid()) {
            int light = Bits.light(w, crown.add(0, 3, 0));
            for (int y = 0; y < 5; y++) Bits.block(w, Blocks.CHERRY_LOG.defaultBlockState(), trunk.add(0, y, 0), 1, 1, 0, 0, light);
            for (BlockPos p : leaves) {
                double off = 0.10 * jolt * (p.getY() - foot.getY());
                Bits.block(w, Blocks.CHERRY_LEAVES.defaultBlockState(), Vec3.atBottomCenterOf(p).add(off * 0.4, -off * 0.5, 0), 1, 1, 0, 0, light);
            }
            for (int y = 0; y < 3; y++) Bits.block(w, Blocks.DARK_OAK_FENCE.defaultBlockState(), Vec3.atBottomCenterOf(post).add(0, y, 0), 1, 1, 0, 0, light);
            for (int i = 1; i < LAMPS - 1; i++) Bits.block(w, Blocks.SHROOMLIGHT.defaultBlockState(), lamp(i), 0.13F, 0.13F, 0, 0, 0xF000F0);
            return;
        }
        for (int i = 1; i < LAMPS - 1; i++) Fx.glow(w, lamp(i).add(0, 0.06, 0), 0.42F, 0xFFC068, 0.5F + 0.12F * Mth.sin(t * 2.3F + i * 1.9F));
    }
}
