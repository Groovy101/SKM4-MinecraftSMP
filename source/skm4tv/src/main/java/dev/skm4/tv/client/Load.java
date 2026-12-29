package dev.skm4.tv.client;

import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.FileSystemException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.function.LongConsumer;
import java.util.zip.GZIPInputStream;

/** Fetching and unpacking the files of the browser. Plain Java, so that tools/check.mjs can try it. */
public final class Load {
    private Load() {}
    /** Written into the folder of the browser when everything is in it. Without it the files do not count. */
    public static final String MARK = "skm4tv-complete";

    /** Copies everything, and gives up when nothing has come for the given time: a line that dies without a word would be waited for without end. */
    public static long copy(InputStream in, OutputStream out, long quiet, long most, LongConsumer got) throws IOException {
        long[] last = {System.nanoTime()};
        boolean[] stalled = {false}, done = {false};
        Thread watch = new Thread(() -> {
            try {
                while (!done[0]) {
                    Thread.sleep(Math.max(10, quiet / 4));
                    synchronized (last) { if (done[0] || System.nanoTime() - last[0] < quiet * 1_000_000) continue; }
                    stalled[0] = true;
                    // Wakes the read that waits.
                    in.close();
                    return;
                }
            } catch (InterruptedException | IOException e) {}
        }, "SKM4 TV download watch");
        watch.setDaemon(true);
        watch.start();
        long all = 0;
        try {
            byte[] b = new byte[1 << 16];
            for (int n; (n = in.read(b)) >= 0; ) {
                synchronized (last) { last[0] = System.nanoTime(); }
                if ((all += n) > most) throw new IOException("too large");
                out.write(b, 0, n);
                got.accept(all);
            }
        } catch (IOException e) {
            throw stalled[0] ? new IOException("nothing has come for " + quiet / 1000 + " s", e) : e;
        } finally {
            done[0] = true;
            watch.interrupt();
        }
        if (stalled[0]) throw new IOException("nothing has come for " + quiet / 1000 + " s");
        return all;
    }

    /**
     * Unpacks the folder "platform" of the archive into libs. It is built next to its place and only moved there when the last file is in it, so a full disk or a
     * closed game never leaves something that looks ready. Unlike MCEF's own code it says when it fails, and it reads in small pieces.
     */
    public static void unpack(Path archive, Path libs, String platform, String stamp) throws IOException {
        Path fresh = libs.resolve(platform + ".new").toAbsolutePath().normalize(), place = libs.resolve(platform);
        delete(fresh);
        try (var tar = new TarArchiveInputStream(new GZIPInputStream(Files.newInputStream(archive), 1 << 16))) {
            byte[] b = new byte[1 << 16];
            for (TarArchiveEntry e; (e = tar.getNextEntry()) != null; ) {
                Path to = fresh.resolve(e.getName()).normalize();
                if (!to.startsWith(fresh)) throw new IOException("a name that leaves the folder: " + e.getName());
                if (e.isDirectory()) { Files.createDirectories(to); continue; }
                if (!e.isFile()) continue;
                Files.createDirectories(to.getParent());
                long all = 0;
                try (OutputStream out = Files.newOutputStream(to)) { for (int n; (n = tar.read(b)) >= 0; all += n) out.write(b, 0, n); }
                if (all != e.getSize()) throw new IOException("cut off: " + e.getName());
                if ((e.getMode() & 0100) != 0) to.toFile().setExecutable(true);
            }
            Path made = fresh.resolve(platform);
            if (!Files.isDirectory(made)) throw new IOException("the archive has no folder " + platform);
            Files.writeString(made.resolve(MARK), stamp);
            patiently(() -> {
                Files.deleteIfExists(place.resolve(MARK));
                delete(place);
                Files.move(made, place);
            });
        } finally { delete(fresh); }
    }

    private interface Step { void run() throws IOException; }
    /**
     * A virus scanner or the search index often holds a file that has just been written for a moment, and then Windows refuses to rename or delete its folder. Waits
     * up to half a minute for that; this runs in the download thread.
     */
    private static void patiently(Step step) throws IOException {
        long end = System.nanoTime() + 30_000_000_000L;
        while (true) {
            try { step.run(); return; }
            catch (FileSystemException e) {
                if (System.nanoTime() > end) throw e;
                try { Thread.sleep(500); }
                catch (InterruptedException i) { throw e; }
            }
        }
    }

    /** Is everything there, for this version of the browser? */
    public static boolean complete(Path folder, String stamp) {
        try { return Files.readString(folder.resolve(MARK)).equals(stamp); }
        catch (IOException e) { return false; }
    }

    private static void delete(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) throws IOException { Files.delete(f); return FileVisitResult.CONTINUE; }
            @Override public FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException { if (e != null) throw e; Files.delete(d); return FileVisitResult.CONTINUE; }
        });
    }
}
