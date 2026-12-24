package dev.skm4.fair.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Looks into a jar that isn't in the pack: does one class name a whole row of ores, and does the jar draw in the world or change how
 * blocks are drawn? Ore finders do both. So do a few big content mods, which makes this a hint and never proof.
 */
final class OreScan {
    /** Each ore by its Mojang name, its id, and the name Fabric mods are compiled with. */
    private static final List<Pattern> ORES = List.of(ore("coal", 10418), ore("iron", 10212), ore("copper", 27120), ore("gold", 10571),
        ore("redstone", 10080), ore("emerald", 10013), ore("lapis", 10090), ore("diamond", 10442), ore("nether_quartz", 10213),
        ore("nether_gold", 23077), Pattern.compile("(?i)ancient_debris|field_22109"));
    private static final List<String> DRAWS = List.of("RenderLevelStageEvent", "WorldRenderEvents", "class_761", "LevelRenderer", "VisGraph",
        "class_852", "shouldRenderFace", "method_9607", "shouldDrawSide", "isFaceCulled");
    /** Recipes, world generation and the like name many ores for good reasons. */
    private static final Pattern HARMLESS = Pattern.compile("(?i)datagen|/data/|recipe|loot|registr|worldgen|world/gen|/init/|tag");
    private static final int ENOUGH = 5;

    private OreScan() {
    }

    private static Pattern ore(String name, int fabric) {
        return Pattern.compile("(?i)(?<![a-z])(deepslate_)?" + name + "_ore|field_" + fabric + "\\b");
    }

    static boolean findsOres(Path jar) {
        boolean ores = false;
        boolean draws = false;
        try (ZipFile z = new ZipFile(jar.toFile())) {
            for (ZipEntry e : z.stream().filter(e -> e.getName().endsWith(".class")).toList()) {
                String s;
                try (var in = z.getInputStream(e)) {
                    s = new String(in.readNBytes(2 << 20), StandardCharsets.ISO_8859_1);
                }
                draws = draws || DRAWS.stream().anyMatch(s::contains);
                boolean maybe = s.contains("_ORE") || s.contains("_ore") || s.contains("field_10");
                if (!ores && maybe && !HARMLESS.matcher(e.getName()).find()) {
                    ores = ORES.stream().filter(p -> p.matcher(s).find()).count() >= ENOUGH;
                }
                if (ores && draws) {
                    return true;
                }
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return false;
    }
}
