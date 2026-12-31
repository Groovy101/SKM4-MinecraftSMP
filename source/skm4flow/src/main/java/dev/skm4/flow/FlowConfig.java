package dev.skm4.flow;

import net.neoforged.neoforge.common.ModConfigSpec;

final class FlowConfig {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue ARRIVAL, DEPARTURE, TITLE, FRIENDS, NOTICES, GLOW, COMPANION, SMOOTH, CUBES, SOFT;

    static {
        var b = new ModConfigSpec.Builder();
        ARRIVAL = flag(b, "arrival", "The camera glides down to you and a whirlwind of petals brings you in when you join.");
        DEPARTURE = flag(b, "departure", "The wind carries you off in petals before the game disconnects (1.6 seconds, a click skips it). With a special entrance its own way out is played, about four seconds.");
        TITLE = flag(b, "leaveToTitle", "Leaving a server ends at the title screen instead of the server list.");
        FRIENDS = flag(b, "friends", "Other players near you also appear and disappear in the wind when they join or leave.");
        NOTICES = flag(b, "notices", "A small card with the player's face when somebody joins or leaves.");
        GLOW = flag(b, "glow", "Light around the petals and the player. Works without shaders, and is turned down by itself when a shader pack is on.");
        COMPANION = flag(b, "companion", "Your own character stands in the title screen, and vanishes in petals when you join.");
        SMOOTH = flag(b, "smoothLoading", "Keeps the loading picture moving while the game is busy loading. Switch this off if joining makes trouble with another mod.");
        CUBES = b.comment("The cubes of the skin fly in the whirlwind too. Off: only petals, and the player forms inside them.")
                .translation("skm4flow.configuration.cubes").define("cubes", false);
        SOFT = b.comment("Halve the brightness of the flashes. Also on when Minecraft's own Hide Lightning Flashes is on.")
                .translation("skm4flow.configuration.softFlash").define("softFlash", false);
        SPEC = b.build();
    }

    private static ModConfigSpec.BooleanValue flag(ModConfigSpec.Builder b, String name, String comment) {
        return b.comment(comment).translation("skm4flow.configuration." + name).define(name, true);
    }

    private static boolean on(ModConfigSpec.BooleanValue v) { return !SPEC.isLoaded() || v.get(); }

    static boolean arrival() { return on(ARRIVAL); }
    static boolean departure() { return on(DEPARTURE); }
    static boolean leaveToTitle() { return on(TITLE); }
    static boolean friends() { return on(FRIENDS); }
    static boolean cubes() { return Boolean.getBoolean("skm4flow.cubes") || SPEC.isLoaded() && CUBES.get(); }
    static boolean glow() { return on(GLOW); }
    static boolean companion() { return on(COMPANION); }
    static boolean smooth() { return on(SMOOTH); }
    static boolean notices() { return on(NOTICES); }

    static float flash() {
        boolean soft = SPEC.isLoaded() && SOFT.get()
                || net.minecraft.client.Minecraft.getInstance().options.hideLightningFlash().get();
        return soft ? 0.5F : 1.0F;
    }
}
