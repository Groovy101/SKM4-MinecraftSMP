package dev.skm4.tv.client;

import java.io.Closeable;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** The film as a file of JPEG pictures (tools/trailer.mjs writes it). Only the places of the pictures are kept in memory. Knows nothing of Minecraft, so that tools/check can use it. */
public final class Reel implements Closeable {
    private static final int MAGIC = 0x534B5456, VERSION = 1, HEAD = 28;
    private final FileChannel file;
    private final int[] at;
    public final int fps, count, wide, high, largest;

    public Reel(Path p) throws IOException {
        file = FileChannel.open(p, StandardOpenOption.READ);
        try {
            ByteBuffer b = ByteBuffer.allocate(HEAD);
            full(b, 0);
            if (b.getInt() != MAGIC || b.getInt() != VERSION) throw new IOException("not a film for this version");
            fps = b.getInt(); count = b.getInt(); wide = b.getInt(); high = b.getInt(); largest = b.getInt();
            if (fps < 1 || fps > 60 || count < 1 || count > 100_000 || wide < 1 || wide > 1920 || high < 1 || high > 1920 || largest < 1 || largest > 4 << 20) throw new IOException("the film has a broken head");
            b = ByteBuffer.allocate((count + 1) * 4);
            full(b, HEAD);
            at = new int[count + 1];
            for (int i = 0; i <= count; i++) {
                at[i] = b.getInt();
                if (i == 0 ? at[0] != HEAD + 4 * (count + 1) : at[i] <= at[i - 1] || at[i] - at[i - 1] > largest) throw new IOException("the film has a broken index at " + i);
            }
            if (at[count] != file.size()) throw new IOException("the film is not whole");
        } catch (IOException | RuntimeException e) { file.close(); throw e; }
    }
    private void full(ByteBuffer b, long from) throws IOException {
        while (b.hasRemaining()) { int n = file.read(b, from + b.position()); if (n < 0) throw new IOException("the film ends too early"); }
        b.flip();
    }

    /** Reads one picture into the buffer, which has room for the largest one, and tells its size. */
    public int read(int i, ByteBuffer to) throws IOException {
        int n = at[i + 1] - at[i];
        to.clear().limit(n);
        for (int done = 0; done < n; ) { int k = file.read(to, at[i] + done); if (k < 0) throw new IOException("the film ends too early"); done += k; }
        return n;
    }
    @Override public void close() throws IOException { file.close(); }
}
