package dev.skm4.quick.mods;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.FutureTask;

import com.google.common.hash.HashCode;
import org.apache.logging.log4j.Logger;

/** PFMGenerator.collectFiles for many files at once: the same files, the same check of the whole content, the same order. */
public final class PfmFiles {
    private static File earlyFolder;
    private static FutureTask<List<String>> early;

    /**
     * Starts reading while the other mods are still being made, on a few threads, so that the answer is there when it is needed 15 seconds later.
     * Nothing writes in that folder in between.
     */
    public static synchronized void start(File directory, Logger log) {
        if (!directory.isDirectory()) return;
        earlyFolder = directory.getAbsoluteFile();
        early = new FutureTask<>(() -> read(Math.min(3, Runtime.getRuntime().availableProcessors()), directory, false, log));
        Thread thread = new Thread(early, "SKM4 Quick furniture files");
        thread.setDaemon(true);
        thread.start();
    }

    /** The early answer counts once, for the first check of a start. After that the files can be new and are read again. */
    public static List<String> get(File directory, boolean hidden, Logger log) throws Exception {
        FutureTask<List<String>> task = null;
        synchronized (PfmFiles.class) {
            if (!hidden && early != null && directory.getAbsoluteFile().equals(earlyFolder)) {
                task = early;
                early = null;
            }
        }
        return task != null ? task.get() : read(Math.max(1, Runtime.getRuntime().availableProcessors() - 1), directory, hidden, log);
    }

    private static List<String> read(int threads, File directory, boolean hidden, Logger log) {
        return Workers.map(threads, List.of(directory), dir -> folder(dir, hidden, log)).getFirst();
    }

    private static List<String> folder(File directory, boolean hidden, Logger log) {
        File[] found = directory.listFiles();
        if (found == null) return List.of();
        List<File> files = new ArrayList<>(Arrays.asList(found));
        files.removeIf(file -> file.getName().equals("pfmCacheData.json"));
        files.sort(Comparator.comparing(File::getName));
        return files.parallelStream().flatMap(file -> {
            try {
                if (!hidden && Files.isHidden(file.toPath())) return null;
                return (file.isDirectory() ? folder(file, hidden, log) : content(file, log)).stream();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).toList();
    }

    private static List<String> content(File file, Logger log) throws IOException {
        try (FileInputStream stream = new FileInputStream(file)) {
            try {
                return List.of(HashCode.fromBytes(stream.readAllBytes()).toString());
            } catch (Exception e) {
                log.warn("File {} was less than 1 byte or invalid, skipping, {}", file.getName(), e);
                return List.of();
            }
        }
    }
}
