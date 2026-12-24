package dev.skm4.core.mixin;

import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.FMLPaths;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Gives Xaero's minimap the colours of the school theme, once per install.
 *
 * <p>Xaero's reads its settings while mods start, in no fixed order, so this runs earlier: as the plugin of the mixin
 * config, before any mod class is loaded. A setting moves only if it is missing or still on Xaero's own default.
 * Anything the player changed stays, and after the first run nothing is touched again.
 */
public final class MinimapColours implements IMixinConfigPlugin {
    private static final String MARKER = "minimap_colours_v1";
    /** name, Xaero's default, ours. Colours are Xaero's numbers: 4 dark red, 6 gold, 9 blue. */
    private static final String[][] SETTINGS = {
            {"minimap_compass_shadow_color", "9", "6"},
            {"minimap_compass_north_shadow_color", "-1", "4"},
            {"minimap_frame_color", "9", "6"},
    };

    @Override
    public void onLoad(String mixinPackage) {
        if (!FMLLoader.getDist().isClient()) return;
        try {
            Path config = FMLPaths.CONFIGDIR.get(), markerFile = config.resolve("skm4core/client_migrations.txt");
            List<String> done = read(markerFile);
            if (done.stream().anyMatch(l -> l.trim().equals(MARKER))) return;

            Path profile = config.resolve("xaero/minimap/profiles/default.cfg");
            List<String> lines = read(profile);
            if (lines.isEmpty()) lines.add("profile_name = Default"); // new install: Xaero's fills in the rest
            for (String[] s : SETTINGS) {
                int at = -1;
                for (int i = 0; i < lines.size(); i++) if (lines.get(i).startsWith(s[0] + " =")) at = i;
                String ours = s[0] + " = " + s[2];
                if (at < 0) lines.add(ours);
                else if (lines.get(at).substring(lines.get(at).indexOf('=') + 1).trim().equals(s[1])) lines.set(at, ours);
            }
            write(profile, lines);
            done.add(MARKER);
            write(markerFile, done);
        } catch (IOException | RuntimeException e) {
            System.err.println("[SKM4] Minimap colours step skipped: " + e);
        }
    }

    private static List<String> read(Path file) throws IOException {
        return Files.exists(file) ? new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8)) : new ArrayList<>();
    }

    private static void write(Path file, List<String> lines) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
