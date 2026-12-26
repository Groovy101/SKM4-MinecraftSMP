package dev.skm4.menu;

import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** config/skm4menu.txt: name = value, one per line. */
final class Settings {
    /** Address behind the Join button. Empty: the SKM4 entry of the server list, and without one the list itself. */
    static String server = "";
    static boolean on = true, sounds = true, pause = true, inventory = true;

    private Settings() {}

    static void load() {
        Path p = FMLPaths.CONFIGDIR.get().resolve("skm4menu.txt");
        try {
            if (!Files.exists(p)) {
                Files.write(p, List.of("# SKM4 menu", "# Address behind the JOIN SKM4 button, for example play.example.com:25565.", "# Empty: the entry with SKM4 in its name from the server list; without one the button opens the list.",
                        "server =", "# false brings the normal menu of the game back.", "enabled = true", "# false: the pause menu (Escape) and its pages keep the look of the game.", "pause = true", "# false: hotbar, inventory, chests and the small buttons keep the look of the game. Works after a restart.", "inventory = true", "# Sounds of the buttons and of the school.", "sounds = true"));
                return;
            }
            for (String line : Files.readAllLines(p)) {
                int i = line.indexOf('=');
                if (line.startsWith("#") || i < 0) continue;
                String v = line.substring(i + 1).trim();
                switch (line.substring(0, i).trim()) {
                    case "server" -> server = v;
                    case "enabled" -> on = !v.equals("false");
                    case "pause" -> pause = !v.equals("false");
                    case "inventory" -> inventory = !v.equals("false");
                    case "sounds" -> sounds = !v.equals("false");
                    default -> {}
                }
            }
        } catch (IOException e) {
            SKM4Menu.LOG.warn("[SKM4 Menu] Could not read {}", p, e);
        }
    }
}
