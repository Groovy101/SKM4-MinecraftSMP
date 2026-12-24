package dev.skm4.flow;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.zip.GZIPInputStream;

/**
 * Much of the first join is the game reading code it has never needed before, piece by piece, on the thread that also draws.
 * The names of those pieces are kept in a list, and are read in advance on a thread of their own while the title screen is open.
 * Nothing is started, only read. What another version of the pack no longer has is skipped.
 */
final class Warm {
    private static boolean done;

    private Warm() {}

    static void start() {
        if (done || !FlowConfig.smooth()) return;
        done = true;
        Thread t = new Thread(Warm::read, "SKM4 Flow reading ahead");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void read() {
        int read = 0, missing = 0;
        long began = System.nanoTime();
        try (InputStream in = Warm.class.getResourceAsStream("/assets/skm4flow/ahead.txt.gz")) {
            if (in == null) return;
            var lines = new BufferedReader(new InputStreamReader(new GZIPInputStream(in)));
            for (String name; (name = lines.readLine()) != null; ) {
                // As soon as somebody joins, all of the computer belongs to the game.
                if (Guest.loading()) break;
                try {
                    Class.forName(name, false, Warm.class.getClassLoader());
                    read++;
                } catch (ClassNotFoundException | LinkageError e) {
                    missing++;
                }
            }
        } catch (Exception e) {
            Flow.LOG.debug("[SKM4 Flow] Reading ahead stopped", e);
        }
        Flow.LOG.info("[SKM4 Flow] Read {} pieces of code ahead of joining in {} ms ({} are not in this pack)", read, (System.nanoTime() - began) / 1_000_000, missing);
    }
}
