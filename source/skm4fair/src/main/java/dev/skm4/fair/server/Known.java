package dev.skm4.fair.server;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Mod ids that say what a jar is for. Only whole ids count, never a part of one: "ore" is in moreculling, "ray" is in half the
 * anti-cheats. And only files that aren't in the pack get this far.
 */
final class Known {
    /** X-ray mods, and cheat clients that have x-ray built in. Nothing else is called this. */
    private static final Set<String> XRAY = Set.of("xray", "advancedxrayfabric", "advancedxray", "xtoxray", "xrayorevision", "wurst", "forgewurst",
        "meteorclient", "meteorrejects", "liquidbounce", "bleachhack", "thunderhack", "baritoe", "baritone", "rusherhack");
    /** The same, but plain words that any mod could have as its id. These need a second sign. */
    private static final Set<String> MAYBE = Set.of("asteroid", "blockfinder", "orehighlighter", "aristois");
    /** In the title or the summary of a project on Modrinth. */
    private static final Pattern SUSPECT = Pattern.compile("(?i)\\bx-?ray|\\besp\\b|\\bore.?(finder|highlight|radar|detector|outline)|find.{0,20}\\bores\\b"
        + "|free.?cam|full.?bright|\\bcheat|\\bhack|seed.?(crack|map)|baritone|chest.?(finder|tracker)|world.?download");

    private static final String CAMERA = "a free camera, which can look into caves and through walls";
    private static final String LIGHT = "full brightness, which makes dark caves bright";
    private static final String FINDER = "a finder that points out blocks or chests";
    private static final String SEED = "a tool that works out where things are from the world seed";
    /** Unfair or not is up to the server; x-ray it is not. */
    private static final Map<String, String> OTHER = Map.ofEntries(
        Map.entry("freecam", CAMERA), Map.entry("legacyfreecam", CAMERA), Map.entry("freecamspectator", CAMERA), Map.entry("zergatulfreecam", CAMERA),
        Map.entry("freecamera", CAMERA), Map.entry("smoothfreecam", CAMERA), Map.entry("cameratweaks", CAMERA), Map.entry("tweakeroo", CAMERA), Map.entry("cmdcam", CAMERA),
        Map.entry("fullbright", LIGHT), Map.entry("fullbrightnesstoggle", LIGHT), Map.entry("optimizedfullbright", LIGHT),
        Map.entry("sodiumfullbright", LIGHT), Map.entry("dynamicfullbright", LIGHT), Map.entry("gammautils", LIGHT), Map.entry("gjeb", LIGHT),
        Map.entry("fastfind", FINDER), Map.entry("espmod", FINDER), Map.entry("orehighlight", FINDER), Map.entry("lpctools", FINDER),
        Map.entry("journeymaporeheatmap", FINDER), Map.entry("oreradar", FINDER), Map.entry("oredetector", FINDER),
        Map.entry("simpleoredetector", FINDER), Map.entry("blockhighlighter", FINDER), Map.entry("nicewurst", "a cheat client with some cheats taken out"),
        Map.entry("seedcrackerx", SEED), Map.entry("seedmapper", SEED), Map.entry("wdl", "a tool that copies the world to the player's computer"));

    private Known() {
    }

    /** @param secondSign something else points to x-ray as well */
    static boolean isXray(String ids, boolean secondSign) {
        for (String id : ids.split(", ")) {
            // "x_ray" is a harmless data pack that would look the same without the line.
            if (!id.equals("x_ray") && (XRAY.contains(plain(id)) || secondSign && MAYBE.contains(plain(id)))) {
                return true;
            }
        }
        return false;
    }

    static boolean isSuspect(Modrinth.Entry m) {
        return SUSPECT.matcher(m.title() + " " + m.about()).find();
    }

    /** What a mod does, in words, or empty. */
    static String about(String ids) {
        for (String id : ids.split(", ")) {
            String s = OTHER.get(plain(id));
            if (s != null) {
                return s;
            }
        }
        return "";
    }

    /** Connector turns "-" into "_" in ids, so neither counts. */
    private static String plain(String id) {
        return id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
}
