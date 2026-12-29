import dev.skm4.tv.Links;
import dev.skm4.tv.client.Load;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import dev.skm4.tv.client.Fence;
import dev.skm4.tv.client.Reel;
import dev.skm4.tv.client.Slots;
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
        fence();
        slots();
        unpack(a.length > 1 ? Path.of(a[1]) : null);
        stall();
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

    static void fence() {
        String id = "dQw4w9WgXcQ", yt = Fence.embed(false, id, 90), tw = Fence.embed(true, "some_name", 0);
        must(Fence.page(yt) && Fence.load(yt) && yt.endsWith("&start=90") && yt.contains("mute=1"), "the video player may be opened, silent: " + yt);
        must(Fence.page(tw) && Fence.load(tw) && tw.contains("muted=true"), "the Twitch player may be opened, silent");
        must(Fence.page(Fence.embed(false, id, -5)) && Fence.embed(false, id, -5).endsWith("start=0"), "no start before the beginning");
        for (String s : new String[] {"https://www.youtube.com/watch?v=" + id, "https://www.youtube.com/", "https://www.twitch.tv/some_name", "https://accounts.google.com/", "https://www.google.com/", "https://player.twitch.tv.evil.com/?channel=x", "https://www.youtube.com@evil.com/embed/" + id, "http://www.youtube.com/embed/" + id, "file:///c:/x", "mod://x/y", "data:text/html,x", null})
            must(!Fence.page(s), "not a page: " + s);
        for (String s : new String[] {"https://rr8---sn-uh-30ask.googlevideo.com/videoplayback?x=a|b{}", "https://i.ytimg.com/vi/x/hqdefault.jpg", "https://usher.ttvnw.net/api/x.m3u8?token={\"a\":1}", "https://static-cdn.jtvnw.net/x.png", "wss://irc-ws.chat.twitch.tv/", "https://b1089c.rufio.hls.live-video.net/x.ts", "https://assets.twitch.tv/x.js", "blob:https://www.youtube-nocookie.com/1234", "data:image/png;base64,AA", "https://jnn-pa.googleapis.com/x", "https://www.google.com/js/th/x.js", "https://aax-us-east.amazon-adsystem.com/x"})
            must(Fence.load(s), "may load " + (s.length() > 70 ? s.substring(0, 70) : s));
        for (String s : new String[] {"https://evil.com/", "https://youtube.com.evil.com/x", "https://evilyoutube.com/x", "https://accounts.google.com/x", "https://google.com/x", "https://mail.google.com/x", "https://sb.scorecardresearch.com/b", "http://www.youtube.com/x", "ws://irc-ws.chat.twitch.tv/", "file:///c:/x", "ftp://youtube.com/x", "http://localhost:25575/", "https://127.0.0.1/", "https://192.168.1.1/", "https://user:pw@youtube.com/", "mod://x/y", "chrome://settings", "blob:http://evil.com/1", "https://evil.com\\@youtube.com/", ""})
            must(!Fence.load(s), "may not load " + s);
    }

    static final Set<String> NONE = Set.of();
    /** Sees the videos (name, squared distance) every 100 ms from "from" to "to" and chooses, like the game does. Returns what is open at the end. */
    static Set<String> watch(Slots<String> s, Set<String> open, long from, long to, Object... seen) {
        for (long t = from; t <= to; t += 100) {
            for (int i = 0; i < seen.length; i += 2) s.see((String) seen[i], "tv" + seen[i], ((Number) seen[i + 1]).doubleValue(), false, t);
            open = s.choose(open, NONE, NONE, t);
        }
        return open;
    }

    static void slots() {
        Slots<String> s = new Slots<>();
        Set<String> open = watch(s, NONE, 1000, 2400, "a", 100);
        must(open.isEmpty(), "no browser for a video that has been in sight for less than 1.5 s");
        must(watch(s, open, 2500, 2500, "a", 100).equals(Set.of("a")), "after 1.5 s without a break there is one");
        s.clear();
        open = watch(s, NONE, 1000, 2500, "a", 100, "b", 25, "c", 400);
        must(open.equals(Set.of("b")), "only one browser is started at a time, the nearest first");
        must(watch(s, open, 2600, 5400, "a", 100, "b", 25, "c", 400).equals(Set.of("b")), "the next one 3 s later at the earliest");
        open = watch(s, open, 5500, 9000, "a", 100, "b", 25, "c", 400);
        must(open.equals(Set.of("a", "b")), "two browsers at most, the nearest win");

        // A redstone clock: 400 ms on, 100 ms off, for a minute. The game drops a video that has no TV and no browser.
        s.clear();
        int starts = 0;
        for (long t = 0; t < 60_000; t += 50) {
            if (t % 500 < 400) s.see("a", "tv", 9, false, t); else s.drop("a");
            if (s.choose(NONE, NONE, NONE, t).contains("a")) starts++;
        }
        must(starts == 0, "a redstone clock starts no browser");
        // Twenty links pasted one after the other, 400 ms each.
        s.clear();
        starts = 0;
        for (long t = 0; t < 8000; t += 50) {
            String k = "v" + t / 400;
            s.see(k, "tv", 9, false, t);
            if (s.choose(NONE, NONE, NONE, t).contains(k)) starts++;
        }
        must(starts == 0, "switching again and again starts none either");

        s.clear();
        open = watch(s, NONE, 0, 1500, "a", 100);
        s.see("a", "tvA2", 4, false, 1520);
        must(s.get("a").tv.equals("tvA2") && s.get("a").far == 4, "of two TVs with one video the nearer one counts for the picture");
        s.get("a").off = 1600;
        must(s.choose(open, NONE, NONE, 1700).equals(Set.of("a")), "a TV that was switched off keeps its browser for now");
        s.clear();
        open = watch(s, NONE, 0, 9000, "a", 100, "b", 121);
        must(open.equals(Set.of("a", "b")), "two open");
        must(watch(s, open, 9100, 13_000, "a", 100, "b", 121, "c", 81).equals(open), "a video only 2 blocks nearer does not take over");
        must(watch(s, open, 13_100, 17_000, "a", 100, "b", 121, "c", 36).equals(Set.of("a", "c")), "one that is clearly nearer does");
        s.clear();
        open = watch(s, NONE, 0, 1500, "a", 9);
        must(s.choose(open, NONE, NONE, 11_400).equals(Set.of("a")), "open for 10 s after the last TV went out of sight");
        must(s.choose(open, NONE, NONE, 11_600).isEmpty() && s.isEmpty(), "then closed and forgotten");
        s.clear();
        for (long t = 0; t <= 6000; t += 100) { s.see("bad", "x", 4, false, t); s.see("good", "x", 400, false, t); s.see("other", "x", 500, false, t); }
        Set<String> first = s.choose(NONE, NONE, Set.of("bad"), 6000);
        must(first.equals(Set.of("good")), "a video that did not play before waits behind the others");
        for (long t = 6100; t <= 9100; t += 100) { s.see("bad", "x", 4, false, t); s.see("good", "x", 400, false, t); s.see("other", "x", 500, false, t); }
        must(s.choose(NONE, Set.of("good"), Set.of("bad"), 9100).equals(Set.of("other")), "and one that does not play now takes no place");
        must(Slots.loudness(0, 100, 1, 1) == 1 && Slots.loudness(4, 60, 1, 1) == 0.6F && Slots.loudness(16 * 16, 100, 1, 1) == 0 && Slots.loudness(30 * 30, 100, 1, 1) == 0, "full up to 2 blocks, silent from 16");
        must(Slots.loudness(81, 100, 1, 1) > Slots.loudness(100, 100, 1, 1) && Slots.loudness(4, 100, 0.5F, 0.5F) == 0.25F && Slots.loudness(4, 0, 1, 1) == 0, "quieter further away, and by the volume of the TV and both sliders");
    }

    /** A tar.gz with the given files (name, content). */
    static Path archive(Path to, Object... files) throws Exception {
        try (var tar = new TarArchiveOutputStream(new java.util.zip.GZIPOutputStream(Files.newOutputStream(to)))) {
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
            for (int i = 0; i < files.length; i += 2) {
                byte[] b = (byte[]) files[i + 1];
                var e = new TarArchiveEntry((String) files[i]);
                e.setSize(b.length);
                tar.putArchiveEntry(e);
                tar.write(b);
                tar.closeArchiveEntry();
            }
        }
        return to;
    }

    static void unpack(Path real) throws Exception {
        Path dir = Files.createTempDirectory("skm4tv-check"), libs = dir.resolve("libs"), folder = libs.resolve("plat");
        Files.createDirectories(folder);
        try {
            byte[] big = new byte[3_000_000];
            new Random(5).nextBytes(big);
            Files.writeString(folder.resolve("old.dll"), "half");
            must(!Load.complete(folder, "v1"), "a folder without the mark does not count");
            Path good = archive(dir.resolve("good.tar.gz"), "plat/a.dll", big, "plat/locales/en.pak", new byte[] {1, 2});
            Load.unpack(good, libs, "plat", "v1");
            must(Load.complete(folder, "v1") && Arrays.equals(Files.readAllBytes(folder.resolve("a.dll")), big) && Files.size(folder.resolve("locales/en.pak")) == 2 && !Files.exists(folder.resolve("old.dll")) && !Files.exists(libs.resolve("plat.new")), "unpacked over an old folder, with the mark");
            must(!Load.complete(folder, "v2"), "another version of the browser does not count");
            // Like a virus scanner: a file of the old folder is held open for a moment, and Windows then refuses to delete or rename around it.
            var held = new java.io.FileInputStream(folder.resolve("a.dll").toFile());
            new Thread(() -> { try { Thread.sleep(1500); held.close(); } catch (Exception e) {} }).start();
            long since = System.nanoTime();
            Load.unpack(good, libs, "plat", "v1");
            must(Load.complete(folder, "v1") && Files.size(folder.resolve("a.dll")) == big.length, "a file held open for a moment is waited for (" + (System.nanoTime() - since) / 1_000_000 + " ms)");
            Path cut = dir.resolve("cut.tar.gz");
            byte[] all = Files.readAllBytes(good);
            Files.write(cut, Arrays.copyOf(all, all.length / 2));
            boolean failed = false;
            try { Load.unpack(cut, libs.resolve("x"), "plat", "v1"); } catch (java.io.IOException e) { failed = true; }
            must(failed && !Files.exists(libs.resolve("x/plat")) && !Files.exists(libs.resolve("x/plat.new")), "half an archive says so and leaves nothing that looks ready");
            failed = false;
            try { Load.unpack(archive(dir.resolve("out.tar.gz"), "plat/../../../evil", new byte[1]), libs, "plat", "v3"); } catch (java.io.IOException e) { failed = true; }
            must(failed && !Files.exists(dir.resolve("evil")) && Load.complete(folder, "v1"), "a name that leaves the folder is refused, the good folder stays");
            if (real != null) {
                long t = System.nanoTime();
                Load.unpack(real, libs, "windows_amd64", "real");
                Path w = libs.resolve("windows_amd64");
                long n, size = 0;
                try (var walk = Files.walk(w)) { var files = walk.filter(Files::isRegularFile).toList(); n = files.size(); for (Path f : files) size += Files.size(f); }
                must(Load.complete(w, "real") && Files.size(w.resolve("libcef.dll")) == 203_074_560 && Files.exists(w.resolve("v8_context_snapshot.bin")), "the real browser archive: " + n + " files, " + (size >> 20) + " MB in " + (System.nanoTime() - t) / 1_000_000 + " ms");
            }
        } finally {
            try (var walk = Files.walk(dir)) { walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        }
    }

    static void stall() throws Exception {
        var out = new java.io.ByteArrayOutputStream();
        must(Load.copy(new java.io.ByteArrayInputStream(new byte[200_000]), out, 500, 1 << 20, n -> {}) == 200_000 && out.size() == 200_000, "a download that runs is copied whole");
        boolean failed = false;
        try { Load.copy(new java.io.ByteArrayInputStream(new byte[200_000]), out, 500, 100_000, n -> {}); } catch (java.io.IOException e) { failed = true; }
        must(failed, "one that is larger than allowed is refused");
        // A line that dies without a word: ten bytes, then nothing, until somebody closes the stream.
        var dead = new java.io.InputStream() {
            int sent;
            boolean closed;
            public int read() { return -1; }
            @Override public synchronized int read(byte[] b, int off, int len) throws java.io.IOException {
                if (sent++ == 0) return 10;
                while (!closed) try { wait(); } catch (InterruptedException e) { throw new java.io.InterruptedIOException(); }
                throw new java.io.IOException("closed");
            }
            @Override public synchronized void close() { closed = true; notifyAll(); }
        };
        long t = System.nanoTime();
        String why = "";
        try { Load.copy(dead, out, 400, 1 << 20, n -> {}); } catch (java.io.IOException e) { why = e.getMessage(); }
        long ms = (System.nanoTime() - t) / 1_000_000;
        must(why.startsWith("nothing has come") && ms >= 350 && ms < 2000, "a dead line is given up after the quiet time (" + ms + " ms)");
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
