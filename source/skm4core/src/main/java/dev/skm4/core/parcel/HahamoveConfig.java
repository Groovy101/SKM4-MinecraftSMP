package dev.skm4.core.parcel;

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
 * config/skm4core/hahamove.json, server only: the player parcel service. Written with these defaults the first time.
 * Money is in sen (Lightman's Currency's smallest coin): 2000 = RM20.
 */
public final class HahamoveConfig {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public boolean enabled = true;
    /** What one parcel costs the sender, in sen. */
    public long priceSen = 2000;
    /** Charged when a player called the van and then cancels it (button, call key again), ignores the rider or walks away / logs out. */
    public long cancelFeeSen = 500;
    /** Insurance care: on top of the cancellation fee when a player hurts the rider away, kills him or blows up the van. */
    public long insuranceSen = 200;
    /** Hurting a rider away, killing him or wrecking a van is a strike. The first this many strikes are warnings. */
    public int warnings = 3;
    /** Then each further strike blocks the player from Hahamove (calls and deliveries) for these minutes; the last repeats. Strikes reset at server start. */
    public int[] blockMinutes = {5, 20, 60};
    /** After any cancel (free or with the fee) no new call for this long. */
    public int cancelCooldownSeconds = 60;
    /** Given back to the sender when the receiver refuses the parcel or never collects it. */
    public long refundSen = 1000;
    /** How long a parcel travels before the rider brings it. */
    public int deliverySeconds = 60;
    /** A parcel nobody collects goes back to the sender after this many days. */
    public int returnAfterDays = 7;
    /** How long the rider waits to be clicked before he leaves. */
    public int waitSeconds = 120;
    /** After he was ignored, a delivery is tried again this much later. */
    public int snoozeMinutes = 5;
    /** No deliveries in the first seconds after joining. */
    public int loginDelaySeconds = 30;
    /** After /hahamove, finding a courier takes a random time between these (seconds) before the van sets off. */
    public int findMinSeconds = 10, findMaxSeconds = 30;
    /** Time between two calls by the same player when nothing was sent. */
    public int callCooldownSeconds = 30;
    /** He always comes in the van: no room to drive and park (tunnels, small rooms) means no call. False: on foot, anywhere. */
    public boolean useVan = true;
    /** Shulker boxes and bundles with items inside can't be sent: one stack must stay one stack. */
    public boolean blockFilledContainers = true;

    static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("skm4core").resolve("hahamove.json");
    }

    public static HahamoveConfig load() {
        Path file = file();
        HahamoveConfig cfg = null;
        boolean exists = Files.exists(file);
        if (exists) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                cfg = GSON.fromJson(r, HahamoveConfig.class);
            } catch (Exception e) {
                SKM4Core.LOG.error("[SKM4] Could not read {}: {}. Using defaults.", file, e.toString());
            }
        }
        if (cfg == null) {
            cfg = new HahamoveConfig();
            // A file with a typo is left alone, so the admin's settings aren't lost; defaults are used until it is fixed.
            if (!exists) try {
                Files.createDirectories(file.getParent());
                try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                    GSON.toJson(cfg, w);
                }
            } catch (IOException e) {
                SKM4Core.LOG.error("[SKM4] Could not write {}: {}", file, e.toString());
            }
        }
        cfg.priceSen = Math.max(0, cfg.priceSen);
        cfg.cancelFeeSen = Math.max(0, cfg.cancelFeeSen);
        cfg.insuranceSen = Math.max(0, cfg.insuranceSen);
        cfg.warnings = Math.clamp(cfg.warnings, 0, 100);
        if (cfg.blockMinutes == null || cfg.blockMinutes.length == 0) cfg.blockMinutes = new int[]{5, 20, 60};
        for (int i = 0; i < cfg.blockMinutes.length; i++) cfg.blockMinutes[i] = Math.clamp(cfg.blockMinutes[i], 1, 10080);
        cfg.cancelCooldownSeconds = Math.clamp(cfg.cancelCooldownSeconds, 0, 3600);
        cfg.refundSen = Math.clamp(cfg.refundSen, 0, cfg.priceSen);
        cfg.deliverySeconds = Math.clamp(cfg.deliverySeconds, 0, 86400);
        cfg.returnAfterDays = Math.clamp(cfg.returnAfterDays, 1, 365);
        cfg.waitSeconds = Math.clamp(cfg.waitSeconds, 20, 1800);
        cfg.snoozeMinutes = Math.clamp(cfg.snoozeMinutes, 1, 600);
        cfg.loginDelaySeconds = Math.clamp(cfg.loginDelaySeconds, 0, 3600);
        cfg.callCooldownSeconds = Math.clamp(cfg.callCooldownSeconds, 0, 3600);
        cfg.findMinSeconds = Math.clamp(cfg.findMinSeconds, 0, 600);
        cfg.findMaxSeconds = Math.clamp(cfg.findMaxSeconds, cfg.findMinSeconds, 600);
        return cfg;
    }
}
