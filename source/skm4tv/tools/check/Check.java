import dev.skm4.tv.Links;
import dev.skm4.tv.client.Reel;
import dev.skm4.tv.client.Tape;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.*;
import java.util.*;

/** Tries the film, the sound and the links with the classes of the mod, without the game. Run: node tools/check.mjs */
public class Check {
    static int bad;
    static void must(boolean ok, String what) { System.out.println((ok ? "ok    " : "WRONG ") + what); if (!ok) bad++; }

    public static void main(String[] a) throws Exception {
        Path res = Path.of(a[0]);
        film(res);
        sound(res);
        links();
        System.out.println(bad == 0 ? "ALL FINE" : bad + " WRONG");
        System.exit(bad == 0 ? 0 : 1);
    }

    static void film(Path res) throws Exception {
        Path f = res.resolve("skm4tv/trailer.tv");
        Properties p = new Properties();
        try (var in = Files.newInputStream(res.resolve("skm4tv/trailer.properties"))) { p.load(in); }
        var sha = java.security.MessageDigest.getInstance("SHA-256");
        long t = System.nanoTime();
        try (var in = Files.newInputStream(f)) { byte[] b = new byte[1 << 16]; for (int n; (n = in.read(b)) > 0; ) sha.update(b, 0, n); }
        must(HexFormat.of().formatHex(sha.digest()).equals(p.getProperty("sha256")) && Files.size(f) == Long.parseLong(p.getProperty("size")), "size and sha256 as written down, checked in " + (System.nanoTime() - t) / 1_000_000 + " ms");
        try (Reel r = new Reel(f)) {
            must(r.count == Integer.parseInt(p.getProperty("count")) && r.fps == Integer.parseInt(p.getProperty("fps")) && r.wide == 426 && r.high == 240, r.count + " pictures of " + r.wide + " x " + r.high + ", " + r.fps + " per second, " + r.count / (double) r.fps + " s; average " + Files.size(f) / r.count + " bytes, largest " + r.largest);
            ByteBuffer b = MemoryUtil.memAlloc(r.largest);
            long d = MemoryUtil.nmemAlloc(12), at = MemoryUtil.memAddress(b);
            Random rnd = new Random(7);
            int good = 0;
            // The first ones only warm up the code.
            for (int i = 0; i < 20; i++) { int n = r.read(rnd.nextInt(r.count), b); long x = STBImage.nstbi_load_from_memory(at, n, d, d + 4, d + 8, 4); if (x != 0 && MemoryUtil.memGetInt(d) == r.wide && MemoryUtil.memGetInt(d + 4) == r.high) good++; if (x != 0) STBImage.nstbi_image_free(x); }
            must(good == 20, good + " of 20 random pictures decoded");
            long read = 0, dec = 0, most = 0;
            for (int i = 0; i < r.count; i++) {
                long t0 = System.nanoTime(); int n = r.read(i, b);
                long t1 = System.nanoTime(); long x = STBImage.nstbi_load_from_memory(at, n, d, d + 4, d + 8, 4);
                long t2 = System.nanoTime(); if (x == 0) bad++; else STBImage.nstbi_image_free(x);
                read += t1 - t0; dec += t2 - t1; most = Math.max(most, t2 - t0);
            }
            System.out.printf(Locale.ROOT, "      all pictures: reading %.3f ms, decoding %.2f ms on average, longest %.2f ms; at %d per second %.1f%% of one core%n", read / 1e6 / r.count, dec / 1e6 / r.count, most / 1e6, r.fps, (read + dec) / 1e9 / r.count * r.fps * 100);
            System.out.printf(Locale.ROOT, "      memory outside the heap: 3 pictures of %d KiB and %d KiB for reading; %d KiB on the graphics card%n", r.wide * r.high * 4 / 1024, r.largest / 1024, r.wide * r.high * 4 / 1024 * 4 / 3);
            MemoryUtil.memFree(b); MemoryUtil.nmemFree(d);
        }
        // A broken file must be refused and not crash.
        Path half = Files.createTempFile("half", ".tv");
        try { byte[] x = Files.readAllBytes(f); Files.write(half, Arrays.copyOf(x, x.length / 2)); boolean no = false; try (Reel r = new Reel(half)) { r.close(); } catch (java.io.IOException e) { no = true; } must(no, "half a film is refused"); }
        finally { Files.delete(half); }
    }

