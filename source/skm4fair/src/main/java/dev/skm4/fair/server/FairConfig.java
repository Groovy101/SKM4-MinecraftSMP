package dev.skm4.fair.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.skm4.fair.SKM4Fair;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** config/skm4fair/fairplay.json on the server. Clients never read it. */
public final class FairConfig {
    public String _help = "packUrl: the pack.toml players sync from; its mods and packs are approved. recheckMinutes: how often a player's "
        + "game is asked again (0 = only on join and after a pack change). answerSeconds: how long a game may take to answer before "
        + "admins hear about it. alertUnknownFiles: also message admins about mods that aren't in the pack, not only about x-ray. "
        + "askModrinth: look up what an unknown file is by its fingerprint; nothing about the player is sent. "
        + "miningCheck: watch how easily players find buried diamonds and ancient debris. alertMining: also say so in the chat; off until you have "
        + "seen what is normal here, the page shows it either way. oreFinderItems: items that show ores to anybody; "
        + "what is found near where they were just used doesn't count.";
    public String packUrl = "https://groovy101.github.io/SKM4-MinecraftSMP/pack.toml";
    public int recheckMinutes = 10;
    public int answerSeconds = 180;
    public boolean alertUnknownFiles = true;
    public boolean askModrinth = true;
    public boolean miningCheck = true;
    public boolean alertMining = false;
    public List<String> oreFinderItems = List.of("botania:divining_rod");

    private static FairConfig current = new FairConfig();

    public static FairConfig get() {
        return current;
    }

    static Path dir() {
        return SKM4Fair.gameDir().resolve("config").resolve("skm4fair");
    }

    static void load() {
        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Path file = dir().resolve("fairplay.json");
        try {
            if (Files.exists(file)) {
                FairConfig c = gson.fromJson(Files.readString(file), FairConfig.class);
                if (c == null) {
                    throw new IOException("empty file");
                }
                c.oreFinderItems = c.oreFinderItems == null ? List.of() : c.oreFinderItems;
                c.packUrl = c.packUrl == null ? "" : c.packUrl.trim();
                c.recheckMinutes = Math.clamp(c.recheckMinutes, 0, 1440);
                c.answerSeconds = Math.clamp(c.answerSeconds, 30, 3600);
                current = c;
            } else {
                current = new FairConfig();
                Approved.save(file, current);
            }
        } catch (IOException | RuntimeException e) {
            SKM4Fair.LOG.error("[SKM4 fair play] Could not read {}: {}. Using the built-in settings.", file, e.toString());
            current = new FairConfig();
        }
    }
}
