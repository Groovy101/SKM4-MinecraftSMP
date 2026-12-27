package dev.skm4.tv.client;

import com.jcraft.jogg.Packet;
import com.jcraft.jogg.Page;
import com.jcraft.jogg.StreamState;
import com.jcraft.jorbis.Block;
import com.jcraft.jorbis.Comment;
import com.jcraft.jorbis.DspState;
import com.jcraft.jorbis.Info;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * The sound of the film (Ogg Vorbis, one channel), played round and round from any moment on, exact to the sample.
 * The file is cut into its pages, so a start in the middle decodes one page more than needed and not everything before it.
 * Knows nothing of Minecraft, so that tools/check can use it.
 */
public final class Tape {
    /** The pages of a file. Read once, used by every tape. */
    public static final class Ogg {
        final byte[] data;
        final int[] at, head, body;
        /** How many samples there are up to the end of each page. */
        final long[] until;
        /** The first page with sound. */
        final int first;
        final int serial;
        public final int rate;

        public Ogg(byte[] d) throws IOException {
            data = d;
            int n = 0;
            int[] a = new int[256], h = new int[256], b = new int[256];
            long[] u = new long[256];
            for (int o = 0; o < d.length; n++) {
                if (o + 27 > d.length || d[o] != 'O' || d[o + 1] != 'g' || d[o + 2] != 'g' || d[o + 3] != 'S') throw new IOException("broken sound at " + o);
                if (n == a.length) { a = Arrays.copyOf(a, n * 2); h = Arrays.copyOf(h, n * 2); b = Arrays.copyOf(b, n * 2); u = Arrays.copyOf(u, n * 2); }
                int s = d[o + 26] & 255, len = 0;
                if (o + 27 + s > d.length) throw new IOException("the sound is not whole");
                for (int i = 0; i < s; i++) len += d[o + 27 + i] & 255;
                a[n] = o; h[n] = 27 + s; b[n] = len;
                for (int i = 7; i >= 0; i--) u[n] = u[n] << 8 | d[o + 6 + i] & 255;
                o += 27 + s + len;
                if (o > d.length) throw new IOException("the sound is not whole");
            }
            at = Arrays.copyOf(a, n); head = Arrays.copyOf(h, n); body = Arrays.copyOf(b, n); until = Arrays.copyOf(u, n);
            if (n < 3) throw new IOException("no sound in it");
            serial = (d[14] & 255) | (d[15] & 255) << 8 | (d[16] & 255) << 16 | (d[17] & 255) << 24;
            Info info = new Info();
            first = heads(info, new StreamState(), new Page(), new Packet());
            if (info.channels != 1) throw new IOException("the sound must have one channel");
            rate = info.rate;
        }

        void page(int i, Page p) { p.header_base = data; p.header = at[i]; p.header_len = head[i]; p.body_base = data; p.body = at[i] + head[i]; p.body_len = body[i]; }

        /** Reads the three packets with the settings. The sound begins on the page after them. */
        int heads(Info info, StreamState stream, Page page, Packet packet) throws IOException {
            Comment comment = new Comment();
            info.init();
            comment.init();
            stream.init(serial);
            int got = 0, p = 0;
            while (got < 3) {
                if (p == at.length) throw new IOException("the sound has no settings");
                page(p++, page);
                stream.pagein(page);
                while (got < 3 && stream.packetout(packet) == 1) { if (info.synthesis_headerin(comment, packet) < 0) throw new IOException("the sound has broken settings"); got++; }
            }
            return p;
        }
    }

    private final Ogg ogg;
    /** Samples of one round. A shorter file is filled up with silence, a longer one is cut. */
    private final long round;
    private final Info info = new Info();
    private final StreamState stream = new StreamState();
    private final Page page = new Page();
    private final Packet packet = new Packet();
    private DspState dsp;
    private Block block;
    private int next;
    /** Decoded and not used yet. */
    private short[] pcm = new short[1 << 16];
    private int from, to;
    /** Samples of this round that have been decoded. */
    private long made;
    private final float[][][] out = new float[1][][];
    private final int[] where = new int[1];

    /** start: sample of the round to begin with. */
    public Tape(Ogg ogg, long round, long start) throws IOException {
        this.ogg = ogg;
        this.round = round;
        ogg.heads(info, stream, page, packet);
        seek(Math.floorMod(start, round));
    }

    private void seek(long s) {
        from = to = 0;
        stream.reset();
        dsp = new DspState();
        dsp.synthesis_init(info);
        block = new Block(dsp);
        int p = ogg.first;
        while (p < ogg.at.length && ogg.until[p] <= s) p++;
        if (p == ogg.at.length) { next = p; made = s; return; }
        // One page earlier: what a page begins with needs the page before it.
        next = Math.max(ogg.first, p - 1);
        if (next == ogg.first) made = 0; else { int page = next; made = 0; page(); made = ogg.until[page]; from = to; }
        while (made <= s && next < ogg.at.length) page();
        from = (int) Math.max(0, to - (made - s));
    }

    /** Decodes the next page. Whoever starts here does not know yet which sample it is; the page tells it at its end. */
    private void page() {
        ogg.page(next, page);
        stream.pagein(page);
        for (int r = stream.packetout(packet); r != 0; r = stream.packetout(packet)) {
            if (r < 0 || block.synthesis(packet) != 0) continue;
            dsp.synthesis_blockin(block);
            for (int n = dsp.synthesis_pcmout(out, where); n > 0; n = dsp.synthesis_pcmout(out, where)) {
                room(n);
                float[] a = out[0][0];
                for (int i = 0, o = where[0]; i < n; i++) pcm[to++] = (short) Math.clamp(Math.round(a[o + i] * 32767), -32768, 32767);
                made += n;
                dsp.synthesis_read(n);
            }
        }
        // The last page may hold less than its packets give.
        long end = Math.min(round, next == ogg.at.length - 1 ? ogg.until[next] : Long.MAX_VALUE);
        if (made > end) { to -= (int) Math.min(to - from, made - end); made = end; }
        next++;
    }
    private void room(int n) {
        if (to + n <= pcm.length) return;
        System.arraycopy(pcm, from, pcm, 0, to - from);
        to -= from; from = 0;
        if (to + n > pcm.length) pcm = Arrays.copyOf(pcm, Math.max(pcm.length * 2, to + n));
    }

    /** Decodes until this many samples are ready. */
    public void prepare(int samples) {
        while (to - from < samples) {
            if (made >= round) { short[] keep = Arrays.copyOfRange(pcm, from, to); seek(0); splice(keep); }
            else if (next < ogg.at.length) page();
            else { int n = (int) Math.min(round - made, 8192); room(n); Arrays.fill(pcm, to, to + n, (short) 0); to += n; made += n; }
        }
    }
    /** What was left of the last round comes before the new one. */
    private void splice(short[] keep) {
        int n = to - from;
        short[] all = new short[Math.max(pcm.length, keep.length + n + 8192)];
        System.arraycopy(keep, 0, all, 0, keep.length);
        System.arraycopy(pcm, from, all, keep.length, n);
        pcm = all; from = 0; to = keep.length + n;
    }

    public void skip(long samples) { while (samples > 0) { int n = (int) Math.min(samples, 8192); prepare(n); from += n; samples -= n; } }
    /** Puts samples into the buffer, 16 bits each. */
    public void read(ByteBuffer b, int samples) {
        prepare(samples);
        for (int i = 0; i < samples; i++) b.putShort(pcm[from + i]);
        from += samples;
    }
}
