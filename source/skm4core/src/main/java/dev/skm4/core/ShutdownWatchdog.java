package dev.skm4.core;

import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Makes a dedicated server process end after /stop.
 *
 * <p>On Linux the server saved and stopped normally, but the JVM stayed alive because a mod left a
 * non-daemon thread pool running ("pool-N-thread-1"). Hosting panels and restart scripts then wait
 * forever. 20 seconds after the server has fully stopped (worlds already saved), this logs which
 * threads are still holding the JVM and exits. If shutdown hooks hang too, it halts 10 seconds later.
 * It never runs on a client, so leaving a singleplayer world is not affected.
 */
public final class ShutdownWatchdog {
    private static final long EXIT_AFTER_MS = 20_000;
    private static final long HALT_AFTER_MS = 10_000;

    private ShutdownWatchdog() {}

    public static void onServerStopped(ServerStoppedEvent event) {
        if (!event.getServer().isDedicatedServer()) return;
        Thread watchdog = new Thread(ShutdownWatchdog::run, "SKM4 shutdown watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    private static void run() {
        try {
            Thread.sleep(EXIT_AFTER_MS);
        } catch (InterruptedException e) {
            return;
        }
        List<String> holders = Thread.getAllStackTraces().entrySet().stream()
                .filter(e -> e.getKey().isAlive() && !e.getKey().isDaemon())
                .filter(e -> !e.getKey().getName().equals("DestroyJavaVM"))
                .map(ShutdownWatchdog::describe)
                .collect(Collectors.toList());
        SKM4Core.LOG.warn("[SKM4] Server stopped {}s ago but the process is still running. Non-daemon threads: {}. Exiting now.",
                EXIT_AFTER_MS / 1000, holders.isEmpty() ? "none" : String.join(" | ", holders));

        Thread halter = new Thread(() -> {
            try {
                Thread.sleep(HALT_AFTER_MS);
            } catch (InterruptedException e) {
                return;
            }
            Runtime.getRuntime().halt(0);
        }, "SKM4 shutdown halter");
        halter.setDaemon(true);
        halter.start();
        Runtime.getRuntime().exit(0);
    }

    private static String describe(Map.Entry<Thread, StackTraceElement[]> e) {
        String frames = Arrays.stream(e.getValue()).limit(4)
                .map(StackTraceElement::toString)
                .collect(Collectors.joining(" < "));
        return e.getKey().getName() + " [" + frames + "]";
    }
}
