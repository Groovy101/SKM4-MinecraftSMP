package dev.skm4.intro.client;

import dev.skm4.intro.SKM4Intro;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;

/** For worlds of your own: one viewing for all of them. Servers remember it themselves. The file holds the edition, and the number of tries as long as it hasn't been seen to the end. */
final class Seen {
    /** A film that never gets to its end, or even takes the game with it, must not come at every start of a world. */
    private static final int TRIES = 3;

    private Seen() {}

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("skm4intro").resolve("seen_in_own_worlds.txt"); }

    /** Edition and tries. -1 tries: seen. */
    private static int[] read() {
        try {
            if (!Files.exists(file())) return new int[] {0, 0};
            String[] s = Files.readString(file()).strip().split("\\s+");
            return new int[] {Integer.parseInt(s[0]), s.length > 1 ? Integer.parseInt(s[1]) : -1};
        } catch (IOException | NumberFormatException e) {
            return new int[] {0, 0};
        }
    }

    static boolean already() {
        int[] r = read();
        return r[0] > SKM4Intro.EDITION || r[0] == SKM4Intro.EDITION && (r[1] < 0 || r[1] >= TRIES);
    }

    /** Before the first picture, because after a crash nobody can write it any more. False: it can't be counted, so better no film. */
    static boolean tried() {
        int[] r = read();
        return write(SKM4Intro.EDITION + " " + (r[0] == SKM4Intro.EDITION ? Math.max(0, r[1]) + 1 : 1));
    }

    static void remember() { write(Integer.toString(SKM4Intro.EDITION)); }

    private static boolean write(String s) {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), s + "\n");
            return true;
        } catch (IOException e) {
            SKM4Intro.LOG.warn("[SKM4 Intro] Could not remember that the film was seen: {}", e.toString());
            return false;
        }
    }
}