    static short[] take(Tape t, int n) { ByteBuffer b = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN); t.read(b, n); b.flip(); short[] s = new short[n]; b.asShortBuffer().get(s); return s; }

    static void sound(Path res) throws Exception {
        Tape.Ogg o = new Tape.Ogg(Files.readAllBytes(res.resolve("assets/skm4tv/sounds/trailer.ogg")));
        long round = 2125L * o.rate / 15;
        long t = System.nanoTime();
        short[] all = take(new Tape(o, round, 0), (int) round);
        System.out.printf(Locale.ROOT, "      sound: %d Hz, the whole film decoded in %d ms%n", o.rate, (System.nanoTime() - t) / 1_000_000);
        double sum = 0; for (short s : all) sum += s * (double) s;
        must(Math.sqrt(sum / all.length) > 500, "it is not silent, loudness " + Math.round(Math.sqrt(sum / all.length)));
        Random rnd = new Random(3);
        int off = 0; long slow = 0; double worst = 0;
        for (int i = 0; i < 60; i++) {
            int s = i == 0 ? (int) round - 1000 : rnd.nextInt((int) round), n = o.rate * 5;
            long t0 = System.nanoTime();
            Tape p = new Tape(o, round, s); p.prepare(n);
            slow = Math.max(slow, System.nanoTime() - t0);
            short[] x = take(p, n);
            double e = 0; for (int k = 0; k < n; k++) e = Math.max(e, Math.abs(x[k] - all[(int) ((s + k) % round)]));
            worst = Math.max(worst, e);
            if (e > 2) off++;
        }
        must(off == 0, "60 starts in the middle give the same samples as playing from the beginning, also over the end (largest difference " + worst + " of 32767)");
        System.out.printf(Locale.ROOT, "      a start in the middle with 5 s prepared takes %.1f ms at most%n", slow / 1e6);
        Tape p = new Tape(o, round, 1234567);
        for (int i = 0; i < 400; i++) take(p, o.rate);
        short[] x = take(p, 1000); int e = 0; for (int k = 0; k < 1000; k++) e = Math.max(e, Math.abs(x[k] - all[(int) ((1234567L + 400L * o.rate + k) % round)]));
        must(e <= 2, "after 400 s without a stop it is still at the exact sample");
    }

    static void links() {
        String id = "dQw4w9WgXcQ";
        for (String s : new String[] {"https://www.youtube.com/watch?v=" + id, "youtube.com/watch?v=" + id + "&t=42s", "https://m.youtube.com/watch?app=desktop&v=" + id + "&list=PL1", "https://youtu.be/" + id + "?si=abc", "https://www.youtube.com/shorts/" + id, "youtube.com/live/" + id + "?feature=share", "https://music.youtube.com/watch?v=" + id + "#x", "  HTTPS://WWW.YOUTUBE.COM/watch?v=" + id + " "})
            must(new Links.Found(dev.skm4.tv.Channel.YOUTUBE, id).equals(Links.read(s)), "video  " + s);
        for (String s : new String[] {"https://www.twitch.tv/Some_Name", "twitch.tv/some_name?x=1", "Some_Name", "@some_name", "https://m.twitch.tv/some_name/about"})
            must(new Links.Found(dev.skm4.tv.Channel.TWITCH, "some_name").equals(Links.read(s)), "twitch " + s);
        for (String s : new String[] {"", "ab", "https://evil.com/watch?v=" + id, "https://youtube.com.evil.com/watch?v=" + id, "https://evil.com/?u=youtube.com/watch?v=" + id, "https://www.youtube.com/@name", "https://www.youtube.com/watch?v=short", "https://www.youtube.com/watch?v=" + id + "x", "https://www.youtube.com/redirect?q=evil&v=" + id, "file:///c:/x", "javascript:alert(1)", "https://user@youtube.com:80/watch?v=" + id, "https://www.twitch.tv/videos/123", "https://www.twitch.tv/directory", "https://clips.twitch.tv/Name", "two words", "https://youtu.be/" + id + "abc", "a".repeat(300), "name\nname"})
            must(Links.read(s) == null, "refused " + (s.length() > 60 ? s.substring(0, 60) + "..." : s).replace("\n", "\\n"));
        must(Links.address(dev.skm4.tv.Channel.YOUTUBE, "bad\"id") == null && Links.address(dev.skm4.tv.Channel.TWITCH, "x/../y") == null, "no address out of a broken id");
    }
}
