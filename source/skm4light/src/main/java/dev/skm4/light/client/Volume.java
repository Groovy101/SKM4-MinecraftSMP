package dev.skm4.light.client;

import com.mojang.blaze3d.platform.GlStateManager;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL21C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;

/**
 * The light around the camera on the graphics card: a 3D texture with one point per block. Red is the light, green says that light
 * can be there at all, so red / green between points leaves the walls out. The world wraps around in it, so nothing has to be moved
 * when the camera does. Blocks without light have red 0, whatever their green is. A copy stays in memory, for everything that is not
 * lit on the card.
 */
final class Volume {
    static final int WIDE = 256, HIGH = 128;
    private static int texture, unit;
    private static long copy;
    /** Boxes of blocks that have to be put together again: x0, y0, z0, x1, y1, z1, both ends included. */
    private static final List<int[]> DIRTY = new ArrayList<>();
    private static byte[] cells = new byte[0], row = new byte[0];

    private Volume() {}

    /** The last texture unit of the card, which nothing else uses, so the texture can simply stay there. */
    static int unit() {
        if (unit == 0) unit = GL11C.glGetInteger(GL20C.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS) - 1;
        return unit;
    }

    static void bind() {
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit());
        if (texture == 0) create();
        else GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, texture);
        GL13C.glActiveTexture(GlStateManager._getActiveTexture());
    }

    private static void create() {
        texture = GL11C.glGenTextures();
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, texture);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL12C.GL_TEXTURE_BASE_LEVEL, 0);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
        for (int wrap : new int[] {GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R})
            GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, wrap, GL11C.GL_REPEAT);
        packing(0, 0);
        long size = 2L * WIDE * HIGH * WIDE;
        if (copy == 0) copy = MemoryUtil.nmemAllocChecked(size);
        MemoryUtil.memSet(copy, 0, size);
        GL12C.nglTexImage3D(GL12C.GL_TEXTURE_3D, 0, GL30C.GL_RG8, WIDE, HIGH, WIDE, 0, GL30C.GL_RG, GL11C.GL_UNSIGNED_BYTE, copy);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
    }

    /** Everything dark, the hard way. */
    static void erase() {
        if (texture != 0) GL11C.glDeleteTextures(texture);
        texture = 0;
        DIRTY.clear();
    }

    private static int place(int x, int y, int z) { return (x & WIDE - 1) + WIDE * ((y & HIGH - 1) + HIGH * (z & WIDE - 1)); }

    /** The light at a point, 0 to 15, worked out the way the card does it. The point has to be inside the volume. */
    static float at(double x, double y, double z) {
        if (texture == 0) return 0;
        double fx = x - 0.5, fy = y - 0.5, fz = z - 0.5;
        int ix = Mth.floor(fx), iy = Mth.floor(fy), iz = Mth.floor(fz);
        float red = 0, green = 0;
        for (int corner = 0; corner < 8; corner++) {
            int bx = ix + (corner & 1), by = iy + (corner >> 1 & 1), bz = iz + (corner >> 2);
            long from = copy + 2L * place(bx, by, bz);
            if (MemoryUtil.memGetByte(from + 1) == 0) continue;
            float weight = (float) ((1 - Math.abs(fx - bx)) * (1 - Math.abs(fy - by)) * (1 - Math.abs(fz - bz)));
            red += weight * (MemoryUtil.memGetByte(from) & 255);
            green += weight;
        }
        return green < 0.001F ? 0 : red / green / Glow.UNIT;
    }

    private static long size(int[] b) { return (b[3] - b[0] + 1L) * (b[4] - b[1] + 1L) * (b[5] - b[2] + 1L); }

    /** The light in this box changed. In a crowd the boxes lie on top of each other, and then one big one is less work. */
    static void changed(int x0, int y0, int z0, int x1, int y1, int z1) {
        // one block more on each side: between a lit and a dark block, the dark one counts too
        int[] box = {x0 - 1, y0 - 1, z0 - 1, x1 + 1, y1 + 1, z1 + 1};
        for (int i = DIRTY.size() - 1; i >= 0; i--) {
            int[] o = DIRTY.get(i);
            int[] both = {Math.min(box[0], o[0]), Math.min(box[1], o[1]), Math.min(box[2], o[2]),
                    Math.max(box[3], o[3]), Math.max(box[4], o[4]), Math.max(box[5], o[5])};
            if (size(both) > size(box) + size(o) || both[3] - both[0] >= WIDE || both[4] - both[1] >= HIGH || both[5] - both[2] >= WIDE) continue;
            DIRTY.remove(i);
            box = both;
            i = DIRTY.size();
        }
        DIRTY.add(box);
    }

    static void flush(Level world, Cells from, List<Glow> glows) {
        if (texture != 0) for (int[] b : DIRTY) write(world, from, glows, b[0], b[1], b[2], b[3], b[4], b[5]);
        DIRTY.clear();
    }

    private static void packing(int rowLength, int imageHeight) {
        GL15C.glBindBuffer(GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ROW_LENGTH, rowLength);
        GL11C.glPixelStorei(GL12C.GL_UNPACK_IMAGE_HEIGHT, imageHeight);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_SKIP_ROWS, 0);
        GL11C.glPixelStorei(GL12C.GL_UNPACK_SKIP_IMAGES, 0);
    }

    /** Puts together what all lights give to a box of blocks and sends it to the card. */
    private static void write(Level world, Cells from, List<Glow> glows, int x0, int y0, int z0, int x1, int y1, int z1) {
        int w = x1 - x0 + 1, h = y1 - y0 + 1, d = z1 - z0 + 1, size = w * h * d;
        if (w > WIDE || h > HIGH || d > WIDE) return;
        if (cells.length < size) cells = new byte[size];
        if (row.length < w) row = new byte[w];
        from.copy(world, x0, y0, z0, w, h, d, cells);
        for (int z = z0, i = 0; z <= z1; z++)
            for (int y = y0; y <= y1; y++) {
                Arrays.fill(row, 0, w, (byte) 0);
                for (int g = 0; g < glows.size(); g++) {
                    Glow glow = glows.get(g);
                    if (y >= glow.y0 && y <= glow.y1 && z >= glow.z0 && z <= glow.z1) glow.addTo(row, x0, w, y, z);
                }
                long to = copy + 2L * place(0, y, z);
                // red is the low byte of the two
                for (int x = 0; x < w; x++, i++)
                    MemoryUtil.memPutShort(to + 2L * (x0 + x & WIDE - 1), (cells[i] & Cells.SOLID) == 0 ? (short) (0xFF00 | row[x] & 255) : 0);
            }
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + unit());
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, texture);
        packing(WIDE, HIGH);
        // the box can go over the edge where the world wraps around
        for (int z = 0, nz; z < d; z = nz) {
            int tz = z0 + z & WIDE - 1;
            nz = Math.min(d, z + WIDE - tz);
            for (int y = 0, ny; y < h; y = ny) {
                int ty = y0 + y & HIGH - 1;
                ny = Math.min(h, y + HIGH - ty);
                for (int x = 0, nx; x < w; x = nx) {
                    int tx = x0 + x & WIDE - 1;
                    nx = Math.min(w, x + WIDE - tx);
                    GL12C.nglTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, tx, ty, tz, nx - x, ny - y, nz - z, GL30C.GL_RG, GL11C.GL_UNSIGNED_BYTE,
                            copy + 2L * place(tx, ty, tz));
                }
            }
        }
        packing(0, 0);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
        GL13C.glActiveTexture(GlStateManager._getActiveTexture());
    }
}
