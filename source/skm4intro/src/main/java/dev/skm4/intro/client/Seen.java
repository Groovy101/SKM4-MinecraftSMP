package dev.skm4.intro.client;

import dev.skm4.intro.SKM4Intro;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;

/** For worlds of your own: one viewing for all of them. Servers remember it themselves. */
final class Seen {
    private Seen() {}

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("skm4intro").resolve("seen_in_own_worlds.txt"); }

    static boolean already() {
        try {
            return Files.exists(file()) && Integer.parseInt(Files.readString(file()).strip()) >= SKM4Intro.EDITION;
        } catch (IOException | NumberFormatException e) {
            return false;
        }
    }

    static void remember() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), SKM4Intro.EDITION + "\n");
        } catch (IOException e) {
            SKM4Intro.LOG.warn("[SKM4 Intro] Could not remember that the film was seen: {}", e.toString());
        }
    }
}
