package dev.skm4.intro.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Something made of blocks that only this film sees. The blocks fly in one by one and can fall apart again. */
public final class Build {
    /** How one block gets to its place. */
    public interface Flight {
        /** k: 0 to 1 on the way in, for the block at p with index i of n. Returns the offset from its place, in blocks. */
        Vec3 offset(BlockPos p, int i, int n, float k);
    }

    public final int size;

    private Build(int size) { this.size = size; }

    public static final class Plan {
        public Plan set(int x, int y, int z, BlockState s) { return this; }
        public Plan box(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) { return this; }
        public Build done() { return new Build(0); }
    }

    /** origin: where block (0,0,0) goes. built: 0 nothing, 1 all of it stands. gone: 0 to 1, falls apart. */
    public void draw(WorldDraw w, Vec3 origin, float yaw, float scale, float built, float gone, Flight flight) {}
}
