package dev.skm4.menu.stage;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.GZIPInputStream;

/** A box of blocks: names and places only. Written by tools/set-export.js. */
public final class Blocks {
    public final int ox, oy, oz, dx, dy, dz;
    public final String[] palette;
    public final char[] cells;

    private Blocks(int[] h, String[] palette, char[] cells) {
        ox = h[0]; oy = h[1]; oz = h[2]; dx = h[3]; dy = h[4]; dz = h[5];
        this.palette = palette;
        this.cells = cells;
    }

    public static Blocks read(InputStream raw) throws IOException {
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new GZIPInputStream(raw)))) {
            int[] h = new int[6];
            for (int i = 0; i < 6; i++) h[i] = in.readInt();
            String[] palette = new String[in.readInt()];
            for (int i = 0; i < palette.length; i++) palette[i] = in.readUTF();
            char[] cells = new char[h[3] * h[4] * h[5]];
            int runs = in.readInt(), at = 0;
            for (int i = 0; i < runs; i++) {
                char p = (char) in.readInt();
                int n = in.readInt();
                java.util.Arrays.fill(cells, at, at + n, p);
                at += n;
            }
            return new Blocks(h, palette, cells);
        }
    }

    /** Index of a cell from its place inside the box. */
    public int at(int x, int y, int z) { return (y * dz + z) * dx + x; }
    public boolean inside(int x, int y, int z) { return x >= 0 && y >= 0 && z >= 0 && x < dx && y < dy && z < dz; }
}
