package dev.skm4.core.ride;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.skm4.core.SKM4Core;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * config/skm4core/gerak.json, server only: the Gerak ride service. Written with these defaults the first time.
 * Money is in sen: 5000 = RM50.
 */
public final class GerakConfig {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public boolean enabled = true;
    /** Base fare for one rider, to a player or a spot on the map. */
    public long soloSen = 5000;
    /** Base fare for two or three riders. */
    public long groupSen = 10000;
    /** Added for every started 100 blocks of distance (players and map spots, not stops). */
    public long perHundredBlocksSen = 100;
    /** Flat fare to an admin stop, any distance, any number of riders. */
    public long stopSen = 3000;
    /** Charged when the caller cancels after the car came, ignores it, walks away or logs out before Go. */
    public long cancelFeeSen = 500;
    /** How long the car waits for its caller to get in. */
    public int boardSeconds = 120;
    /** How long the car waits for Go once the caller sits in it. */
    public int goSeconds = 600;
    /** How long a ride request to another player stays open. */
    public int requestSeconds = 60;
    /** After any cancel, no new call for this long. */
    public int cancelCooldownSeconds = 60;
    /** After /gerak, finding a driver takes a random time between these (seconds) before the car sets off. */
    public int findMinSeconds = 10, findMaxSeconds = 30;
    /** No call while another Gerak car (coming, waiting or driving off) is this close: stops spam calls. */
    public int areaRadius = 48;
    /** Insurance care: on top of the cancellation fee when a player blows up a Gerak car. */
    public long insuranceSen = 200;
    /** Wrecking a car is a strike. The first this many strikes are warnings. */
    public int warnings = 3;
    /** Then each further strike blocks the player from Gerak for these minutes; the last repeats. Strikes reset at server start. */
    public int[] blockMinutes = {5, 20, 60};
    /** Side of one explored cell, in blocks: a map spot is allowed once the player has been near its cell. */
    public int exploreCell = 64;
    /** Cells this far around the player (in cells) count as explored as they move. */
    public int exploreRadius = 2;

    static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("skm4core").resolve("gerak.json");
    }

    public static GerakConfig load() {
        Path file = file();
        GerakConfig cfg = null;
        boolean exists = Files.exists(file);
        if (exists) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                cfg = GSON.fromJson(r, GerakConfig.class);
            } catch (Exception e) {
                SKM4Core.LOG.error("[SKM4] Could not read {}: {}. Using defaults.", file, e.toString());
            }
        }
        if (cfg == null) {
            cfg = new GerakConfig();
            if (!exists) try {
                Files.createDirectories(file.getParent());
                try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                    GSON.toJson(cfg, w);
                }
            } catch (IOException e) {
                SKM4Core.LOG.error("[SKM4] Could not write {}: {}", file, e.toString());
            }
        }
        cfg.soloSen = Math.max(0, cfg.soloSen);
        cfg.groupSen = Math.max(0, cfg.groupSen);
        cfg.perHundredBlocksSen = Math.max(0, cfg.perHundredBlocksSen);
        cfg.stopSen = Math.max(0, cfg.stopSen);
        cfg.cancelFeeSen = Math.max(0, cfg.cancelFeeSen);
        cfg.boardSeconds = Math.clamp(cfg.boardSeconds, 20, 1800);
        cfg.goSeconds = Math.clamp(cfg.goSeconds, 30, 7200);
        cfg.requestSeconds = Math.clamp(cfg.requestSeconds, 10, 600);
        cfg.cancelCooldownSeconds = Math.clamp(cfg.cancelCooldownSeconds, 0, 3600);
        cfg.areaRadius = Math.clamp(cfg.areaRadius, 0, 256);
        cfg.findMinSeconds = Math.clamp(cfg.findMinSeconds, 0, 600);
        cfg.findMaxSeconds = Math.clamp(cfg.findMaxSeconds, cfg.findMinSeconds, 600);
        cfg.insuranceSen = Math.max(0, cfg.insuranceSen);
        cfg.warnings = Math.clamp(cfg.warnings, 0, 100);
        if (cfg.blockMinutes == null || cfg.blockMinutes.length == 0) cfg.blockMinutes = new int[]{5, 20, 60};
        for (int i = 0; i < cfg.blockMinutes.length; i++) cfg.blockMinutes[i] = Math.clamp(cfg.blockMinutes[i], 1, 10080);
        cfg.exploreCell = Math.clamp(cfg.exploreCell, 16, 512);
        cfg.exploreRadius = Math.clamp(cfg.exploreRadius, 0, 8);
        return cfg;
    }

    /** Fare for a ride: stops are flat, everything else is the base for the group size plus distance. */
    public long fare(boolean stop, int riders, double blocks) {
        if (stop) return stopSen;
        long base = riders > 1 ? groupSen : soloSen;
        return base + (long) Math.ceil(Math.max(0, blocks) / 100.0) * perHundredBlocksSen;
    }
}
