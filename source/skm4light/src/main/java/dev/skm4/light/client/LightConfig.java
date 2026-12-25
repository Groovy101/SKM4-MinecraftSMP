package dev.skm4.light.client;

import net.neoforged.neoforge.common.ModConfigSpec;

final class LightConfig {
    static final ModConfigSpec SPEC;
    private static final ModConfigSpec.BooleanValue ENABLED, OTHERS, DROPS;

    static {
        var b = new ModConfigSpec.Builder();
        ENABLED = flag(b, "enabled", "Things that glow light up what is around them while they move.");
        OTHERS = flag(b, "others", "Also show the light of other players, mobs, burning things and TNT. Off: only your own.");
        DROPS = flag(b, "drops", "Glowing items on the ground and in item frames give light too.");
        SPEC = b.build();
    }

    private static ModConfigSpec.BooleanValue flag(ModConfigSpec.Builder b, String name, String comment) {
        return b.comment(comment).translation("skm4light.configuration." + name).define(name, true);
    }

    private static boolean on(ModConfigSpec.BooleanValue v) { return !SPEC.isLoaded() || v.get(); }

    static boolean enabled() { return on(ENABLED); }
    static boolean others() { return on(OTHERS); }
    static boolean drops() { return on(DROPS); }
}
