package dev.skm4.core.client;

import dev.skm4.core.SKM4Core;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One-time move to the pack's key layout for installs made before pack 1.2.0.
 *
 * <p>The layout itself is config/defaultoptions/keybindings.txt, applied by the Default Options mod. That mod
 * leaves every key alone that is already in options.txt, so an older install would keep all the old clashes.
 * Here a key moves only if it still sits on the mod's own original key (old_default_keys.txt). A key the
 * player changed, or unbound, is never touched. Runs once per install (marker in client_migrations.txt).
 */
public final class KeyDefaultsFix {
    private static final String MARKER = "key_layout_v1";
    private static boolean done;

    private KeyDefaultsFix() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(KeyDefaultsFix::onTick);
    }

    /** First client tick: all keys are registered, options.txt is read and Default Options has set the new defaults. */
    private static void onTick(ClientTickEvent.Post event) {
        if (done) return;
        done = true;
        try {
            Path markerFile = FMLPaths.CONFIGDIR.get().resolve(SKM4Core.MODID).resolve("client_migrations.txt");
            List<String> markers = Files.exists(markerFile)
                    ? new ArrayList<>(Files.readAllLines(markerFile, StandardCharsets.UTF_8)) : new ArrayList<>();
            if (markers.stream().anyMatch(l -> l.trim().equals(MARKER))) return;

            Map<String, String> old = readOldDefaults();
            Minecraft mc = Minecraft.getInstance();
            int moved = 0;
            boolean layoutPresent = false;
            for (KeyMapping key : mc.options.keyMappings) {
                String before = old.get(key.getName());
                if (before == null || before.equals(id(key.getDefaultKey().getName(), key.getDefaultKeyModifier().name()))) continue;
                layoutPresent = true;
                if (!before.equals(id(key.getKey().getName(), key.getKeyModifier().name()))) continue;
                key.setToDefault();
                moved++;
            }
            if (!layoutPresent) return; // pack layout not loaded; try again next launch
            if (moved > 0) {
                KeyMapping.resetMapping();
                mc.options.save();
            }
            SKM4Core.LOG.info("[SKM4] Key layout: moved {} untouched keys to the pack's layout", moved);

            markers.add(MARKER);
            Files.createDirectories(markerFile.getParent());
            Files.write(markerFile, markers, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            SKM4Core.LOG.warn("[SKM4] Key layout step skipped", e);
        }
    }

    private static String id(String key, String modifier) {
        return key + ":" + modifier;
    }

    /** Lines: name=key:MODIFIER. */
    private static Map<String, String> readOldDefaults() throws IOException {
        Map<String, String> map = new HashMap<>();
        try (InputStream in = KeyDefaultsFix.class.getResourceAsStream("/assets/skm4core/old_default_keys.txt")) {
            if (in == null) throw new IOException("old_default_keys.txt missing");
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = reader.readLine()) != null; ) {
                int i = line.lastIndexOf('=');
                if (i > 0 && !line.startsWith("#")) map.put(line.substring(0, i), line.substring(i + 1).trim());
            }
        }
        return map;
    }
}
