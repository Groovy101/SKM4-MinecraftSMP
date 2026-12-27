package dev.skm4.tv.client;

import dev.skm4.tv.Clock;
import dev.skm4.tv.SKM4Tv;
import dev.skm4.tv.TvEntity;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Properties;

/** The film of channel 1. One thread decodes and one picture is on the graphics card, however many TVs there are. Nothing runs while nobody sees a TV that shows it. */
final class Trailer {
    private Trailer() {}

    /** What tools/trailer.mjs has written about the film. */
    private record Facts(long size, String sha256, int fps, int count) {}
    private static final Facts FACTS = facts();
    static final Shot SHOT = new Shot("trailer", true);

    /** The nearest TV that shows the film. All others show the same moment. */
    static TvEntity lead;
    /** Some TV has been drawn in this frame that wants the film. */
    static boolean wanted;
    /** There is no film, or it cannot be read. */
    static volatile boolean broken = FACTS == null;
    private static Projector projector;
    private static int shown = -1;

    private static Path inside(String name) { return ModList.get().getModFileById(SKM4Tv.MODID).getFile().findResource("skm4tv", name); }
    private static Facts facts() {
        try (InputStream in = Files.newInputStream(inside("trailer.properties"))) {
            Properties p = new Properties();
            p.load(in);
            return new Facts(Long.parseLong(p.getProperty("size")), p.getProperty("sha256"), Integer.parseInt(p.getProperty("fps")), Integer.parseInt(p.getProperty("count")));
        } catch (Exception e) { SKM4Tv.LOG.warn("[SKM4 TV] There is no trailer in the mod: {}", e.toString()); return null; }
    }

    /** Samples of sound in one round. */
    static long round(int rate) { return (long) FACTS.count * rate / FACTS.fps; }

    /** Before each frame is drawn. Puts up at most one picture and tells the thread what comes next. */
    static boolean frame() {
        boolean go = wanted && lead != null && !broken;
        wanted = false;
        if (!go) return false;
        int most = Settings.FPS.get();
        if (most == 0) return false;
        if (projector == null || projector.ended()) { projector = new Projector(); projector.start(); shown = -1; }
        int step = Math.max(1, Math.ceilDiv(FACTS.fps, most));
        int now = (int) Math.floorMod(Math.floorDiv((Clock.server() - lead.start()) * FACTS.fps, 1000L), (long) FACTS.count);
        now -= now % step;
        projector.ask(now, now + step < FACTS.count ? now + step : 0);
        if (now == shown) return false;
        int i = projector.take(now, shown);
        if (i < 0) return false;
        try { SHOT.put(projector.pixels(i), projector.wide, projector.high); shown = projector.number(i); } finally { projector.give(); }
        return true;
    }

    static void forget() { SHOT.free(); shown = -1; broken = FACTS == null; }

    /** Reads and decodes pictures ahead. Ends by itself when nobody has asked for a while, and gives all its memory back. */
    private static final class Projector extends Thread {
        private static final int SLOTS = 3;
        private static final long IDLE = 20_000_000_000L;
        /** The pictures as the decoder made them, outside the heap, and their numbers. */
        private final long[] pixels = new long[SLOTS];
        private final int[] number = {-1, -1, -1};
        /** The one that the render thread is reading. */
        private int lent = -1;
        private int want = -1, then = -1;
        private long asked = System.nanoTime();
        private boolean ended;
        /** From the head of the file; set before the first picture is ready. */
        int wide, high;

        Projector() { super("SKM4 TV trailer"); setDaemon(true); setPriority(NORM_PRIORITY - 1); }

        synchronized boolean ended() { return ended; }
        synchronized void ask(int now, int next) { asked = System.nanoTime(); if (now != want || next != then) { want = now; then = next; notify(); } }
        /** The place of this picture. On a slow computer that never has it in time: of a slightly older one that has not been shown yet. -1: nothing new. */
        synchronized int take(int now, int shown) {
            int best = -1, far = 12;
            for (int i = 0; i < SLOTS; i++) {
                if (number[i] < 0 || number[i] == shown) continue;
                int d = Math.floorMod(now - number[i], FACTS.count);
                if (d < far) { far = d; best = i; }
            }
            // Never back in time.
            if (best >= 0 && shown >= 0 && far > 0 && Math.floorMod(now - shown, FACTS.count) < far) return -1;
            return lent = best;
        }
        synchronized void give() { lent = -1; }
        long pixels(int i) { return pixels[i]; }
        int number(int i) { return number[i]; }

        /** What to decode next, or -1 when everything is ready. */
        private int job() { return want >= 0 && !has(want) ? want : then >= 0 && !has(then) ? then : -1; }
        private boolean has(int n) { for (int x : number) if (x == n) return true; return false; }
        /** A place whose picture is neither being shown nor needed. */
        private int free() { for (int i = 0; i < SLOTS; i++) if (i != lent && (number[i] < 0 || number[i] != want && number[i] != then)) return i; return -1; }

