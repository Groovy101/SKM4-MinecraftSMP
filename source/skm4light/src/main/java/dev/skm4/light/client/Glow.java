package dev.skm4.light.client;

import java.util.Arrays;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** One thing that glows, and the light it gives to each block around it. */
final class Glow {
    static final int BRIGHTEST = 14, REACH = 15, SIDE = 2 * REACH + 1;
    /** Light is kept in steps of 1/17 level, so that 15 levels fill a byte. */
    static final int UNIT = 17;
    private static final int LAYER = SIDE * SIDE, SIZE = SIDE * LAYER, MIDDLE = REACH + REACH * SIDE + REACH * LAYER;
    /** Levels per second. Slow enough that nothing jumps, fast enough to keep up with somebody who runs. */
    private static final float CHANGE = 40;
    /** To the next block down, up, north, south, west, east. */
    private static final int[] STEP = {-SIDE, SIDE, -LAYER, LAYER, -1, 1};
    private static final byte[] DX = new byte[SIZE], DY = new byte[SIZE], DZ = new byte[SIZE], STRAIGHT = new byte[SIZE];
    // only the render thread gets here, so one set of scratch paper is enough
    private static final byte[] CELLS = new byte[SIZE];
    private static final int[] QUEUE = new int[SIZE];
    private static byte[] spare = new byte[SIZE];

    static {
        for (int i = 0; i < SIZE; i++) {
            DX[i] = (byte) (i % SIDE - REACH);
            DY[i] = (byte) (i / SIDE % SIDE - REACH);
            DZ[i] = (byte) (i / LAYER - REACH);
            STRAIGHT[i] = (byte) (Math.abs(DX[i]) + Math.abs(DY[i]) + Math.abs(DZ[i]));
        }
    }

    /** Null once it has gone out and only fades. */
    Entity entity;
    float level;
    double x, y, z;
    /** The block it is in, which is the middle of the box of values. */
    int cx, cy, cz;
    /** The blocks around it changed. */
    boolean stale = true;
    /** Has been drawn before. Until then, the block above means nothing. */
    boolean placed;
    long updated;
    /** The box of blocks that have any light now, empty when x0 > x1. */
    int x0 = 1, y0, z0, x1, y1, z1;
    private float spreadFor;
    private boolean settled;
    private double px = Double.NaN, py, pz;
    private float plevel;
    private byte[] value = new byte[SIZE];
    /** Blocks the light has to go through to get there, or -1. */
    private final byte[] steps = new byte[SIZE];

    Glow(Entity entity) { this.entity = entity; }

    boolean dark() { return x0 > x1; }

    boolean idle() {
        return settled && !stale && plevel == level && Math.abs(px - x) + Math.abs(py - y) + Math.abs(pz - z) < 0.03;
    }

    boolean near(int bx, int by, int bz, int margin) {
        return Math.abs(bx - cx) <= REACH + margin && Math.abs(by - cy) <= REACH + margin && Math.abs(bz - cz) <= REACH + margin;
    }

    void update(Level world, Cells cells, float seconds) {
        int nx = Mth.floor(x), ny = Mth.floor(y), nz = Mth.floor(z);
        boolean moved = nx != cx || ny != cy || nz != cz;
        if (moved) {
            shift(nx - cx, ny - cy, nz - cz);
            cx = nx;
            cy = ny;
            cz = nz;
        }
        if (moved || stale || level > spreadFor) spread(world, cells);
        paint(Math.max(1, (int) (CHANGE * UNIT * seconds)));
        placed = true;
        px = x;
        py = y;
        pz = z;
        plevel = level;
    }

    /** The values stay where they are in the world when the box moves with its source. */
    private void shift(int dx, int dy, int dz) {
        byte[] to = spare;
        Arrays.fill(to, (byte) 0);
        int w = SIDE - Math.abs(dx);
        if (!dark() && w > 0)
            for (int z = Math.max(0, -dz); z < Math.min(SIDE, SIDE - dz); z++)
                for (int y = Math.max(0, -dy); y < Math.min(SIDE, SIDE - dy); y++)
                    System.arraycopy(value, Math.max(0, dx) + SIDE * (y + dy) + LAYER * (z + dz), to, Math.max(0, -dx) + SIDE * y + LAYER * z, w);
        spare = value;
        value = to;
    }

    private void spread(Level world, Cells cells) {
        stale = false;
        spreadFor = level;
        cells.copy(world, cx - REACH, cy - REACH, cz - REACH, SIDE, SIDE, SIDE, CELLS);
        Arrays.fill(steps, (byte) -1);
        int head = 0, tail = 0;
        if ((CELLS[MIDDLE] & Cells.SOLID) == 0) {
            steps[MIDDLE] = 0;
            QUEUE[tail++] = MIDDLE;
        }
        while (head < tail) {
            int i = QUEUE[head++], step = steps[i];
            // the source can be up to 0.9 away from the middle of its block. Never true at the edge of the box, see BRIGHTEST
            if (level + 0.9F - Mth.sqrt(DX[i] * DX[i] + DY[i] * DY[i] + DZ[i] * DZ[i]) - (step - STRAIGHT[i]) <= 0) continue;
            for (int side = 0; side < 6; side++) {
                if ((CELLS[i] >> side & 1) != 0) continue;
                int j = i + STEP[side];
                if (steps[j] >= 0 || (CELLS[j] & (Cells.SOLID | 1 << (side ^ 1))) != 0) continue;
                steps[j] = (byte) (step + 1);
                QUEUE[tail++] = j;
            }
        }
    }

    /** Moves every value towards what it should be: the straight distance, plus the way around whatever is in between. */
    private void paint(int most) {
        float ox = (float) (cx + 0.5 - x), oy = (float) (cy + 0.5 - y), oz = (float) (cz + 0.5 - z);
        int lx = SIDE, ly = SIDE, lz = SIDE, hx = -1, hy = -1, hz = -1;
        settled = true;
        for (int i = 0; i < SIZE; i++) {
            int now = value[i] & 255, want = 0;
            if (steps[i] >= 0) {
                float dx = DX[i] + ox, dy = DY[i] + oy, dz = DZ[i] + oz;
                want = Math.max(0, (int) ((level - Mth.sqrt(dx * dx + dy * dy + dz * dz) - (steps[i] - STRAIGHT[i])) * UNIT));
            } else if (now == 0) continue;
            if (now != want) {
                int next = now + Mth.clamp(want - now, -most, most);
                if (next != want) settled = false;
                value[i] = (byte) next;
                now = next;
            }
            if (now == 0) continue;
            lx = Math.min(lx, DX[i]);
            hx = Math.max(hx, DX[i]);
            ly = Math.min(ly, DY[i]);
            hy = Math.max(hy, DY[i]);
            lz = Math.min(lz, DZ[i]);
            hz = Math.max(hz, DZ[i]);
        }
        x0 = cx + lx;
        x1 = cx + hx;
        y0 = cy + ly;
        y1 = cy + hy;
        z0 = cz + lz;
        z1 = cz + hz;
        if (lx == SIDE) x1 = x0 - 1;
    }

    /** Brightens a row of blocks along x that starts at {@code from} and lies inside y0..y1 and z0..z1. */
    void addTo(byte[] row, int from, int length, int y, int z) {
        int a = Math.max(from, x0), b = Math.min(from + length - 1, x1);
        int at = REACH - cx + SIDE * (y - cy + REACH) + LAYER * (z - cz + REACH);
        for (int x = a; x <= b; x++) {
            byte v = value[at + x];
            if ((v & 255) > (row[x - from] & 255)) row[x - from] = v;
        }
    }
}
