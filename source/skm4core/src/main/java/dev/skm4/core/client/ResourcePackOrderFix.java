package dev.skm4.core.client;

import dev.skm4.core.SKM4Core;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * One-time fix for installs made before pack 1.1.2.
 *
 * <p>Their options.txt lists resource packs such as 3D Tankards but not "mod_resources", so the
 * game adds the mod resources on top and the mods' own models win over the packs. New installs get
 * the right order from the pack's options.txt, but packwiz never overwrites an existing options.txt.
 *
 * <p>This runs while mods are constructed, which is after options.txt is read and before the
 * selected packs are applied, so the first resource load already uses the fixed order. It runs once
 * per install (marker in config/skm4core/client_migrations.txt), so a player who later moves the
 * packs around by hand keeps their own order.
 */
public final class ResourcePackOrderFix {
    private static final String MARKER = "pack_order_v1";
    private static final String MOD_RESOURCES = "mod_resources";
    private static boolean saveOnFirstTick;

    private ResourcePackOrderFix() {}

    public static void apply() {
        try {
            Path markerFile = FMLPaths.CONFIGDIR.get().resolve(SKM4Core.MODID).resolve("client_migrations.txt");
            List<String> done = Files.exists(markerFile)
                    ? Files.readAllLines(markerFile, StandardCharsets.UTF_8) : new ArrayList<>();
            if (done.stream().anyMatch(l -> l.trim().equals(MARKER))) return;

            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.options == null) return; // not ready; try again next launch

            if (reorder(mc.options.resourcePacks)) {
                SKM4Core.LOG.info("[SKM4] Moved mod_resources below the file resource packs so packs like 3D Tankards apply");
                saveOnFirstTick = true;
                NeoForge.EVENT_BUS.addListener(ResourcePackOrderFix::onTick);
            }

            done.add(MARKER);
            Files.createDirectories(markerFile.getParent());
            Files.write(markerFile, done, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            SKM4Core.LOG.warn("[SKM4] Resource pack order fix skipped", e);
        }
    }

    /**
     * Puts "mod_resources" right above "vanilla"/"fabric" (index 0 is the bottom of the stack)
     * when any file pack sits below it or it is missing while file packs are selected.
     * Returns true if the list changed.
     */
    static boolean reorder(List<String> packs) {
        int firstFile = -1;
        for (int i = 0; i < packs.size(); i++) {
            if (packs.get(i).startsWith("file/")) { firstFile = i; break; }
        }
        if (firstFile < 0) return false;
        int modRes = packs.indexOf(MOD_RESOURCES);
        if (modRes >= 0 && modRes < firstFile) return false;

        if (modRes >= 0) packs.remove(modRes);
        int base = Math.max(packs.indexOf("vanilla"), packs.indexOf("fabric")) + 1;
        packs.add(Math.min(base, packs.size()), MOD_RESOURCES);
        return true;
    }

    private static void onTick(ClientTickEvent.Post event) {
        if (!saveOnFirstTick) return;
        saveOnFirstTick = false;
        Minecraft.getInstance().options.save();
    }
}