        @Override public void run() {
            ByteBuffer in = null;
            long size = 0;
            try (Reel reel = new Reel(unpacked())) {
                if (reel.count != FACTS.count || reel.fps != FACTS.fps) throw new IOException("the film does not fit to its description");
                in = MemoryUtil.memAlloc(reel.largest);
                // Taken now: later it would be the address behind what has been read.
                long at = MemoryUtil.memAddress(in);
                size = MemoryUtil.nmemAllocChecked(12);
                STBImage.stbi_set_flip_vertically_on_load_thread(0);
                wide = reel.wide; high = reel.high;
                int failed = 0;
                while (true) {
                    int job, to;
                    synchronized (this) {
                        while ((job = job()) < 0 || (to = free()) < 0) {
                            if (System.nanoTime() - asked > IDLE) { ended = true; return; }
                            wait(1000);
                        }
                        number[to] = -1;
                    }
                    int n = reel.read(job, in);
                    long p = STBImage.nstbi_load_from_memory(at, n, size, size + 4, size + 8, 4);
                    if (p != 0 && (MemoryUtil.memGetInt(size) != wide || MemoryUtil.memGetInt(size + 4) != high)) { STBImage.nstbi_image_free(p); p = 0; }
                    if (p == 0) {
                        if (++failed > 20) throw new IOException("too many broken pictures");
                        synchronized (this) { wait(50); }
                        continue;
                    }
                    long old;
                    synchronized (this) { old = pixels[to]; pixels[to] = p; number[to] = job; }
                    if (old != 0) STBImage.nstbi_image_free(old);
                }
            } catch (Throwable e) {
                broken = true;
                SKM4Tv.LOG.warn("[SKM4 TV] The trailer cannot be shown", e);
            } finally {
                synchronized (this) {
                    ended = true;
                    // The render thread is just copying one of them; that takes less than a millisecond.
                    while (lent >= 0) try { wait(1); } catch (InterruptedException e) { break; }
                    for (int i = 0; i < SLOTS; i++) { number[i] = -1; if (pixels[i] != 0 && i != lent) STBImage.nstbi_image_free(pixels[i]); pixels[i] = 0; }
                }
                if (in != null) MemoryUtil.memFree(in);
                if (size != 0) MemoryUtil.nmemFree(size);
            }
        }
    }

    /** The film as a file of its own in the game folder: inside the jar it is packed, and Java could only read it as a whole into the memory. */
    private static Path unpacked() throws Exception {
        // The thread starts anew whenever somebody comes back to a TV; reading all 24 MB for the check is only needed once.
        Path known = checked;
        if (known != null && Files.isRegularFile(known) && Files.size(known) == checkedSize) return known;
        Path file = unpack();
        checkedSize = Files.size(file);
        return checked = file;
    }
    private static volatile Path checked;
    private static volatile long checkedSize;
    private static Path unpack() throws Exception {
        Path dir = FMLPaths.GAMEDIR.get().resolve("skm4tv"), file = dir.resolve("trailer-" + FACTS.sha256.substring(0, 12) + ".tv");
        if (right(file)) return file;
        Files.createDirectories(dir);
        // Older films, and pieces of copies that were broken off.
        try (DirectoryStream<Path> old = Files.newDirectoryStream(dir, "trailer-*")) { for (Path p : old) try {
            // A young piece may belong to a second game that is unpacking right now.
            if (p.equals(file) || p.toString().endsWith(".part") && System.currentTimeMillis() - Files.getLastModifiedTime(p).toMillis() < 600_000) continue;
            Files.delete(p);
        } catch (IOException e) { /* in use by a second game */ } }
        Path part = Files.createTempFile(dir, "trailer-", ".part");
        try {
            try (InputStream in = Files.newInputStream(inside("trailer.tv"))) { Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING); }
            if (!right(part)) throw new IOException("the film in the mod is broken");
            try { Files.move(part, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
            catch (AtomicMoveNotSupportedException e) { Files.move(part, file, StandardCopyOption.REPLACE_EXISTING); }
            // A second game may have been faster and holds the file open.
            catch (IOException e) { if (!right(file)) throw e; }
        } finally { Files.deleteIfExists(part); }
        SKM4Tv.LOG.info("[SKM4 TV] Unpacked the trailer to {}", file);
        return file;
    }
    private static boolean right(Path p) throws Exception {
        if (!Files.isRegularFile(p) || Files.size(p) != FACTS.size) return false;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new DigestInputStream(Files.newInputStream(p), sha)) { byte[] b = new byte[1 << 16]; while (in.read(b) >= 0) { /* only reads */ } }
        return HexFormat.of().formatHex(sha.digest()).equals(FACTS.sha256);
    }
}
